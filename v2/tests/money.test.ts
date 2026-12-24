import { sql } from "drizzle-orm";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { getDb } from "@/db";
import * as auth from "@/services/auth";
import * as family from "@/services/family";
import * as jars from "@/services/jars";
import * as money from "@/services/money";
import * as reports from "@/services/reports";
import * as requests from "@/services/requests";
import { istMonth } from "@/lib/time";
import { balance, freshDb, key, ledgerProblems, newFamily, PIN, rs } from "./helpers";

beforeEach(freshDb);
afterEach(async () => expect(await ledgerProblems()).toEqual([]));

const shop = (amount: number, over = {}) => ({
  method: "shop" as const, payee: "Campus Canteen", category: "food" as const, amount, pin: PIN, key: key(), ...over,
});

describe("moving money", () => {
  it("tops up, sends and pays, keeping every balance exact", async () => {
    const { p, c } = await newFamily({ parent: rs(1000), child: rs(500) });
    await money.pay(c, shop(12_345));
    expect(await balance(p.id)).toBe(rs(1000));
    expect(await balance(c.id)).toBe(rs(500) - 12_345);
  });

  it("does nothing when the parent cannot afford a transfer", async () => {
    const { p, c } = await newFamily({ parent: rs(100) });
    await expect(money.sendToChild(p, { childId: c.id, amount: rs(101), pin: PIN, key: key() })).rejects.toThrow(/₹100/);
    expect([await balance(p.id), await balance(c.id)]).toEqual([rs(100), 0]);
  });

  it("undoes the debit when the receiving wallet would go over ₹2,00,000", async () => {
    const { p, c } = await newFamily({ parent: rs(20_000), child: 0 });
    for (let i = 0; i < 13; i++) {
      await money.topUp(p, { amount: rs(15_000), pin: PIN, key: key() });
      await money.sendToChild(p, { childId: c.id, amount: rs(15_000), pin: PIN, key: key() });
    }
    await expect(money.sendToChild(p, { childId: c.id, amount: rs(15_000), pin: PIN, key: key() })).rejects.toThrow(/2,00,000/);
    expect([await balance(p.id), await balance(c.id)]).toEqual([rs(20_000), rs(195_000)]);
  });

  it("charges a double-clicked payment once", async () => {
    const { p, c } = await newFamily({ parent: rs(1000) });
    const input = { childId: c.id, amount: rs(100), pin: PIN, key: "same-click" };
    const [a, b] = await Promise.all([money.sendToChild(p, input), money.sendToChild(p, input)]);
    expect(a.id).toBe(b.id);
    expect(await balance(p.id)).toBe(rs(900));
  });

  it("never overspends when many payments arrive together", async () => {
    const { c } = await newFamily({ child: rs(500) });
    const results = await Promise.allSettled(Array.from({ length: 10 }, () => money.pay(c, shop(rs(100)))));
    expect(results.filter((r) => r.status === "fulfilled")).toHaveLength(5);
    expect(await balance(c.id)).toBe(0);
  });

  it("survives two people paying each other at the same moment", async () => {
    const a = await newFamily({ child: rs(500) });
    const b = await newFamily({ child: rs(500) });
    await Promise.all(Array.from({ length: 6 }, (_, i) => {
      const [from, to] = i % 2 ? [a.c, b.c] : [b.c, a.c];
      return money.pay(from, shop(rs(10), { method: "mobile", payee: to.mobile }));
    }));
    expect([await balance(a.c.id), await balance(b.c.id)]).toEqual([rs(500), rs(500)]);
  });

  it("refuses a wrong PIN, another family's child, and paying yourself", async () => {
    const a = await newFamily({ parent: rs(100), child: rs(100) });
    const b = await newFamily();
    await expect(money.sendToChild(a.p, { childId: a.c.id, amount: rs(1), pin: "9999", key: key() })).rejects.toThrow(/PIN/);
    await expect(money.sendToChild(a.p, { childId: b.c.id, amount: rs(1), pin: PIN, key: key() })).rejects.toThrow(/not found/i);
    await expect(money.pay(a.c, shop(rs(1), { method: "mobile", payee: a.c.mobile }))).rejects.toThrow(/yourself/);
  });

  it("does not let a parent use student actions, or a student use parent ones", async () => {
    const { p, c } = await newFamily({ parent: rs(100), child: rs(100) });
    await expect(money.pay(p, shop(rs(1)))).rejects.toThrow(/student/i);
    await expect(money.topUp(c, { amount: rs(1), pin: PIN, key: key() })).rejects.toThrow(/parent/i);
  });

  it.each([
    ["shop", "Campus Canteen", undefined, "Campus Canteen"],
    ["mobile", "9999999999", undefined, "Mobile 9999999999"],
    ["upi", "Canteen@OKAXIS", undefined, "canteen@okaxis"],
    ["bank", "123456789012", "SBIN0001234", "Bank account ending 9012 (SBIN0001234)"],
  ] as const)("pays by %s", async (method, payee, ifsc, expected) => {
    const { c } = await newFamily({ child: rs(100) });
    expect((await money.pay(c, shop(rs(10), { method, payee, ifsc }))).toName).toBe(expected);
  });
});

