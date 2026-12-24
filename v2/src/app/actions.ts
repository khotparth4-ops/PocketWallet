"use server";

import { revalidatePath } from "next/cache";
import { cookies } from "next/headers";
import { z } from "zod";
import { AppError } from "@/lib/errors";
import { formatShort, parseRupees } from "@/lib/money";
import { CATEGORIES, CATEGORY_NAMES, METHODS } from "@/lib/rules";
import { codesOn } from "@/lib/sms";
import { clearSession, clientIp, currentUser, sessionToken, startSession } from "@/lib/session";
import * as auth from "@/services/auth";
import * as codes from "@/services/codes";
import * as demo from "@/services/demo";
import * as family from "@/services/family";
import * as jars from "@/services/jars";
import * as money from "@/services/money";
import * as reports from "@/services/reports";
import * as requests from "@/services/requests";

export type Result = { ok: true; message?: string; go?: string; codeId?: string; needsPin?: boolean } | { ok: false; error: string };
type Done = { message?: string; go?: string; codeId?: string; needsPin?: boolean } | void;

/** Turns expected problems into messages for the form. Anything unexpected is logged and stays private. */
async function attempt(work: () => Promise<Done>): Promise<Result> {
  try {
    const done = await work();
    revalidatePath("/app", "layout");
    return { ok: true, ...(done ?? {}) };
  } catch (error) {
    revalidatePath("/app", "layout"); // a blocked payment still adds to the history
    if (error instanceof AppError) return { ok: false, error: error.message };
    if (error instanceof z.ZodError) return { ok: false, error: "Something in the form isn't right. Check it and try again." };
    console.error("action failed", error);
    return { ok: false, error: "Something went wrong on our side. Nothing was charged. Try again." };
  }
}

async function signedIn() {
  const user = await currentUser();
  if (!user) throw new AppError("You've been signed out. Sign in again.");
  return user;
}

const text = (form: FormData, name: string) => {
  const value = form.get(name);
  return typeof value === "string" ? value.slice(0, 500) : "";
};
const id = (form: FormData, name: string) => z.uuid().parse(text(form, name));
const category = (form: FormData) => z.enum(CATEGORIES, "Choose a category.").parse(text(form, "category"));
const confirm = (form: FormData) => ({ pin: text(form, "pin"), key: z.uuid().parse(text(form, "key")) });
const amount = (form: FormData, name = "amount") => parseRupees(text(form, name));
const optionalAmount = (form: FormData, name: string) => (text(form, name).trim() ? amount(form, name) : 0);

// ----- Getting in and out -----

export const signIn = async (form: FormData) => attempt(async () => {
  const session = await auth.login({ mobile: text(form, "mobile"), pin: text(form, "pin"), ip: await clientIp() });
  await startSession(session);
  return { go: "/app" };
});

export const sendSignInCode = async (form: FormData) => attempt(async () => (
  { codeId: await codes.requestSignIn({ mobile: text(form, "mobile"), ip: await clientIp() }) }
));

export const sendSignUpCode = async (form: FormData) => attempt(async () => {
  if (text(form, "pin") !== text(form, "pin2")) throw new AppError("The two PINs don't match.");
  return { codeId: await codes.requestSignUp({ name: text(form, "name"), mobile: text(form, "mobile"), pin: text(form, "pin"), ip: await clientIp() }) };
});

/** Finishes a sign-in or a sign-up. */
export const enterCode = async (form: FormData) => attempt(async () => {
  const done = await codes.finish({ id: id(form, "codeId"), code: text(form, "code"), pin: text(form, "pin") || undefined });
  if ("needsPin" in done) return { needsPin: true };
  await startSession(done);
  return { go: "/app" };
});

export const sendPinResetCode = async () => attempt(async () => (
  { codeId: await codes.requestPinReset(await signedIn(), await clientIp()) }
));

