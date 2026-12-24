import { CATEGORIES } from "./rules";
import { isMonth } from "./time";

type Params = Record<string, string | string[] | undefined>;
const one = <T extends string>(value: unknown, allowed: readonly T[]) => allowed.find((x) => x === value);

/** Reads the activity filters from the address bar, ignoring anything that isn't a real choice. */
export function readFilters(params: Params) {
  const text = (name: string) => (typeof params[name] === "string" ? params[name].replace(/\p{C}/gu, "").slice(0, 60) : "");
  return {
    search: text("search") || undefined,
    month: isMonth(text("month")) ? text("month") : undefined,
    category: one(params.category, CATEGORIES),
    status: one(params.status, ["success", "blocked"] as const),
    person: /^[0-9a-f-]{36}$/i.test(text("person")) ? text("person") : undefined,
  };
}
