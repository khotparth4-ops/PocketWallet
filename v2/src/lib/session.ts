import "server-only";
import { cookies, headers } from "next/headers";
import { redirect } from "next/navigation";
import { cache } from "react";
import { sessionUser, type User } from "@/services/auth";

const COOKIE = "pw_session";

export const sessionToken = async () => (await cookies()).get(COOKIE)?.value ?? "";

export async function startSession({ token, expiresAt }: { token: string; expiresAt: Date }) {
  (await cookies()).set(COOKIE, token, {
    httpOnly: true, sameSite: "lax", secure: Boolean(process.env.VERCEL), path: "/", expires: expiresAt,
  });
}

export const clearSession = async () => (await cookies()).delete(COOKIE);

/** The signed-in person, looked up once per request. */
export const currentUser = cache(async (): Promise<User | null> => {
  const token = await sessionToken();
  return token ? sessionUser(token) : null;
});

export async function requireUser(role?: User["role"]): Promise<User> {
  const user = await currentUser();
  if (!user) redirect("/login");
  if (role && user.role !== role) redirect("/app");
  return user;
}

/** Only Vercel's own header is trusted. Anywhere else a visitor could write whatever they like in it. */
export async function clientIp() {
  return process.env.VERCEL ? ((await headers()).get("x-real-ip") ?? "unknown") : "local";
}
