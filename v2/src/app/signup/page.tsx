import type { Metadata } from "next";
import Link from "next/link";
import { redirect } from "next/navigation";
import { signUp } from "@/app/actions";
import { CodeSignUp, SignUpFields } from "@/components/code-forms";
import { ActionForm } from "@/components/form";
import { Logo } from "@/components/ui";
import { codesOn } from "@/lib/sms";
import { currentUser } from "@/lib/session";
import { demoFamily } from "@/services/demo";

export const metadata: Metadata = { title: "Create a family account" };

export default async function SignUp() {
  const user = await currentUser();
  if (user && !(await demoFamily(user))) redirect("/app"); // someone trying the demo may want their own account
  return (
    <main className="gate" id="main">
      <Link className="home" href="/" aria-label="PocketWallet home"><Logo /></Link>
      <nav className="tabs" aria-label="Account"><Link href="/login"><span>Sign in</span></Link><Link href="/signup" aria-current="page"><span>New family</span></Link></nav>
      <h1>Create a family account</h1>
      <p>This account is for the parent. You&apos;ll add your children next.</p>
      {codesOn() ? <CodeSignUp /> : <ActionForm action={signUp} button="Create account" busy="Creating…"><SignUpFields /></ActionForm>}
      <p>Already have an account? <Link href="/login">Sign in</Link></p>
    </main>
  );
}
