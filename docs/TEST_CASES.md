# Pocket Wallet — Test Cases

**Automated:** 152 tests: 131 in `test/TestRunner.java` and 21 in `test/MergedFeatureTests.java` (plain Java, no JUnit; TestRunner runs both). Run `test.bat` / `./test.sh`. Each test prints `PASS`/`FAIL`, a summary is printed at the end, and the exit code is 1 if anything fails. Tests use a fresh in-memory `DataStore` and temporary folders, so they **never touch the real save file**.

**Last run:** `TOTAL: 152   PASSED: 152   FAILED: 0` (JDK 21, Linux, 07-12-2026). The 131 older tests last ran on JDK 25, Windows 11, 05-12-2026; please rerun `test.bat` on Windows before submitting.

**Checking the tests themselves:** for the new features we broke the code on purpose three times (everyone may see every transaction; no rollback when removing a child; the saver drops the last save on shutdown). Each time the matching tests (RCP-02/03 and NOTE-02; FAM-03; AUTO-01/04) failed, then passed again after the code was restored.

Money in the *Input* column is in rupees; the code works in paise (₹1 = 100 paise).
"Actual Output = As expected" means the test asserted exactly the expected output and passed.

## A. Valid inputs

| Test ID | Module | Description | Input | Expected Output | Actual Output | Pass/Fail |
|---|---|---|---|---|---|---|
| MON-01 | MoneyUtil | Text to paise | "250.50" | 25050 | As expected | PASS |
| MON-02 | MoneyUtil | One decimal = tens of paise | "250.5" | 25050 | As expected | PASS |
| MON-03 | MoneyUtil | Spaces trimmed | " 250 " | 25000 | As expected | PASS |
| MON-09 | MoneyUtil | Format with commas | 125050 paise | "₹1,250.50" | As expected | PASS |
| MON-10 | MoneyUtil | Format small amount | 5 paise | "₹0.05" | As expected | PASS |
| MON-11 | MoneyUtil | Amounts with commas | "1,000"; "1,00,000.50" | 100000; 10000050 | As expected | PASS |
| IDG-01 | IdGenerator | IDs count up per prefix | next TXN, TXN, REQ | TXN0001, TXN0002, REQ0001 | As expected | PASS |
| VAL-01 | Validator | Name trimmed | "  Aarav Sharma " | "Aarav Sharma" | As expected | PASS |
| VAL-18 | Validator | Repeated inner spaces collapsed | "Ravi   Kumar" | "Ravi Kumar" | As expected | PASS |
| VAL-04 | Validator | Valid mobile | 9876543210 | Accepted | As expected | PASS |
| VAL-07 | Validator | Valid PIN | 4821 | Accepted | As expected | PASS |
| VAL-12 | Validator | Amount exactly at limit | ₹5,000 (spend limit) | Accepted | As expected | PASS |
| VAL-13 | Validator | Date parsed | "05-12-2026" | 5 Dec 2026 | As expected | PASS |
| WAL-01 | Wallet | Credit then debit | +₹100, −₹25.50 | Balance ₹74.50 | As expected | PASS |
| USR-01 | User | Correct PIN resets wrong attempts | 9999, then 1234 | Login OK, attempts = 0 | As expected | PASS |
| USR-03 | User | Unlock allows login | locked user, unlock() | Correct PIN accepted | As expected | PASS |
| USR-04 | User | Change PIN | old 1234 → new 4821 (and 1234 → 1234) | New PIN works, old fails; same-as-old rejected | As expected | PASS |
| USR-05 | User | Unread notifications | 1 added, markAllRead | 1 unread, then 0; inbox keeps it | As expected | PASS |
| USR-06 | User | PIN hash is salted | two users, both PIN 1234 | different stored hashes; neither is the PIN or its hashCode | As expected | PASS |
| USR-07 | User | Old save-file PIN | stored as `"1234".hashCode()`, no salt | 9999 refused; 1234 accepted and re-hashed with salt; works again after | As expected | PASS |
| STU-01 | Student | Cap not set | no FOOD cap | Effective cap = null (no limit) | As expected | PASS |
| STU-02 | Student | One-month cap raise | FOOD cap ₹2,000, +₹500 for Dec 2026 | Dec ₹2,500; Jan 2027 ₹2,000 | As expected | PASS |
| AUTH-01 | AuthService | Register parent | Mr Sharma, 9876543210, 1234 | Stored, found by mobile, balance ₹0 | As expected | PASS |
| AUTH-04 | AuthService | Add child | Aarav, 9123456780, 1357 | Linked to parent both ways | As expected | PASS |
| AUTH-06 | AuthService | Login | correct / wrong PIN / unknown mobile | User returned / InvalidPin / UserNotFound | As expected | PASS |
| AUTH-08 | AuthService | Parent unlocks child | locked child, unlockChild | Child can log in | As expected | PASS |
| AUTH-10 | AuthService | Parent auto-unlock | locked parent at +29 / +30 min | Still locked / unlocked | As expected | PASS |
| AUTH-11 | AuthService | Fresh counter after auto-unlock | 1 wrong PIN after unlock | "2 attempts left", not locked | As expected | PASS |
| AUTH-13 | AuthService | Change PIN via service | 1234 → 4821 | New PIN works | As expected | PASS |
| AUTH-14 | AuthService | Set caps and threshold | own child FOOD ₹2,000, alert ₹500; cap ₹2,00,000.01; other's child | Set / InvalidAmount / Unauthorized | As expected | PASS |
| NTF-01 | NotificationService | Notification delivered | notify(child, MONEY_RECEIVED) | Unread, right inbox, has ID | As expected | PASS |
| ADD-01 | TransactionService | Add money | ₹10,000 | Balance ₹10,000, SUCCESS entry from BANK | As expected | PASS |
| TRF-01 | TransactionService | Transfer to child | ₹3,000 from ₹10,000 | Parent ₹7,000, child ₹3,000, child notified | As expected | PASS |
| SPD-01 | TransactionService | Valid spend | FOOD ₹150.50 at Canteen, balance ₹2,000 | Balance ₹1,849.50, SUCCESS entry with merchant and category | As expected | PASS |
| SPD-03 | TransactionService | Spend exactly up to cap | TRAVEL cap ₹1,000, spend ₹1,000 | Allowed | As expected | PASS |
| SPD-06 | TransactionService | Cap ignores last month | FOOD cap ₹1,000, ₹1,000 spent last month | This month's ₹1,000 allowed | As expected | PASS |
| SPD-07 | TransactionService | No cap set | MISC spend ₹4,000 | Allowed (only per-txn limit) | As expected | PASS |
| ALR-01 | Alerts | Low balance once, re-arms | threshold ₹500; spend to ₹400, ₹300; top up ₹1,000; spend to ₹300 | 1 alert, then 1 more after top-up | As expected | PASS |
| ALR-02 | Alerts | 80% alert once | cap ₹1,000, spend ₹800 then ₹100 | Exactly 1 NEAR_LIMIT | As expected | PASS |
| ALR-03 | Alerts | 100% alert once | spend straight to 100% | 1 LIMIT_REACHED, no 80% | As expected | PASS |
| REQ-02 | RequestService | Create request | ₹500 FOOD "Canteen this week" | PENDING, parent gets REQUEST_RECEIVED | As expected | PASS |
| REQ-04 | RequestService | Approve | REQ0001 | Money moves, APPROVED, REQUEST_PAYOUT with category, student notified | As expected | PASS |
| REQ-05 | RequestService | Reject | remark "Not this month" | REJECTED with remark, no money moves | As expected | PASS |
| REQ-10 | RequestService | Pending list | mixed requests | Only this parent's PENDING ones | As expected | PASS |
| CAP-01 | RequestService | Approve + raise cap | yes | Cap up this month, spend allowed | As expected | PASS |
| CAP-02 | RequestService | Approve, no raise | no | Money arrives, cap still blocks | As expected | PASS |
| CAP-03 | RequestService | Raise not carried over | next month | Normal cap again | As expected | PASS |
| RPT-01 | ReportService | Mini statement | 7 transactions | Last 5, newest first | As expected | PASS |
| RPT-02 | ReportService | History filters | type / category / status | Only matching entries | As expected | PASS |
| RPT-03 | ReportService | Date range | from–to | Both end days included, others excluded | As expected | PASS |
| RPT-04 | ReportService | Privacy | two families | Never shows other users' entries | As expected | PASS |
| RPT-05 | ReportService | Monthly report totals | spends, transfers, blocked | Correct spent, cap, remaining, %, received, blocked | As expected | PASS |
| RPT-06 | ReportService | Last month's report | report for last month | Ignores this month | As expected | PASS |
| RPT-07 | MonthlyReport | Progress bar | 50% | "[#####-----] 50%" | As expected | PASS |
| RPT-08 | MonthlyReport | Note-row count | full; ₹1 of ₹1,000 left; ₹0 left; no cap | 10; 1; 0; null | As expected | PASS |
| RPT-09 | MonthlyReport | Total left in limits | FOOD ₹700 left, TRAVEL ₹500, MISC no cap | ₹1,200 (no-cap category ignored) | As expected | PASS |
| RPT-10 | ReportService | Family activity | parent + child + another family | 3 entries, newest first, other family excluded | As expected | PASS |
| RPT-11 | ReportService | Family activity size | 6 entries, size 3 | 3 | As expected | PASS |
| RPT-12 | MonthlyReport | Report headline | FOOD ₹300, TRAVEL ₹150 | "Aarav has spent ₹450.00 this month, mostly on food" | As expected | PASS |
| RPT-13 | MonthlyReport | Headline with no spending | this month; March 2026 | "…has not spent anything this month"; "…did not spend anything in March 2026" | As expected | PASS |
| PER-01 | PersistenceService | Save → load round trip | funded child, cap, spend, request | Balances, ledger, requests, inbox, caps equal | As expected | PASS |
| PER-02 | PersistenceService | ID counters survive restart | save after TXN0001 | Next IDs TXN0002, USR0003 | As expected | PASS |
| PER-03 | PersistenceService | Login after load | 9876543210 / 1234 | PARENT; wrong PIN rejected | As expected | PASS |
| PER-04 | PersistenceService | First run | no file | null, no warning | As expected | PASS |
| PER-07 | PersistenceService | Creates folder, replaces save | save twice | Latest data, no .tmp left | As expected | PASS |
| DEMO-01 | DemoDataLoader | Demo logins | 3 demo logins | All work; parent ₹20,000, 2 children | As expected | PASS |
| DEMO-02 | DemoDataLoader | Demo content | — | 1 blocked spend, 1 pending request, 4 parent alerts | As expected | PASS |
| DEMO-03 | DemoDataLoader | No money created | — | Wallets + spent = added | As expected | PASS |
| DEMO-04 | DemoDataLoader | Cap-not-set example | Diya MISC | null | As expected | PASS |

