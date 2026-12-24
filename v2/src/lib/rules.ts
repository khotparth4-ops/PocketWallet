import { AppError } from "./errors";
import { formatShort } from "./money";

const RUPEE = 100;

/** Every limit in one place. Simulated values, loosely based on Indian prepaid-wallet rules. */
export const LIMITS = {
  minAmount: 1 * RUPEE,
  topUp: 50_000 * RUPEE,
  toChild: 15_000 * RUPEE,
  payment: 5_000 * RUPEE,
  walletMax: 200_000 * RUPEE,
  children: 5,
  jars: 4,
  customCategories: 12,
  pinTries: 3,
  parentUnlockMinutes: 30,
} as const;

export const CATEGORIES = ["travel", "food", "misc"] as const;
export type Category = (typeof CATEGORIES)[number];
export const CATEGORY_NAMES: Record<Category, string> = { travel: "Travel", food: "Food", misc: "Other" };

export const METHODS = ["shop", "mobile", "upi", "bank"] as const;
export type Method = (typeof METHODS)[number];

export function checkAmount(paise: number, max: number) {
  if (!Number.isSafeInteger(paise) || paise < LIMITS.minAmount) throw new AppError(`The smallest amount is ${formatShort(LIMITS.minAmount)}.`);
  if (paise > max) throw new AppError(`The most you can enter here is ${formatShort(max)}.`);
  return paise;
}

/** For limits and alert levels, where 0 is a real choice. */
export function checkLevel(paise: number, max: number = LIMITS.walletMax) {
  if (!Number.isSafeInteger(paise) || paise < 0 || paise > max) throw new AppError(`Enter an amount from ₹0 to ${formatShort(max)}.`);
  return paise;
}

export function cleanText(value: string, field: string, max: number, min = 1) {
  const text = value.normalize("NFC").trim().replace(/ +/g, " ");
  // \p{C} = invisible control and direction characters, which can fake or hide text on screen
  if (/\p{C}/u.test(text)) throw new AppError(`${field} contains characters that can't be used.`);
  if (text.length < min || text.length > max) throw new AppError(`${field} must be ${min} to ${max} characters.`);
  return text;
}

export function cleanName(value: string) {
  const name = cleanText(value, "Name", 40, 2);
  if (!/^[\p{L}\p{M}][\p{L}\p{M} .'’-]*$/u.test(name)) throw new AppError("Name can only have letters, spaces, dots, hyphens and apostrophes.");
  return name;
}

export function cleanMobile(value: string) {
  const mobile = value.replace(/[\s-]/g, "").replace(/^\+91/, "");
  if (!/^[6-9]\d{9}$/.test(mobile)) throw new AppError("Enter a 10-digit mobile number starting with 6, 7, 8 or 9.");
  return mobile;
}

export function checkNewPin(pin: string) {
  if (!/^\d{4}$/.test(pin)) throw new AppError("PIN must be 4 digits.");
  const steps = new Set([1, 2, 3].map((i) => Number(pin[i]) - Number(pin[i - 1])));
  if (steps.size === 1 && [0, 1, -1].includes([...steps][0]!)) throw new AppError("That PIN is too easy to guess. Avoid 1111 or 1234.");
  return pin;
}

/** What the payee is called on receipts. Only the last 4 digits of an account number are kept. */
export function payeeName(method: Exclude<Method, "mobile">, payee: string, ifsc = "") {
  if (method === "shop") return cleanText(payee, "Shop name", 50);
  if (method === "upi") {
    const upi = payee.trim().toLowerCase();
    if (!/^[a-z0-9._-]{2,30}@[a-z]{2,15}$/.test(upi)) throw new AppError("Enter a UPI ID like canteen@okaxis.");
    return upi;
  }
  const account = payee.replace(/\s/g, "");
  const code = ifsc.trim().toUpperCase();
  if (!/^\d{9,18}$/.test(account)) throw new AppError("Account number must be 9 to 18 digits.");
  if (!/^[A-Z]{4}0[A-Z0-9]{6}$/.test(code)) throw new AppError("Enter an 11-character IFSC like SBIN0001234.");
  return `Bank account ending ${account.slice(-4)} (${code})`;
}
