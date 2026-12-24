import { and, count, eq, sql } from "drizzle-orm";
import { getDb, type Tx } from "@/db";
import { caps, childSettings, jars, requests, sessions, transactions, users, wallets } from "@/db/schema";
import { AppError } from "@/lib/errors";
import { CATEGORIES, checkLevel, checkNewPin, cleanMobile, cleanName, LIMITS, type Category } from "@/lib/rules";
import { istMonth } from "@/lib/time";
import { hashPin, requirePin, setPin, type User } from "./auth";
import { findChild, lockWallets, post, requireRole } from "./ledger";
import { notify, rearmLowBalance } from "./money";

export async function addChild(parent: User, input: { name: string; mobile: string; pin: string }): Promise<User> {
  requireRole(parent, "parent");
  const name = cleanName(input.name);
  const mobile = cleanMobile(input.mobile);
  const pinHash = await hashPin(checkNewPin(input.pin));
  return (await getDb()).transaction(async (tx) => {
    await lockWallets(tx, parent.id); // so two adds at once cannot both slip under the limit
    const [row] = await tx.select({ n: count() }).from(users)
      .where(and(eq(users.familyId, parent.familyId), eq(users.role, "student"), eq(users.status, "active")));
    if (row!.n >= LIMITS.children) throw new AppError(`A family can have up to ${LIMITS.children} children.`);
    const [child] = await tx.insert(users).values({ familyId: parent.familyId, role: "student", name, mobile, pinHash })
      .onConflictDoNothing({ target: users.mobile }).returning();
    if (!child) throw new AppError("That mobile number already has an account, and a number can belong to only one family.");
    await tx.insert(wallets).values({ userId: child.id });
    await tx.insert(childSettings).values({ childId: child.id });
    return child;
  });
}

export async function listChildren(parent: User) {
  const db = await getDb();
  const [rows, capRows] = await Promise.all([
    db.select({
      id: users.id, name: users.name, mobile: users.mobile, lockedAt: users.lockedAt, balance: wallets.balance,
      lowBalance: childSettings.lowBalance, allowance: childSettings.allowance, allowanceAuto: childSettings.allowanceAuto,
      saved: sql<number>`coalesce((select sum(${jars.saved}) from ${jars} where ${jars.childId} = ${users.id}), 0)::int`,
      allowancePaid: sql<boolean>`exists (select 1 from ${transactions} where ${transactions.createdBy} = ${parent.id}
        and ${transactions.idempotencyKey} = 'allowance:' || ${users.id} || ':' || ${istMonth()})`,
    }).from(users).innerJoin(wallets, eq(wallets.userId, users.id)).innerJoin(childSettings, eq(childSettings.childId, users.id))
      .where(and(eq(users.familyId, parent.familyId), eq(users.role, "student"), eq(users.status, "active"))).orderBy(users.createdAt, users.name),
    db.select({ childId: caps.childId, category: caps.category, amount: caps.amount }).from(caps)
      .innerJoin(users, eq(users.id, caps.childId)).where(eq(users.familyId, parent.familyId)),
  ]);
  return rows.map((row) => ({
    ...row,
    caps: Object.fromEntries(CATEGORIES.map((c) => [c, capRows.find((r) => r.childId === row.id && r.category === c)?.amount ?? null])) as
      Record<Category, number | null>,
  }));
}
export type Child = Awaited<ReturnType<typeof listChildren>>[number];

export async function getChild(parent: User, childId: string): Promise<Child> {
  requireRole(parent, "parent");
  const child = (await listChildren(parent)).find((c) => c.id === childId);
  if (!child) throw new AppError("Child not found in your family.", "not_found");
  return child;
}

export interface LimitsInput {
  caps?: Partial<Record<Category, number | null>>; // null removes the limit
  lowBalance?: number; allowance?: number; allowanceAuto?: boolean;
}

