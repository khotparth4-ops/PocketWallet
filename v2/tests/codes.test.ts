import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { sql } from "drizzle-orm";
import { getDb } from "@/db";
import { codesOn, sendText } from "@/lib/sms";
import * as auth from "@/services/auth";
import * as codes from "@/services/codes";
import { createDemoFamily } from "@/services/demo";
import * as family from "@/services/family";
import * as money from "@/services/money";
import * as reports from "@/services/reports";
import { freshDb, key, mobile, newFamily, PIN, rs } from "./helpers";

const texts: { to: string; code: string }[] = [];
beforeEach(async () => {
  await freshDb();
  texts.length = 0;
  codes.setSender(async (to, body) => { texts.push({ to, code: /\b\d{6}\b/.exec(body)![0] }); });
});
afterEach(() => { codes.setSender(null); vi.unstubAllEnvs(); });
/** Someone who has already proven that the number is theirs. */
async function proven() {
  const f = await newFamily();
  const db = await getDb();
  await db.execute(sql`update users set mobile_verified_at = now() where id in (${f.p.id}, ${f.c.id})`);
  return f;
}
const signIn = async (input: Parameters<typeof codes.finish>[0]) => {
  const done = await codes.finish(input);
  if ("needsPin" in done) throw new Error("asked for the PIN");
  return done;
};
const wrong = (code: string) => (code === "000000" ? "000001" : "000000");

