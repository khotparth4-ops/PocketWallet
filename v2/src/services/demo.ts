import { randomInt } from "node:crypto";
import { and, eq, inArray, lt, or } from "drizzle-orm";
import { getDb, type Tx } from "@/db";
import {
  caps, childSettings, customCategories, families, jars, notifications, requests, transactions, users, wallets,
} from "@/db/schema";
import { AppError } from "@/lib/errors";
import type { Category } from "@/lib/rules";
import { createSession, hashPin, limitTries, type User } from "./auth";
import { post, receiptNumber } from "./ledger";

export const DEMO_PIN = "2580";
const HOUR = 3_600_000;
const rs = (rupees: number) => rupees * 100;

/** Every visitor gets a private sample family, so nobody can spoil the demo for anyone else. Deleted after a day. */
export async function createDemoFamily(ip: string) {
  await limitTries({ key: `demo:${ip}`, max: 20, minutes: 60 });
  const db = await getDb();
  await deleteOldDemos();
  const pinHash = await hashPin(DEMO_PIN);

  const parent = await db.transaction(async (tx) => {
    const [family] = await tx.insert(families).values({ isDemo: true }).returning();
    const person = (role: User["role"], name: string) => addPerson(tx, family!.id, role, name, pinHash);
    const dad = await person("parent", "Rajesh Sharma");
    const aarav = await person("student", "Aarav Sharma");
    const diya = await person("student", "Diya Sharma");

    let hoursAgo = 200;
    const next = () => new Date(Date.now() - (hoursAgo -= 14) * HOUR);
    const bank = { external: "bank", name: "Bank (simulated)" } as const;
    const spend = (who: User, name: string, rupees: number, category: Category, label?: string) => post(tx, {
      kind: "payment", from: { user: who }, to: { external: "merchant", name }, amount: rs(rupees), category, label, createdBy: who.id, createdAt: next(),
    });
    await post(tx, { kind: "top_up", from: bank, to: { user: dad }, amount: rs(30_000), createdBy: dad.id, createdAt: next() });
    for (const [child, rupees] of [[aarav, 6000], [diya, 4500]] as const) {
      await post(tx, { kind: "pocket_money", from: { user: dad }, to: { user: child }, amount: rs(rupees), note: "For the month", createdBy: dad.id, createdAt: next() });
    }
    await spend(aarav, "Campus Canteen", 1450, "food");
    await spend(diya, "Metro card recharge", 500, "travel");
    await spend(aarav, "Railway pass", 385, "travel");
    await spend(diya, "Chai Point", 240, "food");
    await spend(aarav, "Vidyarthi Book Depot", 640, "misc", "Books");
    await spend(diya, "Prithvi Cafe", 860, "food");
    await spend(aarav, "Anand Stall", 180, "food");
    await tx.insert(transactions).values({
      receiptNo: receiptNumber(), kind: "payment", status: "blocked", fromUserId: aarav.id, fromName: aarav.name, toName: "Gaming Zone",
      amount: rs(500), category: "misc", createdBy: aarav.id, createdAt: next(),
      note: "Over the Other limit. ₹360 was left this month.",
    });

    await tx.insert(caps).values([
      { childId: aarav.id, category: "food", amount: rs(2500) }, { childId: aarav.id, category: "travel", amount: rs(1000) },
      { childId: aarav.id, category: "misc", amount: rs(1000) }, { childId: diya.id, category: "food", amount: rs(2000) },
      { childId: diya.id, category: "travel", amount: rs(1500) },
    ]);
    await tx.insert(customCategories).values({ familyId: family!.id, category: "misc", name: "Books" });
    await tx.update(childSettings).set({ allowance: rs(4000), lowBalance: rs(500) }).where(eq(childSettings.childId, aarav.id));
    await tx.insert(jars).values([
      { childId: aarav.id, title: "Goa trip", target: rs(4000), saved: rs(1200) },
      { childId: aarav.id, title: "Headphones", target: rs(1500), saved: rs(900) },
    ]);
    await tx.insert(requests).values({ childId: aarav.id, parentId: dad.id, amount: rs(800), category: "food", reason: "Extra canteen money for exam week" });
    await tx.insert(notifications).values([
      { userId: dad.id, message: "Aarav's ₹500 payment to Gaming Zone was blocked. ₹360 is left in Other this month." },
      { userId: dad.id, message: "Aarav Sharma asked for ₹800 for food: Extra canteen money for exam week" },
      { userId: aarav.id, message: "Rajesh Sharma sent you ₹6,000: For the month" },
      { userId: diya.id, message: "Rajesh Sharma sent you ₹4,500: For the month" },
    ]);
    return dad;
  });
  return createSession(parent.id);
}

async function deleteOldDemos() {
  await (await getDb()).transaction(async (tx) => {
    const old = and(eq(families.isDemo, true), lt(families.createdAt, new Date(Date.now() - 24 * HOUR)));
    const people = tx.select({ id: users.id }).from(users).innerJoin(families, eq(families.id, users.familyId)).where(old);
    // Demo money never leaves a demo family, so these transactions belong to nobody else.
    await tx.delete(transactions).where(or(inArray(transactions.fromUserId, people), inArray(transactions.toUserId, people)));
    await tx.delete(families).where(old);
  });
}

async function addPerson(tx: Tx, familyId: string, role: User["role"], name: string, pinHash: string) {
  for (let tries = 0; tries < 5; tries++) {
    const mobile = `60${String(randomInt(100_000_000)).padStart(8, "0")}`;
    const [user] = await tx.insert(users).values({ familyId, role, name, mobile, pinHash }).onConflictDoNothing({ target: users.mobile }).returning();
    if (!user) continue;
    await tx.insert(wallets).values({ userId: user.id });
    if (role === "student") await tx.insert(childSettings).values({ childId: user.id });
    return user;
  }
  throw new AppError("Couldn't set up the demo. Try again.");
}

/** Demo only: see the same family as the parent or as a child, without signing in again. */
export async function demoFamily(user: User) {
  const db = await getDb();
  const family = await db.query.families.findFirst({ where: and(eq(families.id, user.familyId), eq(families.isDemo, true)) });
  if (!family) return null;
  return db.select({ id: users.id, name: users.name, role: users.role }).from(users)
    .where(and(eq(users.familyId, user.familyId), eq(users.status, "active"))).orderBy(users.role, users.name);
}

export async function switchDemoUser(user: User, targetId: string) {
  const people = await demoFamily(user);
  if (!people?.some((p) => p.id === targetId)) throw new AppError("That person isn't in this demo.", "not_found");
  return createSession(targetId);
}
