import { createHash, timingSafeEqual } from "node:crypto";
import { runAutoAllowances } from "@/services/money";

export const dynamic = "force-dynamic";
const digest = (text: string) => createHash("sha256").update(text).digest();

/** Called daily at 00:30 India time by Vercel Cron, which sends CRON_SECRET. */
export async function GET(request: Request) {
  const secret = process.env.CRON_SECRET;
  const given = request.headers.get("authorization") ?? "";
  if (!secret || !timingSafeEqual(digest(given), digest(`Bearer ${secret}`))) return new Response("Not allowed", { status: 401 });
  const result = await runAutoAllowances();
  console.log(JSON.stringify({ event: "allowances_paid", ...result }));
  return Response.json(result, { status: result.failed ? 500 : 200 }); // 500 makes the failure show up in Vercel
}
