/**
 * Sending texts. Twilio's international route reaches Indian numbers without DLT registration, but costs more per
 * text. To use another provider, change sendWithTwilio and codesOn; nothing else knows about Twilio.
 */
export type Sender = (to: string, body: string) => Promise<void>;

const TWILIO_KEYS = ["TWILIO_ACCOUNT_SID", "TWILIO_AUTH_TOKEN", "TWILIO_FROM"];
let warned = false;
function twilioReady() {
  const missing = TWILIO_KEYS.filter((name) => !process.env[name]);
  if (missing.length && missing.length < TWILIO_KEYS.length && !warned) {
    warned = true;
    console.error(`Codes by text are off: ${missing.join(" and ")} is not set.`);
  }
  return missing.length === 0;
}
/** For trying it on your own computer: codes appear in the terminal. Never allowed online, where logs could leak them. */
const terminalMode = () => process.env.SMS_MODE === "terminal" && !process.env.VERCEL;

let testSender: Sender | null = null;
/** Tests only. */
export function setSender(sender: Sender | null) { testSender = sender; }

/** Without a way to send texts the app uses PIN sign-in instead. */
export const codesOn = () => Boolean(testSender) || twilioReady() || terminalMode();

const sendWithTwilio: Sender = async (to, body) => {
  const account = process.env.TWILIO_ACCOUNT_SID!;
  const response = await fetch(`https://api.twilio.com/2010-04-01/Accounts/${encodeURIComponent(account)}/Messages.json`, {
    method: "POST",
    headers: { Authorization: `Basic ${Buffer.from(`${account}:${process.env.TWILIO_AUTH_TOKEN}`).toString("base64")}` },
    body: new URLSearchParams({ To: to, From: process.env.TWILIO_FROM!, Body: body }),
    signal: AbortSignal.timeout(10_000),
  });
  if (!response.ok) {
    const problem = (await response.json().catch(() => null)) as { code?: number } | null;
    throw new Error(`Twilio refused the text (status ${response.status}, code ${problem?.code ?? "unknown"})`); // no number in the logs
  }
};

export const sendText: Sender = (to, body) => {
  if (testSender) return testSender(to, body);
  if (twilioReady()) return sendWithTwilio(to, body);
  console.log(`\n[text to ${to}] ${body}\n`);
  return Promise.resolve();
};
