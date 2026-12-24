"use client";

import { useRouter } from "next/navigation";
import { useEffect, useId, useRef, useState, useSyncExternalStore, useTransition } from "react";
import type { Result } from "@/app/actions";
import { shake } from "@/lib/shake";
import { useCloseSheet } from "./sheet";
import { useToast } from "./toaster";

const never = () => () => {};
/** False until the page's script is running. */
const useReady = () => useSyncExternalStore(never, () => true, () => false);

/**
 * Every form in the app. It keeps what was typed when something goes wrong, blocks double submits, and sends a
 * one-time key so that even a repeated request can only move money once.
 */
export function ActionForm({ action, button, busy = "Working…", children, tone, hidden, className = "form", onDone }: {
  action: (form: FormData) => Promise<Result>; button: string; busy?: string; children?: React.ReactNode;
  tone?: "quiet" | "danger"; hidden?: Record<string, string>; className?: string;
  onDone?: (result: Extract<Result, { ok: true }>, data: FormData) => void;
}) {
  const router = useRouter();
  const toast = useToast();
  const closeSheet = useCloseSheet();
  const [error, setError] = useState("");
  const [pending, start] = useTransition();
  const key = useRef("");
  const errorId = useId();
  const errorBox = useRef<HTMLParagraphElement>(null);
  const ready = useReady();
  useEffect(() => { if (!error) return; errorBox.current?.scrollIntoView({ block: "nearest" }); shake(errorBox.current); }, [error]);

  function submit(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (pending) return;
    const form = event.currentTarget;
    const data = new FormData(form);
    key.current ||= crypto.randomUUID();
    data.set("key", key.current);
    setError("");
    start(async () => {
      let result: Result;
      try {
        result = await action(data);
      } catch {
        // The answer got lost, so we can't know if it worked. The same key is kept: trying again is safe.
        setError("The connection dropped before we got an answer. Press the button again here and it still happens only once. If you leave this page instead, check Activity first.");
        return;
      }
      if (!result.ok) {
        setError(result.error);
        form.querySelectorAll<HTMLInputElement>("input[data-pin]").forEach((input) => { input.value = ""; });
        const code = form.querySelector<HTMLInputElement>("input[data-code]");
        if (code) { code.value = ""; code.focus(); }
        return;
      }
      key.current = "";
      form.reset();
      onDone?.(result, data);
      closeSheet?.();
      if (result.message) toast(result.message);
      if (result.go) router.push(result.go);
    });
  }

  return (
    <form className={className} method="post" onSubmit={submit} aria-busy={pending}>
      {hidden && Object.entries(hidden).map(([name, value]) => <input key={name} type="hidden" name={name} value={value} />)}
      {children}
      {error && <p className="error" role="alert" id={errorId} ref={errorBox}>{error}</p>}
      {/* On a slow connection a tap before the script runs would send the form, PIN included, the browser's own way. */}
      <button disabled={!ready} className={tone ? `button ${tone}` : "button"} aria-disabled={pending || undefined} aria-describedby={error ? errorId : undefined}>{pending ? busy : button}</button>
    </form>
  );
}

export function Field({ label, hint, prefix, ...input }: { label: string; hint?: string; prefix?: string } & React.ComponentProps<"input">) {
  const id = useId();
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      <div className="input">
        {prefix && <span aria-hidden="true">{prefix}</span>}
        <input id={id} aria-describedby={hint ? `${id}-hint` : undefined} {...input} />
      </div>
      {hint && <p className="hint" id={`${id}-hint`}>{hint}</p>}
    </div>
  );
}

export const AmountField = (props: Partial<React.ComponentProps<typeof Field>>) => (
  <Field label="Amount" name="amount" prefix="₹" inputMode="decimal" autoComplete="off" maxLength={14} required {...props} />
);

export const PinField = (props: Partial<React.ComponentProps<typeof Field>>) => (
  <Field label="Your PIN" name="pin" type="password" inputMode="numeric" autoComplete="off" minLength={4} maxLength={4} pattern="[0-9]{4}" title="4 digits" required data-pin="" {...props} />
);

export const MobileField = (props: Partial<React.ComponentProps<typeof Field>>) => (
  <Field label="Mobile number" name="mobile" type="tel" inputMode="tel" maxLength={16} required {...props} />
);
