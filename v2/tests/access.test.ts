import { beforeEach, describe, expect, it } from "vitest";
import { sql } from "drizzle-orm";
import { getDb } from "@/db";
import { describeTxn } from "@/components/ui";
import * as auth from "@/services/auth";
import { createDemoFamily, switchDemoUser } from "@/services/demo";
import * as family from "@/services/family";
import * as money from "@/services/money";
import * as reports from "@/services/reports";
import { readFilters } from "@/lib/filters";
import { istMonth, monthRange } from "@/lib/time";
import { formatPaise, parseRupees } from "@/lib/money";
import { balance, freshDb, key, ledgerProblems, mobile, newFamily, PIN, rs } from "./helpers";

beforeEach(freshDb);

describe("signing in", () => {
  it("gives the same answer for a wrong PIN and an unknown number", async () => {
    const { p } = await newFamily();
    const a = await auth.login({ mobile: p.mobile!, pin: "0001", ip: "1" }).catch((e) => e.message);
    const b = await auth.login({ mobile: "9888888888", pin: "0001", ip: "1" }).catch((e) => e.message);
    expect(a).toBe(b);
  });

  it("slows down a stranger without locking the owner out", async () => {
    const { p } = await newFamily({ parent: rs(10), child: 0 });
    const mine = await auth.login({ mobile: p.mobile!, pin: PIN, ip: "home" });
    for (let i = 0; i < 5; i++) await auth.login({ mobile: p.mobile!, pin: "0001", ip: "stranger" }).catch(() => {});
    await expect(auth.login({ mobile: p.mobile!, pin: PIN, ip: "stranger" })).rejects.toThrow(/too many/i);
    expect((await auth.sessionUser(mine.token))?.id).toBe(p.id);
    await auth.login({ mobile: p.mobile!, pin: PIN, ip: "home" });
  });

  it("ends other sessions when the PIN changes", async () => {
    const { p } = await newFamily();
    const phone = await auth.login({ mobile: p.mobile!, pin: PIN, ip: "1" });
    const laptop = await auth.login({ mobile: p.mobile!, pin: PIN, ip: "1" });
    await auth.changePin(p, { oldPin: PIN, newPin: "7306" }, laptop.token);
    expect(await auth.sessionUser(phone.token)).toBeNull();
    expect((await auth.sessionUser(laptop.token))?.id).toBe(p.id);
  });

  it.each(["1111", "1234", "4321", "12a4", "123"])("refuses the weak PIN %s", async (pin) => {
    await expect(auth.registerParent({ name: "Test", mobile: mobile(), pin })).rejects.toThrow(/PIN/);
  });
});

describe("the payment PIN", () => {
  it("locks after 3 wrong tries, even all at once, and tells the parent", async () => {
    const { p, c } = await newFamily({ child: rs(100) });
    const guess = (pin: string) => money.pay(c, { method: "shop", payee: "Shop", category: "misc", amount: rs(1), pin, key: key() });
    await Promise.allSettled(["0001", "0002", "0003", "0004", "0005"].map(guess));
    await expect(guess(PIN)).rejects.toThrow(/locked/i);
    expect(await balance(c.id)).toBe(rs(100));
    expect((await reports.notificationsFor(p)).filter((n) => /locked/.test(n.message))).toHaveLength(1);
    await family.unlockChild(p, c.id);
    await guess(PIN);
  });

  it("tells a parent whose own PIN gets locked on the family screen", async () => {
    const { p, c } = await newFamily();
    for (const pin of ["0001", "0002", "0003"]) await family.renameChild(p, c.id, "New Name", pin).catch(() => {});
    expect((await reports.notificationsFor(p)).some((n) => /locked/.test(n.message))).toBe(true);
  });
});

describe("privacy between families", () => {
  it("hides receipts, history, reports and notes from other families", async () => {
    const a = await newFamily({ child: rs(100) });
    const b = await newFamily();
    const t = await money.pay(a.c, { method: "shop", payee: "Shop", category: "misc", amount: rs(1), pin: PIN, key: key() });
    expect((await reports.receipt(a.p, t.receiptNo))?.id).toBe(t.id);
    expect(await reports.receipt(b.p, t.receiptNo)).toBeNull();
    expect(await reports.history(b.p, {})).toEqual([]);
    await expect(reports.monthlyReport(b.p, a.c.id, istMonth())).rejects.toThrow(/not found/i);
    await expect(reports.setNote(b.p, t.id, "hi")).rejects.toThrow(/not found/i);
    await expect(family.setLimits(b.p, a.c.id, { lowBalance: 1 })).rejects.toThrow(/not found/i);
  });

  it("keeps a private note private inside the family too", async () => {
    const { p, c } = await newFamily({ child: rs(100) });
    const t = await money.pay(c, { method: "shop", payee: "Shop", category: "misc", amount: rs(1), pin: PIN, key: key() });
    await reports.setNote(c, t.id, "Birthday surprise");
    expect((await reports.receipt(c, t.receiptNo))?.myNote).toBe("Birthday surprise");
    expect((await reports.receipt(p, t.receiptNo))?.myNote).toBeNull();
  });
});

