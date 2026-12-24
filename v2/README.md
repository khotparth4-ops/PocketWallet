# PocketWallet 2

A wallet for students, funded by their parents. Parents add money and set monthly limits, and students spend from their own wallet.

**It's a simulation.** No real money moves, and no bank or UPI app is contacted.

## Run it on Windows

1. Install [Node.js](https://nodejs.org) (the LTS version), if you don't have it.
2. Double-click `start.bat`.

The first start installs and builds, which takes a few minutes. After that it opens in seconds at http://localhost:3000. On Mac or Linux run `node scripts/start.mjs`.

No database setup is needed. A small PostgreSQL runs inside the app and keeps its data in the `.pocketwallet` folder in your home folder. Delete that folder to start fresh.

If the project is inside OneDrive, move it somewhere like `C:\projects` first. Otherwise OneDrive tries to upload thousands of small files from `node_modules`.

## What it does

| Parents | Students |
|---|---|
| Add money, send pocket money | Pay a shop, mobile number, UPI ID or bank account |
| Monthly limits for food, travel and everything else | See what's left of each limit |
| Allowances, by hand or automatic | Savings jars that really hold the money back |
| Answer requests, and raise a limit for one month | Ask for money, or cancel a request |
| Set a new PIN for a child who forgot theirs | Set a new PIN with a code sent to your phone |
| Add, rename, unlock or close a child's account | Extra categories such as Books |
| Alerts for low balance, 80% and 100% of a limit, blocked payments and locked PINs | Receipts and private notes |

Both get searchable history, spreadsheet download, monthly reports and dark mode.

## How it's built

Next.js 16, React 19, TypeScript, PostgreSQL, Drizzle ORM and Vitest.

```
src/db/schema.ts     tables, and the rules the database itself enforces
src/services/        all business rules (money, jars, requests, family, sign-in)
src/services/ledger.ts   post(): the only function that moves money
src/app/actions.ts   what forms are allowed to do
src/app/, src/components/   screens
tests/               the tests
```

Ideas worth understanding:

- **Double-entry ledger.** Every payment writes two entries that add up to zero, so money can't appear or vanish. The tests check this after every money scenario.
- **Row locks.** A wallet is locked while a payment is checked, so ten payments at once can't overspend it.
- **One-time keys.** Each form sends a unique key, so a double-click charges once.
- **Whole paise.** Money is never a decimal number.

## Tests

`npm test` runs everything against the built-in PostgreSQL. Set `TEST_DATABASE_URL` to an **empty** database to use a real server. The tests erase whatever is in it.

## Put it online with Vercel

1. Push the project to GitHub and import it in Vercel.
2. Add a Postgres database (Vercel Storage, then Neon) in the **Singapore** region, where the app runs too (`vercel.json`). This sets `DATABASE_URL`.
3. Add `CRON_SECRET` with a long random value.
4. Deploy. The tables are created during the production build. Preview builds never change the tables.

## Sign in with a code sent to the phone

Without the settings below, people sign in with mobile number and PIN. With them, they can sign in with a 6-digit code, and the PIN stays as a second way in.

1. Make a [Twilio](https://www.twilio.com) account and get a number that can text India. A trial account can only text numbers you have verified with Twilio.
2. In Vercel, add `TWILIO_ACCOUNT_SID`, `TWILIO_AUTH_TOKEN` and `TWILIO_FROM` (the number, like `+15005550006`), then redeploy.
3. Sign in yourself first, to see a text arrive.

`SMS_DAILY_LIMIT` caps the texts sent in a day, so nobody can run up your bill. It is 100 unless you set it. Sign-ups can use at most half.

To try it on your own computer without Twilio, set `SMS_MODE=terminal`. Codes are then printed in the window that runs the app.

A code works for 10 minutes and 5 tries. The first time a number is used with a code, the app also asks for the PIN, because the number could have been mistyped when the account was made.

## Before real families use it

- A 4-digit PIN is a weak way to sign in, even with limits on guessing. Real accounts should allow only codes, or codes and a password.
- A parent who forgets their PIN, never proved their number and is signed out everywhere can't get back in.
- Each family has one parent account.
- Texts to Indian numbers from an Indian sender need registration with the telecom operators (DLT) first.
- Moving real money needs a licensed payment partner and legal advice.
