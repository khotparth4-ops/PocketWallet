import type { Metadata } from "next";
import Link from "next/link";
import { payAllowances, sendMoney, topUp } from "@/app/actions";
import { ActionForm, AmountField, Field, PinField } from "@/components/form";
import { Notes, Section, TxnList } from "@/components/ui";
import { formatPaise, formatShort } from "@/lib/money";
import { CATEGORIES } from "@/lib/rules";
import { requireUser } from "@/lib/session";
import type { User } from "@/services/auth";
import { listChildren } from "@/services/family";
import { listJars } from "@/services/jars";
import { currentReport, history, walletBalance } from "@/services/reports";
import { listRequests } from "@/services/requests";

export const metadata: Metadata = { title: "Home" };

export default async function Home() {
  const user = await requireUser();
  return user.role === "parent" ? <ParentHome user={user} /> : <StudentHome user={user} />;
}

async function ParentHome({ user }: { user: User }) {
  const [balance, children, recent, requests] = await Promise.all([
    walletBalance(user.id), listChildren(user), history(user, { limit: 6 }), listRequests(user),
  ]);
  const reports = await Promise.all(children.map((c) => currentReport(user, c.id)));
  const waiting = requests.filter((r) => r.status === "pending");
  const due = children.filter((c) => c.allowance > 0 && !c.allowancePaid);
  return <>
    <div className="balance">
      <h1>Your wallet</h1><p>{formatPaise(balance)}</p>
      <div className="hero-actions phone-only">{children.length > 0 && <a className="button" href="#send">Send money</a>}<a className="button quiet" href="#add">Add money</a></div>
    </div>
    {waiting.length > 0 && (
      <Link className="callout" href="/app/requests">
        <b>{waiting.length === 1 ? `${waiting[0]!.childName} asked for ${formatShort(waiting[0]!.amount)}` : `${waiting.length} requests are waiting`}</b>
        <span>{waiting.length === 1 ? waiting[0]!.reason : "Open them to answer"}</span>
      </Link>
    )}
    <div className="columns">
      <div>
        <Section title="Children" link={children.length ? ["/app/family", "Manage"] : undefined}>
          {children.length === 0 && <p className="empty">Add your first child to give them a wallet. <Link href="/app/family">Add a child</Link></p>}
          {children.map((child, i) => (
            <article className="child" key={child.id}>
              <header><h3><Link href={`/app/family/${child.id}`}>{child.name}</Link></h3><b>{formatPaise(child.balance)}</b></header>
              {child.lockedAt && <p className="warn">PIN locked. Open {child.name.split(" ")[0]}&apos;s page to unlock it.</p>}
              {CATEGORIES.map((c) => <Notes key={c} category={c} {...reports[i]!.categories[c]} />)}
            </article>
          ))}
        </Section>
        <Section title="Latest" link={["/app/activity", "See all"]}>
          <TxnList txns={recent} viewer={user} empty="Nothing yet. Add money to get started." />
        </Section>
      </div>
      <div>
        {children.length > 0 && (
          <Section title="Send money" id="send">
            <ActionForm action={sendMoney} button="Send money" busy="Sending…">
              <div className="field"><label htmlFor="child">To</label>
                <select id="child" name="childId" required>{children.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select></div>
              <AmountField hint="Up to ₹15,000 at a time" />
              <Field label="Note (optional)" name="note" maxLength={50} />
              <PinField />
            </ActionForm>
          </Section>
        )}
        {due.length > 0 && (
          <Section title="Allowances due">
            <p>{due.map((c) => `${c.name.split(" ")[0]} ${formatShort(c.allowance)}`).join(", ")}</p>
            <ActionForm action={payAllowances} button={due.length === 1 ? "Pay allowance" : `Pay ${due.length} allowances`} busy="Paying…"><PinField /></ActionForm>
          </Section>
        )}
        <Section title="Add money" id="add">
          <ActionForm action={topUp} button="Add money" busy="Adding…">
            <AmountField hint="Up to ₹50,000 at a time. Simulated, so no bank is charged." />
            <PinField />
          </ActionForm>
        </Section>
      </div>
    </div>
  </>;
}

async function StudentHome({ user }: { user: User }) {
  const [balance, report, jars, recent] = await Promise.all([
    walletBalance(user.id), currentReport(user, user.id), listJars(user.id), history(user, { limit: 6 }),
  ]);
  const saved = jars.reduce((total, jar) => total + jar.saved, 0);
  return <>
    <div className="balance">
      <h1>Free to spend</h1><p>{formatPaise(balance - saved)}</p>
      {saved > 0 && <span>{formatShort(balance)} in your wallet, including {formatShort(saved)} in jars</span>}
      <div className="hero-actions"><Link className="button" href="/app/pay">Pay someone</Link><Link className="button quiet" href="/app/requests">Ask for money</Link></div>
    </div>
    <div className="columns">
      <Section title="Left this month" link={["/app/reports", "Full report"]}>
        {CATEGORIES.map((c) => <Notes key={c} category={c} {...report.categories[c]} />)}
      </Section>
      <Section title="Latest" link={["/app/activity", "See all"]}>
        <TxnList txns={recent} viewer={user} empty="Nothing yet. Your payments will show up here." />
      </Section>
    </div>
  </>;
}
