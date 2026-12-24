"use client";

import { useState } from "react";
import { lookupPayee, pay } from "@/app/actions";
import { formatShort, parseRupees } from "@/lib/money";
import { CATEGORIES, CATEGORY_NAMES, type Category, type Method } from "@/lib/rules";
import { ActionForm, AmountField, Field, PinField } from "./form";
import { Icon } from "./icon";

const PAYEE: Record<Method, { tab: string; label: string; props: React.ComponentProps<"input"> & { hint?: string } }> = {
  shop: { tab: "Shop", label: "Shop name", props: { maxLength: 50 } },
  mobile: { tab: "Mobile", label: "Mobile number", props: { type: "tel", inputMode: "tel", maxLength: 16 } },
  upi: { tab: "UPI", label: "UPI ID", props: { maxLength: 46, autoCapitalize: "none", hint: "Looks like canteen@okaxis" } },
  bank: { tab: "Bank", label: "Account number", props: { inputMode: "numeric", maxLength: 22 } },
};

/** What the amount box holds right now, or 0 while it is empty or half typed. The server does the real check. */
function readAmount(text: string) {
  try { return parseRupees(text); } catch { return 0; }
}

export function PayForm({ left, free, labels }: { left: Record<Category, number | null>; free: number; labels: { name: string; category: Category }[] }) {
  const [method, setMethod] = useState<Method>("shop");
  const [category, setCategory] = useState<Category>("food");
  const [person, setPerson] = useState<string | null>(null);
  const [amount, setAmount] = useState("");
  const paise = readAmount(amount);
  const afterLimit = left[category] === null ? null : left[category] - paise;
  const payee = PAYEE[method];
  const options = labels.filter((l) => l.category === category);

  async function find(value: string) {
    setPerson(null);
    const digits = value.replace(/\D/g, "");
    if (digits.length < 10) return;
    const name = await lookupPayee(value);
    setPerson(name ? `This is ${name}'s PocketWallet.` : "Not on PocketWallet. This will be a simulated payment.");
  }

  return (
    <ActionForm action={pay} button="Pay" busy="Paying…" className="form panel">
      <fieldset className="tabs">
        <legend>Pay by</legend>
        {(Object.keys(PAYEE) as Method[]).map((m) => (
          <label key={m}><input type="radio" name="method" value={m} checked={method === m} onChange={() => { setMethod(m); setPerson(null); }} /><span>{PAYEE[m].tab}</span></label>
        ))}
      </fieldset>
      <Field key={method} label={payee.label} name="payee" autoComplete="off" required {...payee.props}
        onBlur={method === "mobile" ? (e) => void find(e.target.value) : undefined} />
      {method === "mobile" && <p className="hint" role="status">{person}</p>}
      {method === "bank" && <Field label="IFSC" name="ifsc" maxLength={11} autoCapitalize="characters" autoComplete="off" hint="11 characters, like SBIN0001234" required />}
      <div className="amount-field">
        <AmountField hint="Up to ₹5,000 at a time" value={amount} onChange={(e) => setAmount(e.target.value)} />
        <div className="chips" role="group" aria-label="Quick amounts">{[50, 100, 250, 500].map((n) => <button key={n} type="button" className="chip" aria-pressed={amount === String(n)} onClick={() => setAmount(String(n))}>₹{n}</button>)}</div>
      </div>
      <fieldset className="choices">
        <legend>What&apos;s it for?</legend>
        {CATEGORIES.map((c) => (
          <label key={c} className={c}>
            <input type="radio" name="category" value={c} checked={category === c} onChange={() => setCategory(c)} />
            <span><Icon name={c} />{CATEGORY_NAMES[c]}<small>{left[c] === null ? "No limit" : `${formatShort(left[c])} left`}</small></span>
          </label>
        ))}
      </fieldset>
      {options.length > 0 && (
        <div className="field"><label htmlFor="label">More exactly (optional)</label>
          <select id="label" name="label"><option value="">Nothing more exact</option>{options.map((o) => <option key={o.name}>{o.name}</option>)}</select></div>
      )}
      <dl className="facts after">
        {afterLimit !== null && <div data-over={afterLimit < 0 || undefined}><dt>{CATEGORY_NAMES[category]} left after this</dt><dd>{afterLimit < 0 ? "Over the limit" : formatShort(afterLimit)}</dd></div>}
        <div data-over={free - paise < 0 || undefined}><dt>Free to spend after this</dt><dd>{free - paise < 0 ? "Not enough" : formatShort(free - paise)}</dd></div>
      </dl>
      <PinField />
    </ActionForm>
  );
}
