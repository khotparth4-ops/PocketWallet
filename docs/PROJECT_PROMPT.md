# PROMPT FOR CLAUDE CODE — Parent-Funded Student Wallet (Core Java Mini Project)

You are helping a team of 3 first/second-year Computer Engineering students build their college Java mini project. Read this entire prompt before doing anything. Then follow the phases in order and STOP for approval wherever this prompt says STOP.

---

## 1. CONTEXT (read carefully, it shapes every decision)

- **Course:** Continuous Assessment (CA-2), Core Java. Topic chosen from the college list: **"Digital Wallet Application – add money, transfer money, check wallet balance and maintain transaction history."**
- **Deadline:** 19 December 2026. Team of 3.
- **Marks (10 total) are given for:** understanding of the problem and planning, **application of OOP concepts**, Java programming logic, **use of Collections and Exception Handling**, functionality and **testing**, and the **demo + individual viva**.
- **Submission needs:** complete source code, a project report (problem statement, objectives, features, implementation details), output screenshots, and **test cases covering valid AND invalid inputs**.
- **Every team member is assessed individually in the viva** and must understand the complete implementation. Therefore: the code must be simple enough for students to explain line by line, and you must explain everything you build (see Section 9).

## 2. OUR IDEA (the twist on the topic)

A **UPI-style wallet for college students, funded by their parents.** College students spend on travel, food and miscellaneous things but most don't earn, so parents fund them. In this app:

- A **parent** has their own wallet, adds money to it (simulated "from bank"), and sends pocket money to their children's wallets.
- A **student** has their **own wallet** (money is moved into it by the parent, like pocket money) and spends it in categories: **TRAVEL, FOOD, MISC**.
- The parent sets **per-category monthly spending caps** for each child. Spending that would exceed a cap is **blocked**.
- The parent sets a **low-balance threshold** per child. When the child's balance falls below it, the **parent is notified**.
- When a child reaches **80%** of a category cap, the parent is notified ("near limit"); at **100%**, notified again ("limit reached").
- A student can **request money** from the parent (amount + category + reason). The parent **approves** (money transfers automatically) or **rejects** (with a reason). The student is notified either way.
- **One parent can have multiple children.**
- **Data is saved to a file** and survives restarting the program.
- The parent can view a **monthly spending report** per child (category-wise totals vs caps).

This is a **simulation**: no real UPI, bank, SMS or push notifications. Notifications go to an in-app **inbox** shown when the user logs in. Say "simulated" wherever relevant in docs. Real-world inspiration to mention in docs: NPCI's UPI Circle (delegated payments with parent-set limits) and RBI's prepaid payment instrument (wallet) rules — our limits are "inspired by", not legally accurate.

## 3. HARD CONSTRAINTS

- **Core Java only.** JDK 17 or newer. **No external libraries, no frameworks, no Maven/Gradle, no database, no GUI.** Console (terminal) app only.
- Compile and run with plain `javac` / `java`. Provide `run.bat` (Windows) and `run.sh` (Mac/Linux) plus `test.bat` / `test.sh`.
- Project is opened in **VS Code** (Extension Pack for Java). Use a standard `src/` folder with packages.
- **Code must be beginner-readable:** clear names, short methods (aim < 40 lines), no clever tricks, no reflection, no generics wizardry. Streams/lambdas only where they clearly simplify, and explain each one in a comment.
- **Money is stored as `long` paise** (₹1 = 100 paise) to avoid floating-point errors. Convert only for input/display via a `MoneyUtil` class. Explain this choice in DESIGN.md — it's a great viva point.
- Every public method gets a short Javadoc comment. Every non-obvious line gets a "why" comment, not a "what" comment.
- All limits live in ONE constants class (`config/Limits.java`), never hard-coded elsewhere.

## 4. LIMITS (put in `Limits.java`, mark as "simulated, inspired by RBI/NPCI rules")

| Constant | Value |
|---|---|
| MAX_ADD_MONEY_PER_TXN (parent, from bank) | ₹50,000 |
| MAX_WALLET_BALANCE (any wallet) | ₹2,00,000 |
| MAX_TRANSFER_TO_CHILD_PER_TXN | ₹15,000 |
| MAX_SPEND_PER_TXN (student) | ₹5,000 |
| MIN_AMOUNT | ₹1 |
| MAX_PIN_ATTEMPTS (then account locked) | 3 |
| NEAR_LIMIT_PERCENT | 80 |
| MINI_STATEMENT_SIZE | 5 |
| MAX_CHILDREN_PER_PARENT | 5 |

