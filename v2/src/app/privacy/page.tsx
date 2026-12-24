import type { Metadata } from "next";
import Link from "next/link";
import { Logo } from "@/components/ui";

export const metadata: Metadata = { title: "Privacy", description: "What PocketWallet stores about you, and who can see it." };

export default function Privacy() {
  return (
    <main className="gate prose" id="main">
      <Link className="home" href="/" aria-label="PocketWallet home"><Logo /></Link>
      <h1>Privacy</h1>
      <p>PocketWallet is a college project. It asks for a phone number so that you can sign in, and it keeps a record of the practice money you move. There are no ads and no analytics.</p>
      <h2>What we store</h2>
      <ul>
        <li>Your name and mobile number.</li>
        <li>Your PIN, scrambled with scrypt. We can&apos;t read it back.</li>
        <li>Your practice payments, limits, jars, requests, alerts and notes.</li>
        <li>The internet address and number used for each sign-in attempt, cleared after about a day. This is how we stop someone guessing PINs.</li>
      </ul>
      <h2>Who can see it</h2>
      <p>A parent sees their children&apos;s balances, payments, limits, requests and how much is in their jars. A private note on a receipt is shown only to the person who wrote it.</p>
      <p>When someone types your mobile number to pay you, they see your first name and the first letter of your surname.</p>
      <h2>Where it is kept</h2>
      <p>The app runs on Vercel and the database is on Neon, both in Singapore. If sign-in by text message is switched on, your number also goes to Twilio, which sends the text.</p>
      <h2>Cookies</h2>
      <p>There are two. One keeps you signed in and the other remembers whether you chose the light or dark look.</p>
      <h2>Deleting it</h2>
      <p>A parent can close a child&apos;s account from the child&apos;s page. That removes the mobile number, signs the child out and deletes their jars. The name stays on past receipts. Demo families are cleared after about a day. There is no button yet for deleting a parent&apos;s account.</p>
    </main>
  );
}
