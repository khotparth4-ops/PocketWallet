import { and, count, eq, sql } from "drizzle-orm";
import { getDb } from "@/db";
import { jars } from "@/db/schema";
import { AppError } from "@/lib/errors";
import { formatShort } from "@/lib/money";
import { checkAmount, cleanText, LIMITS } from "@/lib/rules";
import type { User } from "./auth";
import { lockWallets, requireRole, savedInJars } from "./ledger";

const notFound = () => new AppError("Jar not found.", "not_found");

export async function listJars(childId: string) {
  return (await getDb()).select().from(jars).where(eq(jars.childId, childId)).orderBy(jars.createdAt);
}

export async function createJar(student: User, input: { title: string; target: number }) {
  requireRole(student, "student");
  const title = cleanText(input.title, "Jar name", 24, 2);
  checkAmount(input.target, LIMITS.walletMax);
  return (await getDb()).transaction(async (tx) => {
    await lockWallets(tx, student.id);
    const [row] = await tx.select({ n: count() }).from(jars).where(eq(jars.childId, student.id));
    if (row!.n >= LIMITS.jars) throw new AppError(`You can have up to ${LIMITS.jars} jars. Delete one to make room.`);
    const [jar] = await tx.insert(jars).values({ childId: student.id, title, target: input.target }).returning();
    return jar!;
  });
}

/** Puts money in (positive) or takes it out (negative). The wallet balance stays the same; only what's free changes. */
export async function moveJar(student: User, jarId: string, change: number) {
  requireRole(student, "student");
  checkAmount(Math.abs(change), LIMITS.walletMax);
  return (await getDb()).transaction(async (tx) => {
    const balance = (await lockWallets(tx, student.id)).get(student.id)!;
    const jar = await tx.query.jars.findFirst({ where: and(eq(jars.id, jarId), eq(jars.childId, student.id)) });
    if (!jar) throw notFound();
    if (change > 0) {
      const free = balance - (await savedInJars(tx, student.id));
      if (change > free) throw new AppError(`You have ${formatShort(free)} free to save.`);
      if (jar.saved + change > jar.target) throw new AppError(`This jar needs only ${formatShort(jar.target - jar.saved)} more.`);
    } else if (-change > jar.saved) {
      throw new AppError(`This jar has ${formatShort(jar.saved)} in it.`);
    }
    const [updated] = await tx.update(jars).set({ saved: sql`${jars.saved} + ${change}` }).where(eq(jars.id, jar.id)).returning();
    return updated!;
  });
}

export async function deleteJar(student: User, jarId: string) {
  requireRole(student, "student");
  await (await getDb()).transaction(async (tx) => {
    await lockWallets(tx, student.id); // waits for a move into this jar to finish first
    const gone = await tx.delete(jars).where(and(eq(jars.id, jarId), eq(jars.childId, student.id))).returning();
    if (!gone.length) throw notFound();
  });
}
