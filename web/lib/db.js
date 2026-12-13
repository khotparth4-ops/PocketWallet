// PocketWallet Cloud Persistence Adapter
// Priority 1: Neon / Supabase Postgres when DATABASE_URL is configured
// Priority 2: Vercel Private Blob Store (pocketwallet-db) when BLOB_READ_WRITE_TOKEN is configured
// Priority 3: Ephemeral memory fallback for local unit tests

import { get as blobGet, put as blobPut } from '@vercel/blob';
import { neon } from '@neondatabase/serverless';

const BLOB_PATH = 'pocketwallet/db-state-v1.json';
let memoryFallback = null;
let pgInitialized = false;

export function getStorageMode() {
  if (process.env.DATABASE_URL) return 'postgres';
  if (process.env.BLOB_READ_WRITE_TOKEN) return 'vercel-blob';
  return 'memory';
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
    const rows = await sql`SELECT payload FROM pw_store_state WHERE id = 1`;
    if (rows.length > 0 && rows[0].payload) {
      return typeof rows[0].payload === 'string' ? JSON.parse(rows[0].payload) : rows[0].payload;
    }
    const fresh = createInitialFn();
    await saveStore(fresh);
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
      // First-time cold start (404 / blob not created yet) falls through to seed
      const msg = String(err && err.message ? err.message : '');
      if (!/not found|404|does not exist/i.test(msg)) {
        throw err;
      }
    }
    const fresh = createInitialFn();
    await saveStore(fresh);
    return fresh;
  }

  if (!memoryFallback) memoryFallback = createInitialFn();
  return structuredClone(memoryFallback);
}

export async function saveStore(store) {
  const mode = getStorageMode();
  store.version = (store.version || 0) + 1;
  store.updatedAt = new Date().toISOString();

  if (mode === 'postgres') {
    const sql = neon(process.env.DATABASE_URL);
    await ensurePgTable(sql);
    const json = JSON.stringify(store);
    await sql`
      INSERT INTO pw_store_state (id, version, payload, updated_at)
      VALUES (1, ${store.version}, ${json}::jsonb, NOW())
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

  memoryFallback = structuredClone(store);
}

export function resetMemoryStore() {
  memoryFallback = null;
}
