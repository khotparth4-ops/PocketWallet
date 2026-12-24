import type { Metadata } from "next";
import Link from "next/link";
import { Logo } from "@/components/ui";

export const metadata: Metadata = { title: "Terms", description: "The short rules for using PocketWallet." };

export default function Terms() {
  return (
    <main className="gate prose" id="main">
      <Link className="home" href="/" aria-label="PocketWallet home"><Logo /></Link>
      <h1>Terms</h1>
      <h2>The money is not real</h2>
      <p>Balances, payments and receipts in PocketWallet are practice. Nothing here can be spent, withdrawn or claimed, and a receipt is not proof that anyone was paid.</p>
      <h2>Your account</h2>
      <p>Sign up with your own number. Add a child only if you are their parent or guardian. Choose a PIN you don&apos;t use for a bank or UPI app, and don&apos;t share it.</p>
      <h2>What not to do</h2>
      <p>Don&apos;t type real bank account numbers, and don&apos;t use a PocketWallet receipt to convince a shop that you paid.</p>
      <h2>No promises</h2>
      <p>This is a college project. It can break, change or go offline, and data can be lost. Keep nothing here that you can&apos;t afford to lose.</p>
      <p>See also <Link href="/privacy">what we store about you</Link>.</p>
    </main>
  );
}
