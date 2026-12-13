// PocketWallet Vercel Serverless API Router (Node.js Fluid Compute, Web Fetch API)
// Routes all /api/* traffic via vercel.json rewrite -> /api/router
import { loadStore, saveStore } from '../lib/db.js';
import { ApiError, createDemoStore, dispatchApi } from '../lib/engine.js';

const MAX_BODY_BYTES = 65536;
const COOKIE_NAME = 'pw_sid';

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

async function handle(request) {
  const url = new URL(request.url);
  const query = Object.fromEntries(url.searchParams.entries());
  const path = query.__pw_path ? '/api/' + query.__pw_path.replace(/^\/+/, '') : url.pathname;
  delete query.__pw_path;
  const cookies = parseCookies(request.headers.get('cookie') || '');
  const sessionToken = cookies[COOKIE_NAME] || null;
  const isHttps = url.protocol === 'https:' || request.headers.get('x-forwarded-proto') === 'https';

  let body = {};
  if (request.method === 'POST') {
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

  let store;
  try {
    store = await loadStore(createDemoStore);
  } catch (err) {
    return jsonResponse({ error: 'Database temporarily unavailable: ' + (err.message || 'Storage error') }, 503);
  }

  try {
    const res = dispatchApi(store, request.method, path, query, body, sessionToken);
    if (res.mutated) await saveStore(store);

    const headers = {};
    if (res.newSessionToken) headers['Set-Cookie'] = makeCookie(res.newSessionToken, 30 * 24 * 3600, isHttps);
    else if (res.clearSession) headers['Set-Cookie'] = makeCookie('', 0, isHttps);

    return jsonResponse(res.data, 200, headers);
  } catch (err) {
    if (err && err._mutated) {
      try { await saveStore(store); } catch {}
    }
    if (err instanceof ApiError) {
      const payload = { error: err.message };
      if (err.locked) payload.locked = true;
      return jsonResponse(payload, err.status || 400);
    }
    return jsonResponse({ error: err && err.message ? err.message : 'Internal server error' }, 500);
  }
}

export async function GET(request) {
  return handle(request);
}

export async function POST(request) {
  return handle(request);
}