describe("limits", () => {
  it("allows spending exactly up to a limit, then blocks and tells the parent", async () => {
    const { p, c } = await newFamily({ child: rs(1000) });
    await family.setLimits(p, c.id, { caps: { food: rs(300) } });
    await money.pay(c, shop(rs(300)));
    await expect(money.pay(c, shop(rs(1)))).rejects.toThrow(/food limit/i);
    const messages = (await reports.notificationsFor(p)).map((m) => m.message).join("\n");
    expect(messages).toMatch(/100%/);
    expect(messages).toMatch(/blocked/i);
    expect((await reports.history(c, { status: "blocked" }))).toHaveLength(1);
  });

  it("warns at 80% only once a month", async () => {
    const { p, c } = await newFamily({ child: rs(1000) });
    await family.setLimits(p, c.id, { caps: { food: rs(1000) } });
    await money.pay(c, shop(rs(800)));
    await money.pay(c, shop(rs(10)));
    expect((await reports.notificationsFor(p)).filter((m) => /8\d%/.test(m.message))).toHaveLength(1);
  });

  it("holds the limit when payments arrive together", async () => {
    const { p, c } = await newFamily({ child: rs(1000) });
    await family.setLimits(p, c.id, { caps: { food: rs(300) } });
    const all = await Promise.allSettled(Array.from({ length: 6 }, () => money.pay(c, shop(rs(100)))));
    expect(all.filter((r) => r.status === "fulfilled")).toHaveLength(3);
  });

  it("sends the low-balance alert once, and again after the balance recovers", async () => {
    const { p, c } = await newFamily({ parent: rs(500), child: rs(500) });
    await family.setLimits(p, c.id, { lowBalance: rs(200) });
    const count = async () => (await reports.notificationsFor(p)).filter((m) => /low/.test(m.message)).length;
    await money.pay(c, shop(rs(350)));
    await money.pay(c, shop(rs(10)));
    expect(await count()).toBe(1);
    await money.sendToChild(p, { childId: c.id, amount: rs(300), pin: PIN, key: key() });
    await money.pay(c, shop(rs(300)));
    expect(await count()).toBe(2);
  });
});

