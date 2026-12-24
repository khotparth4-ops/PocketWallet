import { createHash, randomBytes, scrypt as scryptCallback, timingSafeEqual } from "node:crypto";
import { promisify } from "node:util";
import { and, count, eq, gt, inArray, lt, ne } from "drizzle-orm";
import { getDb, type Tx } from "@/db";
import { families, notifications, sessions, throttleEvents, users, wallets } from "@/db/schema";
import { AppError } from "@/lib/errors";
import { checkNewPin, cleanMobile, cleanName, LIMITS } from "@/lib/rules";

export type User = typeof users.$inferSelect;

const scrypt = promisify(scryptCallback) as (pin: string, salt: Buffer, size: number) => Promise<Buffer>;
const SESSION_DAYS = 14;
const MINUTE = 60_000;

// ----- PINs -----

export async function hashPin(pin: string) {
  const salt = randomBytes(16);
  return `${salt.toString("base64")}.${(await scrypt(pin, salt, 32)).toString("base64")}`;
}

export async function pinMatches(pin: string, stored: string) {
  const [salt, hash] = stored.split(".") as [string, string];
  return timingSafeEqual(await scrypt(pin, Buffer.from(salt, "base64"), 32), Buffer.from(hash, "base64"));
}

/**
 * Confirms a payment or a sensitive change. The user's row stays locked while the PIN is checked, so guesses
 * sent at the same moment are counted one after another and cannot get around the limit.
 */
export async function requirePin(user: User, pin: string) {
  const isParent = user.role === "parent";
  const lockedMessage = isParent
    ? `Your PIN is locked. Try again in ${LIMITS.parentUnlockMinutes} minutes.`
    : "Your PIN is locked. Ask your parent to unlock it.";

  // Returns the problem instead of throwing it: throwing would undo the failure count.
  const problem = await (await getDb()).transaction(async (tx) => {
    const [row] = await tx.select().from(users).where(and(eq(users.id, user.id), eq(users.status, "active"))).for("update");
    if (!row) return "This account is closed.";
    const lockOver = isParent && row.lockedAt && row.lockedAt.getTime() < Date.now() - LIMITS.parentUnlockMinutes * MINUTE;
    if (row.lockedAt && !lockOver) return lockedMessage;
    if (await pinMatches(pin, row.pinHash)) {
      if (row.pinFailures || row.lockedAt) await tx.update(users).set({ pinFailures: 0, lockedAt: null }).where(eq(users.id, user.id));
      return null;
    }
    const failures = lockOver ? 1 : row.pinFailures + 1;
    const nowLocked = failures >= LIMITS.pinTries;
    await tx.update(users).set({ pinFailures: failures, lockedAt: nowLocked ? new Date() : null }).where(eq(users.id, user.id));
    const left = LIMITS.pinTries - failures;
    if (!nowLocked) return `Wrong PIN. ${left} ${left === 1 ? "try" : "tries"} left.`;

    const parent = isParent ? user : await tx.query.users.findFirst({ where: and(eq(users.familyId, user.familyId), eq(users.role, "parent")) });
    await tx.insert(notifications).values({
      userId: parent!.id,
      message: isParent
        ? "Your PIN was locked after 3 wrong tries. If this wasn't you, change it when it unlocks."
        : `${user.name}'s PIN was locked after 3 wrong tries. You can unlock it on their page.`,
    });
    return lockedMessage;
  });
  if (problem) throw new AppError(problem, "pin");
}

// ----- Slowing down guesses -----

/**
 * Allows only so many tries for each key. The try is written down BEFORE counting, so a burst of tries sent at
 * once can't all slip through. Returns a function that forgets the try, for when it turned out to be genuine.
 */
export async function limitTries(...limits: { key: string; max: number; minutes: number }[]) {
  const db = await getDb();
  await db.delete(throttleEvents).where(lt(throttleEvents.createdAt, new Date(Date.now() - 24 * 60 * MINUTE)));
  const rows = await db.insert(throttleEvents).values(limits.map(({ key }) => ({ key }))).returning();
  const forget = async () => { await db.delete(throttleEvents).where(inArray(throttleEvents.id, rows.map((r) => r.id))); };
  for (const { key, max, minutes } of limits) {
    const [row] = await db.select({ n: count() }).from(throttleEvents)
      .where(and(eq(throttleEvents.key, key), gt(throttleEvents.createdAt, new Date(Date.now() - minutes * MINUTE))));
    if (row!.n > max) {
      await forget(); // a refused try doesn't make the wait longer
      throw new AppError(`Too many tries. Try again in ${minutes < 60 ? `${minutes} minutes` : minutes === 60 ? "an hour" : "a day"}.`, "throttled");
    }
  }
  return forget;
}

