CREATE TYPE "public"."code_purpose" AS ENUM('sign_in', 'sign_up', 'pin_reset');--> statement-breakpoint
CREATE TABLE "codes" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"mobile" text NOT NULL,
	"purpose" "code_purpose" NOT NULL,
	"code_hash" text NOT NULL,
	"tries" integer DEFAULT 0 NOT NULL,
	"sign_up_name" text,
	"sign_up_pin_hash" text,
	"expires_at" timestamp with time zone NOT NULL,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	CONSTRAINT "codes_sign_up_details" CHECK (("codes"."purpose" = 'sign_up') = ("codes"."sign_up_name" is not null and "codes"."sign_up_pin_hash" is not null))
);
--> statement-breakpoint
ALTER TABLE "users" ADD COLUMN "mobile_verified_at" timestamp with time zone;--> statement-breakpoint
CREATE INDEX "codes_mobile_idx" ON "codes" USING btree ("mobile","purpose");--> statement-breakpoint
CREATE INDEX "codes_expiry_idx" ON "codes" USING btree ("expires_at");