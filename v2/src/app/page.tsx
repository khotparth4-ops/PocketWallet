import { cookies } from "next/headers";
import Link from "next/link";
import { startDemo } from "@/app/actions";
import { CardDemo } from "@/components/card-demo";
import { ActionForm } from "@/components/form";
import { MonthStory } from "@/components/month-story";
import { ThemeToggle } from "@/components/theme-picker";
import { Logo } from "@/components/ui";
import { VaultGrid } from "@/components/vault-grid";
import { currentUser } from "@/lib/session";

// Who can do what, as [action, parent, student].
const WHO: [string, string, string][] = [
  ["Add money and pay the allowance", "Yes", "No"],
  ["Set a monthly limit", "Yes", "No"],
  ["Pay a shop, a friend or a UPI ID", "No", "Yes"],
  ["See what was spent, and on what", "Yes", "Yes"],
  ["Put money in a jar or take it out", "No", "Yes"],
  ["Read private notes on receipts", "Their own", "Their own"],
  ["Set a new PIN for a child", "Yes", "No"],
];

export default async function Landing() {
  const user = await currentUser();
  const theme = (await cookies()).get("theme")?.value ?? "dark";
  return (
    <div className="landing">
      <header className="top"><div>
        <Logo />
        <nav aria-label="Account">
          <ThemeToggle current={theme} />
          {user ? <Link className="button small" href="/app">Open my wallet</Link> : <Link className="button small" href="/login">Sign in</Link>}
        </nav>
      </div></header>

      <main id="main">
        <section className="hero">
          <div>
            <h1>Pocket money that knows when to stop</h1>
            <p>Parents add money and set a limit for food, travel and everything else. Students pay from their own card. When a limit runs out, the payment doesn&apos;t go through.</p>
            <div className="hero-actions">
              <ActionForm action={startDemo} button="Try the demo" busy="Setting up a sample family…" className="inline" />
              <Link className="button quiet" href="/signup">Create a family account</Link>
            </div>
            <p className="hint">The demo opens a sample family, with no sign-up. No real money moves anywhere in the app.</p>
          </div>
          <VaultGrid />
        </section>

        <section>
          <div className="intro"><h2>Spend from this card until it says no</h2><p>Start with the pizza. The third one won&apos;t go through.</p></div>
          <CardDemo />
        </section>

        <section>
          <div className="intro"><h2>How one December went</h2></div>
          <MonthStory />
        </section>

        <section>
          <div className="intro"><h2>Who can do what</h2></div>
          <table className="who">
            <thead><tr><td /><th scope="col">Parent</th><th scope="col">Student</th></tr></thead>
            <tbody>{WHO.map(([what, parent, student]) => <tr key={what}><th scope="row">{what}</th><td data-no={parent === "No" || undefined}>{parent}</td><td data-no={student === "No" || undefined}>{student}</td></tr>)}</tbody>
          </table>
        </section>
      </main>
      <footer>
        <p>PocketWallet is a college project. The money is practice money, and no bank or UPI app is contacted.</p>
        <nav aria-label="Small print"><Link href="/privacy">Privacy</Link><Link href="/terms">Terms</Link></nav>
      </footer>
    </div>
  );
}
