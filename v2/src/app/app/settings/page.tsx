import type { Metadata } from "next";
import { cookies } from "next/headers";
import { changePin, signOut } from "@/app/actions";
import { PinReset } from "@/components/code-forms";
import { ActionForm, PinField } from "@/components/form";
import { ThemePicker } from "@/components/theme-picker";
import { Section } from "@/components/ui";
import { requireUser } from "@/lib/session";
import { codesOn } from "@/lib/sms";
import { demoFamily } from "@/services/demo";

export const metadata: Metadata = { title: "Settings" };

export default async function Settings() {
  const user = await requireUser();
  const isDemo = Boolean(await demoFamily(user));
  return (
    <div className="narrow">
      <h1>Settings</h1>
      <Section title="Your account"><div className="panel">
        <dl className="facts"><div><dt>Name</dt><dd>{user.name}</dd></div><div><dt>Mobile</dt><dd>{user.mobile}</dd></div></dl>
        <ActionForm action={signOut} button="Sign out" busy="Signing out…" tone="quiet" /></div>
      </Section>
      <Section title="Display"><div className="panel"><ThemePicker current={(await cookies()).get("theme")?.value ?? "dark"} /></div></Section>
      <Section title="Change PIN"><div className="panel">
        <ActionForm action={changePin} button="Change PIN" busy="Changing…">
          <PinField label="Current PIN" name="oldPin" />
          <PinField label="New PIN" name="newPin" autoComplete="new-password" />
          <PinField label="New PIN again" name="newPin2" autoComplete="new-password" />
        </ActionForm>
        {!isDemo && (codesOn()
          ? <details><summary>I forgot my PIN</summary><PinReset mobile={user.mobile!} /></details>
          : user.role === "student" && <p className="hint">Forgot it? Your parent can set a new one from your page in Family.</p>)}</div>
      </Section>
    </div>
  );
}
