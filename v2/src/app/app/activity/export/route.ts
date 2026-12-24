import type { NextRequest } from "next/server";
import { describeTxn } from "@/components/ui";
import { readFilters } from "@/lib/filters";
import { CATEGORY_NAMES } from "@/lib/rules";
import { requireUser } from "@/lib/session";
import { formatDateTime } from "@/lib/time";
import { history } from "@/services/reports";

/** Quotes a cell. A leading apostrophe stops spreadsheets from running text like "=1+1" as a formula. */
const cell = (value: string) => `"${(/^[=+\-@\t\r]/.test(value) ? `'${value}` : value).replaceAll('"', '""')}"`;

export async function GET(request: NextRequest) {
  const user = await requireUser();
  const txns = await history(user, { ...readFilters(Object.fromEntries(request.nextUrl.searchParams)), limit: 5000 });
  const lines = txns.map((t) => [
    cell(t.receiptNo), cell(formatDateTime(t.createdAt)), cell(describeTxn(t, user).kind), cell(t.fromName), cell(t.toName),
    cell(t.label ?? (t.category ? CATEGORY_NAMES[t.category] : "")), cell(t.category ? CATEGORY_NAMES[t.category] : ""), (t.amount / 100).toFixed(2), cell(t.status), cell(t.note ?? ""),
  ].join(","));
  const csv = ["Receipt,Date,Type,From,To,Category,Counts towards,Amount (INR),Result,Note", ...lines].join("\r\n");
  // The invisible mark at the start tells Excel the file is UTF-8, so names in any script show correctly.
  return new Response(`\uFEFF${csv}`, {
    headers: { "Content-Type": "text/csv; charset=utf-8", "Content-Disposition": 'attachment; filename="pocketwallet-activity.csv"', "Cache-Control": "private, no-store" },
  });
}
