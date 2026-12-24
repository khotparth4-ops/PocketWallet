import { and, desc, eq, or } from "drizzle-orm";
import { alias } from "drizzle-orm/pg-core";
import { getDb, type Tx } from "@/db";
import { capRaises, caps, requests, users } from "@/db/schema";
import { AppError } from "@/lib/errors";
import { formatShort } from "@/lib/money";
import { CATEGORY_NAMES, checkAmount, cleanText, LIMITS, type Category } from "@/lib/rules";
import { istMonth } from "@/lib/time";
import { requirePin, type User } from "./auth";
import { findChild, requireRole, lockWallets } from "./ledger";
import { fundChild, notify, parentOf } from "./money";

const child = alias(users, "child");

export async function listRequests(user: User) {
  const rows = await (await getDb()).select({ request: requests, childName: child.name }).from(requests)
    .innerJoin(child, eq(child.id, requests.childId))
    .where(or(eq(requests.parentId, user.id), eq(requests.childId, user.id)))
    .orderBy(desc(requests.createdAt)).limit(100);
  return rows.map((r) => ({ ...r.request, childName: r.childName }));
}

export async function createRequest(student: User, input: { amount: number; category: Category; reason: string }) {
  requireRole(student, "student");
  checkAmount(input.amount, LIMITS.toChild);
  const reason = cleanText(input.reason, "Reason", 50);
  return (await getDb()).transaction(async (tx) => {
    await lockWallets(tx, student.id); // so two sent at once are compared with each other
    const parent = await parentOf(tx, student);
    const open = await tx.query.requests.findMany({ where: and(eq(requests.childId, student.id), eq(requests.status, "pending")) });
    if (open.length >= 5) throw new AppError("You already have 5 requests waiting. Cancel one to send another.");
    if (open.some((r) => r.amount === input.amount && r.category === input.category && r.reason === reason)) {
      throw new AppError("You've already asked for this. It's waiting for an answer.");
    }
    const [row] = await tx.insert(requests)
      .values({ childId: student.id, parentId: parent.id, amount: input.amount, category: input.category, reason }).returning();
    await notify(tx, parent.id, `${student.name} asked for ${formatShort(input.amount)} for ${CATEGORY_NAMES[input.category].toLowerCase()}: ${reason}`);
    return row!;
  });
}

/** Locks the request, so two people answering at once cannot both win. */
async function lockPending(tx: Tx, requestId: string, owner: "parentId" | "childId", user: User) {
  const [row] = /^[0-9a-f-]{36}$/i.test(requestId)
    ? await tx.select().from(requests).where(and(eq(requests.id, requestId), eq(requests[owner], user.id))).for("update")
    : [];
  if (!row) throw new AppError("Request not found.", "not_found");
  if (row.status !== "pending") throw new AppError(`This request was already ${row.status}.`);
  return row;
}

export async function approveRequest(parent: User, requestId: string, input: { pin: string; remark?: string; raiseCap?: boolean }) {
  requireRole(parent, "parent");
  const remark = input.remark?.trim() ? cleanText(input.remark, "Message", 50) : null;
  await requirePin(parent, input.pin);
  return (await getDb()).transaction(async (tx) => {
    const request = await lockPending(tx, requestId, "parentId", parent);
    const student = await findChild(tx, parent, request.childId);
    const { txn } = await fundChild(tx, parent, student, {
      amount: request.amount, kind: "request_payout", key: `request:${request.id}`, category: request.category, note: request.reason,
    });
    await tx.update(requests).set({ status: "approved", remark, payoutTxnId: txn.id, resolvedAt: new Date() }).where(eq(requests.id, request.id));
    let raised = false;
    if (input.raiseCap) {
      const cap = await tx.query.caps.findFirst({ where: and(eq(caps.childId, student.id), eq(caps.category, request.category)) });
      if (cap) {
        await tx.insert(capRaises).values({
          requestId: request.id, childId: student.id, category: request.category, month: `${istMonth()}-01`, amount: request.amount,
        });
        raised = true;
      }
    }
    await notify(tx, student.id, `${parent.name} approved your request for ${formatShort(request.amount)}.${
      raised ? ` Your ${CATEGORY_NAMES[request.category]} limit is higher this month too.` : ""}${remark ? ` "${remark}"` : ""}`);
    return txn;
  });
}

export async function rejectRequest(parent: User, requestId: string, remarkText: string) {
  requireRole(parent, "parent");
  const remark = cleanText(remarkText, "Reason", 50);
  await (await getDb()).transaction(async (tx) => {
    const request = await lockPending(tx, requestId, "parentId", parent);
    await tx.update(requests).set({ status: "rejected", remark, resolvedAt: new Date() }).where(eq(requests.id, request.id));
    await notify(tx, request.childId, `${parent.name} said no to your request for ${formatShort(request.amount)}: ${remark}`);
  });
}

export async function cancelRequest(student: User, requestId: string) {
  requireRole(student, "student");
  await (await getDb()).transaction(async (tx) => {
    const request = await lockPending(tx, requestId, "childId", student);
    await tx.update(requests).set({ status: "cancelled", resolvedAt: new Date() }).where(eq(requests.id, request.id));
  });
}
