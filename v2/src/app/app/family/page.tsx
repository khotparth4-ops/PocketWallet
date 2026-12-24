import type { Metadata } from "next";
import Link from "next/link";
import { addChild } from "@/app/actions";
import { ActionForm, Field, MobileField, PinField } from "@/components/form";
import { Initials, Section } from "@/components/ui";
import { formatPaise, formatShort } from "@/lib/money";
import { LIMITS } from "@/lib/rules";
import { requireUser } from "@/lib/session";
import { listChildren } from "@/services/family";

export const metadata: Metadata = { title: "Family" };

export default async function Family() {
  const children = await listChildren(await requireUser("parent"));
  return <>
    <h1>Family</h1>
    <p className="hint">Each family has one parent account for now.</p>
    <div className="columns">
      <Section title="Children">
        {children.length === 0 ? <p className="empty">No children yet. Add one to give them a wallet.</p> : (
          <ul className="rows">{children.map((c) => (
            <li key={c.id}><Link href={`/app/family/${c.id}`}>
              <Initials name={c.name} /><span><b>{c.name}</b><small>{c.lockedAt ? "PIN locked" : c.allowance ? `${formatShort(c.allowance)} allowance${c.allowanceAuto ? ", paid automatically" : ""}` : "No allowance set"}</small></span>
              <span className="amount">{formatPaise(c.balance)}</span>
            </Link></li>
          ))}</ul>
        )}
      </Section>
      {children.length < LIMITS.children && (
        <Section title="Add a child">
          <div className="panel"><ActionForm action={addChild} button="Add child" busy="Adding…">
            <Field label="Name" name="name" maxLength={40} autoComplete="off" required />
            <MobileField autoComplete="off" hint="They sign in with this." />
            <PinField label="First PIN" autoComplete="off" hint="Tell them this PIN. They can change it in Settings." />
          </ActionForm></div>
        </Section>
      )}
    </div>
  </>;
}
