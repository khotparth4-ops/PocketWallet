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
  const reports = { href: "/app/reports", label: "Reports", icon: "reports" } as const;
  return (
    <div className="shell">
      <header className="bar">
        <Link href="/app" aria-label="PocketWallet home"><Logo /></Link>
        <Nav className="bar-nav" label="More" items={[
          ...(parent ? [] : [reports]),
          { href: "/app/alerts", label: "Alerts", icon: "alerts", badge: unread },
          { href: "/app/settings", label: "Settings", icon: "settings" },
        ]} />
      </header>
      <div className="page">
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
      <Nav className="dock" label="Main" items={[
        { href: "/app", label: "Wallet", icon: "wallet" },
        ...(parent ? [{ href: "/app/family", label: "Family", icon: "family" } as const]
          : [{ href: "/app/pay", label: "Pay", icon: "pay" } as const, { href: "/app/jars", label: "Jars", icon: "jars" } as const]),
        { href: "/app/requests", label: "Requests", icon: "requests", badge: waiting },
        { href: "/app/activity", label: "Activity", icon: "activity" },
        ...(parent ? [reports] : []),
      ]} />
    </div>
  );
}