describe("signing in with a code", () => {
  it("sends a 6-digit code and signs in once with it", async () => {
    const { p } = await proven();
    const id = await codes.requestSignIn({ mobile: p.mobile!, ip: "1" });
    expect(texts).toEqual([{ to: `+91${p.mobile}`, code: expect.stringMatching(/^\d{6}$/) }]);
    const { token } = await signIn({ id, code: texts[0]!.code });
    expect((await auth.sessionUser(token))?.id).toBe(p.id);
    await expect(codes.finish({ id, code: texts[0]!.code })).rejects.toThrow();
  });

  it("does not reveal whether a number has an account", async () => {
    const id = await codes.requestSignIn({ mobile: mobile(), ip: "1" });
    expect(id).toMatch(/^[0-9a-f-]{36}$/);
    expect(texts).toEqual([]);
    await expect(codes.finish({ id, code: "123456" })).rejects.toThrow(/code/i);
  });

  it("allows 5 tries, even all at once, then refuses the right code", async () => {
    const { p } = await proven();
    const a = await codes.requestSignIn({ mobile: p.mobile!, ip: "1" });
    for (let i = 0; i < 4; i++) await codes.finish({ id: a, code: wrong(texts[0]!.code) }).catch(() => {});
    await signIn({ id: a, code: texts[0]!.code });

    const b = await codes.requestSignIn({ mobile: p.mobile!, ip: "1" });
    await Promise.allSettled(Array.from({ length: 5 }, () => codes.finish({ id: b, code: wrong(texts[1]!.code) })));
    await expect(codes.finish({ id: b, code: texts[1]!.code })).rejects.toThrow();
  });

  it("asks for the PIN too until the number is proven, because it may have been mistyped at sign-up", async () => {
    const { c } = await newFamily();
    const id = await codes.requestSignIn({ mobile: c.mobile!, ip: "1" });
    const { code } = texts[0]!;
    expect(await codes.finish({ id, code })).toEqual({ needsPin: true });
    await expect(codes.finish({ id, code, pin: "0001" })).rejects.toThrow(/PIN/);
    await signIn({ id, code, pin: PIN });
    const again = await codes.requestSignIn({ mobile: c.mobile!, ip: "1" });
    await signIn({ id: again, code: texts[1]!.code });
  });

  it("stops working after 10 minutes", async () => {
    const { p } = await proven();
    const id = await codes.requestSignIn({ mobile: p.mobile!, ip: "1" });
    await (await getDb()).execute(sql`update codes set expires_at = now() - interval '1 second'`);
    await expect(codes.finish({ id, code: texts[0]!.code })).rejects.toThrow(/expired/i);
  });

  it("keeps working when somebody else asks for a code for the same number", async () => {
    const { p } = await proven();
    const mine = await codes.requestSignIn({ mobile: p.mobile!, ip: "home" });
    const theirs = await codes.requestSignIn({ mobile: p.mobile!, ip: "stranger" });
    await expect(codes.finish({ id: theirs, code: texts[0]!.code })).rejects.toThrow();
    await signIn({ id: mine, code: texts[0]!.code });
  });

  it("a stranger's requests from elsewhere don't use up the owner's three", async () => {
    const { p } = await proven();
    for (let i = 0; i < 3; i++) await codes.requestSignIn({ mobile: p.mobile!, ip: "stranger" });
    await expect(codes.requestSignIn({ mobile: p.mobile!, ip: "stranger" })).rejects.toThrow(/too many/i);
    await codes.requestSignIn({ mobile: p.mobile!, ip: "home" });
  });

  it("sends one number at most 8 texts a day", async () => {
    const { p } = await proven();
    for (let i = 0; i < 8; i++) await codes.requestSignIn({ mobile: p.mobile!, ip: `n${i}` });
    await expect(codes.requestSignIn({ mobile: p.mobile!, ip: "n9" })).rejects.toThrow(/too many/i);
    expect(texts).toHaveLength(8);
  });

  it("stops one network from asking for codes for many numbers", async () => {
    for (let i = 0; i < 40; i++) await codes.requestSignIn({ mobile: mobile(), ip: "one" });
    await expect(codes.requestSignIn({ mobile: mobile(), ip: "one" })).rejects.toThrow(/too many/i);
  });

  it("caps the site's texts for a day, with the same answer for known and unknown numbers", async () => {
    vi.stubEnv("SMS_DAILY_LIMIT", "4");
    // Sign-ups can use only half, so strangers can't use up everyone's sign-in texts.
    const signUp = (ip: string) => codes.requestSignUp({ name: "New Person", mobile: mobile(), pin: PIN, ip });
    await signUp("1"); await signUp("2");
    await expect(signUp("3")).rejects.toThrow(/too many|later/i);
    const { p } = await proven();
    await codes.requestSignIn({ mobile: p.mobile!, ip: "a" });
    await codes.requestSignIn({ mobile: p.mobile!, ip: "b" });
    const [known, unknown] = await Promise.allSettled([
      codes.requestSignIn({ mobile: p.mobile!, ip: "c" }), codes.requestSignIn({ mobile: mobile(), ip: "d" }),
    ]);
    expect(known.status).toBe("rejected");
    expect(known).toEqual(unknown);
    expect(texts).toHaveLength(4);
  });

  it("keeps the PIN as a way in, for when a text can't arrive", async () => {
    const { p } = await newFamily();
    await auth.login({ mobile: p.mobile!, pin: PIN, ip: "1" });
  });

  it("never texts a demo number, since it may belong to a real person", async () => {
    const dad = (await auth.sessionUser((await createDemoFamily("ip")).token))!;
    await codes.requestSignIn({ mobile: dad.mobile!, ip: "1" });
    await expect(codes.requestPinReset(dad, "1")).rejects.toThrow(/demo/i);
    expect(texts).toEqual([]);
  });

  it("says so when the text can't be sent", async () => {
    const { p } = await newFamily();
    codes.setSender(async () => { throw new Error("provider down"); });
    await expect(codes.requestSignIn({ mobile: p.mobile!, ip: "1" })).rejects.toThrow(/couldn't send/i);
  });
});

describe("creating an account with a code", () => {
  it("makes the account only after the number is proven", async () => {
    const m = mobile();
    const id = await codes.requestSignUp({ name: "Asha Rao", mobile: m, pin: PIN, ip: "1" });
    const db = await getDb();
    expect(await db.query.users.findFirst({ where: (u, { eq }) => eq(u.mobile, m) })).toBeUndefined();
    const { token } = await signIn({ id, code: texts[0]!.code });
    expect((await auth.sessionUser(token))?.name).toBe("Asha Rao");
  });

  it("does not reveal or take over an existing account", async () => {
    const { p } = await newFamily();
    const id = await codes.requestSignUp({ name: "Thief", mobile: p.mobile!, pin: "7306", ip: "1" });
    expect(texts).toEqual([]);
    await expect(codes.finish({ id, code: "123456" })).rejects.toThrow();
  });
});

describe("a forgotten PIN", () => {
  it("is replaced with a code, which also unlocks it and signs out other devices", async () => {
    const { p } = await newFamily();
    const here = await auth.createSession(p.id);
    const stolen = await auth.createSession(p.id);
    for (const pin of ["0001", "0002", "0003"]) await auth.requirePin(p, pin).catch(() => {});
    const id = await codes.requestPinReset(p, "1");
    await codes.finishPinReset(p, { id, code: texts[0]!.code, newPin: "7306" }, here.token);
    await auth.requirePin(p, "7306");
    expect(await auth.sessionUser(stolen.token)).toBeNull();
    expect((await auth.sessionUser(here.token))?.id).toBe(p.id);
  });

  it("checks the new PIN before using up the code", async () => {
    const { p } = await newFamily();
    const { token } = await auth.createSession(p.id);
    const id = await codes.requestPinReset(p, "1");
    await expect(codes.finishPinReset(p, { id, code: texts[0]!.code, newPin: "1234" }, token)).rejects.toThrow(/easy/);
    await codes.finishPinReset(p, { id, code: texts[0]!.code, newPin: "7306" }, token);
  });

  it("cannot use a code meant for someone else or for signing in", async () => {
    const a = await newFamily();
    const b = await newFamily();
    const { token } = await auth.createSession(b.p.id);
    const forA = await codes.requestPinReset(a.p, "1");
    await expect(codes.finishPinReset(b.p, { id: forA, code: texts[0]!.code, newPin: "7306" }, token)).rejects.toThrow();
    const signIn = await codes.requestSignIn({ mobile: b.p.mobile!, ip: "1" });
    await expect(codes.finishPinReset(b.p, { id: signIn, code: texts[1]!.code, newPin: "7306" }, token)).rejects.toThrow();
    await expect(codes.finish({ id: forA, code: texts[0]!.code })).rejects.toThrow();
  });

  it("tells the parent when a child resets theirs", async () => {
    const { p, c } = await newFamily();
    const { token } = await auth.createSession(c.id);
    const id = await codes.requestPinReset(c, "1");
    await codes.finishPinReset(c, { id, code: texts[0]!.code, newPin: "7306" }, token);
    expect((await reports.notificationsFor(p))[0]!.message).toMatch(/new PIN/);
  });
});

describe("sending through Twilio", () => {
  it("is off, with a warning, when only some of the keys are set", () => {
    codes.setSender(null);
    const warn = vi.spyOn(console, "error").mockImplementation(() => {});
    vi.stubEnv("TWILIO_ACCOUNT_SID", "AC1"); vi.stubEnv("TWILIO_AUTH_TOKEN", ""); vi.stubEnv("TWILIO_FROM", "+1500");
    expect(codesOn()).toBe(false);
    expect(warn.mock.calls.flat().join()).toMatch(/TWILIO_AUTH_TOKEN/);
    warn.mockRestore();
  });

  it("sends the number and message, and reports a refusal without logging the number", async () => {
    codes.setSender(null);
    vi.stubEnv("TWILIO_ACCOUNT_SID", "AC1"); vi.stubEnv("TWILIO_AUTH_TOKEN", "secret"); vi.stubEnv("TWILIO_FROM", "+1500");
    const calls: [string, RequestInit][] = [];
    vi.stubGlobal("fetch", async (url: string, init: RequestInit) => { calls.push([url, init]); return new Response("{}", { status: 201 }); });
    await sendText("+919000000000", "hello");
    expect(calls[0]![0]).toBe("https://api.twilio.com/2010-04-01/Accounts/AC1/Messages.json");
    expect(Object.fromEntries(calls[0]![1].body as URLSearchParams)).toEqual({ To: "+919000000000", From: "+1500", Body: "hello" });
    vi.stubGlobal("fetch", async () => Response.json({ code: 21608, message: "+919000000000 is unverified" }, { status: 400 }));
    await expect(sendText("+919000000000", "hello")).rejects.toThrow(/^Twilio refused the text \(status 400, code 21608\)$/);
    vi.unstubAllGlobals();
  });
});

it("lets a parent set a new PIN for a child, without any text", async () => {
  codes.setSender(null);
  const { p, c } = await newFamily({ child: rs(10) });
  const other = await newFamily();
  await expect(family.resetChildPin(other.p, c.id, { newPin: "7306", pin: PIN })).rejects.toThrow(/not found/i);
  await family.resetChildPin(p, c.id, { newPin: "7306", pin: PIN });
  await money.pay(c, { method: "shop", payee: "Shop", category: "misc", amount: rs(1), pin: "7306", key: key() });
  await auth.login({ mobile: c.mobile!, pin: "7306", ip: "1" });
});
