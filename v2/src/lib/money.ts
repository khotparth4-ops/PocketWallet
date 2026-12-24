import { AppError } from "./errors";

/** "1,000.50" becomes 100050 paise. Works on the text itself, so no decimal rounding can creep in. */
export function parseRupees(text: string): number {
  const clean = text.replace(/[₹\s]/g, "");
  // Commas must sit where people write them (1,000 or 1,00,000), or "1,5" meant as 1.50 would become 15.
  const commasOk = !clean.includes(",") || /^\d{1,3}(,\d{2,3})*,\d{3}(\.\d*)?$/.test(clean);
  const match = commasOk ? /^(\d{1,9})(?:\.(\d{1,2}))?$/.exec(clean.replaceAll(",", "")) : null;
  if (!match) throw new AppError("Enter an amount like 250 or 1,000.50.");
  return Number(match[1]) * 100 + Number((match[2] ?? "").padEnd(2, "0"));
}

const withPaise = new Intl.NumberFormat("en-IN", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const whole = new Intl.NumberFormat("en-IN", { maximumFractionDigits: 0 });

export const formatPaise = (paise: number) => `₹${withPaise.format(paise / 100)}`;
/** Drops ".00" for headings and labels. */
export const formatShort = (paise: number) => (paise % 100 === 0 ? `₹${whole.format(paise / 100)}` : formatPaise(paise));