describe("savings jars", () => {
  it("really holds the money back until it is taken out", async () => {
    const { c } = await newFamily({ child: rs(500) });
    const jar = await jars.createJar(c, { title: "Goa trip", target: rs(400) });
    await jars.moveJar(c, jar.id, rs(400));
    await expect(money.pay(c, shop(rs(101)))).rejects.toThrow(/jar/i);
    await money.pay(c, shop(rs(100)));
    await jars.moveJar(c, jar.id, -rs(50));
    await money.pay(c, shop(rs(50)));
    expect(await balance(c.id)).toBe(rs(350));
  });

  it("cannot save more than the free balance or the goal, even at the same moment", async () => {
    const { c } = await newFamily({ child: rs(300) });
    const jar = await jars.createJar(c, { title: "Headphones", target: rs(1000) });
    const all = await Promise.allSettled(Array.from({ length: 5 }, () => jars.moveJar(c, jar.id, rs(100))));
    expect(all.filter((r) => r.status === "fulfilled")).toHaveLength(3);
    await expect(jars.moveJar(c, jar.id, -rs(301))).rejects.toThrow();
  });

  it("stops at four jars and frees the money when one is deleted", async () => {
    const { c } = await newFamily({ child: rs(100) });
    const first = await jars.createJar(c, { title: "One", target: rs(100) });
    for (const title of ["Two", "Three", "Four"]) await jars.createJar(c, { title, target: rs(100) });
    await expect(jars.createJar(c, { title: "Five", target: rs(100) })).rejects.toThrow(/4/);
    await jars.moveJar(c, first.id, rs(100));
    await jars.deleteJar(c, first.id);
    await money.pay(c, shop(rs(100)));
  });

  it("does not open another student's jar", async () => {
    const a = await newFamily({ child: rs(100) });
    const b = await newFamily({ child: rs(100) });
    const jar = await jars.createJar(a.c, { title: "Private", target: rs(100) });
    await expect(jars.moveJar(b.c, jar.id, rs(1))).rejects.toThrow(/not found/i);
    await expect(jars.deleteJar(b.c, jar.id)).rejects.toThrow(/not found/i);
  });
});

describe("requests", () => {
  const ask = (c: Parameters<typeof requests.createRequest>[0]) =>
    requests.createRequest(c, { amount: rs(200), category: "food", reason: "Exam week" });

  it("pays an approved request once, even if approved twice together", async () => {
    const { p, c } = await newFamily({ parent: rs(1000) });
    const r = await ask(c);
    const both = await Promise.allSettled([1, 2].map(() => requests.approveRequest(p, r.id, { pin: PIN })));
    expect(both.filter((x) => x.status === "fulfilled")).toHaveLength(1);
    expect(await balance(c.id)).toBe(rs(200));
  });

  it("raises the limit for this month only when asked to", async () => {
    const { p, c } = await newFamily({ parent: rs(1000), child: rs(100) });
    await family.setLimits(p, c.id, { caps: { food: rs(100) } });
    const r = await ask(c);
    await requests.approveRequest(p, r.id, { pin: PIN, raiseCap: true });
    const now = istMonth();
    expect((await reports.monthlyReport(p, c.id, now)).categories.food.cap).toBe(rs(300));
    expect((await reports.monthlyReport(p, c.id, "2020-01")).categories.food.cap).toBe(rs(100));
  });

  it("stays pending when the parent cannot afford it", async () => {
    const { p, c } = await newFamily({ parent: rs(50) });
    const r = await ask(c);
    await expect(requests.approveRequest(p, r.id, { pin: PIN })).rejects.toThrow();
    expect((await requests.listRequests(p))[0]!.status).toBe("pending");
  });

  it("can be rejected or cancelled, but not by another family", async () => {
    const { p, c } = await newFamily();
    const other = await newFamily();
    const r = await ask(c);
    await expect(requests.rejectRequest(other.p, r.id, "No")).rejects.toThrow(/not found/i);
    await requests.rejectRequest(p, r.id, "Ask next week");
    await expect(requests.cancelRequest(c, r.id)).rejects.toThrow();
    const second = await ask(c);
    await requests.cancelRequest(c, second.id);
  });
});

