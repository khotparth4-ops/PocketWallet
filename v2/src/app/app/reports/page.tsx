import type { Metadata } from "next";
import Link from "next/link";
import { Limits, Section } from "@/components/ui";
import { formatShort } from "@/lib/money";
import { CATEGORIES, CATEGORY_NAMES, type Category } from "@/lib/rules";
import { requireUser } from "@/lib/session";
import { formatMonth, isMonth, istMonth, shiftMonth } from "@/lib/time";
import { listChildren } from "@/services/family";
import { monthlyReport, spendingByMonth } from "@/services/reports";

export const metadata: Metadata = { title: "Reports" };

export default async function Reports({ searchParams }: PageProps<"/app/reports">) {
  const user = await requireUser();
  const params = await searchParams;
  const children = user.role === "parent" ? await listChildren(user) : [];
  const childId = user.role === "student" ? user.id : (children.find((c) => c.id === params.child) ?? children[0])?.id;
  if (!childId) return <><h1>Reports</h1><p className="empty">Add a child first, and their monthly report will show up here. <Link href="/app/family">Add a child</Link></p></>;

  const now = istMonth();
  const month = typeof params.month === "string" && isMonth(params.month) && params.month <= now ? params.month : now;
  const [report, trend] = await Promise.all([
    monthlyReport(user, childId, month), spendingByMonth(user, childId, Array.from({ length: 6 }, (_, i) => shiftMonth(month, i - 5))),
  ]);
  const top = CATEGORIES.reduce((a, b) => (report.categories[b].spent > report.categories[a].spent ? b : a));
  const who = user.role === "student" ? "You" : report.child.name.split(" ")[0]!;
  const max = Math.max(...trend.map((t) => t.spent), 1);
  const href = (changes: Record<string, string>) => `/app/reports?${new URLSearchParams({ child: childId, month, ...changes })}`;
  return <>
    <h1>{report.spent ? `${who} spent ${formatShort(report.spent)}, mostly on ${CATEGORY_NAMES[top].toLowerCase()}` : `${who} spent nothing in ${formatMonth(month)}`}</h1>
    {children.length > 1 && (
      <nav className="chips" aria-label="Child">{children.map((c) => <Link className="chip" key={c.id} href={href({ child: c.id })} aria-current={c.id === childId ? "true" : undefined}>{c.name}</Link>)}</nav>
    )}
    <nav className="months" aria-label="Month">
      <Link href={href({ month: shiftMonth(month, -1) })}>Earlier</Link><b>{formatMonth(month)}</b>
      {month < now ? <Link href={href({ month: shiftMonth(month, 1) })}>Later</Link> : <span />}
    </nav>
    <div className="columns">
      <div>
        <Section title="Where it went"><div className="panel"><Donut spent={CATEGORIES.map((c) => [c, report.categories[c].spent])} total={report.spent} /></div></Section>
        <Section title="Last six months"><div className="panel">
          <ol className="bars">{trend.map((t) => (
            <li key={t.month} aria-current={t.month === month ? "true" : undefined} title={`${formatMonth(t.month)}: ${formatShort(t.spent)}`}>
              <b>{formatShort(t.spent)}</b><span aria-hidden="true"><i style={{ height: `${(t.spent / max) * 100}%` }} /></span><span>{formatMonth(t.month).slice(0, 3)}</span>
            </li>
          ))}</ol></div>
        </Section>
      </div>
      <div>
        <Section title="Limits"><div className="panel"><Limits of={report.categories} /></div></Section>
        <Section title="This month"><div className="panel">
          <dl className="facts">
            <div><dt>Received</dt><dd>{formatShort(report.received)}</dd></div>
            <div><dt>Spent</dt><dd>{formatShort(report.spent)}</dd></div>
            <div><dt>Payments blocked</dt><dd>{report.blocked}</dd></div>
          </dl></div>
        </Section>
      </div>
    </div>
  </>;
}

const AROUND = 2 * Math.PI * 42;
const GAP = 3;
function Donut({ spent, total }: { spent: [Category, number][]; total: number }) {
  const parts = spent.filter(([, amount]) => amount > 0);
  const start = (i: number) => parts.slice(0, i).reduce((sum, [, amount]) => sum + (amount / total) * AROUND, 0);
  return (
    <div className="donut">
      <div>
        <svg viewBox="0 0 100 100" aria-hidden="true">
          <circle cx="50" cy="50" r="42" />
          {parts.map(([c, amount], i) => {
            const size = (amount / total) * AROUND;
            return <circle key={c} className={c} cx="50" cy="50" r="42" strokeDasharray={`${Math.max(1, size - (parts.length > 1 ? GAP : 0))} ${AROUND}`} strokeDashoffset={-start(i)}><title>{`${CATEGORY_NAMES[c]}: ${formatShort(amount)}`}</title></circle>;
          })}
        </svg>
        <p><b className="figure">{formatShort(total)}</b><span>spent</span></p>
      </div>
      <dl>{spent.map(([c, amount]) => <div key={c}><dt><i className={c} />{CATEGORY_NAMES[c]}</dt><dd>{formatShort(amount)}<small>{total ? Math.round((amount / total) * 100) : 0}%</small></dd></div>)}</dl>
    </div>
  );
}