## 5. DESIGN SPEC

### 5.1 Packages and files (create exactly this structure unless you justify a change in Phase 0)

```
src/
  app/        Main.java, ConsoleUI.java, ParentMenu.java, StudentMenu.java, InputHelper.java
  model/      User.java (abstract), Parent.java, Student.java, Wallet.java, Transaction.java,
              MoneyRequest.java, Notification.java, Category.java (enum),
              TransactionType.java (enum), TransactionStatus.java (enum),
              RequestStatus.java (enum), NotificationType.java (enum)
  service/    DataStore.java, AuthService.java, TransactionService.java, RequestService.java,
              NotificationService.java, ReportService.java, PersistenceService.java,
              DemoDataLoader.java
  exception/  WalletException.java (base, checked) + all custom exceptions below
  config/     Limits.java
  util/       MoneyUtil.java, Validator.java, IdGenerator.java
test/
  TestRunner.java (plain-Java test harness, no JUnit)
docs/
  README.md, DESIGN.md, TEST_CASES.md, REPORT_DRAFT.md, VIVA_PREP.md, SCREENSHOTS_CHECKLIST.md
data/         (save file goes here; add to .gitignore)
```

### 5.2 Model classes

- **`User` (abstract, implements `Serializable`)**: `userId`, `name`, `mobile` (unique, login ID), `pin` (store a simple hash, e.g. `String.valueOf(pin.hashCode())`, and explain in a comment that real apps use salted strong hashing), `failedAttempts`, `locked`, `List<Notification> inbox`, `Wallet wallet`. Abstract method `String getRole()`. Methods: `verifyPin(String)` (throws `InvalidPinException` / `AccountLockedException`, increments attempts, locks at 3, resets on success), `changePin(old, new)`, `addNotification(Notification)`, `getUnreadNotifications()`, `markAllRead()`.
- **`Parent extends User`**: `List<String> childIds`. `getRole()` returns "PARENT". Methods to add a child and check `isParentOf(studentId)`.
- **`Student extends User`**: `parentId`, `Map<Category, Long> monthlyCategoryCaps` (EnumMap; 0 = no spending allowed, absent = not set yet → treat as no cap but warn the parent), `long lowBalanceThreshold`, `boolean lowBalanceAlertSent` (so the parent isn't spammed; reset when balance goes back above the threshold). `getRole()` returns "STUDENT".
- **`Wallet`**: `walletId`, `ownerId`, `long balancePaise`. `credit(long)` throws `InvalidAmountException` / `WalletLimitExceededException` (if exceeding MAX_WALLET_BALANCE). `debit(long)` throws `InvalidAmountException` / `InsufficientBalanceException`. Balance is never modified anywhere except through these two methods (encapsulation — explain this).
- **`Transaction`** (immutable after creation except status): `txnId` (e.g. TXN0001), `TransactionType type` (ADD_MONEY, TRANSFER_TO_CHILD, SPEND, REQUEST_PAYOUT), `fromUserId` (null or "BANK" for ADD_MONEY), `toUserId` (or merchant name for SPEND), `long amountPaise`, `Category category` (null unless SPEND/REQUEST_PAYOUT), `LocalDateTime timestamp`, `TransactionStatus status` (SUCCESS, FAILED, ROLLED_BACK), `String note` (reason/merchant/failure reason). **Failed and rolled-back transactions are recorded too.**
- **`MoneyRequest`**: `requestId`, `studentId`, `parentId`, `long amountPaise`, `Category category`, `String reason`, `RequestStatus status` (PENDING, APPROVED, REJECTED), `createdAt`, `resolvedAt`, `String parentRemark`. Only PENDING requests can be resolved.
- **`Notification`**: `id`, `recipientId`, `NotificationType type` (LOW_BALANCE, CATEGORY_NEAR_LIMIT, CATEGORY_LIMIT_REACHED, MONEY_RECEIVED, REQUEST_RECEIVED, REQUEST_APPROVED, REQUEST_REJECTED, ACCOUNT_LOCKED, SPEND_BLOCKED), `message`, `timestamp`, `boolean read`.
- **Interfaces:** create at least one meaningful interface to show abstraction, e.g. `Notifiable` (implemented by `User`: `addNotification`, `getUnreadNotifications`, `markAllRead`) and `Reportable` (implemented by `ReportService` or similar). Do not create interfaces just for show — justify each in DESIGN.md.

### 5.3 Collections to use (and explain why each fits)

- `Map<String, User>` users by ID and `Map<String, String>` mobile → userId (fast lookup, uniqueness).
- `List<Transaction>` ledger (ordered history).
- `Map<String, MoneyRequest>` requests by ID.
- `EnumMap<Category, Long>` for caps and category totals.
- `List<Notification>` inbox per user.
- Sorting/filtering of history (by date, type, category) — use `Comparator` and explain it.
All of these live inside one `DataStore` class that implements `Serializable` (this is what gets saved to file).

### 5.4 Services (business logic lives here, NOT in menus)

- **AuthService:** `registerParent(name, mobile, pin)`; `addChild(parent, name, mobile, initialPin)` (parent creates the child account; checks MAX_CHILDREN_PER_PARENT and duplicate mobile); `login(mobile, pin)` returns `User` (throws `UserNotFoundException`, `InvalidPinException`, `AccountLockedException`); when an account locks, notify the user (and the parent, if it's a student); `unlockChild(parent, childId)` lets a parent unlock their child; `changePin(user, oldPin, newPin)`.
- **TransactionService:**
  - `addMoney(parent, amount)`: simulated bank → parent wallet. Validate amount ≤ MAX_ADD_MONEY_PER_TXN and wallet cap.
  - `transferToChild(parent, childId, amount, note)`: **must be atomic with rollback.** Steps: validate (parent owns child, amount limits) → debit parent → credit child → if the credit fails for ANY reason, re-credit the parent, record the transaction as ROLLED_BACK with the reason, and throw `TransactionFailedException`. Use try/catch/finally clearly and comment each step. Add a `static boolean simulateCreditFailure` flag (default false) used ONLY by tests and the hidden demo option, so the team can demonstrate rollback live in the viva.
  - `spend(student, category, merchantName, amount)`: validate amount ≤ MAX_SPEND_PER_TXN; check balance; compute this month's spent amount in that category **from the ledger** (filter by `YearMonth` — so caps "reset" every month automatically without any reset code; explain this); if (spent + amount) > cap → record FAILED transaction, notify parent with SPEND_BLOCKED, throw `CategoryLimitExceededException` showing remaining allowance; else debit, record SUCCESS, then run alert checks.
  - **Alert checks after every successful debit from a student wallet:** low balance (only once until balance recovers above threshold), category ≥ 80% (once per category per month), category = 100% (once per category per month). Track "already alerted" state so the parent inbox isn't spammed — explain the approach.
  - Every operation, success or failure, appends a `Transaction` to the ledger.
- **RequestService:** `createRequest(student, amount, category, reason)` (validate; notify parent with REQUEST_RECEIVED); `getPendingRequests(parent)`; `approve(parent, requestId)` → calls `transferToChild` (type REQUEST_PAYOUT) and only marks APPROVED if the transfer succeeds; `reject(parent, requestId, remark)`; throws `RequestNotFoundException`, `InvalidRequestStateException` (already resolved), `UnauthorizedActionException` (not this parent's child). Student sees status of all their requests.
- **NotificationService:** one place that creates and delivers notifications (`notify(userId, type, message)`).
- **ReportService:**
  - `getMiniStatement(user)` → last 5 transactions.
  - `getHistory(user, filters)` → filter by type, category, status, date range; sorted newest first.
  - `getMonthlyReport(child, YearMonth)` → per category: spent, cap, remaining, % used; total spent; total received; number of blocked spends. Print as a neat aligned console table.
  - `getCategoryUsage(student)` for the student dashboard (this month).
- **PersistenceService:** save the whole `DataStore` with `ObjectOutputStream` (try-with-resources) to `data/wallet_data.ser`; load at startup. Save after every state-changing operation AND on exit. Handle `IOException` and `ClassNotFoundException`: if the file is missing → start fresh; if corrupt → rename it to `wallet_data.corrupt.<timestamp>`, warn the user, start fresh. Never crash on file problems. Make sure `IdGenerator` counters are saved/restored too, so IDs never repeat after a restart.
- **DemoDataLoader:** on first run with no save file, ask "Load demo data? (y/n)". Demo data: 1 parent (Mr. Sharma, mobile 9876543210, PIN 1234, ₹20,000), 2 children (Aarav 9123456780 PIN 1111, Diya 9123456781 PIN 2222), caps set, a few past transactions across categories (including one blocked spend), one pending money request, a few notifications. Print the demo logins on screen.

### 5.5 Exceptions

Base class `WalletException extends Exception` (checked — explain checked vs unchecked in VIVA_PREP). Subclasses: `InvalidPinException`, `AccountLockedException`, `InsufficientBalanceException`, `CategoryLimitExceededException`, `TransactionLimitExceededException`, `WalletLimitExceededException`, `InvalidAmountException`, `InvalidInputException`, `UserNotFoundException`, `DuplicateUserException`, `UnauthorizedActionException`, `RequestNotFoundException`, `InvalidRequestStateException`, `TransactionFailedException`, `ChildLimitExceededException`. Each carries a clear user-facing message. Also handle built-in `NumberFormatException`/`InputMismatchException` (in InputHelper), `IOException`, `ClassNotFoundException`, `DateTimeParseException`. Use `finally` at least once meaningfully (e.g., the transfer step logging). Menus catch `WalletException` and show the message; **the program must never crash or print a stack trace to the user**, whatever they type.

### 5.6 Validation rules (in `Validator`)

- Name: letters and spaces, 2–40 chars, trimmed.
- Mobile: exactly 10 digits, starts with 6–9, unique.
- PIN: exactly 4 digits, not all the same digit (reject 0000, 1111…), new PIN ≠ old PIN.
- Amount: numeric, > 0, at most 2 decimal places, within the relevant limit.
- Caps and threshold: ≥ 0, ≤ MAX_WALLET_BALANCE.
- Merchant name / reason / remark: 1–50 chars, not blank.
- Menu choice: integer within the shown range; otherwise re-prompt with a friendly message.
- Dates (history filter): format `dd-MM-yyyy`, start ≤ end.

### 5.7 Console menus

All input through `InputHelper` (one shared `Scanner`, safe readers like `readInt(prompt, min, max)`, `readAmount(prompt)`, `readPin(prompt)`, `readNonBlank(prompt)`, `readYesNo(prompt)`, each re-prompting on bad input). Show ₹ amounts formatted like `₹1,250.50`. Show a header with the user's name, role, balance and **unread notification count** on every menu screen.

- **Main menu:** 1 Register as Parent · 2 Login · 0 Save & Exit
- **Parent menu:** 1 View balance · 2 Add money (from bank) · 3 Add child · 4 View my children (name, mobile, balance, locked?) · 5 Send pocket money to child · 6 Set category caps for a child · 7 Set low-balance alert for a child · 8 Money requests (view pending → approve/reject) · 9 Notifications (show, then mark read) · 10 Child's transaction history (with filters) · 11 Monthly report for a child · 12 Unlock a child's account · 13 My transaction history · 14 Change PIN · 0 Logout
- **Student menu:** 1 Balance + this month's category usage (spent / cap / remaining, with a simple text progress bar like `[#####-----] 50%`) · 2 Spend (choose category, merchant, amount) · 3 Request money · 4 My requests (status + parent remark) · 5 Mini statement · 6 Full history (with filters) · 7 Notifications · 8 Change PIN · 0 Logout
- **Hidden demo option** (e.g., typing `99` in the parent menu, not shown in the list): toggle "simulate transfer failure" to demonstrate rollback live. Clearly label it as a demo/testing tool in code comments and docs.

## 6. TEST REQUIREMENTS

- `test/TestRunner.java`: a plain-Java test harness (own `assertEquals`, `assertTrue`, `assertThrows` helpers), prints `PASS`/`FAIL` per test and a final summary, exits with code 1 if anything fails. Tests must use a fresh in-memory `DataStore` and must NOT touch the real save file.
- **Minimum 45 tests**, covering at least: registration valid/duplicate/invalid mobile/invalid PIN; login correct/wrong PIN/lock after 3/unlock by parent; add money valid/zero/negative/over limit/over wallet cap; transfer valid/not-my-child/insufficient balance/over limit/**rollback when credit fails (both balances unchanged, txn ROLLED_BACK)**; spend valid/over cap blocked/exactly at cap/over per-txn limit/insufficient balance; monthly cap ignores last month's spending; low-balance alert fires once and re-arms after top-up; 80% and 100% alerts fire once; request create/approve/reject/approve-twice/approve-other-parent's-child/approve with insufficient parent balance (request stays PENDING); mini statement returns last 5 newest first; history filters; monthly report totals; persistence save → load round trip keeps balances, ledger, requests and ID counters; corrupt file handled; validator edge cases (amount with 3 decimals, name with digits, mobile starting with 5).
- `docs/TEST_CASES.md`: a table for the report — Test ID | Module | Description | Input | Expected Output | Actual Output | Pass/Fail — split into **Valid inputs** and **Invalid inputs** sections, matching the TestRunner tests, plus manual UI tests (bad menu input, letters in amount field, etc.).

## 7. CROSS-CHECK PROTOCOL (MANDATORY after EVERY file you write or edit)

After writing or changing **each file**, before moving on:
1. **Compile the whole project:** `javac -d out -sourcepath src $(find src -name "*.java")` (use the Windows equivalent if on Windows, or the build script). If it doesn't compile, fix it before writing anything else.
2. **Re-read the file you just wrote** and check it against this prompt's spec, line by line. Explicitly confirm: (a) every field/method from the spec is present, (b) every input is validated, (c) every exception is thrown where it should be and caught where it should be, (d) no path can create or destroy money (debits and credits always balance or roll back), (e) no hard-coded limits outside `Limits`, (f) comments and Javadoc present, (g) nothing unused or duplicated.
3. **Run the relevant tests** (once TestRunner exists) and the full suite at the end of each phase.
4. Print a short **"✅ Cross-check: <file>"** block listing what you verified and anything you fixed.

At the end of **each phase**, also:
- Run the full TestRunner and paste the summary.
- Do a quick manual run of the app with piped input (e.g., `printf "..." | java -cp out app.Main`) that exercises the phase's features, including at least 2 invalid inputs, and show the output.
- Re-check the whole phase against Sections 2–6 and list anything missing. Fix it before stopping.
- Commit to git with a clear message (`git init` in Phase 1 if no repo exists; add `out/` and `data/` to `.gitignore`).

Never claim something works without having compiled and run it. If something in this prompt is contradictory or impossible, stop and ask instead of guessing.

## 8. PHASES (STOP after each one and wait for my "go ahead")

- **Phase 0 — Plan only, no code.** Check `java -version` and `javac -version` (must be 17+; if not, tell me how to install it). List the available skills and your skill plan (Section 10). Restate the project in your own words, list every file you'll create with a one-line purpose, show the class diagram (Mermaid + plain-text version), list any doubts or improvements you'd suggest, and ask me for the **app name** (use it everywhere afterwards). Also suggest which team member (A = Accounts & Auth, B = Transactions & Requests, C = History, Notifications, Reports, Persistence & UI) owns each file. **STOP.**
- **Phase 1 — Foundation:** folder structure, build/run/test scripts, `.gitignore`, `Limits`, `MoneyUtil`, `Validator`, `IdGenerator`, all enums, all exceptions, all model classes. **STOP.**
- **Phase 2 — Data & Auth:** `DataStore`, `NotificationService`, `AuthService` (register, add child, login, lock/unlock, change PIN) + their tests. **STOP.**
- **Phase 3 — Money:** `TransactionService` (add money, transfer with rollback, spend with caps, all alert logic) + tests. **STOP.**
- **Phase 4 — Requests & Reports:** `RequestService`, `ReportService` + tests. **STOP.**
- **Phase 5 — Persistence & Demo data:** `PersistenceService`, `DemoDataLoader` + tests. **STOP.**
- **Phase 6 — Console UI:** `InputHelper`, `ConsoleUI`, `ParentMenu`, `StudentMenu`, `Main`. Then a full manual walkthrough with piped input covering every menu option and the hidden rollback demo. **STOP.**
- **Phase 7 — Final verification:** full test run (all pass), try to break the app with nasty input (empty lines, huge numbers, letters, negative values, 3-decimal amounts, special characters), fix anything found, final review of every file against this prompt. **STOP.**
- **Phase 8 — Documentation** in `docs/`:
  - `README.md`: what it is, requirements, how to compile/run/test in VS Code and terminal, demo logins.
  - `DESIGN.md`: class diagram, package overview, **a table mapping each OOP concept (encapsulation, inheritance, polymorphism, abstraction, interfaces) and each Collection and exception to the exact file and method where it's used**, the paise decision, the rollback design, the "caps computed from ledger by month" design, team ownership of files.
  - `TEST_CASES.md` (see Section 6).
  - `REPORT_DRAFT.md`: problem statement, objectives, features, implementation details, technologies, limitations ("simulated, no real UPI"), future scope (real UPI integration, Android app, SMS alerts, GUI) — written in simple English that the team will edit in their own words.
  - `VIVA_PREP.md`: 30+ likely viva questions with short answers, grouped by team member's module, including: why abstract class vs interface here, why EnumMap, why long paise, checked vs unchecked exceptions, how rollback works, how monthly caps reset, why Serializable, what happens if the save file is corrupt, how PIN lock works.
  - `SCREENSHOTS_CHECKLIST.md`: the exact screens to capture for the report (registration, login, wrong PIN/lock, add money, transfer, rollback demo, blocked spend, low-balance notification, request approve/reject, monthly report, history filter, test runner summary).
  **STOP.**

## 9. TEACHING MODE (very important — we must be able to defend every line in the viva)

At the end of every phase, give a **plain-English explanation** for the team:
- What each new class does, and **why** it's designed that way.
- Which Java concept it shows (OOP pillar, Collection, exception, etc.) and where exactly.
- One "what would break if we did it differently?" example.
- **3 quick quiz questions** about that phase (answers hidden at the bottom), so we can check our understanding before saying "go ahead".

Keep explanations short and simple, like explaining to a smart first-year student. Avoid jargon unless you define it.

## 10. SKILLS TO USE (planning, building, cross-checking, optimizing)

Use the skills installed in this Claude Code setup at the right moments. If a skill named below is not installed, say so and carry on with the closest available one; never stop the project because a skill is missing. Names may differ slightly between setups; match by purpose. Use each skill only in the phase where it adds value, not all at once, to save tokens.

| Purpose | Skills to look for | When |
|---|---|---|
| Full team review (10x team) | the `10x-team` skill and its role skills (`cto`, `senior-engineer`, `sde`, `qa-engineer`, `security-engineer`, `engineering-manager`) | Phase 7 (final review) |
| Lean code + lower token use (Ponytail) | `ponytail` and `/ponytail-review` | Keep it on for Phases 5–7 and run `/ponytail-review` at the end of Phase 7. Ponytail decides HOW code is written, never WHAT gets built: it must not cut any feature, validation, exception, test, Javadoc, comment, doc or teaching explanation required by this prompt. If ponytail and this prompt disagree, this prompt wins. |
| Clean, minimal coding (Karpathy-style) | `anthropic-skills:surgical-coding`, `superpowers:executing-plans`, `mattpocock-skills:implement` | Phases 5–6 |
| Backend / business logic quality | `sde`, `senior-engineer`, `engineering:architecture` | Phase 5 |
| Test-first and test strategy | `superpowers:test-driven-development`, `mattpocock-skills:tdd`, `engineering:testing-strategy`, `qa-engineer` | Phase 5 and Phase 7 |
| Cross-checking code | `superpowers:verification-before-completion`, `engineering:code-review`, `mattpocock-skills:code-review`, `superpowers:requesting-code-review` | After every file (on top of Section 7) and at the end of each phase |
| Debugging | `superpowers:systematic-debugging`, `engineering:debug`, `mattpocock-skills:diagnosing-bugs` | Whenever a compile error, failing test or wrong output appears; find the root cause |
| Optimization and cleanup | `engineering:tech-debt`, `staff-engineer` | Phase 7. Never trade readability for cleverness. |
| Security sanity check | `security-engineer` | Phase 7: PIN handling, lock logic, input validation, save-file handling |
| Docs and report | `engineering:documentation`, `mattpocock-skills:writing-for-agents` | Phase 8 |
| Front-end / UI design skills | Do NOT use them to add a GUI. Console-only. Use only to make console menus, tables and progress bars clean. | Phase 6 (optional) |

At the end of each phase, add one line to your phase summary: "Skills used this phase: …" and what each one changed or caught.
