import { cookies } from "next/headers";
import Link from "next/link";
import { startDemo } from "@/app/actions";
import { CardDemo } from "@/components/card-demo";
import { ActionForm } from "@/components/form";
import { Icon, type IconName } from "@/components/icon";
import { ThemeToggle } from "@/components/theme-picker";
import { Logo, Meter } from "@/components/ui";
import { VaultGrid } from "@/components/vault-grid";
import { currentUser } from "@/lib/session";

// Date, what happens, and how many of the ten Food segments are left afterwards.
const MONTH: [string, string, string, number][] = [
  ["1 Dec", "The allowance arrives", "₹4,000 moves from Papa's wallet to Aarav's by itself.", 10],
  ["9 Dec", "Aarav pays at the canteen", "He picks Food and enters his PIN.", 9],
  ["17 Dec", "A dinner is blocked", "It would cross the Food limit, so no money moves and Papa hears about it.", 1],
  ["18 Dec", "Aarav asks for ₹800", "He says it's for exam week.", 1],
  ["18 Dec", "Papa says yes", "The money lands at once, and the Food limit goes up for December only.", 5],
];
const SIDES: [string, [IconName, string][]][] = [
  ["Parents decide", [["shield", "How much can go on food, travel and everything else"], ["calendar", "When the allowance goes out"], ["requests", "Yes or no to each request, with the reason in front of them"], ["alerts", "When to hear about a low balance"]]],
  ["Students keep", [["wallet", "Their own wallet and their own PIN"], ["jars", "Savings jars that hold money back until they open them"], ["receipt", "Private notes on receipts, which parents can't see"], ["ask", "A way to ask for more without an awkward call"]]],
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
            <h1>Family pocket money, with <em>quiet control.</em></h1>
            <p>Parents add the money and set the limits. Students spend from their own card, and always know what&apos;s left.</p>
            <div className="hero-actions">
              <ActionForm action={startDemo} button="Try the demo" busy="Setting up a sample family…" className="inline" />
              <Link className="button quiet" href="/signup">Create a family account</Link>
            </div>
            <p className="hint">The demo needs no sign-up. It&apos;s a practice app, so no real money moves.</p>
          </div>
          <VaultGrid />
        </section>

        <section>
          <div className="intro"><h2>One card. Clear limits.</h2><p>This one works. Spend from it and watch the limits run down.</p></div>
          <CardDemo />
        </section>

        <section className="month">
          <div className="intro"><h2>One December, start to finish</h2><p>Aarav&apos;s Food limit shrinks, stops a payment, and grows again when Papa says yes.</p></div>
          <ol>
            {MONTH.map(([date, title, body, left]) => (
              <li key={title}><time>{date}</time><div><h3>{title}</h3><p>{body}</p></div>
                <div role="img" aria-label={`${left} of 10 Food segments left`}><Meter category="food" left={left} cap={10} /></div></li>
            ))}
          </ol>
        </section>

        <section className="sides">
          {SIDES.map(([title, items]) => (
            <div key={title}><h2>{title}</h2><ul>{items.map(([icon, text]) => <li key={text}><Icon name={icon} />{text}</li>)}</ul></div>
          ))}
        </section>

        <section className="closing">
          <h2>See it from both sides</h2>
          <p>Open the sample family as Papa, then switch to Aarav or Diya.</p>
          <ActionForm action={startDemo} button="Try the demo" busy="Setting up a sample family…" className="inline" />
        </section>
      </main>
      <footer>PocketWallet is a simulation. No bank or UPI app is contacted.</footer>
    </div>
  );
}
