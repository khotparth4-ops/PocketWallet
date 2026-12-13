# Screenshots Checklist (for the report)

## Console app (screenshots 1–25)

**Setup:** delete `data/wallet_data.ser` (if present), run `run.bat` (or `./run.sh`) and answer `y` to load demo data. Maximise the terminal and use a readable font size. Capture the whole screen section, including the header line with name, role, balance and unread count.

Demo logins: parent **9876543210 / 1234**, Aarav **9123456780 / 1357**, Diya **9123456781 / 2468**.

| # | Screen | How to get there | What must be visible |
|---|---|---|---|
| 1 | Demo data loaded | First start, answer `y` | "Demo logins" list and the main menu |
| 2 | Registration | Main menu `1`, a new name, mobile and PIN | "Registered! Log in with mobile …" |
| 3 | Registration with invalid input | `1`, name `Rahul 2` (or mobile `5876543210`) | The friendly error message |
| 4 | Login | `2`, parent mobile and PIN | "Welcome, Mr Sharma! You have 4 unread notification(s)." and the parent menu |
| 5 | Wrong PIN and lock | `2`, Aarav's mobile, PIN `0000` three times | "2 attempt(s) left", "1 attempt(s) left", "Account is now locked. Ask your parent to unlock it." |
| 6 | Parent unlocks child | Log in as parent, option `12`, choose Aarav | "Aarav Sharma's account is unlocked." (the ACCOUNT_LOCKED notification is in option 9) |
| 7 | Add money | Parent option `2`, `5000` | "Added ₹5,000.00. New balance: …" |
| 8 | Add money over limit | Parent option `2`, `60000` | "Amount is above the limit of ₹50,000.00 per transaction." |
| 9 | View my children | Parent option `4` | Balances, caps, and the warning "no MISC cap set" for Diya |
| 10 | Transfer (pocket money) | Parent option `5`, Diya, `500`, note | "Sent ₹500.00 to Diya Sharma." |
| 11 | **Rollback demo** | Parent types `99`, then option `5`, Aarav, `100` | "[DEMO] … ON", then "Transfer failed and was reversed … balance is unchanged" |
| 12 | Rollback in history | Parent option `13`, `n` | Top row: `TRANSFER_TO_CHILD … ROLLED_BACK`; balance unchanged in the header. (Type `99` again to switch the demo off) |
| 13 | Parent notifications | Parent option `9` | LOW_BALANCE (Diya), CATEGORY_NEAR_LIMIT (Aarav FOOD 81%), SPEND_BLOCKED, REQUEST_RECEIVED with [NEW] markers |
| 14 | Approve request + cap raise | Parent option `8`, `REQ0001`, `1`, `y` | "Approved. ₹500.00 sent…" and "FOOD cap raised for this month only" |
| 15 | Reject request | As Diya: option `3` (any request). As parent: option `8`, the new ID, `2`, a reason | "Request rejected." Then as Diya option `4` shows REJECTED + parent's remark |
| 16 | Student dashboard | Log in as Aarav, option `1` | Table with spent / cap / remaining and progress bars `[#######---]` |
| 17 | **Blocked spend** | Aarav option `2`, FOOD, `Cafe`, `2000` | "Blocked: this crosses your FOOD limit for this month. Remaining allowance: …" |
| 18 | Successful spend | Aarav option `2`, TRAVEL, `Metro`, `50` | "Paid ₹50.00 at Metro. Balance left: …" |
| 19 | Invalid amount input | Aarav option `2`, any category, amount `12.345` then `abc` | Re-prompt messages, no crash |
| 20 | Mini statement | Aarav option `5` | Last 5 transactions, newest first |
| 21 | **History filter** | Parent option `10`, Aarav, `y`, type `3` (SPEND), category `0`, status `2` (FAILED), blank dates | Only the blocked FAILED spends |
| 22 | **Monthly report** | Parent option `11`, Aarav, Enter (this month) | Aligned table with caps, remaining, % bars, total spent/received, blocked count |
| 23 | Restart keeps data | Exit with `0`, run again, log in | Same balances; no demo question |
| 24 | Corrupt save file | Exit, open `data/wallet_data.ser` in Notepad, type some text and save, run again | "[!] The save file was damaged … renamed to wallet_data.corrupt.…" |
| 25 | **Test runner summary** | Run `test.bat` | PASS lines and `TOTAL: 152   PASSED: 152   FAILED: 0` |

Tip: take screenshot 24 last (it resets the data), or copy `data/wallet_data.ser` somewhere safe first.

## Desktop app (screenshots 26–32)

**Setup:** close the console app, delete `data/wallet_data.ser`, double-click `gui.bat`, and click **Yes** to load demo data. Keep the window at its normal size (1100×720). On Windows, **Alt + Print Screen** copies only the active window.

| # | Screen | How to get there | What must be visible |
|---|---|---|---|
| 26 | Login | the first window after the demo question | Night panel with the logo, the drawn wallet and "Pocket money, managed together"; the login card and demo logins |
| 27 | Parent home | log in as the parent | Balance card with the three stats, the Move money form, "Waiting for you" with Aarav's request; scroll down for the children's note rows and Recent activity |
| 28 | Raise limit | Approve Aarav's request | The window "Raise Aarav Sharma's food limit too?" with both buttons |
| 29 | Rollback demo | Requests & controls → switch On; then Home → Send ₹500 to Aarav | Red toast "Transfer failed and was reversed…" and the struck-through Rolled back row (switch it Off afterwards) |
| 30 | Report | Reports (or "View report" on Aarav's card) | Headline "Aarav has spent … mostly on food", KPIs, note rows, table, bar chart, history table (scroll down) |
| 31 | Blocked payment | log out, log in as Aarav, Pay: Food, 2000, Cafe | Red message "Blocked: this crosses your FOOD limit…" under the form |
| 32 | Alerts | log in as the parent, open Alerts | Unread alerts highlighted with the blue bar, and "Mark all as read" |

## Merged version: new screens

| # | Screenshot | How to get it | What must be visible |
|---|---|---|---|
| 33 | **Landing page** | Start `gui.bat` | Headline, banknote with the guilloche pattern, three steps |
| 34 | **Create a family account** | Landing page, "Create a family account" | Name, mobile, PIN, confirm PIN |
| 35 | **Family screen** | Parent, sidebar "Family" | Add-child form, children with Rename / Remove |
| 36 | **Paying by UPI ID** | Aarav, Pay by "UPI ID", canteen@okaxis, ₹50 | Toast with the receipt number |
| 37 | **Receipt with a private note** | Click the new row, write a note, "Save note" | Receipt text with "Your note" |

