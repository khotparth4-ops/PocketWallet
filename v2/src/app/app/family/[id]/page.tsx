import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { removeChild, renameChild, resetChildPin, saveLimits, unlockChild } from "@/app/actions";
import { ActionForm, AmountField, Field, PinField } from "@/components/form";
import { Initials, Limits, Section, TxnList } from "@/components/ui";
import { AppError } from "@/lib/errors";
import { formatPaise, formatShort } from "@/lib/money";
import { CATEGORIES, CATEGORY_NAMES } from "@/lib/rules";
import { requireUser } from "@/lib/session";
import { getChild } from "@/services/family";
import { currentReport, history } from "@/services/reports";

export const metadata: Metadata = { title: "Child" };
const show = (paise: number | null) => (paise === null ? "" : String(paise / 100));

export default async function ChildPage({ params }: PageProps<"/app/family/[id]">) {
  const user = await requireUser("parent");
  const { id } = await params;
  const child = await getChild(user, id).catch((error) => {
    if (error instanceof AppError) notFound();
    throw error;
  });
  const [report, recent] = await Promise.all([currentReport(user, child.id), history(user, { person: child.id, limit: 6 })]);
  const first = child.name.split(" ")[0]!;
  const hidden = { childId: child.id };
  return <>
    <Link className="back" href="/app/family">Back to family</Link>
    <div className="balance">
      <Initials name={child.name} />
      <div><h1>{child.name}</h1><span>{child.mobile}</span></div>
      <p>{formatPaise(child.balance)}{child.saved > 0 && <small>including {formatShort(child.saved)} in jars</small>}</p>
    </div>
    {child.lockedAt && (
      <div className="callout"><b>{first}&apos;s PIN is locked after 3 wrong tries</b>
        <ActionForm action={unlockChild} hidden={hidden} button="Unlock PIN" className="inline" /></div>
    )}
    <div className="columns">
      <div>
        <Section title="Left this month" link={[`/app/reports?child=${child.id}`, "Full report"]}>
          <div className="panel"><Limits of={report.categories} /></div>
        </Section>
        <Section title="Latest" link={[`/app/activity?person=${child.id}`, "See all"]}>
          <TxnList txns={recent} viewer={user} about={child.id} empty={`${first} hasn't used the wallet yet.`} />
        </Section>
      </div>
      <div>
        <Section title="Monthly limits"><div className="panel">
          {/* The key redraws the form with the saved values after a change. */}
          <ActionForm key={JSON.stringify([child.caps, child.lowBalance, child.allowance, child.allowanceAuto])} action={saveLimits} hidden={hidden} button="Save limits" busy="Saving…">
            {CATEGORIES.map((c) => <AmountField key={c} label={CATEGORY_NAMES[c]} name={c} required={false} defaultValue={show(child.caps[c])} placeholder="No limit" />)}
            <AmountField label="Tell me when the balance drops below" name="lowBalance" required={false} defaultValue={child.lowBalance ? show(child.lowBalance) : ""} placeholder="Off" />
            <AmountField label="Monthly allowance" name="allowance" required={false} defaultValue={child.allowance ? show(child.allowance) : ""} placeholder="None" />
            <label className="check"><input type="checkbox" name="allowanceAuto" defaultChecked={child.allowanceAuto} /> Pay the allowance automatically each month</label>
            <p className="hint">Leave a limit empty for no limit. Enter 0 to block that category.</p>
          </ActionForm></div>
        </Section>
        <details><summary>Set a new PIN for {first}</summary>
          <p>For when {first} forgets it. This signs {first} out everywhere.</p>
          <ActionForm action={resetChildPin} hidden={hidden} button="Set new PIN"><PinField label={`New PIN for ${first}`} name="newPin" /><PinField /></ActionForm></details>
        <details><summary>Change name</summary>
          <ActionForm action={renameChild} hidden={hidden} button="Change name"><Field key={child.name} label="Name" name="name" defaultValue={child.name} maxLength={40} required /><PinField /></ActionForm></details>
        <details><summary>Close {first}&apos;s account</summary>
          <p>{formatShort(child.balance)} comes back to your wallet, jars are emptied and open requests are cancelled. Old receipts stay. This can&apos;t be undone.</p>
          <ActionForm action={removeChild} hidden={hidden} button="Close account" busy="Closing…" tone="danger"><PinField /></ActionForm></details>
      </div>
    </div>
  </>;
}
