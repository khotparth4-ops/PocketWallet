import Link from "next/link";
import { switchDemo } from "@/app/actions";
import { ActionForm } from "@/components/form";
import { KeepFocus } from "@/components/keep-focus";
import { Nav } from "@/components/nav";
import { Logo } from "@/components/ui";
import { requireUser } from "@/lib/session";
import { DEMO_PIN, demoFamily } from "@/services/demo";
import { unreadCount } from "@/services/reports";
import { listRequests } from "@/services/requests";

export default async function AppLayout({ children }: { children: React.ReactNode }) {
  const user = await requireUser();
  const parent = user.role === "parent";
  const [unread, people, requests] = await Promise.all([unreadCount(user), demoFamily(user), parent ? listRequests(user) : []]);
  const waiting = requests.filter((r) => r.status === "pending").length;
  const extras = [
    { href: "/app/reports", label: "Reports", extra: true },
    { href: "/app/alerts", label: "Alerts", badge: unread, extra: true },
    { href: "/app/settings", label: "Settings", extra: true },
  ];
  return (
    <div className="shell">
      <aside>
        <Link href="/app" aria-label="PocketWallet home"><Logo /></Link>
        <Nav className="nav" label="Main" items={[
          { href: "/app", label: "Home" },
          parent ? { href: "/app/family", label: "Family" } : { href: "/app/pay", label: "Pay" },
          ...(parent ? [] : [{ href: "/app/jars", label: "Jars" }]),
          { href: "/app/requests", label: "Requests", badge: waiting },
          { href: "/app/activity", label: "Activity" },
          ...extras,
        ]} />
      </aside>
      <div className="page">
        <header className="phone-top"><Link href="/app" aria-label="PocketWallet home"><Logo /></Link><Nav className="nav-top" label="More" items={extras} /></header>
        {people && (
          <section className="demo-bar" aria-label="Demo family">
            <p>Demo family. The PIN is <b>{DEMO_PIN}</b> for everyone. See it as:</p>
            {people.map((p) => p.id === user.id
              ? <span key={p.id} className="chip" aria-current="true">{p.name.split(" ")[0]}</span>
              : <ActionForm key={p.id} action={switchDemo} hidden={{ userId: p.id }} button={p.name.split(" ")[0]!} busy="Switching…" className="inline" tone="quiet" />)}
          </section>
        )}
        <main id="main" tabIndex={-1}>{children}</main>
        <KeepFocus />
      </div>
    </div>
  );
}
