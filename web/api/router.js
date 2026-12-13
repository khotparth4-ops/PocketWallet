// PocketWallet Vercel Serverless API Router (Node.js Fluid Compute, Web Fetch API)
// Hardened: CSRF origin/content-type checks, per-IP rate limiting, serialized writes,
// optimistic CAS retry, and sanitized 5xx error responses.
import crypto from 'node:crypto';
import { ConflictError, loadStore, saveStore, withWriteLock } from '../lib/db.js';
import { ApiError, createDemoStore, dispatchApi } from '../lib/engine.js';

const MAX_BODY_BYTES = 65536;
const COOKIE_NAME = 'pw_sid';
const MAX_CONFLICT_RETRIES = 3;

const SENSITIVE_PATHS = new Set([
  '/api/auth/login',
  '/api/auth/register',
  '/api/student/lookup',
  '/api/demo/reset'
]);

const RATE_WINDOW_MS = 60_000;
const RATE_GENERAL_MAX = 90;
const RATE_SENSITIVE_MAX = 20;
const rateBuckets = new Map();

function checkRateLimit(ip, path) {
  const now = Date.now();
  const isSensitive = SENSITIVE_PATHS.has(path);
  const key = `${ip}:${isSensitive ? 'S' : 'G'}`;
  const max = isSensitive ? RATE_SENSITIVE_MAX : RATE_GENERAL_MAX;
  let list = rateBuckets.get(key);
  if (!list) {
    if (rateBuckets.size > 2000) {
      // Prune stale buckets to bound memory
      for (const [k, arr] of rateBuckets) {
        if (!arr.length || now - arr[arr.length - 1] > RATE_WINDOW_MS) rateBuckets.delete(k);
      }
    }
    list = [];
    rateBuckets.set(key, list);
  }
  while (list.length && now - list[0] > RATE_WINDOW_MS) list.shift();
  if (list.length >= max) {
    return false;
  }
  list.push(now);
  return true;
}

function getClientIp(request) {
  const fwd = request.headers.get('x-forwarded-for') || request.headers.get('x-real-ip') || '';
  return fwd.split(',')[0].trim() || 'local';
}

function parseCookies(header) {
  const out = {};
  if (!header) return out;
  for (const part of header.split(';')) {
    const eq = part.indexOf('=');
    if (eq > 0) {
      out[part.slice(0, eq).trim()] = decodeURIComponent(part.slice(eq + 1).trim());
    }
  }
  return out;
}

function makeCookie(value, maxAgeSec, isHttps) {
  const parts = [
    `${COOKIE_NAME}=${encodeURIComponent(value)}`,
    'Path=/',
    'HttpOnly',
    'SameSite=Lax',
    `Max-Age=${maxAgeSec}`
  ];
  if (isHttps) parts.push('Secure');
  return parts.join('; ');
}

function jsonResponse(payload, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: {
      'Content-Type': 'application/json; charset=utf-8',
      'Cache-Control': 'no-store',
      'X-Content-Type-Options': 'nosniff',
      'X-Frame-Options': 'DENY',
      'Referrer-Policy': 'no-referrer',
      ...extraHeaders
    }
  });
}

function validateCsrfPost(request, url) {
  // 1. Require application/json Content-Type on POST endpoints (prevents HTML form CSRF)
  const ct = (request.headers.get('content-type') || '').toLowerCase();
  if (!ct.includes('application/json')) {
    return 'POST requests must use Content-Type: application/json.';
  }
  // 2. Reject browser-declared cross-site requests
  const fetchSite = (request.headers.get('sec-fetch-site') || '').toLowerCase();
  if (fetchSite === 'cross-site') {
    return 'Cross-site requests are not allowed.';
  }
  // 3. Verify Origin matches request Host when present
  const origin = request.headers.get('origin');
  if (origin) {
    try {
      const originHost = new URL(origin).host.toLowerCase();
      const expectedHost = (request.headers.get('x-forwarded-host') || request.headers.get('host') || url.host).toLowerCase();
      if (originHost && expectedHost && originHost !== expectedHost) {
        return 'Cross-origin requests are not allowed.';
      }
    } catch {
      return 'Invalid Origin header.';
    }
  }
  return null;
}

