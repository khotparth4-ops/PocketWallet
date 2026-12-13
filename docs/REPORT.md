# Pocket Wallet – A Parent-Funded Digital Wallet for College Students

**Course:** Java CA-2 Mini Project
**Topic from the list:** Digital Wallet Application – add money, transfer money, check wallet balance and maintain transaction history
**Team members:** [Member A], [Member B], [Member C]

---

## 1. Problem Statement

Most of us in college do not earn yet. Our parents pay for our travel, food and other small expenses, usually by sending money over UPI whenever we ask. This works, but it has a few problems. Parents cannot easily see where the money goes. Students sometimes spend too much early in the month and run short later. And when we need extra money, there is no proper way to ask for it with a reason and get a clear yes or no.

So for our wallet project we picked this angle: a wallet where the parent funds the child's wallet, sets spending limits, and gets told when something important happens. The student still has their own wallet and spends from it, but within the limits the parent has set.

The app is a simulation. There is no real bank, UPI, SMS or push notification involved. The idea came from NPCI's UPI Circle feature, where one person can give someone else limited payment access, and the limits we used are loosely based on RBI's rules for prepaid wallets. They are not the actual legal limits.

## 2. Objectives

1. Build the basic wallet operations from the topic: add money, transfer money, check the balance and keep a transaction history.
2. Let a parent control spending with a monthly limit (cap) for each spending category and a low-balance alert for each child.
3. Make sure money is never lost or created by mistake, even when a transfer fails halfway.
4. Use OOP concepts, Collections and Exception Handling properly, not just for the sake of it.
5. Save all data to a file so nothing is lost when the program is closed.
6. Test the app with both valid and invalid inputs.

## 3. Features

### Parent side
- Register with name, mobile number and a 4-digit PIN, and log in with mobile and PIN.
- Add money to their own wallet "from the bank" (simulated).
- Create accounts for their children (up to 5).
- Send pocket money to a child, with an optional note.
- Set a monthly cap for each category (TRAVEL, FOOD, MISC) for each child.
- Set a low-balance alert level for each child.
- See money requests from children and approve or reject them. When approving, the parent can also raise that category's cap by the same amount for the current month only.
- Read notifications.
- See a child's transaction history (with filters), a monthly report for a child, and their own history.
- Unlock a child's account if it got locked.
- Rename a child, or remove a child's account. Removing sends the child's whole balance back to the parent and keeps the old history, shown as "Name (removed)". Both ask for the parent's PIN again.
- Change PIN.

