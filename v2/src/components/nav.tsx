"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { Icon, type IconName } from "./icon";

export function Nav({ items, label: name, className }: { items: { href: string; label: string; icon: IconName; badge?: number }[]; label: string; className: string }) {
  const path = usePathname();
  return (
    <nav className={className} aria-label={name}>
      {items.map(({ href, label, icon, badge }) => {
        const active = href === "/app" ? path === href : path.startsWith(href);
        return (
          <Link key={href} href={href} aria-current={active ? "page" : undefined}>
            <Icon name={icon} />
            <span>{label}</span>
            {badge ? <strong>{badge > 9 ? "9+" : badge}<span className="sr"> new</span></strong> : null}
          </Link>
        );
      })}
    </nav>
  );
}
