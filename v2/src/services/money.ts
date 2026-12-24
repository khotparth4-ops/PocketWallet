import { and, eq, gt, sql } from "drizzle-orm";
import { getDb, type Tx } from "@/db";
import { alertsSent, childSettings, customCategories, families, notifications, transactions, users } from "@/db/schema";
import { AppError } from "@/lib/errors";
import { formatShort } from "@/lib/money";
import { CATEGORY_NAMES, checkAmount, cleanMobile, cleanText, LIMITS, payeeName, type Category, type Method } from "@/lib/rules";
import { formatMonth, istMonth } from "@/lib/time";
import { requirePin, type User } from "./auth";
import {
  alreadyDone, effectiveCap, findChild, lockWallets, post, receiptNumber, requireRole, savedInJars, spentThisMonth, type Txn,
} from "./ledger";

type Confirmed = { pin: string; key: string };

export const notify = (tx: Tx, userId: string, message: string) => tx.insert(notifications).values({ userId, message });

export async function parentOf(tx: Tx, child: User) {
  return (await tx.query.users.findFirst({ where: and(eq(users.familyId, child.familyId), eq(users.role, "parent")) }))!;
}

/** Turns the low-balance alert back on once the balance has recovered. */
export async function rearmLowBalance(tx: Tx, childId: string, balance: number) {
  const settings = await tx.query.childSettings.findFirst({ where: eq(childSettings.childId, childId) });
  if (settings?.lowBalanceAlerted && balance >= settings.lowBalance) {
    await tx.update(childSettings).set({ lowBalanceAlerted: false }).where(eq(childSettings.childId, childId));
  }
}

// ----- Parent -----

export async function topUp(parent: User, input: { amount: number } & Confirmed) {
  requireRole(parent, "parent");
  checkAmount(input.amount, LIMITS.topUp);
  await requirePin(parent, input.pin);
  return (await getDb()).transaction(async (tx) => {
    await lockWallets(tx, parent.id);
    return (await alreadyDone(tx, parent.id, input.key)) ?? post(tx, {
      kind: "top_up", from: { external: "bank", name: "Bank (simulated)" }, to: { user: parent },
      amount: input.amount, createdBy: parent.id, key: input.key,
    });
  });
}

/** Shared by pocket money, allowances and approved requests. The caller has already checked the PIN. */
export async function fundChild(tx: Tx, parent: User, child: User, input: {
  amount: number; key: string; kind: "pocket_money" | "allowance" | "request_payout"; note?: string; category?: Category;
}) {
  checkAmount(input.amount, LIMITS.toChild);
  const balances = await lockWallets(tx, parent.id, child.id);
  const before = await alreadyDone(tx, parent.id, input.key);
  if (before) return { txn: before, isNew: false };
  const available = balances.get(parent.id)!;
  if (available < input.amount) throw new AppError(`You have ${formatShort(available)}. Add money first.`);
  const txn = await post(tx, { ...input, from: { user: parent }, to: { user: child }, createdBy: parent.id });
  await rearmLowBalance(tx, child.id, balances.get(child.id)! + input.amount);
  return { txn, isNew: true };
}

export async function sendToChild(parent: User, input: { childId: string; amount: number; note?: string } & Confirmed) {
  requireRole(parent, "parent");
  const note = input.note?.trim() ? cleanText(input.note, "Note", 50) : undefined;
  const db = await getDb();
  await findChild(db as unknown as Tx, parent, input.childId);
  await requirePin(parent, input.pin);
  return db.transaction(async (tx) => {
    const child = await findChild(tx, parent, input.childId);
    const { txn, isNew } = await fundChild(tx, parent, child, { amount: input.amount, note, key: input.key, kind: "pocket_money" });
    if (isNew) await notify(tx, child.id, `${parent.name} sent you ${formatShort(input.amount)}${note ? `: ${note}` : "."}`);
    return txn;
  });
}

async function payOneAllowance(parent: User, childId: string, month: string) {
  return (await getDb()).transaction(async (tx) => {
    const child = await findChild(tx, parent, childId);
    await lockWallets(tx, parent.id, child.id);
    const settings = await tx.query.childSettings.findFirst({ where: eq(childSettings.childId, child.id) });
    if (!settings?.allowance) return false;
    // The key names the child and month, so an allowance can be paid only once however often this runs.
    const { isNew } = await fundChild(tx, parent, child, {
      amount: settings.allowance, kind: "allowance", key: `allowance:${child.id}:${month}`, note: `Allowance for ${formatMonth(month)}`,
    });
    if (isNew) await notify(tx, child.id, `Your ${formatMonth(month)} allowance of ${formatShort(settings.allowance)} has arrived.`);
    return isNew;
  });
}

