import type { Metadata } from "next";
import { createJar, deleteJar, moveJar } from "@/app/actions";
import { ActionForm, AmountField, Field } from "@/components/form";
import { Badge } from "@/components/icon";
import { formatShort } from "@/lib/money";
import { LIMITS } from "@/lib/rules";
import { requireUser } from "@/lib/session";
import { listJars } from "@/services/jars";
import { walletBalance } from "@/services/reports";

export const metadata: Metadata = { title: "Jars" };

export default async function Jars() {
  const user = await requireUser("student");
  const [balance, jars] = await Promise.all([walletBalance(user.id), listJars(user.id)]);
  const saved = jars.reduce((t, j) => t + j.saved, 0);
  return <>
    <h1>Jars</h1>
    <p className="lead">Money in a jar can&apos;t be spent until you take it out.</p>
    <dl className="stats"><div><dt>In your wallet</dt><dd>{formatShort(balance)}</dd></div><div><dt>In jars</dt><dd>{formatShort(saved)}</dd></div><div><dt>Free to save</dt><dd>{formatShort(balance - saved)}</dd></div></dl>
    <div className="jars">
      {jars.map((jar) => {
        const percent = Math.floor((jar.saved * 100) / jar.target);
        return (
          <article className="panel" key={jar.id}>
            <header><Badge name="jars" tone="gold" /><h2>{jar.title}</h2><b>{percent}%</b></header>
            <p><b className="figure">{formatShort(jar.saved)}</b> of {formatShort(jar.target)}</p>
            <progress max={100} value={percent} aria-label={`${jar.title}: ${percent}% saved`} />
            {percent === 100 && <p className="good">You&apos;ve reached your goal.</p>}
            {jar.saved < jar.target && (
              <ActionForm action={moveJar} hidden={{ jarId: jar.id, direction: "in" }} button="Save" className="form row"><AmountField label="Put in" /></ActionForm>
            )}
            {jar.saved > 0 && (
              <ActionForm action={moveJar} hidden={{ jarId: jar.id, direction: "out" }} button="Take out" tone="quiet" className="form row"><AmountField label="Take out" /></ActionForm>
            )}
            <details><summary>Delete jar</summary>
              <p>The {formatShort(jar.saved)} inside goes back to your free money.</p>
              <ActionForm action={deleteJar} hidden={{ jarId: jar.id }} button="Delete jar" tone="danger" />
            </details>
          </article>
        );
      })}
      {jars.length < LIMITS.jars && (
        <article className="panel new">
          <h2>{jars.length ? "Start another jar" : "Start your first jar"}</h2>
          <ActionForm action={createJar} button="Create jar">
            <Field label="Saving for" name="title" maxLength={24} required />
            <AmountField label="Goal" name="target" />
          </ActionForm>
        </article>
      )}
    </div>
  </>;
}
