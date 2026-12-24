import { AppError } from "./errors";

// India has one time zone and no daylight saving, so the offset is always +05:30.
const IST_OFFSET_MS = 5.5 * 60 * 60 * 1000;

export const istDate = (at = new Date()) => new Date(at.getTime() + IST_OFFSET_MS).toISOString().slice(0, 10);
export const istMonth = (at = new Date()) => istDate(at).slice(0, 7);

export function isMonth(month: string) {
  return /^20\d{2}-(0[1-9]|1[0-2])$/.test(month);
}

export function monthRange(month: string) {
  if (!isMonth(month)) throw new AppError("Choose a valid month.");
  const [year, m] = month.split("-").map(Number) as [number, number];
  return {
    start: new Date(Date.UTC(year, m - 1, 1) - IST_OFFSET_MS),
    end: new Date(Date.UTC(year, m, 1) - IST_OFFSET_MS),
  };
}

export function shiftMonth(month: string, by: number) {
  const [year, m] = month.split("-").map(Number) as [number, number];
  return new Date(Date.UTC(year, m - 1 + by, 1)).toISOString().slice(0, 7);
}

const zone = "Asia/Kolkata";
const day = new Intl.DateTimeFormat("en-IN", { day: "numeric", month: "short", timeZone: zone });
const full = new Intl.DateTimeFormat("en-IN", { day: "numeric", month: "short", year: "numeric", hour: "numeric", minute: "2-digit", timeZone: zone });
const monthName = new Intl.DateTimeFormat("en-IN", { month: "long", year: "numeric", timeZone: "UTC" });

export const formatDay = (at: Date) => day.format(at);
export const formatDateTime = (at: Date) => full.format(at);
export const formatMonth = (month: string) => monthName.format(new Date(`${month}-01T00:00:00Z`));