const childrenWithAllowance = async (where: ReturnType<typeof and>) =>
  (await getDb()).select({ child: users, settings: childSettings }).from(childSettings)
    .innerJoin(users, eq(users.id, childSettings.childId))
    .where(and(eq(users.status, "active"), gt(childSettings.allowance, 0), where)).orderBy(users.createdAt);

/** Pays every allowance still due this month. Stops at the first one the wallet can't cover. */
export async function payAllowances(parent: User, input: { pin: string }) {
  requireRole(parent, "parent");
  await requirePin(parent, input.pin);
  const month = istMonth();
  let paid = 0;
  for (const { child } of await childrenWithAllowance(and(eq(users.familyId, parent.familyId)))) {
    try {
      if (await payOneAllowance(parent, child.id, month)) paid++;
    } catch (error) {
      if (!(error instanceof AppError)) throw error;
      throw new AppError(`${paid ? `Paid ${paid}, then stopped at ${child.name}. ` : ""}${error.message}`);
    }
  }
  return paid;
}

/** Run by the scheduler every day. Safe to run again: nobody is paid twice. One family's problem never stops the rest. */
export async function runAutoAllowances() {
  const db = await getDb();
  const month = istMonth();
  let paid = 0;
  let failed = 0;
  for (const { child, settings } of await childrenWithAllowance(eq(childSettings.allowanceAuto, true))) {
    try {
      const parent = await parentOf(db as unknown as Tx, child);
      const problem = await payOneAllowance(parent, child.id, month).then((isNew) => { if (isNew) paid++; }, (error) => {
        if (error instanceof AppError) return error;
        throw error;
      });
      if (!problem) continue;
      // This runs daily and keeps trying, but one message a month is enough.
      const start = `${child.name}'s ${formatMonth(month)} allowance of ${formatShort(settings.allowance)} couldn't be paid.`;
      const told = await db.query.notifications.findFirst({ where: and(eq(notifications.userId, parent.id), sql`starts_with(${notifications.message}, ${start})`) });
      if (!told) await notify(db as unknown as Tx, parent.id, `${start} ${problem.message} We'll try again every day.`);
    } catch (error) {
      failed++;
      console.error("allowance failed", child.id, error);
    }
  }
  return { paid, failed };
}

// ----- Student -----

/** The PocketWallet account behind a mobile number. Demo families can only see themselves, and nobody can see them. */
async function findPayee(student: User, mobile: string) {
  const [row] = await (await getDb()).select({ user: users, isDemo: families.isDemo }).from(users)
    .innerJoin(families, eq(families.id, users.familyId)).where(eq(users.mobile, mobile));
  if (!row) return undefined;
  if (row.user.familyId === student.familyId) return row.user;
  const mine = await (await getDb()).query.families.findFirst({ where: eq(families.id, student.familyId) });
  return row.isDemo || mine?.isDemo ? undefined : row.user;
}

export interface PayInput extends Confirmed {
  method: Method; payee: string; ifsc?: string; category: Category; label?: string; amount: number;
}

class Blocked extends AppError {
  constructor(message: string, readonly tellParent: string | null, readonly record = message) {
    super(message, "blocked");
  }
}

