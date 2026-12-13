// PocketWallet Cloud Persistence Adapter (with Optimistic CAS + Per-Instance Write Lock)
// Priority 1: Neon / Supabase Postgres when DATABASE_URL is configured
// Priority 2: Vercel Private Blob Store (pocketwallet-db) when BLOB_READ_WRITE_TOKEN is configured
// Priority 3: Ephemeral memory fallback for local unit tests

import { get as blobGet, put as blobPut } from '@vercel/blob';
import { neon } from '@neondatabase/serverless';

const BLOB_PATH = 'pocketwallet/db-state-v1.json';
let memoryFallback = null;
let pgInitialized = false;
let writeQueue = Promise.resolve();

export class ConflictError extends Error {
  constructor(message = 'Concurrent write detected; please retry.') {
    super(message);
    this.name = 'ConflictError';
    this.status = 409;
  }
}

export function getStorageMode() {
  if (process.env.DATABASE_URL) return 'postgres';
  if (process.env.BLOB_READ_WRITE_TOKEN) return 'vercel-blob';
  return 'memory';
}

// Serializes mutating requests within a warm Fluid Compute Node instance
export function withWriteLock(fn) {
  const run = writeQueue.then(fn, fn);
  writeQueue = run.then(() => {}, () => {});
  return run;
}

async function ensurePgTable(sql) {
  if (pgInitialized) return;
  await sql`
    CREATE TABLE IF NOT EXISTS pw_store_state (
      id         INTEGER PRIMARY KEY CHECK (id = 1),
      version    BIGINT NOT NULL DEFAULT 1,
      payload    JSONB NOT NULL,
      updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
    )
  `;
  pgInitialized = true;
}

async function streamToText(stream) {
  const reader = stream.getReader();
  const decoder = new TextDecoder();
  let out = '';
  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    out += decoder.decode(value, { stream: true });
  }
  out += decoder.decode();
  return out;
}

export async function loadStore(createInitialFn) {
  const mode = getStorageMode();

  if (mode === 'postgres') {
    const sql = neon(process.env.DATABASE_URL);
    await ensurePgTable(sql);
    const rows = await sql`SELECT version, payload FROM pw_store_state WHERE id = 1`;
    if (rows.length > 0 && rows[0].payload) {
      const parsed = typeof rows[0].payload === 'string' ? JSON.parse(rows[0].payload) : rows[0].payload;
      parsed.version = Number(rows[0].version || parsed.version || 1);
      return parsed;
    }
    const fresh = await createInitialFn();
    await saveStore(fresh, null);
    return fresh;
  }

  if (mode === 'vercel-blob') {
    try {
      const res = await blobGet(BLOB_PATH, { access: 'private', useCache: false });
      if (res && res.statusCode === 200 && res.stream) {
        const text = await streamToText(res.stream);
        if (text && text.trim()) return JSON.parse(text);
      }
    } catch (err) {
      const msg = String(err && err.message ? err.message : '');
      if (!/not found|404|does not exist/i.test(msg)) {
        throw err;
      }
    }
    const fresh = await createInitialFn();
    await saveStore(fresh, null);
    return fresh;
  }

  if (!memoryFallback) memoryFallback = await createInitialFn();
  return structuredClone(memoryFallback);
}

export async function saveStore(store, expectedVersion = null) {
  const mode = getStorageMode();
  const prevVersion = expectedVersion !== null ? Number(expectedVersion) : Number(store.version || 0);
  const nextVersion = prevVersion + 1;
  store.version = nextVersion;
  store.updatedAt = new Date().toISOString();

  if (mode === 'postgres') {
    const sql = neon(process.env.DATABASE_URL);
    await ensurePgTable(sql);
    const json = JSON.stringify(store);
    if (expectedVersion !== null) {
      const updated = await sql`
        UPDATE pw_store_state
        SET version = ${nextVersion}, payload = ${json}::jsonb, updated_at = NOW()
        WHERE id = 1 AND version = ${prevVersion}
        RETURNING version
      `;
      if (updated.length === 0) {
        throw new ConflictError();
      }
      return;
    }
    await sql`
      INSERT INTO pw_store_state (id, version, payload, updated_at)
      VALUES (1, ${nextVersion}, ${json}::jsonb, NOW())
      ON CONFLICT (id)
      DO UPDATE SET version = EXCLUDED.version, payload = EXCLUDED.payload, updated_at = NOW()
    `;
    return;
  }

  if (mode === 'vercel-blob') {
    await blobPut(BLOB_PATH, JSON.stringify(store), {
      access: 'private',
      addRandomSuffix: false,
      allowOverwrite: true,
      contentType: 'application/json'
    });
    return;
  }

  if (expectedVersion !== null && memoryFallback && Number(memoryFallback.version || 0) !== prevVersion) {
    throw new ConflictError();
  }
  memoryFallback = structuredClone(store);
}

export function resetMemoryStore() {
  memoryFallback = null;
}
