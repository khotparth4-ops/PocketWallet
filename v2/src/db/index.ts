import { mkdirSync } from "node:fs";
import { homedir } from "node:os";
import path from "node:path";
import type { PgDatabase, PgQueryResultHKT } from "drizzle-orm/pg-core";
import * as schema from "./schema";

export type Db = PgDatabase<PgQueryResultHKT, typeof schema>;
export type Tx = Parameters<Parameters<Db["transaction"]>[0]>[0];

const store = globalThis as unknown as { __pwDb?: Promise<Db> };

async function connect(): Promise<Db> {
  const url = process.env.DATABASE_URL;
  if (url) {
    const [{ drizzle }, { Pool }] = await Promise.all([import("drizzle-orm/node-postgres"), import("pg")]);
    const pool = new Pool({ connectionString: url, max: 5, idleTimeoutMillis: 5_000, connectionTimeoutMillis: 10_000 });
    pool.on("error", (error) => console.error("database connection dropped", error.message)); // the pool opens a new one
    return drizzle(pool, { schema }) as unknown as Db;
  }
  if (process.env.VERCEL) throw new Error("DATABASE_URL is not set. Add a Postgres database to this project.");

  // No database configured: run real Postgres inside this process. The data lives in the home folder and not in
  // the project, because sync tools such as OneDrive can damage a database that is in use.
  const [{ PGlite }, { drizzle }, { migrate }] = await Promise.all([
    import("@electric-sql/pglite"), import("drizzle-orm/pglite"), import("drizzle-orm/pglite/migrator"),
  ]);
  const dir = process.env.POCKETWALLET_DATA ?? path.join(homedir(), ".pocketwallet");
  mkdirSync(dir, { recursive: true });
  const db = drizzle(new PGlite(path.join(dir, "postgres")), { schema });
  await migrate(db, { migrationsFolder: path.join(process.cwd(), "drizzle") });
  return db as unknown as Db;
}

export function getDb(): Promise<Db> {
  store.__pwDb ??= connect().catch((error) => {
    store.__pwDb = undefined; // let the next request try again
    throw error;
  });
  return store.__pwDb;
}

/** Tests only. */
export function setDb(db: Db) {
  store.__pwDb = Promise.resolve(db);
}
