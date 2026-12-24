"use client";

import { useEffect, useRef, useState } from "react";
import { Money } from "./pass-card";
import { Meter } from "./ui";

// What Aarav's Food limit looks like after each day. Rupees.
const DAYS: { date: string; title: string; body: string; left: number; cap: number }[] = [
  { date: "1 Dec", title: "The allowance arrives", body: "₹4,000 moves from Papa's wallet to Aarav's. ₹2,000 of it may go on food.", left: 2000, cap: 2000 },
  { date: "9 Dec", title: "Canteen thali, ₹180", body: "He picks Food and enters his PIN.", left: 1820, cap: 2000 },
  { date: "14 Dec", title: "A friend's birthday, ₹1,610", body: "That takes him past 80%, so Papa gets a message.", left: 210, cap: 2000 },
  { date: "17 Dec", title: "Dinner, ₹650, is blocked", body: "He has ₹210 left for food. The payment stops and no money moves.", left: 210, cap: 2000 },
  { date: "18 Dec", title: "Aarav asks for ₹800", body: "He writes that it's for the canteen in exam week.", left: 210, cap: 2000 },
  { date: "18 Dec", title: "Papa says yes", body: "The money lands at once. The Food limit goes up by ₹800 for December only.", left: 1010, cap: 2800 },
];

/** The limit stays in view and changes as each day scrolls past. */
export function MonthStory() {
  const [at, setAt] = useState(0);
  const list = useRef<HTMLOListElement>(null);
  useEffect(() => {
    const watch = new IntersectionObserver((seen) => {
      for (const entry of seen) if (entry.isIntersecting) setAt(Number((entry.target as HTMLElement).dataset.day));
    }, { rootMargin: "-55% 0px -44% 0px" });
    for (const day of list.current!.children) watch.observe(day);
    return () => watch.disconnect();
  }, []);
  const day = DAYS[at]!;
  return (
    <div className="story">
      <div className="story-limit" aria-hidden="true">
        <p>{day.date}</p>
        <p className="story-left"><Money paise={day.left * 100} short /></p>
        <p>left for food, of ₹{day.cap.toLocaleString("en-IN")}</p>
        <Meter category="food" left={day.left} cap={day.cap} />
      </div>
      <ol ref={list}>
        {DAYS.map((d, i) => (
          <li key={d.title} data-day={i} data-now={i === at ? "" : undefined}><time>{d.date}</time><div><h3>{d.title}</h3><p>{d.body}</p></div></li>
        ))}
      </ol>
    </div>
  );
}
