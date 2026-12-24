"use client";

import { useRef, useState } from "react";
import { CATEGORIES, CATEGORY_NAMES, type Category } from "@/lib/rules";
import { shake } from "@/lib/shake";
import { Icon } from "./icon";
import { PassCard } from "./pass-card";
import { Limits } from "./ui";

const LIMIT: Record<Category, number> = { food: 2000, travel: 1000, misc: 1500 };
const ITEMS: { name: string; price: number; category: Category }[] = [
  { name: "Canteen thali", price: 200, category: "food" },
  { name: "Pizza with friends", price: 900, category: "food" },
  { name: "Metro recharge", price: 300, category: "travel" },
  { name: "Concert ticket", price: 1200, category: "misc" },
];
const START: Record<Category, number> = { food: 0, travel: 0, misc: 0 };
const rupees = (n: number) => `₹${n.toLocaleString("en-IN")}`;

const WALLET = 4500;

export function CardDemo() {
  const [spent, setSpent] = useState(START);
  const [last, setLast] = useState<{ blocked: boolean; text: string; note?: string } | null>(null);

  const card = useRef<HTMLDivElement>(null);
  function buy(item: (typeof ITEMS)[number]) {
    const left = LIMIT[item.category] - spent[item.category];
    const name = CATEGORY_NAMES[item.category];
    if (item.price > left) {
      shake(card.current?.firstElementChild);
      setLast({ blocked: true, text: `${item.name} is blocked.`, note: `Papa gets a message: Aarav tried to spend ${rupees(item.price)}, with ${rupees(left)} left in ${name}.` });
      return;
    }
    const now = spent[item.category] + item.price;
    setSpent({ ...spent, [item.category]: now });
    const percent = Math.floor((now / LIMIT[item.category]) * 100);
    setLast({ blocked: false, text: `Paid ${rupees(item.price)} for ${item.name.toLowerCase()}.`,
      note: percent >= 80 ? `Papa gets a message: Aarav has used ${percent}% of the ${name} limit.` : undefined });
  }

  const total = CATEGORIES.reduce((sum, c) => sum + spent[c], 0);
  const limits = Object.fromEntries(CATEGORIES.map((c) => [c, { spent: spent[c] * 100, cap: LIMIT[c] * 100 }])) as Record<Category, { spent: number; cap: number }>;
  return (
    <div className="demo">
      <div className="demo-card" ref={card}>
        <PassCard kind="student" label="Free to spend" paise={(WALLET - total) * 100} meta={["Aarav Sharma", "Sample card"]}
          back={[["Parent", "Rajesh Sharma"], ["Monthly allowance", "₹4,000"], ["PIN", "Locks after 3 wrong tries"]]} />
        <div className="demo-items" role="group" aria-label="Spend from the sample card">
          {ITEMS.map((item) => (
            <button key={item.name} type="button" className="tile wide" onClick={() => buy(item)}><Icon name={item.category} />{item.name}<b>{rupees(item.price)}</b></button>
          ))}
        </div>
      </div>
      <div className="panel">
        <h3>Left this month</h3>
        <Limits of={limits} />
        <div className="demo-result" role="status" data-blocked={last?.blocked ? "" : undefined}>
          {last ? <><b>{last.text}</b>{last.note && <span>{last.note}</span>}</> : <span>Tap something to buy it, and keep going until a payment is blocked.</span>}
        </div>
        <button type="button" className="link plain" onClick={() => { setSpent(START); setLast(null); }}>Start the month again</button>
      </div>
    </div>
  );
}
