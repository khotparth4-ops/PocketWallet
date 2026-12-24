import { sql } from "drizzle-orm";
import {
  bigint, boolean, check, date, index, integer, pgEnum, pgTable, primaryKey, text, timestamp, uniqueIndex, uuid,
} from "drizzle-orm/pg-core";

// Money is always a whole number of paise (₹1 = 100 paise). Never a decimal.
const paise = (name: string) => bigint(name, { mode: "number" });
const createdAt = () => timestamp("created_at", { withTimezone: true }).notNull().defaultNow();
const id = () => uuid("id").primaryKey().defaultRandom();

export const roleEnum = pgEnum("role", ["parent", "student"]);
export const userStatusEnum = pgEnum("user_status", ["active", "removed"]);
export const categoryEnum = pgEnum("category", ["travel", "food", "misc"]);
export const txnKindEnum = pgEnum("txn_kind", [
  "top_up", "pocket_money", "allowance", "request_payout", "payment", "wallet_transfer", "account_closed",
]);
export const txnStatusEnum = pgEnum("txn_status", ["success", "blocked"]);
export const externalEnum = pgEnum("external_account", ["bank", "merchant"]);
export const requestStatusEnum = pgEnum("request_status", ["pending", "approved", "rejected", "cancelled"]);

export const families = pgTable("families", {
  id: id(),
  isDemo: boolean("is_demo").notNull().default(false),
  createdAt: createdAt(),
}, (t) => [index("families_demo_idx").on(t.isDemo, t.createdAt)]);

export const users = pgTable("users", {
  id: id(),
  familyId: uuid("family_id").notNull().references(() => families.id, { onDelete: "cascade" }),
  role: roleEnum("role").notNull(),
  status: userStatusEnum("status").notNull().default("active"),
  name: text("name").notNull(),
  mobile: text("mobile").unique(), // null only after the account is removed, so the number is free again
  mobileVerifiedAt: timestamp("mobile_verified_at", { withTimezone: true }), // set once a texted code was entered correctly
  pinHash: text("pin_hash").notNull(),
  pinFailures: integer("pin_failures").notNull().default(0),
  lockedAt: timestamp("locked_at", { withTimezone: true }),
  createdAt: createdAt(),
}, (t) => [
  index("users_family_idx").on(t.familyId),
  uniqueIndex("one_parent_per_family").on(t.familyId).where(sql`${t.role} = 'parent'`),
  check("users_name_len", sql`char_length(${t.name}) between 2 and 40`),
  check("users_mobile_format", sql`${t.mobile} ~ '^[6-9][0-9]{9}$'`),
  check("users_active_has_mobile", sql`${t.status} = 'removed' or ${t.mobile} is not null`),
]);

export const wallets = pgTable("wallets", {
  userId: uuid("user_id").primaryKey().references(() => users.id, { onDelete: "cascade" }),
  balance: paise("balance_paise").notNull().default(0),
}, (t) => [check("wallet_balance_range", sql`${t.balance} between 0 and 20000000`)]);

export const childSettings = pgTable("child_settings", {
  childId: uuid("child_id").primaryKey().references(() => users.id, { onDelete: "cascade" }),
  lowBalance: paise("low_balance_paise").notNull().default(0), // 0 = alert off
  lowBalanceAlerted: boolean("low_balance_alerted").notNull().default(false),
  allowance: paise("allowance_paise").notNull().default(0), // 0 = no allowance
  allowanceAuto: boolean("allowance_auto").notNull().default(false),
}, (t) => [check("settings_not_negative", sql`${t.lowBalance} >= 0 and ${t.allowance} between 0 and 1500000`)]);

export const caps = pgTable("caps", {
  childId: uuid("child_id").notNull().references(() => users.id, { onDelete: "cascade" }),
  category: categoryEnum("category").notNull(),
  amount: paise("amount_paise").notNull(),
}, (t) => [
  primaryKey({ columns: [t.childId, t.category] }),
  check("cap_range", sql`${t.amount} between 0 and 20000000`),
]);

// Extra room for ONE month, given when a parent approves a request.
export const capRaises = pgTable("cap_raises", {
  requestId: uuid("request_id").primaryKey().references(() => requests.id, { onDelete: "cascade" }),
  childId: uuid("child_id").notNull().references(() => users.id, { onDelete: "cascade" }),
  category: categoryEnum("category").notNull(),
  month: date("month").notNull(),
  amount: paise("amount_paise").notNull(),
}, (t) => [
  index("cap_raises_lookup_idx").on(t.childId, t.month),
  check("cap_raise_positive", sql`${t.amount} > 0`),
]);

export const customCategories = pgTable("custom_categories", {
  id: id(),
  familyId: uuid("family_id").notNull().references(() => families.id, { onDelete: "cascade" }),
  category: categoryEnum("category").notNull(), // the limit this label counts towards
  name: text("name").notNull(),
}, (t) => [
  uniqueIndex("custom_category_unique").on(t.familyId, sql`lower(${t.name})`),
  check("custom_category_len", sql`char_length(${t.name}) between 2 and 20`),
]);

export const transactions = pgTable("transactions", {
  id: id(),
  receiptNo: text("receipt_no").notNull().unique(),
  kind: txnKindEnum("kind").notNull(),
  status: txnStatusEnum("status").notNull(),
  fromUserId: uuid("from_user_id").references(() => users.id, { onDelete: "set null" }),
  toUserId: uuid("to_user_id").references(() => users.id, { onDelete: "set null" }),
  fromName: text("from_name").notNull(),
  toName: text("to_name").notNull(),
  amount: paise("amount_paise").notNull(),
  category: categoryEnum("category"),
  label: text("label"),
  note: text("note"), // shared message, or why a payment was blocked
  createdBy: uuid("created_by").references(() => users.id, { onDelete: "set null" }),
  idempotencyKey: text("idempotency_key"),
  createdAt: createdAt(),
}, (t) => [
  uniqueIndex("txn_once_per_key").on(t.createdBy, t.idempotencyKey),
  index("txn_from_idx").on(t.fromUserId, t.createdAt),
  index("txn_to_idx").on(t.toUserId, t.createdAt),
  check("txn_amount_positive", sql`${t.amount} > 0`),
]);

