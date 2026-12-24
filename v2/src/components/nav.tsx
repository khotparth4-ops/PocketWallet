"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";

const PATHS: Record<string, string> = {
  "/app": "M4 11 12 4l8 7v9H4zM10 20v-6h4v6",
  "/app/pay": "M5 19 19 5M9 5h10v10",
  "/app/family": "M9 11a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7M2.5 20a6.5 6.5 0 0 1 13 0M16 5a3 3 0 0 1 0 6M18 14.500a6 6 0 0 1 3.500 5.500",
  "/app/jars": "M7 4h10M6 8h12a1 1 0 0 1 1 1v9a3 3 0 0 1-3 3H8a3 3 0 0 1-3-3V9a1 1 0 0 1 1-1M5 14h14",
  "/app/requests": "M4 5h16v11H11l-5 4v-4H4z",
  "/app/activity": "M4 6h16M4 12h16M4 18h10",
  "/app/reports": "M5 20V11M12 20V4M19 20v-6",
  "/app/alerts": "M6 16V11a6 6 0 0 1 12 0v5l2 2H4zM10 21h4",
  "/app/settings": "M4 7h9M17 7h3M4 17h3M11 17h9M15 4.500v5M9 14.500v5",
};

/** On a computer everything is in the side menu. On a phone the "extra" links move to the top of the page. */
export function Nav({ items, label: name, className }: { items: { href: string; label: string; badge?: number; extra?: boolean }[]; label: string; className: string }) {
  const path = usePathname();
  return (
    <nav className={className} aria-label={name}>
      {items.map(({ href, label, badge, extra }) => {
        const active = href === "/app" ? path === href : path.startsWith(href);
        return (
          <Link key={href} href={href} className={extra ? "extra" : undefined} aria-current={active ? "page" : undefined}>
            <svg viewBox="0 0 24 24" aria-hidden="true"><path d={PATHS[href]} /></svg>
            <span>{label}</span>
            {badge ? <strong>{badge > 9 ? "9+" : badge}<span className="sr"> new</span></strong> : null}
          </Link>
        );
      })}
    </nav>
  );
}
