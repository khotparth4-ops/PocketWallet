"use client";

import { useEffect, useState } from "react";
import { Icon, type IconName } from "./icon";

const Segments = ({ tone, left }: { tone: string; left: number }) => <span className={`meter ${tone}`}>{Array.from({ length: 10 }, (_, i) => <i key={i} data-spent={i >= left ? "" : undefined} />)}</span>;
const Line = ({ a, b, good }: { a: string; b: string; good?: boolean }) => <span className="mini-line"><span>{a}</span><b className={good ? "good" : undefined}>{b}</b></span>;

// Each tile shows a small piece of the real app, not only a sentence about it.
const MODULES: { icon: IconName; tone: string; label: string; text: string; scene: React.ReactNode }[] = [
  { icon: "wallet", tone: "gold", label: "Wallet", text: "Everyone in the family has their own balance.", scene: <><Line a="Papa" b="₹19,500" /><Line a="Aarav" b="₹3,345" /></> },
  { icon: "shield", tone: "travel", label: "Limits", text: "Each limit is ten segments. When they run out, payments stop.", scene: <><Line a="Food" b="₹870 left" /><Segments tone="food" left={4} /></> },
  { icon: "pay", tone: "green", label: "Pay", text: "Pay a shop, a phone number, a UPI ID or a bank account.", scene: <><Line a="Campus Canteen" b="−₹180" /><Line a="Metro card" b="−₹120" /></> },
  { icon: "jars", tone: "food", label: "Jars", text: "Money in a jar can't be spent until you take it out.", scene: <><Line a="Goa trip" b="₹1,200 of ₹4,000" /><span className="mini-bar"><i style={{ width: "30%" }} /></span></> },
  { icon: "requests", tone: "green", label: "Requests", text: "Students ask with a reason. Parents answer with one tap.", scene: <><Line a="Exam week food" b="₹800" /><Line a="Papa" b="Approved" good /></> },
  { icon: "calendar", tone: "gold", label: "Allowance", text: "Goes out once a month, by itself if you like.", scene: <><Line a="1 December" b="+₹4,000" good /><Line a="1 January" b="+₹4,000" good /></> },
  { icon: "reports", tone: "misc", label: "Reports", text: "See where the month went, category by category.", scene: <span className="mini-bars"><i style={{ height: "38%" }} /><i style={{ height: "64%" }} /><i style={{ height: "46%" }} /><i style={{ height: "82%" }} /><i style={{ height: "57%" }} /><i style={{ height: "100%" }} /></span> },
  { icon: "receipt", tone: "plain", label: "Receipts", text: "Every payment leaves one, with room for a private note.", scene: <><Line a="Vidyarthi Book Depot" b="₹640" /><Line a="Note" b="physics guide" /></> },
  { icon: "lock", tone: "bad", label: "PIN lock", text: "Three wrong tries lock the wallet until a parent opens it.", scene: <span className="mini-pin"><i /><i /><i /><i data-empty="" /></span> },
];

export function VaultGrid() {
  const [active, setActive] = useState(0);
  const [playing, setPlaying] = useState(true);
  useEffect(() => {
    if (!playing || matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    const timer = setInterval(() => { if (!document.hidden) setActive((i) => (i + 1) % MODULES.length); }, 3200);
    return () => clearInterval(timer);
  }, [playing]);
  const shown = MODULES[active]!;
  const pick = (i: number) => { setPlaying(false); setActive(i); };

  return (
    <div className="vault">
      <div className="tray" role="group" aria-label="What's inside PocketWallet"
        onPointerMove={(e) => {
          if (e.pointerType !== "mouse") return;
          // One light over the whole tray: every tile gets the pointer's position measured from its own corner.
          for (const tile of e.currentTarget.children as HTMLCollectionOf<HTMLElement>) {
            const box = tile.getBoundingClientRect();
            tile.style.setProperty("--lx", `${e.clientX - box.left}px`);
            tile.style.setProperty("--ly", `${e.clientY - box.top}px`);
          }
        }}>
        {MODULES.map((m, i) => (
          <button key={m.label} type="button" className={`module ${m.tone}`} aria-pressed={i === active} style={{ "--i": (i % 3) + Math.floor(i / 3) } as React.CSSProperties} onClick={() => pick(i)}>
            <Icon name={m.icon} /><span>{m.label}</span>
          </button>
        ))}
      </div>
      <div className="inspector">
        <div key={active} className="inspector-in"><div className="mini" aria-hidden="true">{shown.scene}</div><p aria-live={playing ? "off" : "polite"}>{shown.text}</p></div>
        <button type="button" className="link plain" onClick={() => setPlaying(!playing)}>{playing ? "Pause" : "Play"}<span className="sr"> the tour</span></button>
      </div>
    </div>
  );
}
