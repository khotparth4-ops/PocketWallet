import type { Metadata } from "next";
import Link from "next/link";
import { redirect } from "next/navigation";
import { signIn, startDemo } from "@/app/actions";
import { ActionForm, MobileField, PinField } from "@/components/form";
import { CodeSignIn } from "@/components/code-forms";
import { Logo } from "@/components/ui";
import { codesOn } from "@/lib/sms";
import { currentUser } from "@/lib/session";
import { demoFamily } from "@/services/demo";

export const metadata: Metadata = { title: "Sign in" };

export default async function Login() {
  const user = await currentUser();
  if (user && !(await demoFamily(user))) redirect("/app"); // someone trying the demo may want their own account
  return (
    <main className="gate" id="main">
      <Link className="home" href="/" aria-label="PocketWallet home"><Logo /></Link>
      <nav className="tabs" aria-label="Account"><Link href="/login" aria-current="page"><span>Sign in</span></Link><Link href="/signup"><span>New family</span></Link></nav>
      <h1>Sign in</h1>
      {codesOn() ? <CodeSignIn /> : (
        <ActionForm action={signIn} button="Sign in" busy="Signing in…">
          <MobileField autoComplete="username" />
          <PinField label="PIN" autoComplete="current-password" />
        </ActionForm>
      )}
      <p>New here? <Link href="/signup">Create a family account</Link>. Students are added by a parent.</p>
      <ActionForm action={startDemo} button="Try the demo instead" busy="Setting up a sample family…" tone="quiet" />
    </main>
  );
}
