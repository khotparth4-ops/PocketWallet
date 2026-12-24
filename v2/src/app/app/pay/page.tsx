import type { Metadata } from "next";
import { addLabel } from "@/app/actions";
import { ActionForm, Field } from "@/components/form";
import { PayForm } from "@/components/pay-form";
import { CategoryPicker } from "@/components/ui";
import { formatShort } from "@/lib/money";
import { CATEGORIES, type Category } from "@/lib/rules";
import { requireUser } from "@/lib/session";
import { listJars } from "@/services/jars";
import { listLabels } from "@/services/money";
import { currentReport, walletBalance } from "@/services/reports";

export const metadata: Metadata = { title: "Pay" };

export default async function Pay() {
  const user = await requireUser("student");
  const [balance, jars, report, labels] = await Promise.all([walletBalance(user.id), listJars(user.id), currentReport(user, user.id), listLabels(user)]);
  const free = balance - jars.reduce((t, j) => t + j.saved, 0);
  const left = Object.fromEntries(CATEGORIES.map((c) => {
    const { cap, spent } = report.categories[c];
    return [c, cap === null ? null : Math.max(0, cap - spent)];
  })) as Record<Category, number | null>;
  return (
    <div className="narrow">
      <h1>Pay</h1>
      <p className="lead">{formatShort(free)} is free to spend.</p>
      <PayForm left={left} free={free} labels={labels.map(({ name, category }) => ({ name, category }))} />
      <details className="panel">
        <summary>Add your own category</summary>
        <ActionForm action={addLabel} button="Add category" tone="quiet">
          <Field label="Name" name="name" maxLength={20} required hint="Like Books or Gym. It counts towards the limit you pick below." />
          <CategoryPicker />
        </ActionForm>
      </details>
    </div>
  );
}
