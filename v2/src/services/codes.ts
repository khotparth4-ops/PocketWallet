import { createHmac, randomBytes, randomInt, timingSafeEqual } from "node:crypto";
import { and, eq, gt, lt, sql } from "drizzle-orm";
import { getDb } from "@/db";
import { codes, families, users } from "@/db/schema";
import { AppError } from "@/lib/errors";
import { checkNewPin, cleanMobile, cleanName } from "@/lib/rules";
import { codesOn, sendText, setSender } from "@/lib/sms";
import { createParent, createSession, hashPin, limitTries, pinMatches, setPin, type User } from "./auth";
import { notify, parentOf } from "./money";

export { setSender };

const MINUTES = 10;
const MAX_TRIES = 5;
const DAY = 24 * 60;
type Purpose = (typeof codes.$inferSelect)["purpose"];

/** Salted with random bytes, so equal codes look different in the database. */
function hashCode(code: string, salt = randomBytes(16).toString("base64url")) {
  return `${salt}.${createHmac("sha256", salt).update(code).digest("base64url")}`;
}
const matches = (code: string, stored: string) =>
  timingSafeEqual(Buffer.from(hashCode(code, stored.split(".")[0])), Buffer.from(stored));

/**
 * Starts a code. When `send` is false nothing is texted, but the answer looks the same. Codes asked for by somebody
 * else don't cancel yours: each one only works together with the id its own browser was given.
 */
async function start(input: { mobile: string; purpose: Purpose; ip: string; send: boolean; signUp?: { name: string; pinHash: string } }) {
  if (!codesOn()) throw new AppError("Codes by text aren't set up here.");
  const { mobile, purpose } = input;
  // Every text costs money, so the site has a daily ceiling. Sign-ups, which anyone can start, may use half of it.
  const daily = Number(process.env.SMS_DAILY_LIMIT) || 100;
  const forgetText = await limitTries(
    { key: "texts", max: daily, minutes: DAY },
    ...(purpose === "sign_up" ? [{ key: "texts-sign-up", max: Math.ceil(daily / 2), minutes: DAY }] : []),
  ).catch((error) => {
    console.error("the daily limit for texts was reached");
    throw error;
  });
  try {
    await limitTries(
      { key: `code:${mobile}:${input.ip}`, max: 3, minutes: 15 }, // per network, so a stranger can't use up the owner's
      { key: `code-day:${mobile}`, max: 8, minutes: DAY },
      { key: `code-ip:${input.ip}`, max: 40, minutes: 60 }, // a school or hostel shares one address
    );
  } catch (error) {
    await forgetText();
    throw error;
  }
  if (!input.send) await forgetText();

  const code = String(randomInt(1_000_000)).padStart(6, "0");
  const db = await getDb();
  await db.delete(codes).where(lt(codes.expiresAt, new Date()));
  const [row] = await db.insert(codes).values({
    mobile, purpose, codeHash: hashCode(code), signUpName: input.signUp?.name, signUpPinHash: input.signUp?.pinHash,
    expiresAt: new Date(Date.now() + MINUTES * 60_000),
  }).returning();
  if (input.send) {
    try {
      await sendText(`+91${mobile}`, `${code} is your PocketWallet code. It works for ${MINUTES} minutes. Don't share it with anyone.`);
    } catch (error) {
      console.error("text not sent", error);
      throw new AppError("We couldn't send the text. Try again in a minute, or sign in with your PIN instead.");
    }
  }
  return row!.id;
}

const badCode = () => new AppError("That code isn't right, or it has expired. Check it or ask for a new one.");

/** Counts the try first, in one database step, so guesses sent together can't get extra tries. */
async function check(id: string, given: string, allowed: Purpose[]) {
  const [row] = await (await getDb()).update(codes).set({ tries: sql`${codes.tries} + 1` })
    .where(and(eq(codes.id, id), lt(codes.tries, MAX_TRIES), gt(codes.expiresAt, new Date()))).returning();
  if (!row || !allowed.includes(row.purpose) || !matches(given.replace(/\s/g, ""), row.codeHash)) throw badCode();
  return row;
}

/** Each code works once. Of two requests with the same right code, only one gets through. */
async function useUp(id: string) {
  if (!(await (await getDb()).delete(codes).where(eq(codes.id, id)).returning()).length) throw badCode();
}

async function accountFor(mobile: string) {
  const [row] = await (await getDb()).select({ user: users, isDemo: families.isDemo }).from(users)
    .innerJoin(families, eq(families.id, users.familyId)).where(eq(users.mobile, mobile));
  return row;
}

export async function requestSignIn(input: { mobile: string; ip: string }) {
  const mobile = cleanMobile(input.mobile);
  const account = await accountFor(mobile);
  // Demo numbers are made up and may belong to a real person, so they never get a text.
  return start({ mobile, purpose: "sign_in", ip: input.ip, send: Boolean(account && !account.isDemo) });
}

export async function requestSignUp(input: { name: string; mobile: string; pin: string; ip: string }) {
  const mobile = cleanMobile(input.mobile);
  const signUp = { name: cleanName(input.name), pinHash: await hashPin(checkNewPin(input.pin)) };
  return start({ mobile, purpose: "sign_up", ip: input.ip, signUp, send: !(await accountFor(mobile)) });
}

/** Finishes a sign-in or a sign-up. */
export async function finish(input: { id: string; code: string; pin?: string }) {
  const row = await check(input.id, input.code, ["sign_in", "sign_up"]);
  const mobileVerifiedAt = new Date();
  if (row.purpose === "sign_up") {
    await useUp(row.id);
    return createSession((await createParent({ name: row.signUpName!, mobile: row.mobile, pinHash: row.signUpPinHash!, mobileVerifiedAt })).id);
  }
  const account = await accountFor(row.mobile);
  if (!account || account.isDemo) throw badCode();
  const { user } = account;
  if (!user.mobileVerifiedAt) {
    // Nobody has proven yet that this number belongs to the account. If it was mistyped, the code went to a stranger.
    if (!input.pin) return { needsPin: true as const };
    if (!(await pinMatches(input.pin, user.pinHash))) throw new AppError("That PIN isn't right for this account.");
    await (await getDb()).update(users).set({ mobileVerifiedAt }).where(eq(users.id, user.id));
  }
  await useUp(row.id);
  return createSession(user.id);
}

export async function requestPinReset(user: User, ip: string) {
  if ((await accountFor(user.mobile!))?.isDemo) throw new AppError("The demo's PIN can't be reset.");
  return start({ mobile: user.mobile!, purpose: "pin_reset", ip, send: true });
}

export async function finishPinReset(user: User, input: { id: string; code: string; newPin: string }, keepToken: string) {
  const pinHash = await hashPin(checkNewPin(input.newPin));
  const db = await getDb();
  const mine = await db.query.codes.findFirst({ where: and(eq(codes.id, input.id), eq(codes.mobile, user.mobile!)) });
  if (!mine) throw badCode();
  await check(input.id, input.code, ["pin_reset"]);
  await useUp(input.id);
  await db.transaction(async (tx) => {
    await setPin(tx, user.id, pinHash, keepToken);
    await tx.update(users).set({ mobileVerifiedAt: new Date() }).where(eq(users.id, user.id));
    if (user.role === "student") {
      await notify(tx, (await parentOf(tx, user)).id, `${user.name} set a new PIN using a code sent to their phone.`);
    }
  });
}