describe("limits form", () => {
  it("saves everything or nothing", async () => {
    const { p, c } = await newFamily();
    await expect(family.setLimits(p, c.id, { caps: { food: rs(123) }, allowance: rs(99_999) })).rejects.toThrow();
    expect((await family.getChild(p, c.id)).caps.food).toBeNull();
  });
});

describe("demo", () => {
  it("gives every visitor their own family", async () => {
    const one = await createDemoFamily("ip-1");
    const two = await createDemoFamily("ip-2");
    const a = (await auth.sessionUser(one.token))!;
    const b = (await auth.sessionUser(two.token))!;
    expect(a.familyId).not.toBe(b.familyId);
    expect(await ledgerProblems()).toEqual([]);
    const kids = await family.listChildren(a);
    const asKid = await switchDemoUser(a, kids[0]!.id);
    expect((await auth.sessionUser(asKid.token))?.id).toBe(kids[0]!.id);
    await expect(switchDemoUser(a, b.id)).rejects.toThrow();
  });

  it("never lets a real account be switched into", async () => {
    const { p, c } = await newFamily();
    await expect(switchDemoUser(p, c.id)).rejects.toThrow();
  });
});

describe("money and months", () => {
  it.each([["250", 25000], ["1,000", 100000], ["1,00,000.5", 10000050], [" ₹99.99 ", 9999]])("reads %s", (text, paise) => {
    expect(parseRupees(text)).toBe(paise);
  });
  it.each(["1,5", "5,0,0", "1,00", ",500", "500,", "1.5,0", "", "abc", "-5", "1.234", "1e5", "0x10"])("refuses %j", (text) => expect(() => parseRupees(text)).toThrow());
  it("writes Indian digit groups", () => expect(formatPaise(12345678)).toBe("₹1,23,456.78"));
  it("starts the month at midnight in India, not in London", () => {
    expect(monthRange("2026-12").start.toISOString()).toBe("2026-11-30T18:30:00.000Z");
    expect(istMonth(new Date("2026-11-30T19:00:00Z"))).toBe("2026-12");
  });
});

describe("found in review", () => {
  it("does not let a burst of guesses past the sign-in slowdown", async () => {
    const { p } = await newFamily();
    const all = await Promise.allSettled(Array.from({ length: 20 }, (_, i) =>
      auth.login({ mobile: p.mobile!, pin: String(5000 + i), ip: "stranger" })));
    const checked = all.filter((r) => r.status === "rejected" && /don't match/.test(r.reason.message));
    expect(checked.length).toBeLessThanOrEqual(5);
  });

  it("keeps demo money away from real families", async () => {
    const real = await newFamily();
    const dad = (await auth.sessionUser((await createDemoFamily("ip")).token))!;
    const kids = await family.listChildren(dad);
    const kid = (await auth.sessionUser((await switchDemoUser(dad, kids[0]!.id)).token))!;
    expect(await money.lookupPayee(kid, real.c.mobile!)).toBeNull();
    await money.pay(kid, { method: "mobile", payee: real.c.mobile!, category: "food", amount: rs(10), pin: "2580", key: key() });
    expect(await balance(real.c.id)).toBe(0);
  });

  it("clears out old demo families completely", async () => {
    const { p } = await newFamily({ parent: rs(5) });
    await createDemoFamily("ip");
    const db = await getDb();
    await db.execute(sql`update families set created_at = now() - interval '2 days' where is_demo`);
    await createDemoFamily("ip");
    const left = (await db.execute(sql`select
      (select count(*)::int from families where is_demo) as demos,
      (select count(*)::int from transactions where from_user_id is null and to_user_id is null) as strays`)) as unknown as { rows: { demos: number; strays: number }[] };
    expect(left.rows[0]).toEqual({ demos: 1, strays: 0 });
    expect(await ledgerProblems()).toEqual([]);
    expect(await balance(p.id)).toBe(rs(5));
  });
});

it("finds activity by your own private note, and never by someone else's", async () => {
  const { p, c } = await newFamily({ child: rs(100) });
  const txn = await money.pay(c, { method: "shop", payee: "Canteen", category: "food", amount: rs(10), pin: PIN, key: key() });
  await reports.setNote(c, txn.id, "samosa with Riya");
  expect(await reports.history(c, { search: "samosa" })).toHaveLength(1);
  expect(await reports.history(p, { search: "samosa" })).toHaveLength(0);
});

it("shows money a child received as money in, when the parent looks at that child", async () => {
  const { p, c } = await newFamily({ child: rs(100) });
  const [sent] = await reports.history(p, { person: c.id });
  expect(describeTxn(sent!, p, c.id)).toMatchObject({ incoming: true, title: "Mr Sharma" });
  expect(describeTxn(sent!, p)).toMatchObject({ incoming: false, title: "Aarav Sharma" });
});

it("copes with invisible characters in the address", async () => {
  const { p } = await newFamily();
  expect(await reports.history(p, readFilters({ search: "\0" }))).toEqual([]);
  expect(await reports.receipt(p, "PW-\0")).toBeNull();
});
