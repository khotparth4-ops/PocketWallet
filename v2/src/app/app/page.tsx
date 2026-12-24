import type { Metadata } from "next";
import Link from "next/link";
import { payAllowances, sendMoney, topUp } from "@/app/actions";
import { ActionForm, AmountField, Field, PinField } from "@/components/form";
import { Icon, type IconName } from "@/components/icon";
import { PassCard } from "@/components/pass-card";
import { SheetTile } from "@/components/sheet";
import { Initials, Limits, Section, TxnList } from "@/components/ui";
import { formatPaise, formatShort } from "@/lib/money";
import { requireUser } from "@/lib/session";
import type { User } from "@/services/auth";
import { listChildren } from "@/services/family";
import { listJars } from "@/services/jars";
import { currentReport, history, walletBalance } from "@/services/reports";
import { listRequests } from "@/services/requests";

export const metadata: Metadata = { title: "Wallet" };

const LinkTile = ({ href, icon, label, primary }: { href: string; icon: IconName; label: string; primary?: boolean }) => (
  <Link href={href} className={primary ? "tile primary" : "tile"}><span><Icon name={icon} /></span>{label}</Link>
);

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
  const held = children.reduce((total, c) => total + c.balance, 0);
  return (
    <div className="columns home">
      <div className="stay">
        <h1>Wallet</h1>
        <PassCard kind="parent" label="Your balance" paise={balance} meta={[user.name, `Children hold ${formatShort(held)}`]}
          back={[["Mobile", user.mobile!], ["Children", String(children.length)], ["Money you can add at a time", "₹50,000"]]} />
        <div className="tiles">
          <SheetTile icon="add" label="Add money" title="Add money" primary>
            <ActionForm action={topUp} button="Add money" busy="Adding…">
              <AmountField hint="Up to ₹50,000 at a time. Simulated, so no bank is charged." />
              <PinField />
            </ActionForm>
          </SheetTile>
          {children.length > 0 && (
            <SheetTile icon="pay" label="Send money" title="Send money">
              <ActionForm action={sendMoney} button="Send money" busy="Sending…">
                <div className="field"><label htmlFor="child">To</label>
                  <select id="child" name="childId" required>{children.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select></div>
                <AmountField hint="Up to ₹15,000 at a time" />
                <Field label="Note (optional)" name="note" maxLength={50} />
                <PinField />
              </ActionForm>
            </SheetTile>
          )}
          {due.length > 0 && (
            <SheetTile icon="calendar" label={due.length === 1 ? "Pay allowance" : `Pay ${due.length} allowances`} title="Allowances due">
              <dl className="facts">{due.map((c) => <div key={c.id}><dt>{c.name}</dt><dd>{formatShort(c.allowance)}</dd></div>)}</dl>
              <ActionForm action={payAllowances} button={due.length === 1 ? "Pay allowance" : `Pay ${due.length} allowances`} busy="Paying…"><PinField /></ActionForm>
            </SheetTile>
          )}
          {children.length === 0 && <LinkTile href="/app/family" icon="family" label="Add a child" />}
          <LinkTile href="/app/reports" icon="reports" label="Reports" />
        </div>
      </div>
      <div>
        {waiting.length > 0 && (
          <Link className="callout" href="/app/requests">
            <b>{waiting.length === 1 ? `${waiting[0]!.childName} asked for ${formatShort(waiting[0]!.amount)}` : `${waiting.length} requests are waiting`}</b>
            <span>{waiting.length === 1 ? waiting[0]!.reason : "Open them to answer"}</span>
          </Link>
        )}
        <Section title="Children" link={children.length ? ["/app/family", "Manage"] : undefined}>
          {children.length === 0 && <p className="empty">Add your first child to give them a wallet. <Link href="/app/family">Add a child</Link></p>}
          {children.map((child, i) => (
            <article className="panel" key={child.id}>
              <header><Initials name={child.name} /><h3><Link href={`/app/family/${child.id}`}>{child.name}</Link></h3><b className="figure">{formatPaise(child.balance)}</b></header>
              {child.lockedAt && <p className="warn">PIN locked. Open {child.name.split(" ")[0]}&apos;s page to unlock it.</p>}
              <Limits of={reports[i]!.categories} />
            </article>
          ))}
        </Section>
      </div>
      <div className="under">
        <Section title="Latest" link={["/app/activity", "See all"]}>
          <TxnList txns={recent} viewer={user} empty="Nothing yet. Add money to get started." />
        </Section>
      </div>
    </div>
  );
}

async function StudentHome({ user }: { user: User }) {
  const [balance, report, jars, recent] = await Promise.all([
    walletBalance(user.id), currentReport(user, user.id), listJars(user.id), history(user, { limit: 6 }),
  ]);
  const saved = jars.reduce((total, jar) => total + jar.saved, 0);
  return (
    <div className="columns home">
      <div className="stay">
        <h1>Wallet</h1>
        <PassCard kind="student" label="Free to spend" paise={balance - saved} meta={saved > 0 ? [`${formatShort(balance)} in your wallet`, `${formatShort(saved)} of it in jars`] : [user.name, "Nothing in jars"]}
          back={[["Name", user.name], ["Mobile", user.mobile!], ["Spent this month", formatShort(report.spent)]]} />
        <div className="tiles">
          <LinkTile href="/app/pay" icon="pay" label="Pay someone" primary />
          <LinkTile href="/app/requests" icon="ask" label="Ask for money" />
          <LinkTile href="/app/jars" icon="jars" label="Jars" />
          <LinkTile href="/app/reports" icon="reports" label="Report" />
        </div>
      </div>
      <div>
        <Section title="Left this month" link={["/app/reports", "Full report"]}><div className="panel"><Limits of={report.categories} /></div></Section>
        <Section title="Latest" link={["/app/activity", "See all"]}>
          <TxnList txns={recent} viewer={user} empty="Nothing yet. Your payments will show up here." />
        </Section>
      </div>
    </div>
  );
}