// ----- Sessions -----

const hashToken = (token: string) => createHash("sha256").update(token).digest("hex");

export async function createSession(userId: string) {
  const db = await getDb();
  const token = randomBytes(32).toString("base64url");
  const expiresAt = new Date(Date.now() + SESSION_DAYS * 24 * 60 * MINUTE);
  await db.delete(sessions).where(lt(sessions.expiresAt, new Date()));
  await db.insert(sessions).values({ tokenHash: hashToken(token), userId, expiresAt });
  return { token, expiresAt };
}

export async function sessionUser(token: string): Promise<User | null> {
  const db = await getDb();
  const [row] = await db.select({ user: users }).from(sessions).innerJoin(users, eq(users.id, sessions.userId))
    .where(and(eq(sessions.tokenHash, hashToken(token)), gt(sessions.expiresAt, new Date()), eq(users.status, "active")));
  return row?.user ?? null;
}

export async function logout(token: string) {
  await (await getDb()).delete(sessions).where(eq(sessions.tokenHash, hashToken(token)));
}

// ----- Accounts -----

export async function registerParent(input: { name: string; mobile: string; pin: string }): Promise<User> {
  return createParent({ name: cleanName(input.name), mobile: cleanMobile(input.mobile), pinHash: await hashPin(checkNewPin(input.pin)) });
}

/** The details must already be checked. */
export async function createParent({ name, mobile, pinHash, mobileVerifiedAt }: {
  name: string; mobile: string; pinHash: string; mobileVerifiedAt?: Date;
}): Promise<User> {
  const db = await getDb();
  return db.transaction(async (tx) => {
    const [family] = await tx.insert(families).values({}).returning();
    const [user] = await tx.insert(users).values({ familyId: family!.id, role: "parent", name, mobile, pinHash, mobileVerifiedAt })
      .onConflictDoNothing({ target: users.mobile }).returning();
    if (!user) throw new AppError("That mobile number already has an account. Sign in instead.");
    await tx.insert(wallets).values({ userId: user.id });
    return user;
  });
}

const DUMMY_HASH = hashPin("0000"); // checked for unknown numbers, so both answers take the same time

/**
 * Wrong tries are counted per number AND network, so a stranger guessing from elsewhere slows only themselves
 * down. The wider hourly count stops guesses spread over many networks. Signed-in sessions are never touched.
 */
export async function login(input: { mobile: string; pin: string; ip: string }) {
  const mobile = cleanMobile(input.mobile);
  const forget = await limitTries(
    { key: `login:${mobile}:${input.ip}`, max: 5, minutes: 15 },
    { key: `login:${mobile}`, max: 30, minutes: 60 },
    { key: `login-ip:${input.ip}`, max: 40, minutes: 15 },
  );
  const db = await getDb();
  const user = await db.query.users.findFirst({ where: eq(users.mobile, mobile) });
  const ok = await pinMatches(input.pin, user?.pinHash ?? (await DUMMY_HASH));
  if (!user || !ok) throw new AppError("That mobile number and PIN don't match.");
  await forget();
  return { user, ...(await createSession(user.id)) };
}

export async function changePin(user: User, input: { oldPin: string; newPin: string }, keepToken: string) {
  checkNewPin(input.newPin);
  if (input.oldPin === input.newPin) throw new AppError("Choose a PIN that's different from the old one.");
  await requirePin(user, input.oldPin);
  const pinHash = await hashPin(input.newPin);
  await (await getDb()).transaction((tx) => setPin(tx, user.id, pinHash, keepToken));
}

/** Saves a new PIN, unlocks it, and signs out every device except the one with keepToken. */
export async function setPin(tx: Tx, userId: string, pinHash: string, keepToken?: string) {
  await tx.update(users).set({ pinHash, pinFailures: 0, lockedAt: null }).where(eq(users.id, userId));
  await tx.delete(sessions).where(and(eq(sessions.userId, userId), keepToken ? ne(sessions.tokenHash, hashToken(keepToken)) : undefined));
}