// Double-entry ledger: the entries of every successful transaction add up to exactly zero.
export const entries = pgTable("entries", {
  id: id(),
  txnId: uuid("txn_id").notNull().references(() => transactions.id, { onDelete: "cascade" }),
  userId: uuid("user_id").references(() => users.id, { onDelete: "cascade" }),
  external: externalEnum("external"),
  amount: paise("amount_paise").notNull(),
}, (t) => [
  index("entries_txn_idx").on(t.txnId),
  index("entries_user_idx").on(t.userId),
  check("entry_one_side", sql`num_nonnulls(${t.userId}, ${t.external}) = 1`),
  check("entry_not_zero", sql`${t.amount} <> 0`),
]);

export const jars = pgTable("jars", {
  id: id(),
  childId: uuid("child_id").notNull().references(() => users.id, { onDelete: "cascade" }),
  title: text("title").notNull(),
  target: paise("target_paise").notNull(),
  saved: paise("saved_paise").notNull().default(0),
  createdAt: createdAt(),
}, (t) => [
  index("jars_child_idx").on(t.childId),
  check("jar_title_len", sql`char_length(${t.title}) between 2 and 24`),
  check("jar_amounts", sql`${t.target} > 0 and ${t.saved} between 0 and ${t.target}`),
]);

export const requests = pgTable("requests", {
  id: id(),
  childId: uuid("child_id").notNull().references(() => users.id, { onDelete: "cascade" }),
  parentId: uuid("parent_id").notNull().references(() => users.id, { onDelete: "cascade" }),
  amount: paise("amount_paise").notNull(),
  category: categoryEnum("category").notNull(),
  reason: text("reason").notNull(),
  status: requestStatusEnum("status").notNull().default("pending"),
  remark: text("remark"),
  payoutTxnId: uuid("payout_txn_id").references(() => transactions.id, { onDelete: "set null" }),
  createdAt: createdAt(),
  resolvedAt: timestamp("resolved_at", { withTimezone: true }),
}, (t) => [
  index("requests_parent_idx").on(t.parentId, t.status, t.createdAt),
  index("requests_child_idx").on(t.childId, t.createdAt),
  index("requests_payout_idx").on(t.payoutTxnId),
  check("request_amount_positive", sql`${t.amount} > 0`),
  check("request_resolved", sql`(${t.status} = 'pending') = (${t.resolvedAt} is null)`),
]);

export const notifications = pgTable("notifications", {
  id: id(),
  userId: uuid("user_id").notNull().references(() => users.id, { onDelete: "cascade" }),
  message: text("message").notNull(),
  readAt: timestamp("read_at", { withTimezone: true }),
  createdAt: createdAt(),
}, (t) => [index("notifications_user_idx").on(t.userId, t.createdAt)]);

export const notes = pgTable("notes", {
  userId: uuid("user_id").notNull().references(() => users.id, { onDelete: "cascade" }),
  txnId: uuid("txn_id").notNull().references(() => transactions.id, { onDelete: "cascade" }),
  body: text("body").notNull(),
}, (t) => [
  primaryKey({ columns: [t.userId, t.txnId] }),
  index("notes_txn_idx").on(t.txnId),
  check("note_len", sql`char_length(${t.body}) between 1 and 100`),
]);

// Remembers which limit alerts went out, so each is sent once a month.
export const alertsSent = pgTable("alerts_sent", {
  childId: uuid("child_id").notNull().references(() => users.id, { onDelete: "cascade" }),
  category: categoryEnum("category").notNull(),
  month: date("month").notNull(),
  level: integer("level").notNull(),
}, (t) => [primaryKey({ columns: [t.childId, t.category, t.month, t.level] })]);

export const sessions = pgTable("sessions", {
  tokenHash: text("token_hash").primaryKey(),
  userId: uuid("user_id").notNull().references(() => users.id, { onDelete: "cascade" }),
  expiresAt: timestamp("expires_at", { withTimezone: true }).notNull(),
  createdAt: createdAt(),
}, (t) => [index("sessions_user_idx").on(t.userId)]);

export const codePurposeEnum = pgEnum("code_purpose", ["sign_in", "sign_up", "pin_reset"]);

// One-time codes sent by text. Only a hash is kept. For a sign-up, the details wait here until the code is right.
export const codes = pgTable("codes", {
  id: id(),
  mobile: text("mobile").notNull(),
  purpose: codePurposeEnum("purpose").notNull(),
  codeHash: text("code_hash").notNull(),
  tries: integer("tries").notNull().default(0),
  signUpName: text("sign_up_name"),
  signUpPinHash: text("sign_up_pin_hash"),
  expiresAt: timestamp("expires_at", { withTimezone: true }).notNull(),
  createdAt: createdAt(),
}, (t) => [
  index("codes_mobile_idx").on(t.mobile, t.purpose),
  index("codes_expiry_idx").on(t.expiresAt),
  check("codes_sign_up_details", sql`(${t.purpose} = 'sign_up') = (${t.signUpName} is not null and ${t.signUpPinHash} is not null)`),
]);

export const throttleEvents = pgTable("throttle_events", {
  id: id(),
  key: text("key").notNull(),
  createdAt: createdAt(),
}, (t) => [index("throttle_key_idx").on(t.key, t.createdAt)]);
