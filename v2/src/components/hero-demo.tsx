"use client";

import { useState } from "react";
import { CATEGORY_NAMES, type Category } from "@/lib/rules";

const LIMIT: Record<Category, number> = { food: 2000, travel: 1000, misc: 1500 };
const ITEMS: { name: string; price: number; category: Category }[] = [
  { name: "Canteen thali", price: 200, category: "food" },
  { name: "Pizza with friends", price: 900, category: "food" },
  { name: "Metro recharge", price: 300, category: "travel" },
  { name: "Concert ticket", price: 1200, category: "misc" },
];
const START: Record<Category, number> = { food: 0, travel: 0, misc: 0 };
const rupees = (n: number) => `₹${n.toLocaleString("en-IN")}`;

export function HeroDemo() {
  const [spent, setSpent] = useState(START);
  const [last, setLast] = useState<{ blocked: boolean; text: string; note?: string } | null>(null);

  function buy(item: (typeof ITEMS)[number]) {
    const left = LIMIT[item.category] - spent[item.category];
    const name = CATEGORY_NAMES[item.category];
    if (item.price > left) {
      setLast({ blocked: true, text: `${item.name} is blocked.`, note: `Papa gets a message: Aarav tried to spend ${rupees(item.price)}, with ${rupees(left)} left in ${name}.` });
      return;
    }
    const now = spent[item.category] + item.price;
    setSpent({ ...spent, [item.category]: now });
    const percent = Math.floor((now / LIMIT[item.category]) * 100);
    setLast({ blocked: false, text: `Paid ${rupees(item.price)} for ${item.name.toLowerCase()}.`,
      note: percent >= 80 ? `Papa gets a message: Aarav has used ${percent}% of the ${name} limit.` : undefined });
  }

  return (
    <div className="demo">
      <h2>Aarav&apos;s month</h2>
      {(Object.keys(LIMIT) as Category[]).map((c) => {
        const left = LIMIT[c] - spent[c];
        const filled = Math.ceil((left * 10) / LIMIT[c]);
        return (
          <div className="limit" key={c}>
            <p><b>{CATEGORY_NAMES[c]}</b><span>{rupees(left)} left</span></p>
            <div className={`notes big ${c}`} aria-hidden="true">
              {Array.from({ length: 10 }, (_, i) => <i key={i} data-spent={i >= filled ? "" : undefined} />)}
            </div>
          </div>
        );
      })}
      <p className="demo-ask" id="buy">Spend some of it</p>
      <div className="demo-items" role="group" aria-labelledby="buy">
        {ITEMS.map((item) => (
          <button key={item.name} type="button" onClick={() => buy(item)}><span>{item.name}</span><b>{rupees(item.price)}</b></button>
        ))}
      </div>
      <div className="demo-result" role="status" data-blocked={last?.blocked ? "" : undefined}>
        {last ? <><b>{last.text}</b>{last.note && <span>{last.note}</span>}</> : <span>Each limit is ten notes. Buy something and watch them go.</span>}
      </div>
      <button type="button" className="link" onClick={() => { setSpent(START); setLast(null); }}>Start the month again</button>
    </div>
  );
}
