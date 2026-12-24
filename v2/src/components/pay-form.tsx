"use client";

import { useState } from "react";
import { lookupPayee, pay } from "@/app/actions";
import { CATEGORY_NAMES, type Category, type Method } from "@/lib/rules";
import { ActionForm, AmountField, Field, PinField } from "./form";

const PAYEE: Record<Method, { tab: string; label: string; props: React.ComponentProps<"input"> & { hint?: string } }> = {
  shop: { tab: "Shop", label: "Shop name", props: { maxLength: 50 } },
  mobile: { tab: "Mobile", label: "Mobile number", props: { type: "tel", inputMode: "tel", maxLength: 16 } },
  upi: { tab: "UPI", label: "UPI ID", props: { maxLength: 46, autoCapitalize: "none", hint: "Looks like canteen@okaxis" } },
  bank: { tab: "Bank", label: "Account number", props: { inputMode: "numeric", maxLength: 22 } },
};

export function PayForm({ left, labels }: { left: Record<Category, string>; labels: { name: string; category: Category }[] }) {
  const [method, setMethod] = useState<Method>("shop");
  const [category, setCategory] = useState<Category>("food");
  const [person, setPerson] = useState<string | null>(null);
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
    <ActionForm action={pay} button="Pay" busy="Paying…">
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
      <AmountField hint="Up to ₹5,000 at a time" />
      <fieldset className="choices">
        <legend>What&apos;s it for?</legend>
        {(Object.keys(CATEGORY_NAMES) as Category[]).map((c) => (
          <label key={c} className={c}>
            <input type="radio" name="category" value={c} checked={category === c} onChange={() => setCategory(c)} />
            <span>{CATEGORY_NAMES[c]}<small>{left[c]}</small></span>
          </label>
        ))}
      </fieldset>
      {options.length > 0 && (
        <div className="field"><label htmlFor="label">More exactly (optional)</label>
          <select id="label" name="label"><option value="">Nothing more exact</option>{options.map((o) => <option key={o.name}>{o.name}</option>)}</select></div>
      )}
      <PinField />
    </ActionForm>
  );
}