## B. Invalid inputs

| Test ID | Module | Description | Input | Expected Output | Actual Output | Pass/Fail |
|---|---|---|---|---|---|---|
| MON-04 | MoneyUtil | 3 decimals | "10.555" | InvalidAmountException | As expected | PASS |
| MON-05 | MoneyUtil | Letters | "abc" | InvalidAmountException | As expected | PASS |
| MON-06 | MoneyUtil | Negative | "-5" | InvalidAmountException | As expected | PASS |
| MON-07 | MoneyUtil | Empty | "" | InvalidAmountException | As expected | PASS |
| MON-08 | MoneyUtil | Huge number | "12345678901" | InvalidAmountException | As expected | PASS |
| MON-12 | MoneyUtil | Badly placed commas | ",100", "100,", "1,,0", "1,5", "1,00.5" | InvalidAmountException (a decimal comma is never guessed) | As expected | PASS |
| MON-13 | MoneyUtil | Commas past the size limit | "1,000,000,000" | InvalidAmountException | As expected | PASS |
| VAL-02 | Validator | Name with digits | "Aarav2" | InvalidInputException | As expected | PASS |
| VAL-03 | Validator | 1-letter name | "A" | InvalidInputException | As expected | PASS |
| VAL-05 | Validator | Mobile starting with 5 | 5876543210 | InvalidInputException | As expected | PASS |
| VAL-06 | Validator | Short mobile | 98765 | InvalidInputException | As expected | PASS |
| VAL-08 | Validator | Same-digit PIN | 1111 | InvalidInputException | As expected | PASS |
| VAL-09 | Validator | PIN with letter | 12a4 | InvalidInputException | As expected | PASS |
| VAL-10 | Validator | Amount 0 | 0 | InvalidAmountException | As expected | PASS |
| VAL-11 | Validator | Above per-txn limit | ₹5,000.01 spend | TransactionLimitExceededException | As expected | PASS |
| VAL-14 | Validator | Impossible date | "31-02-2026" | InvalidInputException | As expected | PASS |
| VAL-15 | Validator | Start after end | 05-12 → 01-12 | InvalidInputException | As expected | PASS |
| VAL-16 | Validator | Blank / 51-char text | "", 51 chars | InvalidInputException | As expected | PASS |
| VAL-17 | Validator | Cap above wallet max | ₹2,00,000.01 | InvalidAmountException | As expected | PASS |
| VAL-19 | Validator | Control characters | "Books" + ESC code | InvalidInputException | As expected | PASS |
| WAL-02 | Wallet | Debit more than balance | ₹10.01 from ₹10.00 | InsufficientBalance, balance unchanged | As expected | PASS |
| WAL-03 | Wallet | Credit above max | over ₹2,00,000 | WalletLimitExceeded, balance unchanged | As expected | PASS |
| WAL-04 | Wallet | Credit 0 / negative | 0, −1 | InvalidAmountException | As expected | PASS |
| USR-02 | User | Lock after 3 wrong PINs | 0000 ×3, then 1234 | Locked; correct PIN refused | As expected | PASS |
| PAR-01 | Parent | 6th child | addChild ×6 | ChildLimitExceededException | As expected | PASS |
| REQ-01 | MoneyRequest | Resolve twice | approve, approve, reject | InvalidRequestStateException | As expected | PASS |
| AUTH-02 | AuthService | Duplicate mobile | 9876543210 again | DuplicateUserException | As expected | PASS |
| AUTH-03 | AuthService | Invalid mobile / weak PIN | 5876543210 / 1111 | InvalidInputException | As expected | PASS |
| AUTH-05 | AuthService | 6th child not stored | 6th addChild | Exception; mobile not registered | As expected | PASS |
| AUTH-07 | AuthService | Child locks | 0000 ×3 | Locked; child and parent notified once | As expected | PASS |
| AUTH-09 | AuthService | Unlock other's child | other parent | UnauthorizedActionException | As expected | PASS |
| AUTH-12 | AuthService | Student never auto-unlocks | +1 day | Still locked | As expected | PASS |
| ADD-02 | TransactionService | Add 0 / negative | 0, −₹1 | InvalidAmount; FAILED entries recorded | As expected | PASS |
| ADD-03 | TransactionService | Above ₹50,000 | ₹50,000.01 | TransactionLimitExceeded | As expected | PASS |
| ADD-04 | TransactionService | Above wallet max | to over ₹2,00,000 | WalletLimitExceeded, balance unchanged | As expected | PASS |
| TRF-02 | TransactionService | Not my child | other's child | Unauthorized, nothing moves | As expected | PASS |
| TRF-03 | TransactionService | More than parent balance | ₹600 from ₹500 | InsufficientBalance | As expected | PASS |
| TRF-04 | TransactionService | Above ₹15,000 | ₹15,000.01 | TransactionLimitExceeded | As expected | PASS |
| TRF-05 | TransactionService | **Rollback (simulated)** | simulateCreditFailure = true | TransactionFailed; both balances unchanged; ROLLED_BACK | As expected | PASS |
| TRF-06 | TransactionService | **Rollback (real cause)** | child wallet near max | Money back to parent; ROLLED_BACK | As expected | PASS |
| TRF-07 | TransactionService | Note too long | 51 chars | InvalidInput; FAILED entry | As expected | PASS |
| SPD-02 | TransactionService | Over cap | FOOD cap ₹1,000, spent ₹900, spend ₹200 | Blocked, FAILED entry, SPEND_BLOCKED, balance unchanged | As expected | PASS |
| SPD-04 | TransactionService | Above ₹5,000 | ₹5,000.01 | TransactionLimitExceeded | As expected | PASS |
| SPD-05 | TransactionService | More than balance | ₹200 from ₹100 | InsufficientBalance; parent NOT sent SPEND_BLOCKED | As expected | PASS |
| SPD-08 | TransactionService | Cap of 0 | MISC cap ₹0, spend ₹1 | Blocked | As expected | PASS |
| SPD-09 | TransactionService | Blank merchant | "  " | InvalidInput; FAILED entry | As expected | PASS |
| REQ-03 | RequestService | Bad request | ₹0 / blank reason / ₹15,000.01 | Rejected | As expected | PASS |
| REQ-06 | RequestService | Approve twice | approve ×2 | InvalidRequestState; money sent once | As expected | PASS |
| REQ-07 | RequestService | Other parent approves | other parent | UnauthorizedActionException | As expected | PASS |
| REQ-08 | RequestService | Parent balance too low | approve ₹500 with ₹100 | Fails; request stays PENDING | As expected | PASS |
| REQ-09 | RequestService | Unknown ID | REQ9999 | RequestNotFoundException | As expected | PASS |
| CAP-04 | RequestService | Bad cap raise | raise twice / on PENDING / no cap set | All rejected | As expected | PASS |
| PER-05 | PersistenceService | Corrupt file | text "this is not a save file" | Renamed to .corrupt.&lt;time&gt;, warning, fresh start | As expected | PASS |
| PER-06 | PersistenceService | Wrong object in file | a serialized String | Treated as corrupt | As expected | PASS |
| PER-08 | PersistenceService | Tampered deep nesting | 200 nested lists | Refused with warning, no crash | As expected | PASS |
| INP-01 | InputHelper | Bad menu choices | "abc", "15", "", then "99" | Re-prompts; secret 99 accepted only where allowed | As expected | PASS |
| INP-02 | InputHelper | Bad whole numbers | "1.5", "2147483648", then "2" | Re-prompts, returns 2 | As expected | PASS |
| INP-03 | InputHelper | Bad amounts | "10.555", "-5", "abc", then "250.50" | Re-prompts, returns 25050 | As expected | PASS |
| INP-04 | InputHelper | Bad PIN / yes-no / date | "12a4", "maybe", "32-01-2026" | Re-prompts; blank date = no filter | As expected | PASS |
| INP-05 | InputHelper | Input ends | end of input | NoSuchElementException (Main saves, exits) | As expected | PASS |

