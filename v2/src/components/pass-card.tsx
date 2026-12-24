"use client";

import { useEffect, useRef, useState } from "react";
import { formatPaise, formatShort } from "@/lib/money";

const still = () => matchMedia("(prefers-reduced-motion: reduce)").matches;

/** Rolls to the new amount when it changes. It never rolls when the page opens, so the balance can be read at once. */
export function Money({ paise, short }: { paise: number; short?: boolean }) {
  const [shown, setShown] = useState(paise);
  const from = useRef(paise);
  useEffect(() => {
    const start = from.current;
    from.current = paise;
    if (start === paise) return;
    let frame = 0;
    const began = performance.now();
    const step = (now: number) => {
      const p = still() ? 1 : Math.min(1, (now - began) / 500);
      setShown(Math.round(start + (paise - start) * (1 - (1 - p) ** 3)));
      if (p < 1) frame = requestAnimationFrame(step);
    };
    frame = requestAnimationFrame(step);
    return () => { cancelAnimationFrame(frame); setShown(paise); };
  }, [paise]);
  return <>{short ? formatShort(Math.round(shown / 100) * 100) : formatPaise(shown)}</>;
}

/** The wallet card. The gold engraving shifts as the card tilts, and the card turns over for details. */
export function PassCard({ kind, label, paise, meta, back }: { kind: string; label: string; paise: number; meta: string[]; back: [string, string][] }) {
  const [flipped, setFlipped] = useState(false);
  const card = useRef<HTMLDivElement>(null);
  const light = (x: number, y: number) => {
    const style = card.current!.style;
    style.setProperty("--x", x.toFixed(3));
    style.setProperty("--y", y.toFixed(3));
  };
  return (
    <div className="pass-stage"
      onPointerMove={(e) => {
        if (e.pointerType !== "mouse" || still()) return;
        const box = e.currentTarget.getBoundingClientRect();
        light((e.clientX - box.left) / box.width - .5, (e.clientY - box.top) / box.height - .5);
      }}
      onPointerLeave={() => light(0, 0)}>
      <div className="pass" ref={card} data-flipped={flipped || undefined}>
        <div className="pass-face" inert={flipped}>
          <div className="pass-top"><span>PocketWallet {kind}</span><button type="button" onClick={() => setFlipped(true)}>Details</button></div>
          <div><p className="pass-label">{label}</p><p className="pass-amount"><Money paise={paise} /></p></div>
          <div className="pass-meta">{meta.map((m) => <span key={m}>{m}</span>)}</div>
        </div>
        <div className="pass-face pass-back" inert={!flipped}>
          <div className="pass-top"><span>Card details</span><button type="button" onClick={() => setFlipped(false)}>Balance</button></div>
          <dl>{back.map(([k, v]) => <div key={k}><dt>{k}</dt><dd>{v}</dd></div>)}</dl>
        </div>
      </div>
    </div>
  );
}