async function handle(request) {
  const reqId = crypto.randomBytes(6).toString('hex');
  const url = new URL(request.url);
  const query = Object.fromEntries(url.searchParams.entries());
  const path = query.__pw_path ? '/api/' + query.__pw_path.replace(/^\/+/, '') : url.pathname;
  delete query.__pw_path;

  const clientIp = getClientIp(request);
  if (!checkRateLimit(clientIp, path)) {
    return jsonResponse(
      { error: 'Too many requests. Please wait a minute and try again.' },
      429,
      { 'Retry-After': '60' }
    );
  }

  const cookies = parseCookies(request.headers.get('cookie') || '');
  const sessionToken = cookies[COOKIE_NAME] || null;
  const isHttps = url.protocol === 'https:' || request.headers.get('x-forwarded-proto') === 'https';

  let body = {};
  if (request.method === 'POST') {
    const csrfErr = validateCsrfPost(request, url);
    if (csrfErr) {
      return jsonResponse({ error: csrfErr }, 403);
    }
    const raw = await request.text();
    if (Buffer.byteLength(raw, 'utf8') > MAX_BODY_BYTES) {
      return jsonResponse({ error: 'Request body too large.' }, 413);
    }
    if (raw.trim()) {
      try {
        const parsed = JSON.parse(raw);
        if (parsed && typeof parsed === 'object' && !Array.isArray(parsed)) body = parsed;
      } catch {
        return jsonResponse({ error: 'Malformed JSON body.' }, 400);
      }
    }
  }

  const executeAttempt = async () => {
    let store;
    try {
      store = await loadStore(createDemoStore);
    } catch (err) {
      console.error(JSON.stringify({ level: 'error', reqId, path, phase: 'loadStore', message: err?.message || 'Storage error' }));
      return jsonResponse({ error: 'Database temporarily unavailable.', requestId: reqId }, 503);
    }
    const expectedVersion = Number(store.version || 0);

    try {
      const res = await dispatchApi(store, request.method, path, query, body, sessionToken);
      if (res.mutated) await saveStore(store, expectedVersion);

      const headers = {};
      if (res.newSessionToken) headers['Set-Cookie'] = makeCookie(res.newSessionToken, 30 * 24 * 3600, isHttps);
      else if (res.clearSession) headers['Set-Cookie'] = makeCookie('', 0, isHttps);

      return jsonResponse(res.data, 200, headers);
    } catch (err) {
      if (err instanceof ConflictError) throw err;
      if (err && err._mutated) {
        try { await saveStore(store, expectedVersion); } catch (saveErr) {
          if (saveErr instanceof ConflictError) throw saveErr;
        }
      }
      if (err instanceof ApiError) {
        const payload = { error: err.message };
        if (err.locked) payload.locked = true;
        return jsonResponse(payload, err.status || 400);
      }
      console.error(JSON.stringify({ level: 'error', reqId, path, phase: 'dispatch', message: err?.message || 'Unknown error' }));
      return jsonResponse({ error: 'Internal server error.', requestId: reqId }, 500);
    }
  };

  const runWithRetries = async () => {
    for (let attempt = 1; attempt <= MAX_CONFLICT_RETRIES; attempt++) {
      try {
        return await executeAttempt();
      } catch (err) {
        if (err instanceof ConflictError && attempt < MAX_CONFLICT_RETRIES) continue;
        if (err instanceof ConflictError) {
          return jsonResponse({ error: 'Concurrent update conflict. Please retry.', requestId: reqId }, 409);
        }
        console.error(JSON.stringify({ level: 'error', reqId, path, phase: 'outer', message: err?.message || 'Unknown error' }));
        return jsonResponse({ error: 'Internal server error.', requestId: reqId }, 500);
      }
    }
    return jsonResponse({ error: 'Concurrent update conflict. Please retry.', requestId: reqId }, 409);
  };

  if (request.method === 'POST') {
    return withWriteLock(runWithRetries);
  }
  return executeAttempt();
}

export async function GET(request) {
  return handle(request);
}

export async function POST(request) {
  return handle(request);
}
