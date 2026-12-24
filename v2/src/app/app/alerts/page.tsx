import type { Metadata } from "next";
import { markAllRead } from "@/app/actions";
import { ActionForm } from "@/components/form";
import { requireUser } from "@/lib/session";
import { formatDateTime } from "@/lib/time";
import { notificationsFor } from "@/services/reports";

export const metadata: Metadata = { title: "Alerts" };

export default async function Alerts() {
  const alerts = await notificationsFor(await requireUser());
  return (
    <div className="narrow">
      <h1>Alerts</h1>
      {alerts.some((a) => !a.readAt) && <ActionForm action={markAllRead} button="Mark all as read" tone="quiet" className="inline" />}
      {alerts.length === 0 ? <p className="empty">Nothing yet. Money, limits and requests will show up here.</p> : (
        <ul className="rows">{alerts.map((a) => (
          <li key={a.id}><div><span>{a.readAt ? a.message : <b>{a.message}</b>}<small>{!a.readAt && "New, "}{formatDateTime(a.createdAt)}</small></span></div></li>
        ))}</ul>
      )}
    </div>
  );
}