## C. Manual UI tests (piped input, run in Phases 6 and 7)

| Test ID | Screen | Input | Expected Output | Actual Output | Pass/Fail |
|---|---|---|---|---|---|
| M-01 | Main menu | `abc`, empty line, `2147483648`, `-1`, `1.5` | "Please enter a number from the menu (0 to 2)." each time | As expected | PASS |
| M-02 | Demo question | `maybe`, empty | "Please type y or n." | As expected | PASS |
| M-03 | Register | name `Rahul 2` | "Name can contain only letters and spaces." | As expected | PASS |
| M-04 | Register | mobile `5876543210`, PIN `12a4` | PIN re-prompt, then mobile error | As expected | PASS |
| M-05 | Register | 200-character name | "Name must be 2-40 characters long." | As expected | PASS |
| M-06 | Register | PIN 4826 / confirm 4827 | "The two PINs do not match. Nothing was changed." | As expected | PASS |
| M-07 | Add money | `-500`, `1e3`, `0x10`, `₹100`, `1,5`, `99999999999999999999` | Re-prompts with a format hint / "Amount is too large." (`1,000` is accepted since the desktop phase) | As expected | PASS |
| M-08 | Add money | `0`, `0.01`, `50000.01` | "at least ₹1.00" / "above the limit of ₹50,000.00" | As expected | PASS |
| M-09 | Add money | 5 × ₹50,000 | 5th: "above the maximum balance of ₹200,000.00" | As expected | PASS |
| M-10 | Send money | child `abc` / `9`; ₹16,000 | Re-prompt; "above the limit of ₹15,000.00" | As expected | PASS |
| M-11 | Send money | note with `<script>; DROP TABLE` and Hindi text | Accepted as plain text (no SQL, nothing executed) | As expected | PASS |
| M-12 | Set cap | `-5`, `200001` | "cannot be negative" / "between ₹0.00 and ₹200,000.00" | As expected | PASS |
| M-13 | History filter | from `32-01-2026`; from 05-12 to 01-12 | Date format hint; "Start date must be on or before the end date." | As expected | PASS |
| M-14 | Monthly report | `2026-12`, `13-2026` | "Month must look like 12-2026 (MM-yyyy)." | As expected | PASS |
| M-15 | Parent menu | `15`, `100` | "Please enter a number from the menu (0 to 14)." | As expected | PASS |
| M-16 | Student menu | `99` (secret is parent-only) | Rejected | As expected | PASS |
| M-17 | Spend | blank merchant | "This cannot be empty." | As expected | PASS |
| M-18 | Hidden 99 + transfer | 99, send ₹100 | "Transfer failed and was reversed… balance is unchanged"; ROLLED_BACK in history | As expected | PASS |
| M-19 | Hidden 99 + logout | 99, logout, login, send ₹100 | Transfer succeeds (demo switch reset) | As expected | PASS |
| M-20 | Login lock | wrong PIN ×3 for student | Locked; parent notified; parent unlocks (option 12) | As expected | PASS |
| M-21 | Restart | run again after exit | Data kept; next request ID continues (REQ0003) | As expected | PASS |
| M-22 | Corrupt save | file containing "garbage" | Warning, renamed `.corrupt.<time>`, fresh start | As expected | PASS |
| M-23 | Locked save file | file held open by another program | Clear message, app stops, file untouched | As expected | PASS |
| M-24 | Input ends | input stops mid-prompt | "Input ended." "Data saved. Goodbye!", no stack trace | As expected | PASS |
| M-25 | Request reason | text containing an ESC control code | "Reason cannot contain control characters." | As expected | PASS |

