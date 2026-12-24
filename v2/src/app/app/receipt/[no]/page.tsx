import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { saveNote } from "@/app/actions";
import { ActionForm, Field } from "@/components/form";
import { PrintButton } from "@/components/print-button";
import { describeTxn } from "@/components/ui";
import { formatPaise } from "@/lib/money";
import { CATEGORY_NAMES } from "@/lib/rules";
import { requireUser } from "@/lib/session";
import { formatDateTime } from "@/lib/time";
import { receipt } from "@/services/reports";

export const metadata: Metadata = { title: "Receipt" };

export default async function Receipt({ params }: PageProps<"/app/receipt/[no]">) {
  const user = await requireUser();
  const txn = await receipt(user, decodeURIComponent((await params).no));
  if (!txn) notFound();
  const blocked = txn.status === "blocked";
  const rows = [
    ["From", txn.fromName], ["To", txn.toName], ["Type", describeTxn(txn, user).kind],
    txn.category && ["Category", txn.label ? `${txn.label} (${CATEGORY_NAMES[txn.category]})` : CATEGORY_NAMES[txn.category]],
    ["Date", formatDateTime(txn.createdAt)], ["Receipt number", txn.receiptNo],
    txn.note && [blocked ? "Why" : "Note", txn.note],
  ].filter((r): r is string[] => Boolean(r));
  return (
    <div className="narrow">
      <div className="paper"><article className="receipt" data-blocked={blocked ? "" : undefined}>
        <h1>{blocked ? "Payment blocked" : "Receipt"}</h1>
        <p className="total">{formatPaise(txn.amount)}</p>
        {blocked && <p>No money moved.</p>}
        <dl>{rows.map(([k, v]) => <div key={k}><dt>{k}</dt><dd>{v}</dd></div>)}</dl>
        <div className="receipt-foot"><p className="hint">Practice money. This is not proof of a real payment.</p><span className="stamp" aria-hidden="true">{blocked ? "Blocked" : "Paid"}</span></div>
      </article></div>
      <PrintButton />
      <ActionForm action={saveNote} hidden={{ txnId: txn.id }} button="Save note" tone="quiet">
        <Field key={txn.myNote} label="Private note" name="note" maxLength={100} defaultValue={txn.myNote ?? ""} hint="Only you can see this. Clear it to delete the note." />
      </ActionForm>
    </div>
  );
}
