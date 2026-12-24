import { sql } from "drizzle-orm";
import { getDb, setDb, type Db } from "@/db";
import * as schema from "@/db/schema";
import * as auth from "@/services/auth";
import * as family from "@/services/family";
import * as money from "@/services/money";

let ready = false;

/** In-process Postgres by default; set TEST_DATABASE_URL to use a real server. */
export async function freshDb() {
  if (!ready) {
    const url = process.env.TEST_DATABASE_URL;
    if (url) {
      const { drizzle } = await import("drizzle-orm/node-postgres");
      const { migrate } = await import("drizzle-orm/node-postgres/migrator");
      const { Pool } = await import("pg");
      const db = drizzle(new Pool({ connectionString: url, max: 10 }), { schema });
      await migrate(db, { migrationsFolder: "./drizzle" });
      setDb(db as unknown as Db);
    } else {
      const { PGlite } = await import("@electric-sql/pglite");
      const { drizzle } = await import("drizzle-orm/pglite");
      const { migrate } = await import("drizzle-orm/pglite/migrator");
      const db = drizzle(new PGlite(), { schema });
      await migrate(db, { migrationsFolder: "./drizzle" });
      setDb(db as unknown as Db);
    }
    ready = true;
  }
  await (await getDb()).execute(sql`truncate families, throttle_events, transactions, codes cascade`);
}

export const rs = (rupees: number) => rupees * 100;
export const PIN = "4821";
let n = 0;
let k = 0;
export const mobile = () => `9${String(++n).padStart(9, "0")}`;
export const key = () => `key-${++k}`;

export async function newFamily({ parent = 0, child = 0 } = {}) {
  const p = await auth.registerParent({ name: "Mr Sharma", mobile: mobile(), pin: PIN });
  const c = await family.addChild(p, { name: "Aarav Sharma", mobile: mobile(), pin: PIN });
  let left = parent + child;
  while (left > 0) {
    const part = Math.min(left, rs(50_000));
    await money.topUp(p, { amount: part, pin: PIN, key: key() });
    left -= part;
  }
  if (child) await money.sendToChild(p, { childId: c.id, amount: child, pin: PIN, key: key() });
  return { p, c };
}

export async function balance(userId: string) {
  const db = await getDb();
  const row = await db.query.wallets.findFirst({ where: (w, { eq }) => eq(w.userId, userId) });
  return row!.balance;
}

/** The ledger must always agree with itself: entries sum to zero, and to each wallet's balance. */
export async function ledgerProblems() {
  const db = await getDb();
  const bad = await db.execute(sql`
    select txn_id::text as id from entries group by txn_id having sum(amount_paise) <> 0
    union all
    select w.user_id::text from wallets w left join entries e on e.user_id = w.user_id
    group by w.user_id, w.balance_paise having w.balance_paise <> coalesce(sum(e.amount_paise), 0)
    union all
    select t.id::text from transactions t left join entries e on e.txn_id = t.id
    group by t.id, t.status having (t.status = 'success') <> (count(e.id) = 2)`);
  return (bad as unknown as { rows: unknown[] }).rows;
}
