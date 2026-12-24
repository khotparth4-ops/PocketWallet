"use client";

import { useEffect, useState } from "react";
import { enterCode, finishPinReset, sendPinResetCode, sendSignInCode, sendSignUpCode, signIn, type Result } from "@/app/actions";
import { ActionForm, Field, MobileField, PinField } from "./form";

const CodeField = ({ sentTo }: { sentTo: string }) => (
  <Field label="6-digit code" name="code" inputMode="numeric" autoComplete="one-time-code" maxLength={7} required autoFocus data-code=""
    hint={`Sent to ${sentTo}. It works for 10 minutes.`} />
);

type Sent = { codeId: string; mobile: string; at: number };

/** Remembers that a code was sent, since phones often reload the page after a look at the messages app. */
function useSent(name: string) {
  const [sent, setSent] = useState<Sent | null>(null);
  const place = `pw-code-${name}`;
  useEffect(() => {
    try {
      const saved = JSON.parse(sessionStorage.getItem(place) ?? "null") as Sent | null;
      if (saved && Date.now() - saved.at < 10 * 60_000) setSent(saved);
    } catch { /* storage is blocked: the code step still works until the page is reloaded */ }
  }, [place]);
  return [sent, (next: Sent | null) => {
    setSent(next);
    try { if (next) sessionStorage.setItem(place, JSON.stringify(next)); else sessionStorage.removeItem(place); } catch { /* as above */ }
  }] as const;
}

/** Step 1 asks for the details, step 2 for the code that was texted, and step 3 for the PIN if the number isn't proven yet. */
function CodeSteps({ name, send, sendLabel, finishLabel, children, help }: {
  name: string; send: (form: FormData) => Promise<Result>; sendLabel: string; finishLabel: string; children: (mobile: string) => React.ReactNode; help: string;
}) {
  const [sent, setSent] = useSent(name);
  const [mobile, setMobile] = useState("");
  const [code, setCode] = useState("");
  const again = () => { setSent(null); setCode(""); };
  if (!sent) {
    return (
      <ActionForm key="send" action={send} button={sendLabel} busy="Sending…" onDone={(result, data) => {
        if (!result.codeId) return;
        setMobile(String(data.get("mobile")));
        setSent({ codeId: result.codeId, mobile: String(data.get("mobile")), at: Date.now() });
      }}>
        {children(mobile)}
      </ActionForm>
    );
  }
  if (code) {
    return <>
      <p>The code is right. Because this is the first time this number is used to sign in, enter your PIN too.</p>
      <ActionForm key="pin" action={enterCode} hidden={{ codeId: sent.codeId, code }} button={finishLabel} busy="Checking…" onDone={() => setSent(null)}><PinField autoFocus autoComplete="current-password" /></ActionForm>
      <button type="button" className="link" onClick={again}>Start again</button>
    </>;
  }
  return <>
    <ActionForm key="code" action={enterCode} hidden={{ codeId: sent.codeId }} button={finishLabel} busy="Checking…"
      onDone={(result, data) => { if (result.needsPin) setCode(String(data.get("code"))); else setSent(null); }}>
      <CodeField sentTo={sent.mobile} />
    </ActionForm>
    <p className="hint">{help}</p>
    <button type="button" className="link" onClick={again}>Change the number or get a new code</button>
  </>;
}

export function CodeSignIn() {
  const [byPin, setByPin] = useState(false);
  return <>
    {byPin ? (
      <ActionForm key="by-pin" action={signIn} button="Sign in" busy="Signing in…">
        <MobileField autoComplete="username" autoFocus />
        <PinField label="PIN" autoComplete="current-password" />
      </ActionForm>
    ) : (
      <CodeSteps name="sign-in" send={sendSignInCode} sendLabel="Send code" finishLabel="Sign in" help="No text? Check the number. It may not have an account yet.">
        {(mobile) => <MobileField autoComplete="tel" defaultValue={mobile} autoFocus={Boolean(mobile)} />}
      </CodeSteps>
    )}
    <button type="button" className="link" onClick={() => setByPin(!byPin)}>{byPin ? "Sign in with a code instead" : "Sign in with your PIN instead"}</button>
  </>;
}

export function SignUpFields({ byText = false, mobile }: { byText?: boolean; mobile?: string }) {
  return <>
    <Field label="Your name" name="name" autoComplete="name" maxLength={40} required />
    <MobileField autoComplete="tel" defaultValue={mobile} hint={byText ? "We'll text you a code to check it's yours." : "You'll sign in with this. No message is sent to it."} />
    <PinField label="Choose a 4-digit PIN" autoComplete="new-password" hint={byText ? "You'll use it to confirm payments." : "You'll use it to sign in and to confirm payments."} />
    <PinField label="Type the PIN again" name="pin2" autoComplete="new-password" />
  </>;
}

export const CodeSignUp = () => (
  <CodeSteps name="sign-up" send={sendSignUpCode} sendLabel="Send code" finishLabel="Create account" help="No text? You may already have an account. Try signing in.">
    {(mobile) => <SignUpFields byText mobile={mobile} />}
  </CodeSteps>
);

export function PinReset({ mobile }: { mobile: string }) {
  const [sent, setSent] = useSent("reset");
  if (!sent) return <ActionForm key="send" action={sendPinResetCode} button="Text me a code" busy="Sending…" tone="quiet" onDone={(result) => result.codeId && setSent({ codeId: result.codeId, mobile, at: Date.now() })} />;
  return <>
    <ActionForm key="finish" action={finishPinReset} hidden={{ codeId: sent.codeId }} button="Save new PIN" busy="Saving…" onDone={() => setSent(null)}>
      <CodeField sentTo={mobile} />
      <PinField label="New PIN" name="newPin" autoComplete="new-password" />
      <PinField label="New PIN again" name="newPin2" autoComplete="new-password" />
    </ActionForm>
    <button type="button" className="link" onClick={() => setSent(null)}>Cancel or get a new code</button>
  </>;
}
