import type { Metadata } from "next";
import Form from "next/form";
import { TxnList } from "@/components/ui";
import { readFilters } from "@/lib/filters";
import { CATEGORIES, CATEGORY_NAMES } from "@/lib/rules";
import { requireUser } from "@/lib/session";
import { formatMonth, istMonth, shiftMonth } from "@/lib/time";
import { listChildren } from "@/services/family";
import { history } from "@/services/reports";

export const metadata: Metadata = { title: "Activity" };

export default async function Activity({ searchParams }: PageProps<"/app/activity">) {
  const user = await requireUser();
  const filter = readFilters(await searchParams);
  const [txns, children] = await Promise.all([history(user, filter), user.role === "parent" ? listChildren(user) : []]);
  const active = Object.entries(filter).filter((e): e is [string, string] => Boolean(e[1]));
  const query = new URLSearchParams(active).toString();
  return <>
    <h1>Activity</h1>
    <Form action="/app/activity" className="filters" key={query}>
      <label>Search<input type="search" name="search" defaultValue={filter.search} placeholder="Name, note or receipt number" /></label>
      <label>Month<select name="month" defaultValue={filter.month ?? ""}><option value="">All</option>
        {Array.from({ length: 12 }, (_, i) => shiftMonth(istMonth(), -i)).map((m) => <option key={m} value={m}>{formatMonth(m)}</option>)}</select></label>
      <label>Category<select name="category" defaultValue={filter.category ?? ""}><option value="">All</option>{CATEGORIES.map((c) => <option key={c} value={c}>{CATEGORY_NAMES[c]}</option>)}</select></label>
      <label>Result<select name="status" defaultValue={filter.status ?? ""}><option value="">All</option><option value="success">Went through</option><option value="blocked">Blocked</option></select></label>
      {children.length > 0 && <label>Person<select name="person" defaultValue={filter.person ?? ""}><option value="">Everyone</option>{children.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select></label>}
      <button className="button">Show</button>
    </Form>
    <TxnList txns={txns} viewer={user} about={filter.person} empty={active.length ? "Nothing matches. Try fewer filters." : "Nothing yet."} />
    {txns.length > 0 && <p><a href={`/app/activity/export?${query}`} download>Download as a spreadsheet (CSV)</a></p>}
    {txns.length === 100 && <p className="hint">Showing the latest 100. Pick a month to see older ones.</p>}
  </>;
}