export const finishPinReset = async (form: FormData) => attempt(async () => {
  if (text(form, "newPin") !== text(form, "newPin2")) throw new AppError("The two new PINs don't match.");
  await codes.finishPinReset(await signedIn(), { id: id(form, "codeId"), code: text(form, "code"), newPin: text(form, "newPin") }, await sessionToken());
  return { message: "New PIN saved. Other devices were signed out.", go: "/app/settings" };
});

export const signUp = async (form: FormData) => attempt(async () => {
  if (codesOn()) throw new AppError("Refresh the page to create your account with a code.");
  await auth.limitTries({ key: `signup:${await clientIp()}`, max: 40, minutes: 60 });
  if (text(form, "pin") !== text(form, "pin2")) throw new AppError("The two PINs don't match.");
  const user = await auth.registerParent({ name: text(form, "name"), mobile: text(form, "mobile"), pin: text(form, "pin") });
  await startSession(await auth.createSession(user.id));
  return { go: "/app" };
});

export const startDemo = async () => attempt(async () => {
  await startSession(await demo.createDemoFamily(await clientIp()));
  return { go: "/app" };
});

export const switchDemo = async (form: FormData) => attempt(async () => {
  const user = await signedIn();
  const old = await sessionToken();
  await startSession(await demo.switchDemoUser(user, id(form, "userId")));
  await auth.logout(old);
  return { go: "/app" };
});

export const signOut = async () => attempt(async () => {
  await auth.logout(await sessionToken());
  await clearSession();
  return { go: "/" };
});

export const changePin = async (form: FormData) => attempt(async () => {
  if (text(form, "newPin") !== text(form, "newPin2")) throw new AppError("The two new PINs don't match.");
  await auth.changePin(await signedIn(), { oldPin: text(form, "oldPin"), newPin: text(form, "newPin") }, await sessionToken());
  return { message: "PIN changed. Other devices were signed out." };
});

export const setTheme = async (theme: string) => {
  const value = z.enum(["light", "dark", "system"]).parse(theme);
  (await cookies()).set("theme", value, { path: "/", maxAge: 31_536_000, sameSite: "lax" });
};

// ----- Parent -----

export const topUp = async (form: FormData) => attempt(async () => {
  const txn = await money.topUp(await signedIn(), { amount: amount(form), ...confirm(form) });
  return { message: `Added ${formatShort(txn.amount)}` };
});

export const sendMoney = async (form: FormData) => attempt(async () => {
  const txn = await money.sendToChild(await signedIn(), { childId: id(form, "childId"), amount: amount(form), note: text(form, "note"), ...confirm(form) });
  return { message: `Sent ${formatShort(txn.amount)} to ${txn.toName}` };
});

export const payAllowances = async (form: FormData) => attempt(async () => {
  const paid = await money.payAllowances(await signedIn(), { pin: text(form, "pin") });
  return { message: paid ? `Paid ${paid} ${paid === 1 ? "allowance" : "allowances"}` : "Every allowance was already paid" };
});

export const addChild = async (form: FormData) => attempt(async () => {
  const child = await family.addChild(await signedIn(), { name: text(form, "name"), mobile: text(form, "mobile"), pin: text(form, "pin") });
  return { message: `Added ${child.name}`, go: `/app/family/${child.id}` };
});

export const saveLimits = async (form: FormData) => attempt(async () => {
  const named = <T>(label: string, read: () => T) => {
    try { return read(); } catch (error) { throw error instanceof AppError ? new AppError(`${label}: ${error.message}`) : error; }
  };
  const caps = Object.fromEntries(CATEGORIES.map((c) => [c, text(form, c).trim() ? named(`${CATEGORY_NAMES[c]} limit`, () => amount(form, c)) : null]));
  const allowance = named("Allowance", () => optionalAmount(form, "allowance"));
  const allowanceAuto = form.get("allowanceAuto") === "on";
  await family.setLimits(await signedIn(), id(form, "childId"), {
    caps, lowBalance: named("Low balance", () => optionalAmount(form, "lowBalance")), allowance, allowanceAuto,
  });
  return { message: allowance && !allowanceAuto ? "Limits saved. Pay the allowance yourself from Home each month" : "Limits saved" };
});