## D. Desktop app (JavaFX) manual tests (Phase G5, 04-12-2026)

Run with the real `PocketWalletApp`, driven step by step and checked on snapshots of the window.

| Test ID | Screen | Input / action | Expected Output | Actual Output | Pass/Fail |
|---|---|---|---|---|---|
| G-01 | Start, no save file | start the app | "Load demo data?" Yes/No window | As expected | PASS |
| G-02 | Start, answer No | No | Info: no accounts, use the console app; empty login screen without demo logins | As expected | PASS |
| G-03 | Login | empty mobile / empty PIN, then Enter | "Enter your mobile number." / "Enter your PIN." (not counted as a wrong PIN) | As expected | PASS |
| G-04 | Login | Aarav, PIN 9999 | "Wrong PIN. 2 attempt(s) left…", PIN field cleared | As expected | PASS |
| G-05 | Login lock | Diya, wrong PIN ×3 | "Wrong PIN 3 times. Account is now locked. Ask your parent to unlock it." | As expected | PASS |
| G-06 | Requests & controls | parent: "Unlock Diya Sharma" (card shown only while locked) | Toast "Diya Sharma's account is unlocked"; card disappears | As expected | PASS |
| G-07 | Parent home: Send | Aarav, "1,000", note "March bus pass" | Toast "Sent ₹1,000.00 to Aarav Sharma"; balances and stats updated | As expected | PASS |
| G-08 | Parent home: Send | "12abc" | Inline + red toast "Enter a number like 250, 1,000 or 250.50…"; typed text kept | As expected | PASS |
| G-09 | Approve with a limit | Approve REQ0001 → "Raise it this month" | Toast "Approved ₹500.00 … Food limit raised for this month."; Answered shows "Limit raised" | As expected | PASS |
| G-10 | Rollback demo | switch On, send ₹500 | Red toast "Transfer failed and was reversed… balance is unchanged"; ROLLED_BACK row struck through | As expected | PASS |
| G-11 | Log out | log out with the demo On | Switch is Off again (flag false) | As expected | PASS |
| G-12 | Student Pay | amounts `1,00.5`, `100.555`, `99999999999`, `-5`; blank "Paid to" | Format / "too large" / "cannot be negative" / "cannot be empty" messages, no crash | As expected | PASS |
| G-13 | Student Pay | Food ₹800 with ₹550 left (demo data) | "Blocked: this crosses your FOOD limit…"; Stopped row; parent alert | As expected | PASS |
| G-14 | Ask for money | empty reason, then "Lab manual" ₹300 | Inline error; then "Asked Mr Sharma for ₹300.00", Waiting pill, parent badge +1 | As expected | PASS |
| G-15 | Alerts | Mark all as read | Highlight removed, badge and bell dot gone | As expected | PASS |
| G-16 | Reports | picker: Diya; Type = Approved request | Headline "Diya has spent ₹1,050.00 this month, mostly on misc"; empty-table message | As expected | PASS |
| G-17 | Restart | close, start again, log in as Aarav | Same balance as before closing; no demo question | As expected | PASS |
| G-18 | Second copy | start while another copy holds the lock | "Pocket Wallet is already running…" window, app closes, data untouched | As expected | PASS |
| G-19 | Damaged save file | file containing "garbage" | Warning window, file renamed `wallet_data.corrupt.<time>`, then the demo question | As expected | PASS |
| G-20 | Small window | resize to 960×640 | Cards in one column, nothing cut off | As expected | PASS |

