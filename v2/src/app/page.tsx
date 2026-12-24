import Link from "next/link";
import { startDemo } from "@/app/actions";
import { ActionForm } from "@/components/form";
import { HeroDemo } from "@/components/hero-demo";
import { Logo } from "@/components/ui";
import { currentUser } from "@/lib/session";

// Date, what happens, and how many of the ten Food notes are left afterwards.
const MONTH: [string, string, string, number][] = [
  ["1 Dec", "The allowance arrives", "₹4,000 moves from Papa's wallet to Aarav's by itself, once a month.", 10],
  ["9 Dec", "Aarav pays at the canteen", "He picks Food and enters his PIN. One note disappears from his Food row.", 9],
  ["17 Dec", "A dinner is blocked", "It would cross the Food limit, so no money moves. Papa sees what happened.", 1],
  ["18 Dec", "Aarav asks for ₹800", "He says it's for exam week. Papa sees the reason with the request.", 1],
  ["18 Dec", "Papa says yes", "The money lands at once. Papa also raises the Food limit, for December only.", 5],
];

export default async function Landing() {
  const user = await currentUser();
  return (
    <div className="landing">
      <header className="top">
        <Logo />
        <nav aria-label="Account">
          {user ? <Link className="button" href="/app">Open my wallet</Link> : <>
            <Link href="/login">Sign in</Link>
            <Link className="button" href="/signup">Create account</Link>
          </>}
        </nav>
      </header>

      <main id="main">
        <section className="hero">
          <div>
            <h1>Pocket money that lasts the month</h1>
            <p>Parents add the money and set a limit for food, travel and everything else. Students spend from their own wallet, and see exactly what&apos;s left.</p>
            <p><b>It&apos;s a practice app. No real money moves.</b></p>
            <div className="hero-actions">
              <ActionForm action={startDemo} button="Try the demo" busy="Setting up a sample family…" className="inline" />
              <Link className="button quiet" href="/signup">Create a family account</Link>
            </div>
            <p className="hint">The demo needs no sign-up. You get your own sample family for a day.</p>
          </div>
          <HeroDemo />
        </section>

        <section className="month">
          <div><h2>One December, start to finish</h2><p>Watch the Food limit shrink, stop a payment, and grow again when Papa says yes.</p></div>
          <ol>
            {MONTH.map(([date, title, body, left]) => (
              <li key={title}><time>{date}</time><div><h3>{title}</h3><p>{body}</p></div>
                <div className="notes food" role="img" aria-label={`${left} of 10 Food notes left`}>{Array.from({ length: 10 }, (_, i) => <i key={i} data-spent={i >= left ? "" : undefined} />)}</div></li>
            ))}
          </ol>
        </section>

        <section className="two">
          <div>
            <h2>What parents decide</h2>
            <ul>
              <li>How much each child can spend on food, travel and everything else each month</li>
              <li>When the allowance goes out, and whether it goes by itself</li>
              <li>When to hear about a low balance</li>
              <li>Yes or no to each request, with the reason in front of them</li>
            </ul>
          </div>
          <div>
            <h2>What stays with the student</h2>
            <ul>
              <li>Their own wallet, their own PIN</li>
              <li>Savings jars that hold money back until they take it out</li>
              <li>Private notes on any receipt, which parents can&apos;t see</li>
              <li>A way to ask for more without an awkward call</li>
            </ul>
          </div>
        </section>

        <section className="jar-line">
          <h2>Money in a jar can&apos;t be spent by accident</h2>
          <p>Put ₹1,200 towards a Goa trip and it stops counting as free money. A payment that would dip into it is blocked until the student opens the jar.</p>
        </section>

        <section className="closing">
          <h2>See it from both sides</h2>
          <p>Open the demo as the parent, then switch to Aarav or Diya.</p>
          <ActionForm action={startDemo} button="Try the demo" busy="Setting up a sample family…" className="inline" />
        </section>
      </main>
      <footer>PocketWallet is a simulation. No real money moves, and no bank or UPI app is contacted.</footer>
    </div>
  );
}