export const renameChild = async (form: FormData) => attempt(async () => {
  await family.renameChild(await signedIn(), id(form, "childId"), text(form, "name"), text(form, "pin"));
  return { message: "Name changed" };
});

export const resetChildPin = async (form: FormData) => attempt(async () => {
  await family.resetChildPin(await signedIn(), id(form, "childId"), { newPin: text(form, "newPin"), pin: text(form, "pin") });
  return { message: "New PIN saved. Tell them what it is" };
});

export const unlockChild = async (form: FormData) => attempt(async () => {
  await family.unlockChild(await signedIn(), id(form, "childId"));
  return { message: "PIN unlocked" };
});

export const removeChild = async (form: FormData) => attempt(async () => {
  const returned = await family.removeChild(await signedIn(), id(form, "childId"), text(form, "pin"));
  return { message: `Account closed. ${formatShort(returned)} is back in your wallet`, go: "/app/family" };
});

export const approveRequest = async (form: FormData) => attempt(async () => {
  const txn = await requests.approveRequest(await signedIn(), id(form, "requestId"), {
    pin: text(form, "pin"), remark: text(form, "remark"), raiseCap: form.get("raiseCap") === "on",
  });
  return { message: `Approved. Sent ${formatShort(txn.amount)}` };
});

export const rejectRequest = async (form: FormData) => attempt(async () => {
  await requests.rejectRequest(await signedIn(), id(form, "requestId"), text(form, "remark"));
  return { message: "Request declined" };
});

// ----- Student -----

export const pay = async (form: FormData) => attempt(async () => {
  const txn = await money.pay(await signedIn(), {
    method: z.enum(METHODS).parse(text(form, "method")), payee: text(form, "payee"), ifsc: text(form, "ifsc"),
    category: category(form), label: text(form, "label"), amount: amount(form), ...confirm(form),
  });
  return { message: `Paid ${formatShort(txn.amount)} to ${txn.toName}`, go: `/app/receipt/${txn.receiptNo}` };
});

export async function lookupPayee(mobile: string): Promise<string | null> {
  const user = await currentUser();
  if (!user) return null;
  try {
    await auth.limitTries({ key: `lookup:${user.id}`, max: 30, minutes: 60 });
    return await money.lookupPayee(user, mobile);
  } catch (error) {
    if (error instanceof AppError) return null;
    throw error;
  }
}

export const addLabel = async (form: FormData) => attempt(async () => {
  const label = await money.addLabel(await signedIn(), { name: text(form, "name"), category: category(form) });
  return { message: `Added ${label.name}` };
});

export const askForMoney = async (form: FormData) => attempt(async () => {
  await requests.createRequest(await signedIn(), { amount: amount(form), category: category(form), reason: text(form, "reason") });
  return { message: "Request sent" };
});

export const cancelRequest = async (form: FormData) => attempt(async () => {
  await requests.cancelRequest(await signedIn(), id(form, "requestId"));
  return { message: "Request cancelled" };
});

export const createJar = async (form: FormData) => attempt(async () => {
  const jar = await jars.createJar(await signedIn(), { title: text(form, "title"), target: amount(form, "target") });
  return { message: `Created ${jar.title}` };
});

export const moveJar = async (form: FormData) => attempt(async () => {
  const out = text(form, "direction") === "out";
  const value = amount(form);
  const jar = await jars.moveJar(await signedIn(), id(form, "jarId"), out ? -value : value);
  return { message: out ? `Took ${formatShort(value)} out of ${jar.title}` : `Saved ${formatShort(value)} in ${jar.title}` };
});

export const deleteJar = async (form: FormData) => attempt(async () => {
  await jars.deleteJar(await signedIn(), id(form, "jarId"));
  return { message: "Jar deleted. Its money is free to spend again" };
});

// ----- Everyone -----

export const saveNote = async (form: FormData) => attempt(async () => {
  await reports.setNote(await signedIn(), id(form, "txnId"), text(form, "note"));
  return { message: "Note saved" };
});

export const markAllRead = async () => attempt(async () => {
  await reports.markAllRead(await signedIn());
});