## D. Merged features and the background saver (`test/MergedFeatureTests.java`)

| Test ID | Module | Description | Input | Expected Output | Actual Output | Pass/Fail |
|---|---|---|---|---|---|---|
| RCP-01 | ReceiptService | Receipt code format, unique | every ledger entry | `PW-<yyyyMMdd>-TXN<nnnn>`, no two alike | As expected | PASS |
| RCP-02 | ReceiptService | Receipt content and who may see it | Aarav's ₹120 canteen spend | Names, ₹120.00, SUCCESS; parent may view; other family gets `UnauthorizedActionException` | As expected | PASS |
| RCP-03 | ReceiptService | Find by code | code in lower case; unknown code; other family | Found; `InvalidInputException`; `InvalidInputException` | As expected | PASS |
| RCP-04 | ReceiptService | Save as text file | temp folder | `receipt-PW-....txt`, UTF-8, contains ₹120.00 | As expected | PASS |
| NOTE-01 | NoteService | Notes are private | child and parent each note the same spend | Each sees only their own; neither appears on the other's receipt | As expected | PASS |
| NOTE-02 | NoteService | Note rules | 101 chars; 100 chars; blank; other family; `TXN9999` | rejected; saved; deleted; `Unauthorized`; `InvalidInput` | As expected | PASS |
| NOTE-03 | Persistence | Notes survive restart | save, load | Same note after load | As expected | PASS |
| FAM-01 | FamilyService | Rename child | wrong PIN; "Aarav Kumar"; same name; "R2D2" | `InvalidPinException`, unchanged; renamed + child told; rejected; rejected | As expected | PASS |
| FAM-02 | FamilyService | Remove child | Aarav with ₹1,500 and a pending request | ₹1,500 back to parent, `CHILD_REMOVED` entry, account gone, request closed, "Aarav (removed)", mobile reusable | As expected | PASS |
| FAM-03 | FamilyService | Remove is all-or-nothing | parent wallet at ₹2,00,000 max, child ₹15,000 | `WalletLimitExceededException`; both balances and the ledger unchanged | As expected | PASS |
| FAM-04 | FamilyService | Wrong family / wrong PIN | other family's child; 3 wrong PINs | `Unauthorized`; 3rd attempt `AccountLockedException`; child not removed | As expected | PASS |
| PAY-01 | TransactionService | Pay by UPI | " Canteen@OkAxis ", ₹200 then ₹200 with ₹300 Food cap | "UPI canteen@okaxis" spend; 2nd blocked by cap | As expected | PASS |
| PAY-02 | TransactionService | Pay by bank | 123456785678 + sbin0001234; bad IFSC; 5-digit account | "Bank XXXX5678 SBIN0001234"; rejected, nothing recorded, balance same | As expected | PASS |
| PAY-03 | TransactionService | Pay by mobile | 9988776655; a Pocket Wallet number; 1234567890 | "Mobile 9988776655"; rejected; rejected | As expected | PASS |
| PAY-04 | TransactionService | Bad UPI IDs | `canteen`, `@okaxis`, `can teen@okaxis`, `canteen@ok1` | all rejected; shop name still works | As expected | PASS |
| AUTO-01 | AutoSaver | Save reaches disk | one request, shutdown | File loads with the right balance; thread stopped | As expected | PASS |
| AUTO-02 | PersistenceService | Snapshot is a frozen copy | snapshot, then spend ₹500 | Written file still shows the old balance | As expected | PASS |
| AUTO-03 | AutoSaver | Many threads at once | 8 threads × 50 requests | No error, 1–400 writes, file loads, thread stopped | As expected | PASS |
| AUTO-04 | AutoSaver | No lost last change | request then shutdown at once | Last change is in the file; later request throws `IllegalStateException` | As expected | PASS |
| AUTO-05 | AutoSaver | Write failure | a file where the data folder should be | `onError` called once, 0 writes, no crash | As expected | PASS |
| OLD-01 | Model | Old save files | new fields set to null (as after loading an old file) | Notes and removed names still work | As expected | PASS |

### Manual checks of the new screens (desktop app, 07-12-2026, OpenJFX 11 on Linux)

| Test ID | Screen | Steps | Expected Output | Actual Output | Pass/Fail |
|---|---|---|---|---|---|
| G-21 | Landing page | start the app | Landing page with the banknote and three steps | As expected | PASS |
| G-22 | Sign-up | "Priya Rao", 9000000011, PIN 2580 twice | Logged in as Priya Rao, toast "Account created…" | As expected | PASS |
| G-23 | Student Pay by UPI | Pay by: UPI ID, canteen@okaxis, ₹50 | Balance −₹50; activity "UPI canteen@okaxis"; toast with receipt number | As expected | PASS |
| G-24 | Receipt dialog | click the new row, type a note, Save note | Receipt shows "Your note"; row shows the note | As expected | PASS |
| G-25 | Console remove child | parent option 16, Diya, y, PIN | "₹950.00 returned"; history shows "Diya Sharma (removed)" | As expected | PASS |

