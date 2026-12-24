CREATE TYPE "public"."category" AS ENUM('travel', 'food', 'misc');--> statement-breakpoint
CREATE TYPE "public"."external_account" AS ENUM('bank', 'merchant');--> statement-breakpoint
CREATE TYPE "public"."request_status" AS ENUM('pending', 'approved', 'rejected', 'cancelled');--> statement-breakpoint
CREATE TYPE "public"."role" AS ENUM('parent', 'student');--> statement-breakpoint
CREATE TYPE "public"."txn_kind" AS ENUM('top_up', 'pocket_money', 'allowance', 'request_payout', 'payment', 'wallet_transfer', 'account_closed');--> statement-breakpoint
CREATE TYPE "public"."txn_status" AS ENUM('success', 'blocked');--> statement-breakpoint
CREATE TYPE "public"."user_status" AS ENUM('active', 'removed');--> statement-breakpoint
CREATE TABLE "alerts_sent" (
	"child_id" uuid NOT NULL,
	"category" "category" NOT NULL,
	"month" date NOT NULL,
	"level" integer NOT NULL,
	CONSTRAINT "alerts_sent_child_id_category_month_level_pk" PRIMARY KEY("child_id","category","month","level")
);
--> statement-breakpoint
CREATE TABLE "cap_raises" (
	"request_id" uuid PRIMARY KEY NOT NULL,
	"child_id" uuid NOT NULL,
	"category" "category" NOT NULL,
	"month" date NOT NULL,
	"amount_paise" bigint NOT NULL,
	CONSTRAINT "cap_raise_positive" CHECK ("cap_raises"."amount_paise" > 0)
);
--> statement-breakpoint
CREATE TABLE "caps" (
	"child_id" uuid NOT NULL,
	"category" "category" NOT NULL,
	"amount_paise" bigint NOT NULL,
	CONSTRAINT "caps_child_id_category_pk" PRIMARY KEY("child_id","category"),
	CONSTRAINT "cap_range" CHECK ("caps"."amount_paise" between 0 and 20000000)
);
--> statement-breakpoint
CREATE TABLE "child_settings" (
	"child_id" uuid PRIMARY KEY NOT NULL,
	"low_balance_paise" bigint DEFAULT 0 NOT NULL,
	"low_balance_alerted" boolean DEFAULT false NOT NULL,
	"allowance_paise" bigint DEFAULT 0 NOT NULL,
	"allowance_auto" boolean DEFAULT false NOT NULL,
	CONSTRAINT "settings_not_negative" CHECK ("child_settings"."low_balance_paise" >= 0 and "child_settings"."allowance_paise" between 0 and 1500000)
);
--> statement-breakpoint
CREATE TABLE "custom_categories" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"family_id" uuid NOT NULL,
	"category" "category" NOT NULL,
	"name" text NOT NULL,
	CONSTRAINT "custom_category_len" CHECK (char_length("custom_categories"."name") between 2 and 20)
);
--> statement-breakpoint
CREATE TABLE "entries" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"txn_id" uuid NOT NULL,
	"user_id" uuid,
	"external" "external_account",
	"amount_paise" bigint NOT NULL,
	CONSTRAINT "entry_one_side" CHECK (num_nonnulls("entries"."user_id", "entries"."external") = 1),
	CONSTRAINT "entry_not_zero" CHECK ("entries"."amount_paise" <> 0)
);
--> statement-breakpoint
CREATE TABLE "families" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"is_demo" boolean DEFAULT false NOT NULL,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL
);
--> statement-breakpoint
CREATE TABLE "jars" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"child_id" uuid NOT NULL,
	"title" text NOT NULL,
	"target_paise" bigint NOT NULL,
	"saved_paise" bigint DEFAULT 0 NOT NULL,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	CONSTRAINT "jar_title_len" CHECK (char_length("jars"."title") between 2 and 24),
	CONSTRAINT "jar_amounts" CHECK ("jars"."target_paise" > 0 and "jars"."saved_paise" between 0 and "jars"."target_paise")
);
--> statement-breakpoint
CREATE TABLE "notes" (
	"user_id" uuid NOT NULL,
	"txn_id" uuid NOT NULL,
	"body" text NOT NULL,
	CONSTRAINT "notes_user_id_txn_id_pk" PRIMARY KEY("user_id","txn_id"),
	CONSTRAINT "note_len" CHECK (char_length("notes"."body") between 1 and 100)
);
--> statement-breakpoint
CREATE TABLE "notifications" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"user_id" uuid NOT NULL,
	"message" text NOT NULL,
	"read_at" timestamp with time zone,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL
);
--> statement-breakpoint
CREATE TABLE "requests" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"child_id" uuid NOT NULL,
	"parent_id" uuid NOT NULL,
	"amount_paise" bigint NOT NULL,
	"category" "category" NOT NULL,
	"reason" text NOT NULL,
	"status" "request_status" DEFAULT 'pending' NOT NULL,
	"remark" text,
	"payout_txn_id" uuid,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"resolved_at" timestamp with time zone,
	CONSTRAINT "request_amount_positive" CHECK ("requests"."amount_paise" > 0),
	CONSTRAINT "request_resolved" CHECK (("requests"."status" = 'pending') = ("requests"."resolved_at" is null))
);
--> statement-breakpoint
CREATE TABLE "sessions" (
	"token_hash" text PRIMARY KEY NOT NULL,
	"user_id" uuid NOT NULL,
	"expires_at" timestamp with time zone NOT NULL,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL
);
--> statement-breakpoint
CREATE TABLE "throttle_events" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"key" text NOT NULL,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL
);
--> statement-breakpoint
CREATE TABLE "transactions" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"receipt_no" text NOT NULL,
	"kind" "txn_kind" NOT NULL,
	"status" "txn_status" NOT NULL,
	"from_user_id" uuid,
	"to_user_id" uuid,
	"from_name" text NOT NULL,
	"to_name" text NOT NULL,
	"amount_paise" bigint NOT NULL,
	"category" "category",
	"label" text,
	"note" text,
	"created_by" uuid,
	"idempotency_key" text,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	CONSTRAINT "transactions_receipt_no_unique" UNIQUE("receipt_no"),
	CONSTRAINT "txn_amount_positive" CHECK ("transactions"."amount_paise" > 0)
);
--> statement-breakpoint
CREATE TABLE "users" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"family_id" uuid NOT NULL,
	"role" "role" NOT NULL,
	"status" "user_status" DEFAULT 'active' NOT NULL,
	"name" text NOT NULL,
	"mobile" text,
	"pin_hash" text NOT NULL,
	"pin_failures" integer DEFAULT 0 NOT NULL,
	"locked_at" timestamp with time zone,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	CONSTRAINT "users_mobile_unique" UNIQUE("mobile"),
	CONSTRAINT "users_name_len" CHECK (char_length("users"."name") between 2 and 40),
	CONSTRAINT "users_mobile_format" CHECK ("users"."mobile" ~ '^[6-9][0-9]{9}$'),
	CONSTRAINT "users_active_has_mobile" CHECK ("users"."status" = 'removed' or "users"."mobile" is not null)
);
--> statement-breakpoint
CREATE TABLE "wallets" (
	"user_id" uuid PRIMARY KEY NOT NULL,
	"balance_paise" bigint DEFAULT 0 NOT NULL,
	CONSTRAINT "wallet_balance_range" CHECK ("wallets"."balance_paise" between 0 and 20000000)
);
--> statement-breakpoint
ALTER TABLE "alerts_sent" ADD CONSTRAINT "alerts_sent_child_id_users_id_fk" FOREIGN KEY ("child_id") REFERENCES "public"."users"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "cap_raises" ADD CONSTRAINT "cap_raises_request_id_requests_id_fk" FOREIGN KEY ("request_id") REFERENCES "public"."requests"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "cap_raises" ADD CONSTRAINT "cap_raises_child_id_users_id_fk" FOREIGN KEY ("child_id") REFERENCES "public"."users"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "caps" ADD CONSTRAINT "caps_child_id_users_id_fk" FOREIGN KEY ("child_id") REFERENCES "public"."users"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "child_settings" ADD CONSTRAINT "child_settings_child_id_users_id_fk" FOREIGN KEY ("child_id") REFERENCES "public"."users"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "custom_categories" ADD CONSTRAINT "custom_categories_family_id_families_id_fk" FOREIGN KEY ("family_id") REFERENCES "public"."families"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "entries" ADD CONSTRAINT "entries_txn_id_transactions_id_fk" FOREIGN KEY ("txn_id") REFERENCES "public"."transactions"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "entries" ADD CONSTRAINT "entries_user_id_users_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."users"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "jars" ADD CONSTRAINT "jars_child_id_users_id_fk" FOREIGN KEY ("child_id") REFERENCES "public"."users"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "notes" ADD CONSTRAINT "notes_user_id_users_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."users"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "notes" ADD CONSTRAINT "notes_txn_id_transactions_id_fk" FOREIGN KEY ("txn_id") REFERENCES "public"."transactions"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "notifications" ADD CONSTRAINT "notifications_user_id_users_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."users"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "requests" ADD CONSTRAINT "requests_child_id_users_id_fk" FOREIGN KEY ("child_id") REFERENCES "public"."users"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "requests" ADD CONSTRAINT "requests_parent_id_users_id_fk" FOREIGN KEY ("parent_id") REFERENCES "public"."users"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "requests" ADD CONSTRAINT "requests_payout_txn_id_transactions_id_fk" FOREIGN KEY ("payout_txn_id") REFERENCES "public"."transactions"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "sessions" ADD CONSTRAINT "sessions_user_id_users_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."users"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "transactions" ADD CONSTRAINT "transactions_from_user_id_users_id_fk" FOREIGN KEY ("from_user_id") REFERENCES "public"."users"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "transactions" ADD CONSTRAINT "transactions_to_user_id_users_id_fk" FOREIGN KEY ("to_user_id") REFERENCES "public"."users"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "transactions" ADD CONSTRAINT "transactions_created_by_users_id_fk" FOREIGN KEY ("created_by") REFERENCES "public"."users"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "users" ADD CONSTRAINT "users_family_id_families_id_fk" FOREIGN KEY ("family_id") REFERENCES "public"."families"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "wallets" ADD CONSTRAINT "wallets_user_id_users_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."users"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
CREATE INDEX "cap_raises_lookup_idx" ON "cap_raises" USING btree ("child_id","month");--> statement-breakpoint
CREATE UNIQUE INDEX "custom_category_unique" ON "custom_categories" USING btree ("family_id",lower("name"));--> statement-breakpoint
CREATE INDEX "entries_txn_idx" ON "entries" USING btree ("txn_id");--> statement-breakpoint
CREATE INDEX "entries_user_idx" ON "entries" USING btree ("user_id");--> statement-breakpoint
CREATE INDEX "families_demo_idx" ON "families" USING btree ("is_demo","created_at");--> statement-breakpoint
CREATE INDEX "jars_child_idx" ON "jars" USING btree ("child_id");--> statement-breakpoint
CREATE INDEX "notes_txn_idx" ON "notes" USING btree ("txn_id");--> statement-breakpoint
CREATE INDEX "notifications_user_idx" ON "notifications" USING btree ("user_id","created_at");--> statement-breakpoint
CREATE INDEX "requests_parent_idx" ON "requests" USING btree ("parent_id","status","created_at");--> statement-breakpoint
CREATE INDEX "requests_child_idx" ON "requests" USING btree ("child_id","created_at");--> statement-breakpoint
CREATE INDEX "requests_payout_idx" ON "requests" USING btree ("payout_txn_id");--> statement-breakpoint
CREATE INDEX "sessions_user_idx" ON "sessions" USING btree ("user_id");--> statement-breakpoint
CREATE INDEX "throttle_key_idx" ON "throttle_events" USING btree ("key","created_at");--> statement-breakpoint
CREATE UNIQUE INDEX "txn_once_per_key" ON "transactions" USING btree ("created_by","idempotency_key");--> statement-breakpoint
CREATE INDEX "txn_from_idx" ON "transactions" USING btree ("from_user_id","created_at");--> statement-breakpoint
CREATE INDEX "txn_to_idx" ON "transactions" USING btree ("to_user_id","created_at");--> statement-breakpoint
CREATE INDEX "users_family_idx" ON "users" USING btree ("family_id");--> statement-breakpoint
CREATE UNIQUE INDEX "one_parent_per_family" ON "users" USING btree ("family_id") WHERE "users"."role" = 'parent';