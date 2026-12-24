import { and, count, desc, eq, exists, gte, ilike, inArray, isNull, lt, or, sql, sum } from "drizzle-orm";
import { getDb } from "@/db";
import { capRaises, caps, notes, notifications, transactions, users, wallets } from "@/db/schema";
import { AppError } from "@/lib/errors";
import { CATEGORIES, cleanText, type Category } from "@/lib/rules";
import { istMonth, monthRange } from "@/lib/time";
import type { User } from "./auth";
import type { Txn } from "./ledger";

/** Who may see a transaction: the people in it, plus a parent for their own family. Used by every screen. */
function visibleTo(user: User) {
  if (user.role === "student") return or(eq(transactions.fromUserId, user.id), eq(transactions.toUserId, user.id))!;
  const inFamily = (column: typeof transactions.fromUserId | typeof transactions.toUserId) =>
    exists(sql`(select 1 from ${users} where ${users.id} = ${column} and ${users.familyId} = ${user.familyId})`);
  return or(inFamily(transactions.fromUserId), inFamily(transactions.toUserId))!;
}

export interface HistoryFilter {
  person?: string; category?: Category; status?: Txn["status"]; month?: string; search?: string; limit?: number;
}

export async function history(user: User, filter: HistoryFilter) {
  const range = filter.month ? monthRange(filter.month) : null;
  const like = filter.search?.trim() ? `%${filter.search.trim().replace(/[\\%_]/g, "\\$&")}%` : null;
  return (await getDb()).select().from(transactions).where(and(
    visibleTo(user),
    filter.person ? or(eq(transactions.fromUserId, filter.person), eq(transactions.toUserId, filter.person)) : undefined,
    filter.category ? eq(transactions.category, filter.category) : undefined,
    filter.status ? eq(transactions.status, filter.status) : undefined,
    range ? and(gte(transactions.createdAt, range.start), lt(transactions.createdAt, range.end)) : undefined,
    like ? or(...[transactions.toName, transactions.fromName, transactions.receiptNo, transactions.note, transactions.label].map((c) => ilike(c, like)),
      exists((await getDb()).select({ one: sql`1` }).from(notes).where(and(eq(notes.txnId, transactions.id), eq(notes.userId, user.id), ilike(notes.body, like))))) : undefined,
  )).orderBy(desc(transactions.createdAt), desc(transactions.id)).limit(filter.limit ?? 100);
}

export async function receipt(user: User, receiptNo: string) {
  const db = await getDb();
  const [row] = await db.select({ txn: transactions, note: notes.body }).from(transactions)
    .leftJoin(notes, and(eq(notes.txnId, transactions.id), eq(notes.userId, user.id)))
    .where(and(visibleTo(user), eq(transactions.receiptNo, receiptNo.replace(/[^\w-]/g, "").toUpperCase())));
  return row ? { ...row.txn, myNote: row.note } : null;
}

export async function setNote(user: User, txnId: string, text: string) {
  const db = await getDb();
  const [txn] = await db.select({ id: transactions.id }).from(transactions).where(and(visibleTo(user), eq(transactions.id, txnId)));
  if (!txn) throw new AppError("Receipt not found.", "not_found");
  if (!text.trim()) {
    await db.delete(notes).where(and(eq(notes.userId, user.id), eq(notes.txnId, txnId)));
    return;
  }
  const body = cleanText(text, "Note", 100);
  await db.insert(notes).values({ userId: user.id, txnId, body })
    .onConflictDoUpdate({ target: [notes.userId, notes.txnId], set: { body } });
}

export async function monthlyReport(viewer: User, childId: string, month: string) {
  const db = await getDb();
  const { start, end } = monthRange(month);
  const child = await db.query.users.findFirst({
    where: and(eq(users.id, childId), eq(users.familyId, viewer.familyId), eq(users.role, "student"), eq(users.status, "active")),
  });
  if (!child || (viewer.role === "student" && viewer.id !== childId)) throw new AppError("Child not found in your family.", "not_found");
  const during = and(gte(transactions.createdAt, start), lt(transactions.createdAt, end));
  const [spent, received, blocked, capRows, raises] = await Promise.all([
    db.select({ category: transactions.category, total: sum(transactions.amount) }).from(transactions)
      .where(and(during, eq(transactions.fromUserId, childId), eq(transactions.status, "success"), inArray(transactions.kind, ["payment", "wallet_transfer"])))
      .groupBy(transactions.category),
    db.select({ total: sum(transactions.amount) }).from(transactions)
      .where(and(during, eq(transactions.toUserId, childId), eq(transactions.status, "success"))),
    db.select({ n: count() }).from(transactions).where(and(during, eq(transactions.fromUserId, childId), eq(transactions.status, "blocked"))),
    db.select().from(caps).where(eq(caps.childId, childId)),
    db.select({ category: capRaises.category, total: sum(capRaises.amount) }).from(capRaises)
      .where(and(eq(capRaises.childId, childId), eq(capRaises.month, `${month}-01`))).groupBy(capRaises.category),
  ]);
  const categories = Object.fromEntries(CATEGORIES.map((c) => {
    const base = capRows.find((r) => r.category === c)?.amount;
    const cap = base === undefined ? null : base + Number(raises.find((r) => r.category === c)?.total ?? 0);
    return [c, { spent: Number(spent.find((r) => r.category === c)?.total ?? 0), cap }];
  })) as Record<Category, { spent: number; cap: number | null }>;
  return {
    child: { id: child.id, name: child.name }, month, categories,
    spent: CATEGORIES.reduce((total, c) => total + categories[c].spent, 0),
    received: Number(received[0]?.total ?? 0), blocked: blocked[0]!.n,
  };
}
export type Report = Awaited<ReturnType<typeof monthlyReport>>;

/** Spending for each of the last few months, oldest first. */
export async function spendingByMonth(viewer: User, childId: string, months: string[]) {
  const all = await Promise.all(months.map((m) => monthlyReport(viewer, childId, m)));
  return all.map((r) => ({ month: r.month, spent: r.spent }));
}

export async function walletBalance(userId: string) {
  const row = await (await getDb()).query.wallets.findFirst({ where: eq(wallets.userId, userId) });
  return row?.balance ?? 0;
}

export async function notificationsFor(user: User) {
  return (await getDb()).select().from(notifications).where(eq(notifications.userId, user.id))
    .orderBy(desc(notifications.createdAt), desc(notifications.id)).limit(60);
}

export async function unreadCount(user: User) {
  const [row] = await (await getDb()).select({ n: count() }).from(notifications)
    .where(and(eq(notifications.userId, user.id), isNull(notifications.readAt)));
  return row!.n;
}

export async function markAllRead(user: User) {
  await (await getDb()).update(notifications).set({ readAt: new Date() })
    .where(and(eq(notifications.userId, user.id), isNull(notifications.readAt)));
}

export const currentReport = (viewer: User, childId: string) => monthlyReport(viewer, childId, istMonth());