export async function pay(student: User, input: PayInput): Promise<Txn> {
  requireRole(student, "student");
  checkAmount(input.amount, LIMITS.payment);
  const db = await getDb();
  const mobile = input.method === "mobile" ? cleanMobile(input.payee) : null;
  if (mobile === student.mobile) throw new AppError("You can't pay yourself.");
  const friend = mobile ? await findPayee(student, mobile) : undefined;
  const toName = friend?.name ?? (input.method === "mobile" ? `Mobile ${mobile}` : payeeName(input.method, input.payee, input.ifsc));
  const label = input.label?.trim() ? await knownLabel(student, input.label, input.category) : null;
  await requirePin(student, input.pin);

  const month = istMonth();
  const name = CATEGORY_NAMES[input.category];
  const who = student.name.split(" ")[0];
  try {
    return await db.transaction(async (tx) => {
      const balances = await lockWallets(tx, ...[student.id, friend?.id].filter((x) => x !== undefined));
      const before = await alreadyDone(tx, student.id, input.key);
      if (before) return before;

      const balance = balances.get(student.id)!;
      const saved = await savedInJars(tx, student.id);
      if (input.amount > balance) {
        throw new Blocked(`You have ${formatShort(balance - saved)} to spend${saved ? ` and ${formatShort(saved)} in jars` : ""}. That isn't enough for this payment.`, null);
      }
      if (input.amount > balance - saved) {
        throw new Blocked(`Only ${formatShort(balance - saved)} is free to spend. ${formatShort(saved)} is in your jars, so take some out first.`, null);
      }
      const cap = await effectiveCap(tx, student.id, input.category, month);
      const spent = await spentThisMonth(tx, student.id, input.category, month);
      if (cap !== null && spent + input.amount > cap) {
        const left = formatShort(Math.max(0, cap - spent));
        throw new Blocked(`This would cross your ${name} limit. You have ${left} left this month. You can ask your parent for more in Requests.`,
          `${who}'s ${formatShort(input.amount)} payment to ${toName} was blocked. ${left} is left in ${name} this month.`,
          `Over the ${name} limit. ${left} was left this month.`); // read by the parent too, so not "your limit"
      }

      const txn = await post(tx, {
        kind: friend ? "wallet_transfer" : "payment",
        from: { user: student }, to: friend ? { user: friend } : { external: "merchant", name: toName },
        amount: input.amount, category: input.category, label, createdBy: student.id, key: input.key,
      });
      if (friend) {
        await notify(tx, friend.id, `${student.name} sent you ${formatShort(input.amount)}.`);
        if (friend.role === "student") await rearmLowBalance(tx, friend.id, balances.get(friend.id)! + input.amount);
      }
      await sendAlerts(tx, student, { balance: balance - input.amount, category: input.category, spent: spent + input.amount, cap, month });
      return txn;
    });
  } catch (error) {
    if (error instanceof Blocked) {
      // The payment was undone, so the blocked attempt is recorded separately. It has no ledger entries.
      await db.transaction(async (tx) => {
        await tx.insert(transactions).values({
          receiptNo: receiptNumber(), kind: friend ? "wallet_transfer" : "payment", status: "blocked",
          fromUserId: student.id, fromName: student.name, toName, amount: input.amount,
          category: input.category, label, note: error.record, createdBy: student.id,
        });
        if (error.tellParent) await notify(tx, (await parentOf(tx, student)).id, error.tellParent);
      });
    }
    throw error;
  }
}

async function sendAlerts(tx: Tx, student: User, now: { balance: number; category: Category; spent: number; cap: number | null; month: string }) {
  const parent = await parentOf(tx, student);
  const who = student.name.split(" ")[0];
  const settings = await tx.query.childSettings.findFirst({ where: eq(childSettings.childId, student.id) });
  if (settings && now.balance < settings.lowBalance && !settings.lowBalanceAlerted) {
    await notify(tx, parent.id, `${who}'s balance is low: ${formatShort(now.balance)}.`);
    await tx.update(childSettings).set({ lowBalanceAlerted: true }).where(eq(childSettings.childId, student.id));
  }
  if (!now.cap) return;
  const percent = Math.floor((now.spent * 100) / now.cap);
  const level = percent >= 100 ? 100 : percent >= 80 ? 80 : 0;
  if (!level) return;
  const row = { childId: student.id, category: now.category, month: `${now.month}-01` };
  // Going straight to 100% also uses up the 80% warning.
  const added = await tx.insert(alertsSent).values(level === 100 ? [{ ...row, level: 80 }, { ...row, level: 100 }] : [{ ...row, level }])
    .onConflictDoNothing().returning();
  if (added.some((a) => a.level === level)) {
    await notify(tx, parent.id, `${who} has used ${percent}% of this month's ${CATEGORY_NAMES[now.category]} limit (${formatShort(now.spent)} of ${formatShort(now.cap)}).`);
  }
}

// ----- Custom categories -----

export async function listLabels(user: User) {
  return (await getDb()).select().from(customCategories).where(eq(customCategories.familyId, user.familyId)).orderBy(customCategories.name);
}

async function knownLabel(user: User, label: string, category: Category) {
  const found = (await listLabels(user)).find((l) => l.name === label && l.category === category);
  if (!found) throw new AppError("Choose one of your family's categories.");
  return found.name;
}

export async function addLabel(user: User, input: { name: string; category: Category }) {
  const name = cleanText(input.name, "Category name", 20, 2);
  if (Object.values(CATEGORY_NAMES).some((n) => n.toLowerCase() === name.toLowerCase())) throw new AppError(`${name} already exists.`);
  if ((await listLabels(user)).length >= LIMITS.customCategories) throw new AppError(`You can have up to ${LIMITS.customCategories} extra categories.`);
  const [row] = await (await getDb()).insert(customCategories)
    .values({ familyId: user.familyId, name, category: input.category }).onConflictDoNothing().returning();
  if (!row) throw new AppError(`${name} already exists.`);
  return row;
}

/** Shows who a mobile number belongs to before paying. Only the first name and initial, to limit snooping. */
export async function lookupPayee(student: User, mobileText: string) {
  requireRole(student, "student");
  const mobile = cleanMobile(mobileText);
  const found = await findPayee(student, mobile);
  if (!found) return null;
  const [first, ...rest] = found.name.split(" ");
  return rest.length ? `${first} ${rest.at(-1)![0]}.` : first!;
}
