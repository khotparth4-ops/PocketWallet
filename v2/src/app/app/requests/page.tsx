import type { Metadata } from "next";
import { approveRequest, askForMoney, cancelRequest, rejectRequest } from "@/app/actions";
import { ActionForm, AmountField, Field, PinField } from "@/components/form";
import { Badge } from "@/components/icon";
import { CategoryPicker, Section } from "@/components/ui";
import { formatShort } from "@/lib/money";
import { CATEGORY_NAMES } from "@/lib/rules";
import { requireUser } from "@/lib/session";
import { formatDay } from "@/lib/time";
import { listChildren } from "@/services/family";
import { listRequests } from "@/services/requests";

export const metadata: Metadata = { title: "Requests" };
const STATUS = { pending: "Waiting", approved: "Approved", rejected: "Declined", cancelled: "Cancelled" };

export default async function Requests() {
  const user = await requireUser();
  const parent = user.role === "parent";
  const [all, children] = await Promise.all([listRequests(user), parent ? listChildren(user) : []]);
  const waiting = all.filter((r) => r.status === "pending");
  const answered = all.filter((r) => r.status !== "pending");
  return <>
    <h1>Requests</h1>
    <div className="columns">
      <Section title="Waiting">
        {waiting.length === 0 && <p className="empty">{parent ? "No requests right now. You'll get an alert when one comes in." : "Nothing waiting for an answer."}</p>}
        {waiting.map((r) => {
          const capped = children.find((c) => c.id === r.childId)?.caps[r.category] != null;
          return (
            <article className="panel" key={r.id}>
              <header><Badge name={r.category} /><h3>{parent ? r.childName : CATEGORY_NAMES[r.category]}</h3><b className="figure">{formatShort(r.amount)}</b></header>
              <p>{r.reason}</p>
              <p className="hint">{parent && `${CATEGORY_NAMES[r.category]}, `}asked on {formatDay(r.createdAt)}</p>
              {parent ? <>
                <ActionForm action={approveRequest} hidden={{ requestId: r.id }} button={`Approve ${formatShort(r.amount)}`} busy="Sending…">
                  {capped && <label className="check"><input type="checkbox" name="raiseCap" /> Also raise the {CATEGORY_NAMES[r.category]} limit by {formatShort(r.amount)} this month</label>}
                  <Field label="Message (optional)" name="remark" maxLength={50} />
                  <PinField />
                </ActionForm>
                <details><summary>Decline</summary>
                  <ActionForm action={rejectRequest} hidden={{ requestId: r.id }} button="Decline request" tone="danger"><Field label="Tell them why" name="remark" maxLength={50} required /></ActionForm>
                </details>
              </> : <ActionForm action={cancelRequest} hidden={{ requestId: r.id }} button="Cancel request" tone="quiet" />}
            </article>
          );
        })}
      </Section>
      <div>
        {!parent && (
          <Section title="Ask for money">
            <div className="panel"><ActionForm action={askForMoney} button="Send request" busy="Sending…">
              <AmountField hint="Up to ₹15,000" />
              <CategoryPicker />
              <Field label="Reason" name="reason" maxLength={50} required />
            </ActionForm></div>
          </Section>
        )}
        <Section title="Answered">
          {answered.length === 0 ? <p className="empty">Answered requests will show up here.</p> : (
            <ul className="rows">{answered.map((r) => (
              <li key={r.id}><div><Badge name={r.category} /><span><b>{parent ? `${r.childName}: ` : ""}{r.reason}</b><small>{STATUS[r.status]} on {formatDay(r.resolvedAt!)}{r.remark && `. "${r.remark}"`}</small></span><span className="amount">{formatShort(r.amount)}</span></div></li>
            ))}</ul>
          )}
        </Section>
      </div>
    </div>
  </>;
}