describe("allowances", () => {
  it("pays each child once a month, whoever triggers it", async () => {
    const { p, c } = await newFamily({ parent: rs(5000) });
    await family.setLimits(p, c.id, { allowance: rs(1000), allowanceAuto: true });
    await Promise.all([money.payAllowances(p, { pin: PIN }), money.runAutoAllowances()]);
    await money.runAutoAllowances();
    expect(await balance(c.id)).toBe(rs(1000));
  });

  it("tells the parent when an automatic allowance cannot be paid", async () => {
    const { p, c } = await newFamily({ parent: rs(10) });
    await family.setLimits(p, c.id, { allowance: rs(1000), allowanceAuto: true });
    await money.runAutoAllowances();
    await money.runAutoAllowances();
    expect(await balance(c.id)).toBe(0);
    expect((await reports.notificationsFor(p)).filter((n) => /allowance/.test(n.message))).toHaveLength(1);
    await money.topUp(p, { amount: rs(1000), pin: PIN, key: key() });
    await money.runAutoAllowances();
    expect(await balance(c.id)).toBe(rs(1000));
  });
});

describe("removing a child", () => {
  it("returns all the money, closes requests and jars, and frees the number", async () => {
    const { p, c } = await newFamily({ child: rs(500) });
    const jar = await jars.createJar(c, { title: "Trip", target: rs(100) });
    await jars.moveJar(c, jar.id, rs(100));
    await requests.createRequest(c, { amount: rs(1), category: "misc", reason: "Pen" });
    const { token } = await auth.login({ mobile: c.mobile!, pin: PIN, ip: "1" });
    expect(await family.removeChild(p, c.id, PIN)).toBe(rs(500));
    expect(await balance(p.id)).toBe(rs(500));
    expect(await auth.sessionUser(token)).toBeNull();
    expect((await requests.listRequests(p)).filter((r) => r.status === "pending")).toEqual([]);
    expect(await jars.listJars(c.id)).toEqual([]);
    expect((await reports.history(p, {})).length).toBeGreaterThan(0);
    await family.addChild(p, { name: "New Child", mobile: c.mobile!, pin: PIN });
  });
});

describe("things that happen at the same moment", () => {
  it("never leaves money in an account that is being closed", async () => {
    for (let i = 0; i < 12; i++) {
      const a = await newFamily({ child: rs(100) });
      const b = await newFamily({ child: rs(50) });
      await Promise.allSettled([
        family.removeChild(b.p, b.c.id, PIN),
        money.pay(a.c, { method: "mobile", payee: b.c.mobile!, category: "misc", amount: rs(10), pin: PIN, key: key() }),
      ]);
      expect(await balance(b.c.id)).toBe(0);
    }
    expect(await ledgerProblems()).toEqual([]);
  });

  it("keeps paying the other allowances when one fails unexpectedly", async () => {
    const one = await newFamily({ parent: rs(1000) });
    const two = await newFamily({ parent: rs(1000) });
    for (const f of [one, two]) await family.setLimits(f.p, f.c.id, { allowance: rs(100), allowanceAuto: true });
    const db = await getDb();
    await db.execute(sql`create function boom() returns trigger language plpgsql as $$ begin if new.to_name = 'Broken Child' and new.kind = 'allowance' then raise exception 'boom'; end if; return new; end $$`);
    await db.execute(sql`create trigger boom before insert on transactions for each row execute function boom()`);
    const log = vi.spyOn(console, "error").mockImplementation(() => {});
    try {
      await db.execute(sql`update users set name = 'Broken Child' where id = ${one.c.id}`);
      expect(await money.runAutoAllowances()).toEqual({ paid: 1, failed: 1 });
      expect(await balance(two.c.id)).toBe(rs(100));
    } finally {
      await db.execute(sql`drop trigger boom on transactions`); await db.execute(sql`drop function boom`); log.mockRestore();
    }
  });
});

it("doesn't send the same request twice while the first is waiting", async () => {
  const { c } = await newFamily();
  const ask = () => requests.createRequest(c, { amount: rs(300), category: "misc", reason: "Football shoes" });
  const both = await Promise.allSettled([ask(), ask()]);
  expect(both.filter((r) => r.status === "fulfilled")).toHaveLength(1);
});