/** Checks everything first and saves in one database transaction, so a mistake in one box changes nothing. */
export async function setLimits(parent: User, childId: string, input: LimitsInput) {
  requireRole(parent, "parent");
  const capList = Object.entries(input.caps ?? {}) as [Category, number | null][];
  for (const [, amount] of capList) if (amount !== null) checkLevel(amount);
  if (input.lowBalance !== undefined) checkLevel(input.lowBalance);
  if (input.allowance !== undefined) checkLevel(input.allowance, LIMITS.toChild);
  await (await getDb()).transaction(async (tx) => {
    const child = await findChild(tx, parent, childId);
    const balance = (await lockWallets(tx, child.id)).get(child.id)!;
    for (const [category, amount] of capList) {
      if (amount === null) await tx.delete(caps).where(and(eq(caps.childId, child.id), eq(caps.category, category)));
      else await tx.insert(caps).values({ childId: child.id, category, amount })
        .onConflictDoUpdate({ target: [caps.childId, caps.category], set: { amount } });
    }
    const { lowBalance, allowance, allowanceAuto } = input;
    if (lowBalance !== undefined || allowance !== undefined || allowanceAuto !== undefined) {
      await tx.update(childSettings).set({ lowBalance, allowance, allowanceAuto }).where(eq(childSettings.childId, child.id));
      await rearmLowBalance(tx, child.id, balance);
    }
  });
}

export async function renameChild(parent: User, childId: string, newName: string, pin: string) {
  requireRole(parent, "parent");
  const name = cleanName(newName);
  await requirePin(parent, pin);
  await (await getDb()).transaction(async (tx) => {
    const child = await findChild(tx, parent, childId);
    await tx.update(users).set({ name }).where(eq(users.id, child.id));
    await notify(tx, child.id, `${parent.name} changed your name to ${name}.`);
  });
}

/** For a child who forgot their PIN. Works without any text message. */
export async function resetChildPin(parent: User, childId: string, input: { newPin: string; pin: string }) {
  requireRole(parent, "parent");
  const pinHash = await hashPin(checkNewPin(input.newPin));
  await findChild((await getDb()) as unknown as Tx, parent, childId);
  await requirePin(parent, input.pin);
  await (await getDb()).transaction(async (tx) => {
    const child = await findChild(tx, parent, childId);
    await setPin(tx, child.id, pinHash);
    await notify(tx, child.id, `${parent.name} set a new PIN for you.`);
  });
}

export async function unlockChild(parent: User, childId: string) {
  requireRole(parent, "parent");
  await (await getDb()).transaction(async (tx) => {
    const child = await findChild(tx, parent, childId);
    await tx.update(users).set({ pinFailures: 0, lockedAt: null }).where(eq(users.id, child.id));
    await notify(tx, child.id, `${parent.name} unlocked your PIN.`);
  });
}

/** Sends all their money back, then closes the account. Old receipts stay. Returns the amount sent back. */
export async function removeChild(parent: User, childId: string, pin: string) {
  requireRole(parent, "parent");
  const db = await getDb();
  await findChild(db as unknown as Tx, parent, childId);
  await requirePin(parent, pin);
  return db.transaction(async (tx) => {
    const child = await findChild(tx, parent, childId);
    const amount = (await lockWallets(tx, parent.id, child.id)).get(child.id)!;
    if (amount > 0) {
      await post(tx, {
        kind: "account_closed", from: { user: child }, to: { user: parent }, amount, createdBy: parent.id,
        note: `Returned when ${child.name}'s account was closed`,
      });
    }
    await tx.delete(jars).where(eq(jars.childId, child.id));
    await tx.delete(sessions).where(eq(sessions.userId, child.id));
    await tx.update(requests).set({ status: "cancelled", resolvedAt: new Date() })
      .where(and(eq(requests.childId, child.id), eq(requests.status, "pending")));
    await tx.update(users).set({ status: "removed", mobile: null }).where(eq(users.id, child.id));
    return amount;
  });
}
