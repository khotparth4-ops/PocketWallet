"use client";

import Link, { useLinkStatus } from "next/link";
import { usePathname } from "next/navigation";
import { Icon, type IconName } from "./icon";

/** Pulses while the page behind this link is still on its way. */
const TabIcon = ({ name }: { name: IconName }) => <span className="tab-icon" data-loading={useLinkStatus().pending || undefined}><Icon name={name} /></span>;

export function Nav({ items, label: name, className }: { items: { href: string; label: string; icon: IconName; badge?: number }[]; label: string; className: string }) {
  const path = usePathname();
  const at = items.findIndex(({ href }) => (href === "/app" ? path === href : path.startsWith(href)));
  return (
    <nav className={className} aria-label={name} style={{ "--count": items.length, "--at": Math.max(at, 0) } as React.CSSProperties}>
      {className === "dock" && <i className="dock-mark" data-hidden={at < 0 || undefined} />}
      {items.map(({ href, label, icon, badge }) => {
        const active = href === "/app" ? path === href : path.startsWith(href);
        return (
          <Link key={href} href={href} aria-current={active ? "page" : undefined}>
            <TabIcon name={icon} />
            <span className="tab-label">{label}</span>
            {badge ? <strong>{badge > 9 ? "9+" : badge}<span className="sr"> new</span></strong> : null}
          </Link>
        );
      })}
    </nav>
  );
}
