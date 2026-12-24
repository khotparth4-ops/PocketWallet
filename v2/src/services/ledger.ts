import { randomInt } from "node:crypto";
import { and, eq, gte, inArray, lt, sql, sum } from "drizzle-orm";
import type { Tx } from "@/db";
import { capRaises, caps, entries, jars, transactions, users, wallets } from "@/db/schema";
import { AppError } from "@/lib/errors";
import { formatShort } from "@/lib/money";
import { LIMITS, type Category } from "@/lib/rules";
import { istDate, monthRange } from "@/lib/time";
import type { User } from "./auth";

export type Txn = typeof transactions.$inferSelect;
type Party = { user: Pick<User, "id" | "name"> } | { external: "bank" | "merchant"; name: string };

// No 0/O or 1/I, so a receipt number can be read out loud and typed back.
const LETTERS = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
export const receiptNumber = (at = new Date()) =>
  `PW-${istDate(at).replaceAll("-", "")}-${Array.from({ length: 8 }, () => LETTERS[randomInt(LETTERS.length)]).join("")}`;

/** Locks wallets, always in the same order, so two transfers can never wait on each other forever. */
export async function lockWallets(tx: Tx, ...userIds: string[]) {
  const rows = await tx.select().from(wallets).where(inArray(wallets.userId, userIds)).orderBy(wallets.userId).for("update");
  return new Map(rows.map((r) => [r.userId, r.balance]));
}

/** If this exact click was already handled, returns what it did. Call after locking the wallet. */
export const alreadyDone = (tx: Tx, userId: string, key: string) =>
  tx.query.transactions.findFirst({ where: and(eq(transactions.createdBy, userId), eq(transactions.idempotencyKey, key)) });

export async function savedInJars(tx: Tx, childId: string) {
  const [row] = await tx.select({ total: sum(jars.saved) }).from(jars).where(eq(jars.childId, childId));
  return Number(row?.total ?? 0);
}

export async function spentThisMonth(tx: Tx, childId: string, category: Category, month: string) {
  const { start, end } = monthRange(month);
  const [row] = await tx.select({ total: sum(transactions.amount) }).from(transactions).where(and(
    eq(transactions.fromUserId, childId), eq(transactions.status, "success"), eq(transactions.category, category),
    inArray(transactions.kind, ["payment", "wallet_transfer"]),
    gte(transactions.createdAt, start), lt(transactions.createdAt, end),
  ));
  return Number(row?.total ?? 0);
}

/** This month's limit including any one-month raise, or null when the parent set none. */
export async function effectiveCap(tx: Tx, childId: string, category: Category, month: string) {
  const base = await tx.query.caps.findFirst({ where: and(eq(caps.childId, childId), eq(caps.category, category)) });
  if (!base) return null;
  const [raise] = await tx.select({ total: sum(capRaises.amount) }).from(capRaises)
    .where(and(eq(capRaises.childId, childId), eq(capRaises.category, category), eq(capRaises.month, `${month}-01`)));
  return base.amount + Number(raise?.total ?? 0);
}

/**
 * The only place money moves. Writes the transaction, its two ledger entries and both balances together.
 * Runs inside the caller's database transaction: if anything fails, everything is undone.
 */
export async function post(tx: Tx, input: {
  kind: Txn["kind"]; from: Party; to: Party; amount: number; createdBy: string | null; key?: string;
  category?: Category; label?: string | null; note?: string | null; createdAt?: Date;
}): Promise<Txn> {
  const { from, to, amount } = input;
  const [txn] = await tx.insert(transactions).values({
    receiptNo: receiptNumber(input.createdAt), kind: input.kind, status: "success",
    fromUserId: "user" in from ? from.user.id : null, toUserId: "user" in to ? to.user.id : null,
    fromName: "user" in from ? from.user.name : from.name, toName: "user" in to ? to.user.name : to.name,
    amount, category: input.category, label: input.label, note: input.note,
    createdBy: input.createdBy, idempotencyKey: input.key, createdAt: input.createdAt,
  }).returning();

  for (const [party, change] of [[from, -amount], [to, amount]] as const) {
    await tx.insert(entries).values({
      txnId: txn!.id, amount: change,
      ...("user" in party ? { userId: party.user.id } : { external: party.external }),
    });
    if (!("user" in party)) continue;
    const [wallet] = await tx.update(wallets).set({ balance: sql`${wallets.balance} + ${change}` })
      .where(and(
        eq(wallets.userId, party.user.id), sql`${wallets.balance} + ${change} between 0 and ${LIMITS.walletMax}`,
        // The account may have been closed while this payment waited for the wallet. Money sent there would be lost.
        change > 0 ? sql`exists (select 1 from users u where u.id = ${party.user.id} and u.status = 'active')` : undefined,
      ))
      .returning();
    if (!wallet) {
      const person = await tx.query.users.findFirst({ where: eq(users.id, party.user.id) });
      if (person?.status !== "active") throw new AppError(`${party.user.name}'s account has been closed.`);
      throw new AppError(change < 0
        ? "There isn't enough money in the wallet."
        : `${party.user.name}'s wallet can't hold more than ${formatShort(LIMITS.walletMax)}.`);
    }
  }
  return txn!;
}

export async function findChild(tx: Tx, parent: User, childId: string): Promise<User> {
  const child = /^[0-9a-f-]{36}$/i.test(childId) && parent.role === "parent"
    ? await tx.query.users.findFirst({
        where: and(eq(users.id, childId), eq(users.familyId, parent.familyId), eq(users.role, "student"), eq(users.status, "active")),
      })
    : undefined;
  if (!child) throw new AppError("Child not found in your family.", "not_found");
  return child;
}

export function requireRole(user: User, role: User["role"]) {
  if (user.role !== role) throw new AppError(`Only a ${role} can do this.`);
}
