import Link from "next/link";
import { formatPaise, formatShort } from "@/lib/money";
import { CATEGORIES, CATEGORY_NAMES, type Category } from "@/lib/rules";
import { formatDay } from "@/lib/time";
import type { User } from "@/services/auth";
import type { Txn } from "@/services/ledger";
import { Badge, Icon } from "./icon";

/** Ten segments, one for each tenth of the limit. Any money left shows at least one. */
export function Meter({ category, left, cap }: { category: Category; left: number; cap: number }) {
  const filled = cap ? Math.ceil((left * 10) / cap) : 0;
  return <span className={`meter ${category}`} aria-hidden="true">{Array.from({ length: 10 }, (_, i) => <i key={i} data-spent={i >= filled ? "" : undefined} />)}</span>;
}

export function Limit({ category, spent, cap }: { category: Category; spent: number; cap: number | null }) {
  const left = Math.max(0, (cap ?? 0) - spent);
  return (
    <div className="limit">
      <Badge name={category} />
      <p><b>{CATEGORY_NAMES[category]}</b><span>{cap === null ? `${formatShort(spent)} spent, no limit` : `${formatShort(left)} left of ${formatShort(cap)}`}</span></p>
      {cap !== null && <Meter category={category} left={left} cap={cap} />}
    </div>
  );
}

export const Limits = ({ of }: { of: Record<Category, { spent: number; cap: number | null }> }) => (
  <div className="limits">{CATEGORIES.map((c) => <Limit key={c} category={c} {...of[c]} />)}</div>
);

export const Initials = ({ name }: { name: string }) => <span className="badge initials" aria-hidden="true">{name.split(" ").map((w) => [...w][0]).slice(0, 2).join("")}</span>;

const TITLES: Record<Txn["kind"], string> = {
  top_up: "Added from bank", pocket_money: "Pocket money", allowance: "Allowance", request_payout: "Approved request",
  payment: "Payment", wallet_transfer: "Sent to wallet", account_closed: "Returned when the account closed",
};

/** `about` is the child a parent is looking at: money that reached the child then counts as money in. */
export function describeTxn(txn: Txn, viewer: Pick<User, "id" | "role">, about = viewer.id) {
  const incoming = txn.toUserId === about;
  return {
    incoming, kind: TITLES[txn.kind],
    title: txn.kind === "top_up" ? "Added from bank" : incoming ? txn.fromName : txn.toName,
    detail: [
      viewer.role === "parent" && !incoming && about === viewer.id && txn.fromUserId && txn.fromUserId !== viewer.id && txn.kind !== "account_closed" ? `${txn.fromName.split(" ")[0]} ${txn.status === "blocked" ? "tried" : "paid"}` : null,
      txn.kind === "request_payout" ? TITLES.request_payout : null,
      txn.label ?? (txn.category ? CATEGORY_NAMES[txn.category] : TITLES[txn.kind]), formatDay(txn.createdAt),
    ].filter(Boolean).join(", "),
  };
}

export function TxnList({ txns, viewer, about, empty }: { txns: Txn[]; viewer: User; about?: string; empty: string }) {
  if (!txns.length) return <p className="empty">{empty}</p>;
  return (
    <ul className="rows">
      {txns.map((txn) => {
        const { title, detail, incoming } = describeTxn(txn, viewer, about);
        const blocked = txn.status === "blocked";
        return (
          <li key={txn.id}>
            <Link href={`/app/receipt/${txn.receiptNo}`}>
              <Badge name={txn.category ?? (txn.kind === "top_up" ? "add" : "wallet")} />
              <span><b>{title}</b><small>{detail}</small></span>
              <span className={blocked ? "amount blocked" : incoming ? "amount in" : "amount"}>
                {blocked ? <><s>{formatPaise(txn.amount)}</s><small>Blocked</small></> : `${incoming ? "+" : "−"}${formatPaise(txn.amount)}`}
              </span>
            </Link>
          </li>
        );
      })}
    </ul>
  );
}

export function Section({ title, link, id, children }: { title: string; id?: string; link?: [string, string]; children: React.ReactNode }) {
  return (
    <section className="block" id={id}>
      <header><h2>{title}</h2>{link && <Link href={link[0]}>{link[1]}</Link>}</header>
      {children}
    </section>
  );
}

export const Logo = () => (
  <span className="logo"><span className="mark" aria-hidden="true"><svg viewBox="0 0 24 24"><rect x="3" y="4" width="18" height="16" rx="4" /><circle cx="12" cy="12" r="3.500" /></svg></span>PocketWallet</span>
);

export function CategoryPicker({ left }: { left?: Partial<Record<Category, string>> }) {
  return (
    <fieldset className="choices">
      <legend>What&apos;s it for?</legend>
      {CATEGORIES.map((c) => (
        <label key={c} className={c}>
          <input type="radio" name="category" value={c} required />
          <span><Icon name={c} />{CATEGORY_NAMES[c]}{left?.[c] && <small>{left[c]}</small>}</span>
        </label>
      ))}
    </fieldset>
  );
}