### Student side
- See the balance and how much of each category's cap has been used this month, with a small text progress bar like `[#####-----] 50%`.
- Spend money in a category at a shop, or pay by mobile number, UPI ID or bank account + IFSC (we only check the format; nothing real is contacted). If the payment would cross the monthly cap, it is blocked.
- Request money from the parent with an amount, category and reason.
- See all their requests and whether they were approved or rejected (with the parent's remark).
- Mini statement (last 5 transactions), full history with filters, and notifications.
- Change PIN.

### For everyone
- Every transaction has a receipt number like `PW-20261207-TXN0012`. The receipt can be opened again, searched by its number, and saved as a text file.
- Each person can write their own private note on a transaction. Nobody else can see it, not even the parent.

### Automatic notifications
The parent is notified when:
- a child's balance falls below the alert level;
- a child reaches 80% of a category cap;
- a child reaches 100% of a category cap;
- a child's spend is blocked;
- a child sends a money request;
- a child's account gets locked.

The student is notified when money arrives, when a request is approved or rejected, when their own account gets locked, and when their parent renames them.

## 4. System Design

We split the code into six packages:

| Package | What it contains |
|---|---|
| `model` | The data classes: `User`, `Parent`, `Student`, `Wallet`, `Transaction`, `MoneyRequest`, `Notification`, the `Notifiable` interface and the enums (`Category`, `TransactionType`, `TransactionStatus`, `RequestStatus`, `NotificationType`) |
| `service` | All the rules: `AuthService`, `TransactionService`, `RequestService`, `NotificationService`, `ReportService` (with `MonthlyReport`), `PersistenceService`, `DemoDataLoader`, and `DataStore`, which holds all the data |
| `app` | The console screens: `Main`, `ConsoleUI`, `ParentMenu`, `StudentMenu`, `InputHelper` |
| `exception` | `WalletException` and 15 more specific exceptions |
| `config` | `Limits` (every limit in one place) and `AppInfo` (the app name) |
| `util` | `MoneyUtil`, `Validator`, `IdGenerator` |

The menus only read what the user types, call one service method and print the result. All the rules are in the service classes, so a rule is written once, and the menus, the demo data and the tests all use the same rules.

Simple class diagram:

```
                 <<interface>> Notifiable
                          ^  (implements)
                 <<abstract>> User ---- has a ----> Wallet
                    |    has an inbox: List<Notification>
          +---------+---------+
          |                   |
        Parent             Student
     (childIds)     (caps, alert level, alerts sent)

DataStore (saved to file) holds:
   users by ID, mobile -> user ID, ledger (List<Transaction>),
   money requests by ID, IdGenerator counters

Services:  AuthService   TransactionService <-- RequestService
           NotificationService   ReportService -> MonthlyReport
           PersistenceService   DemoDataLoader

Screens:   Main -> ConsoleUI -> ParentMenu / StudentMenu  (all input through InputHelper)
```

## 5. Implementation Details

### 5.1 OOP concepts

**Encapsulation.**
- In `Wallet`, the balance is private and there is no setter. The only way to change it is `credit()` or `debit()`, and both check the rules (no negative amounts, no going below zero, no going above ₹2,00,000).
- In `User`, the PIN is stored only as a hash in a private field, and the inbox is given out as a read-only list.
- `Transaction` has only final fields and no setters, so once a transaction is recorded nobody can change it.

**Inheritance.** `Parent` and `Student` both extend `User`. The PIN check, account lock, inbox and wallet are written once in `User`. `Parent` adds the list of children; `Student` adds caps and alert settings.

**Abstraction.** `User` is an abstract class with an abstract method `getRole()`. We never create a plain `User`, only a `Parent` or a `Student`. We chose an abstract class instead of an interface because `User` needs real fields and shared code, which an interface cannot have.

**Polymorphism.**
- `getRole()` returns "PARENT" in `Parent` and "STUDENT" in `Student`. `ConsoleUI` uses it after login to open the right menu.
- `canAutoUnlock()` returns false in `User` and is overridden in `Parent` to return true. So a locked parent unlocks by itself after 30 minutes, but a locked student stays locked until the parent unlocks them.

**Interface.** `Notifiable` has three methods: `addNotification()`, `getUnreadNotifications()` and `markAllRead()`. `User` implements it, and `NotificationService` works with `Notifiable` instead of `User`, because sending a notification only needs those three things.

### 5.2 Collections

| Collection | Where | Why we used it |
|---|---|---|
| `LinkedHashMap<String, User>` | users by ID in `DataStore` | Quick lookup by ID, and it keeps the order users were added |
| `HashMap<String, String>` | mobile number → user ID | Login by mobile is one lookup, and checking for a duplicate mobile is one `containsKey` |
| `ArrayList<Transaction>` | the ledger in `DataStore` | History has to stay in order, and we only ever add to the end |
| `LinkedHashMap<String, MoneyRequest>` | requests by ID | Find a request by its ID; listing keeps the order they were made |
| `EnumMap<Category, Long>` | caps in `Student`, totals in `MonthlyReport` | The keys are a fixed enum. It is faster than a HashMap and always goes TRAVEL, FOOD, MISC in order |
| `HashSet<String>` | alerts already sent, in `Student` | Fast check of "was this alert already sent?" with no duplicates |
| `HashMap<String, Long>` | one-month cap raises, in `Student` | Key like `FOOD-2026-12`, so a raise only counts in that month |
| `ArrayList` | each user's inbox, each parent's list of child IDs | Ordered lists |
| `Comparator` | `ReportService` | Sorts history newest first, using the transaction ID when two have the same time |

### 5.3 Exception handling

- We made our own checked exception `WalletException` and 15 exceptions that extend it, for example `InsufficientBalanceException`, `CategoryLimitExceededException`, `AccountLockedException`, `InvalidPinException`, `DuplicateUserException` and `TransactionFailedException`. Each one carries a message written for the user.
- We made `WalletException` checked so the compiler forces us to handle these cases. A wrong PIN or a blocked spend is something the user should always be told about.
- The menus catch `WalletException` and print the message.
- We also handle Java's own exceptions:
  - `NumberFormatException` when someone types letters where a number is expected;
  - `DateTimeParseException` for wrong dates;
  - `IOException` and `ClassNotFoundException` when reading the save file.
- When the input ends suddenly, `Main` prints "Input ended." and still saves. `Main` also has a last safety net for any unexpected error, so the user never sees a stack trace.
- We used `finally` in two places:
  - In `TransactionService.transfer()`, so every transfer attempt is written to the ledger exactly once, whether it worked or not.
  - In `Main`, so the data is always saved when the program ends.

### 5.4 Money stored in paise

We store money as whole paise in a `long` (₹1 = 100 paise), not as rupees in a `double`. A `double` cannot store most decimal numbers exactly. For example, `0.1 + 0.2` gives `0.30000000000000004`, and over many transactions these small errors would make balances wrong. With whole paise every calculation is exact.

`MoneyUtil` converts only at the edges: what the user types ("250.50") becomes 25050 paise, and 25050 paise is shown as "₹250.50". Amounts with more than 2 decimal places are rejected.

### 5.5 Transfer with rollback

Sending money from parent to child has to be all-or-nothing. `TransactionService.transfer()` does it in steps:

1. Check that the child belongs to this parent and that the amount is within the limits.
2. Take the money from the parent's wallet.
3. Add the money to the child's wallet.
4. If step 3 fails for any reason, put the money back in the parent's wallet, record the transaction as `ROLLED_BACK` with the reason, and show the user that the transfer was reversed.

So the money is either in both places correctly or back where it started. It can never disappear. To show this in the demo, there is a hidden option `99` in the parent menu. It makes step 3 fail on purpose so we can show the rollback live. It turns itself off when the parent logs out. Approving a money request uses the same transfer method, and the request is only marked approved if the transfer actually worked.

### 5.6 Monthly caps calculated from the ledger

We do not keep a "spent this month" counter that has to be reset. When a student tries to spend, `DataStore.getSpent()` adds up that student's successful spends in that category from the ledger, counting only transactions in the current month. If what was already spent plus the new amount would go over the cap, the spend is blocked, recorded as `FAILED`, and the parent gets a notification.

Because the month is part of the calculation, the caps start fresh every month without any reset code. Spending exactly up to the cap is allowed. If no cap is set for a category, that category has no monthly limit (only the ₹5,000 per-spend limit applies), and the parent sees a warning in "View my children" and in the monthly report.

To avoid sending the same alert again and again, we remember which alerts were sent:
- The low-balance alert has a flag that resets only when the balance goes back up.
- The 80% and 100% alerts are stored with keys like `FOOD-2026-12-80`, so they are sent once per category per month.

### 5.7 Saving to a file

All the data lives in one `DataStore` object, which implements `Serializable`. `PersistenceService` saves that one object to `data/wallet_data.ser` using `ObjectOutputStream` inside try-with-resources. Since the object holds everything (users, wallets, inboxes, ledger, requests and the ID counters), saving it saves the whole app.

- **When it saves:** after every menu action and when the program closes.
- **Safe writing:** it writes to a temporary file first and then replaces the old file, so a crash in the middle of saving cannot leave a half-written file.
- **Missing file:** this is the first run, so the app asks whether to load demo data.
- **Damaged file:** it is renamed to `wallet_data.corrupt.<date-time>`, the user is warned, and the app starts fresh.
- **Locked file:** if the file cannot be read or renamed (for example another program has it open), the app stops without saving so it does not overwrite the real data.
- **Only our classes:** a filter allows only our own classes and basic Java classes to be read back from the file.

The ID counters (like TXN0001, REQ0001) are inside `DataStore` as a normal field, not a static one. Java does not save static fields, so static counters would start again from 1 after a restart and create duplicate IDs.

### 5.8 Limits used

| Limit | Value |
|---|---|
| Add money per transaction | ₹50,000 |
| Maximum wallet balance | ₹2,00,000 |
| Transfer to a child per transaction (also the maximum for a request) | ₹15,000 |
| Student spend per transaction | ₹5,000 |
| Minimum amount | ₹1 |
| Wrong PIN attempts before lock | 3 |
| "Near limit" alert | 80% of a cap |
| Mini statement | last 5 transactions |
| Children per parent | 5 |
| Parent auto-unlock | 30 minutes |

All of these are in `config/Limits.java` and nowhere else.

### 5.9 Multithreading: saving in the background

In the desktop app, saving happens on a second thread so the window never waits for the disk. After every action the JavaFX thread turns all the data into bytes in memory (`PersistenceService.snapshot`) and hands them to `AutoSaver` with `requestSave`. The `autosave` thread waits with `wait()` until there are bytes, then writes them to the file. The two threads share only two fields, and every access to them is `synchronized`; `requestSave` wakes the thread with `notifyAll()`. When the window closes, we save once more and `join()` the thread, so the last change is always written. We copy the data on the JavaFX thread first because that is the thread that changes it, so the copy is always complete; the background thread only ever touches its own bytes. If several saves are asked for while one is writing, only the newest is kept.

### 5.10 Graphical user interface

Our teacher asked us to give the project a proper desktop window, so we added a **JavaFX** front end next to the console menus. We didn't copy any rules into it. Every screen only reads what the user typed, calls the same service methods as the console app, and shows the result. Both front ends use the same save file, so you can close one, open the other and see the same data. You can't run both at once: the second one refuses to start, so they can't overwrite each other's data.

After logging in, a parent sees their balance, a form to send pocket money or top up, the requests waiting for them, one card per child, and the family's recent activity. A student sees their balance, a pay form and their limits. The app opens on a landing page, where a new parent can create a family account. The other screens are:
- **Family:** add a child, rename a child or remove a child's account.
- **Receipts:** clicking any transaction opens its receipt and the user's private note; there is a "Find receipt" box at the top of every screen.
- **Reports:** a sentence that sums up the month (for example "Aarav has spent ₹2,870.00 this month, mostly on food"), a bar chart of spending against the limit, and the full history in a table with filters.
- **Requests & controls:** limits, the low-balance alert, unlocking a child, and the rollback demo switch.
- **Ask for money** and **Alerts**.

The balance card is designed like a banknote: dark ink blue, the wallet number printed like a serial number, and a **guilloche** pattern (the fine line pattern on real notes) drawn by `Guilloche` from a hypotrochoid curve. The part we like most is the **note row**. Each spending limit is drawn as ten small notes in the colour of a real rupee note (₹50 blue for travel, ₹200 yellow for food, ₹100 lavender for misc). The filled notes show how much is left this month, so a child can see at a glance that only two notes of food money remain. The number of notes is worked out in `MonthlyReport.notesLeft()` and tested like any other rule.

We built every screen in Java code (no FXML) so we can explain each line. Each screen *extends* a JavaFX layout class, buttons use lambdas as event handlers, and all colours and sizes are in one stylesheet, `theme.css`. Errors never show a stack trace: the user gets the same plain message as in the console, under the form and in a small red pop-up at the bottom of the window.

## 6. Testing

We wrote our own small test program, `test/TestRunner.java` (plus `test/MergedFeatureTests.java` for the newest features), because the project had to use only core Java (no JUnit).
- It has its own `assertEquals`, `assertTrue` and `assertThrows` methods.
- It prints PASS or FAIL for each test and a total at the end.
- It exits with code 1 if any test fails.
- Every test starts with fresh data in memory, and the file tests use temporary folders that are deleted at the end, so the real save file is never touched.

**Result: 152 automated tests, 152 passed, 0 failed.** That's 118 from the console phases, plus 11 for the methods the desktop app needed (amounts with commas, the note-row count, the report headline, money left in limits, and the family activity list), plus 2 for the stronger PIN hashing, plus 21 for receipts, private notes, renaming and removing a child, paying by UPI / mobile / bank, the background saver thread and loading older save files.

Some examples of **valid** inputs we tested:
- "250.50" converts to 25050 paise.
- A parent adds ₹10,000 and the balance becomes ₹10,000.
- Transferring ₹3,000 from ₹10,000 leaves the parent with ₹7,000 and the child with ₹3,000.
- Spending exactly up to a ₹1,000 cap is allowed.
- Last month's spending does not count against this month's cap.
- An approved request moves the money and is marked APPROVED.
- Saving and loading keeps all balances, transactions, requests and ID counters.

Some examples of **invalid** inputs we tested:
- an amount with 3 decimals ("10.555");
- a name with digits ("Aarav2");
- a mobile starting with 5;
- PIN "1111";
- adding ₹50,000.01;
- spending over the cap (blocked, and the parent is notified);
- spending more than the balance;
- approving the same request twice;
- another parent trying to approve our child's request;
- a damaged save file;
- the 3rd wrong PIN locking the account.

The rollback test turns on the simulated failure and checks that both balances stay the same and the transaction is marked `ROLLED_BACK`.

We also did 25 manual tests on the actual menus with bad input:
- letters and empty lines at menu choices;
- very large numbers;
- negative amounts;
- "1e3", "₹100" and "1,000" as amounts;
- impossible dates like 32-01-2026;
- special characters;
- a corrupt save file;
- input stopping in the middle.

The app never crashed and always showed a clear message.

For the desktop app we went through every screen as the parent and as each child:
- sending money and topping up;
- hitting a limit;
- approving with and without raising the limit, and saying no;
- the rollback demo;
- setting a limit and a low-balance alert;
- marking alerts as read;
- three wrong PINs;
- logging out and back in, and restarting to check the data was saved;
- starting a second copy, and a damaged save file;
- typing letters, `-5`, `100.555`, `99999999999` and `1,5` as amounts.

While testing we found that our first version read `1,5` as ₹15, when someone used to a decimal comma would mean ₹1.50. We changed the rule so commas must group digits properly (`1,000` and `1,00,000` still work).

The full list of tests with input, expected output and result is in `TEST_CASES.md`.

## 7. Screenshots

[Screenshot 1: Demo data loaded, showing the demo logins and main menu]
[Screenshot 2: Registering a new parent]
[Screenshot 3: Registration with invalid input and the error message]
[Screenshot 4: Parent login with the welcome message and parent menu]
[Screenshot 5: Wrong PIN three times and the account getting locked]
[Screenshot 6: Parent unlocking the child's account]
[Screenshot 7: Adding money from the bank]
[Screenshot 8: Adding money above the ₹50,000 limit]
[Screenshot 9: View my children, with the "no MISC cap set" warning]
[Screenshot 10: Sending pocket money to a child]
[Screenshot 11: Rollback demo using hidden option 99]
[Screenshot 12: The ROLLED_BACK entry in the parent's history]
[Screenshot 13: Parent notifications]
[Screenshot 14: Approving a request and raising the cap for this month]
[Screenshot 15: Rejecting a request and the student seeing the remark]
[Screenshot 16: Student dashboard with category usage and progress bars]
[Screenshot 17: A spend blocked by the FOOD cap]
[Screenshot 18: A successful spend]
[Screenshot 19: Invalid amount input being re-asked]
[Screenshot 20: Mini statement]
[Screenshot 21: History filtered to failed spends]
[Screenshot 22: Monthly report for a child]
[Screenshot 23: Data still there after restarting the app]
[Screenshot 24: Damaged save file being detected and renamed]
[Screenshot 25: Test runner showing 152 passed]
[Screenshot 26: Desktop app login screen]
[Screenshot 27: Parent home with balance card, requests and note rows]
[Screenshot 28: "Raise Aarav's food limit too?" after approving]
[Screenshot 29: Rollback demo with the red message and the struck-through amount]
[Screenshot 30: Report with headline, bar chart and history table]
[Screenshot 31: Student home with a payment blocked by the food limit]
[Screenshot 32: Alerts with unread ones highlighted]
[Screenshot 33: Landing page]
[Screenshot 34: Creating a family account]
[Screenshot 35: Family screen: adding, renaming and removing a child]
[Screenshot 36: Paying by UPI ID]
[Screenshot 37: Receipt with a private note]

## 8. Technologies Used

- **Java** (JDK 17 or newer; we tested on JDK 25), using only the standard library: `java.util`, `java.time`, `java.io`, `java.nio.file`, and threads (`Thread`, `synchronized`, `wait` / `notifyAll`)
- **Console** (text menus) and **JavaFX 25** (a desktop window, through BellSoft Liberica Full JDK 25) for the interface
- **CSS** (JavaFX's version) for the desktop app's look
- **Java serialization** for saving data to a file
- **VS Code** with the Extension Pack for Java
- **Git** for version control
- Batch and shell scripts (`run.bat`, `test.bat`, `run.sh`, `test.sh`) to build, run and test

## 9. Limitations

- It is only a simulation. There is no real UPI, bank, SMS or push notification. Notifications are shown inside the app.
- The PIN is visible on screen while typing, because a normal console cannot hide it.
- The PIN is stored as a salted PBKDF2 hash, but a 4-digit PIN has only 10,000 possible values, so someone who copies the save file could still try them all given a few minutes. The save file itself is not encrypted.
- The save file is not encrypted, so someone with access to the computer's files could read or change it.
- The login message says whether a mobile number is registered or not, which tells others which numbers have accounts.
- Only one person can use the app at a time on one computer.
- Paying by UPI, mobile or bank only checks the format of what was typed; it cannot tell whether the account really exists.
- Removing a child cannot be undone (their history stays, but the account and its private notes are gone).
- If a parent raises a cap after the 100% alert was already sent, a second 100% alert is not sent in that month.
- The desktop app needs a JDK with JavaFX built in (Liberica Full JDK), which is an extra download.
- Nobody is logged out automatically if the computer is left unattended.

## 10. Future Scope

- Connecting to real UPI or bank payments through an approved payment provider
- An Android app that reuses the same services as our desktop app
- SMS, email or push notifications
- Strong PIN hashing, fingerprint login, and a database instead of a file
- Charts of spending, savings goals and automatic weekly pocket money
- Paying shops by scanning a QR code

## 11. Conclusion

We built a working digital wallet that covers the topic we were given: adding money, transferring money, checking the balance and keeping a full transaction history. We added parent controls on top of that because it is a real problem for students and parents like ours.

While building it we learned why money should be stored as whole numbers, how to make a transfer safe with rollback, and how calculating limits from the history avoids reset code. We also saw how custom exceptions make error handling clearer, and how saving one object can save a whole app. All 131 of our tests pass, and the app handled every kind of bad input we tried without crashing.

## 12. Work Division

| Member | Area | Files |
|---|---|---|
| [Member A] | Accounts, login and notifications | `User`, `Parent`, `Student`, `Notifiable`, `Notification`, `NotificationType`, `AuthService`, `NotificationService`, `DemoDataLoader`, `Validator`, `IdGenerator`, `AppInfo`, and the account-related exceptions (`InvalidPinException`, `AccountLockedException`, `UserNotFoundException`, `DuplicateUserException`, `ChildLimitExceededException`, `InvalidInputException`, `UnauthorizedActionException`) |
| [Member B] | Money and requests | `Limits`, `MoneyUtil`, `Wallet`, `Transaction`, `MoneyRequest`, `Category`, `TransactionType`, `TransactionStatus`, `RequestStatus`, `TransactionService`, `RequestService`, `WalletException` and the money-related exceptions (`InsufficientBalanceException`, `CategoryLimitExceededException`, `TransactionLimitExceededException`, `WalletLimitExceededException`, `InvalidAmountException`, `TransactionFailedException`, `RequestNotFoundException`, `InvalidRequestStateException`) |
| [Member C] | Reports, saving and screens | `DataStore`, `ReportService`, `MonthlyReport`, `PersistenceService`, `Main`, `ConsoleUI`, `ParentMenu`, `StudentMenu`, `InputHelper`, the test program `TestRunner` and the run/test scripts |

For the desktop app:
- **Member A** built the login, student home, Ask for money and Alerts screens.
- **Member B** built the parent home, Requests & controls, the request card and the raise-limit dialog.
- **Member C** built the app start-up, the theme, the main window, the reports, the note row and the other shared components.

Even though we split the files, each of us went through the whole code so we can explain any part of it.
