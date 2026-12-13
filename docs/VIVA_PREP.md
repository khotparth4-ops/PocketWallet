# Viva Preparation — Pocket Wallet

Short answers, grouped by module. **Everyone should know all of them**: the viva is individual and examiners ask across modules. File and method names are given so you can open the code and point.

---

## General (everyone)

**1. Explain your project in one minute.**
It's a simulated UPI-style wallet where parents fund their children. The parent adds money (simulated bank), sends pocket money, and sets monthly caps for TRAVEL, FOOD and MISC plus a low-balance alert. The student spends within those caps and can request more money. The parent approves (money moves automatically) or rejects. Everything is recorded and saved to a file.

**2. How does it cover the given topic (add money, transfer, balance, history)?**
- Add money: `TransactionService.addMoney()`
- Transfer: `transferToChild()`
- Balance: shown in every menu header
- History: the `ledger` in `DataStore`, shown via `ReportService.getHistory()` with filters, the mini statement and the monthly report

**3. What are the layers and why?**
- `app` (menus) calls `service` (rules), which uses `model` (data).
- The menus never contain rules, so a rule is written once and tested once. The demo loader and the tests use the same services as the menus.

**4. Is this real money / real UPI?**
No. It is a simulation. "From bank" is just a recorded entry, and notifications go to an in-app inbox. The limits are inspired by RBI prepaid-wallet rules and NPCI UPI Circle, not legally accurate.

**5. How did you test it?**
- `test/TestRunner.java` and `test/MergedFeatureTests.java`: 152 plain-Java tests with our own `assertEquals`, `assertTrue` and `assertThrows`. It prints PASS/FAIL, ends with a summary, and exits with code 1 on failure.
- Tests use an in-memory `DataStore` and temporary files.
- Manual piped-input runs with bad input are listed in `TEST_CASES.md`.

**6. Why no JUnit?**
The project must use core Java only. Our harness does the same job: a `test(name, body)` method catches failures and counts them.

---

## Member A — Accounts, Auth, Notifications

**7. Why is `User` an abstract class and not an interface?**
Parent and Student share real **fields and code**: PIN hash, failed attempts, lock, inbox, wallet, `verifyPin()`. An interface cannot hold instance fields, but an abstract class can, and it can still force subclasses to implement `getRole()`. A plain "User" never exists, so `User` can't be instantiated.

**8. Then why do you also have an interface (`Notifiable`)?**
`NotificationService.notify()` only needs "something that can receive notifications". It doesn't need a whole User. The interface states exactly that ability. Any future receiver (an admin, a school) could implement it without extending User. We did **not** add a `Reportable` interface: it would have only one implementation, so it adds a file without adding meaning.

**9. Where is polymorphism?**
- `getRole()` is overridden in Parent and Student. `ConsoleUI.login()` calls it to open the right menu.
- `canAutoUnlock()` returns false in User and is overridden to true in Parent. `User.verifyPin()` calls it, so parents auto-unlock after 30 minutes and students don't.

**10. How does the PIN lock work?**
`User.verifyPin()`:
- A wrong PIN increases `failedAttempts`. At 3 (`Limits.MAX_PIN_ATTEMPTS`), `locked = true` and `lockedAt = now`, and `AccountLockedException` is thrown.
- A correct PIN resets the counter.
- A wrong *old* PIN while changing the PIN counts too.
- Students stay locked until the parent uses "Unlock a child's account" (`AuthService.unlockChild`).
- When a student locks, both the student and the parent get an ACCOUNT_LOCKED notification, sent only on the attempt that caused the lock.

**11. How do you store the PIN?**
Never the PIN itself. Each user gets a random 16-byte **salt**, and we store PBKDF2-HMAC-SHA256(PIN, salt, 60,000 rounds), using `javax.crypto` from the standard library. The salt means equal PINs give different hashes; the rounds make each guess slow. We compare with `MessageDigest.isEqual`, which takes the same time wherever the bytes differ. Our first version used `hashCode()`; old save files still log in and are upgraded on the next correct login. Honest limit: a 4-digit PIN has only 10,000 values, so the 3-wrong-PINs lock is the real protection inside the app.

**12. How do you stop duplicate mobile numbers?**
`DataStore.userIdByMobile` is a HashMap from mobile to userId. `AuthService.checkNewMobile()` throws `DuplicateUserException` if `isMobileTaken()` is true.

**13. Why can't a student register themselves?**
A child account must be linked to a parent, so the parent creates it (`AuthService.addChild`). That function also enforces the maximum of 5 children (`ChildLimitExceededException`, thrown in `Parent.addChild()` *before* the child is stored).

**14. What validation do you do?**
`util/Validator.java`:
- **Name:** letters and spaces, 2–40 characters, trimmed, repeated spaces collapsed.
- **Mobile:** 10 digits starting with 6–9.
- **PIN:** 4 digits, not all the same digit, and the new PIN must differ from the old one.
- **Amount:** at least ₹1, at most 2 decimals, within the relevant limit.
- **Caps / threshold:** from ₹0 to ₹2,00,000.
- **Free text:** 1–50 characters, no control characters.
- **Dates:** `dd-MM-yyyy` in strict mode (31-02 is rejected), and the start date must not be after the end date.

**15. How do notifications avoid spamming the parent?**
- Low balance: a boolean `lowBalanceAlertSent`, cleared only when the balance recovers.
- 80% / 100% of a cap: keys like `FOOD-2026-12-80` stored in a `HashSet` (`Student.alertsSent`), so each alert fires once per category per month.

**16. Why did the demo PINs change from 1111/2222?**
Our own rule rejects one-digit-repeated PINs, so we used 1357 and 2468 instead of bypassing validation.

---

## Member B — Transactions & Requests

**17. Why store money as `long` paise and not `double`?**
`double` cannot represent most decimals exactly: `0.1 + 0.2 = 0.30000000000000004`. Those errors pile up over many transactions. Whole paise in a `long` are exact integers. `MoneyUtil.toPaise("250.50")` = 25050, and `format(25050)` = "₹250.50". We convert only at input and output.

**18. Explain the transfer rollback.**
`TransactionService.transfer()`:
1. Validate: is this the parent's child, and is the amount within limits?
2. Debit the parent.
3. Credit the child.
4. If step 3 throws anything (`catch (WalletException | RuntimeException e)`), call `refundParent()` to put the money back, set the status to ROLLED_BACK, and throw `TransactionFailedException`.

The `finally` block records the transaction once, in every case. Either both wallets change or neither does.

**19. How do you show rollback in the demo?**
Type the hidden option `99` in the parent menu. It sets `TransactionService.simulateCreditFailure = true`, so step 3 fails on purpose. Send money and you get "Transfer failed and was reversed", with a ROLLED_BACK row in the history and both balances unchanged. The switch resets on logout. It's a demo/testing tool only (test TRF-05).

**20. Can rollback itself fail?**
No. The same amount was in the parent's wallet a moment earlier, so it is positive and cannot push the balance over the maximum. Just in case, `refundParent()` turns an impossible error into an `IllegalStateException` instead of hiding it.

**21. How do monthly caps "reset" every month?**
There is no reset code. `DataStore.getSpent(student, category, month)` adds up successful SPEND entries from the ledger whose date falls in that `YearMonth`. In January, December's spends simply aren't counted (test SPD-06).

**22. What happens when a spend crosses the cap?**
`checkCategoryCap()` throws `CategoryLimitExceededException` with the remaining allowance. A FAILED transaction is recorded and the parent gets SPEND_BLOCKED. The balance is not touched. Balance is checked *before* the cap, so the parent isn't alerted about a spend the child couldn't afford anyway.

**23. Exactly at the cap: allowed or blocked?**
Allowed. The rule is `spent + amount > cap`, which means blocked, so reaching exactly the cap is fine (test SPD-03) and triggers the 100% alert.

**24. What if a cap isn't set?**
`getEffectiveCap()` returns `null`, which means no category limit (only the ₹5,000 per-spend limit applies). The parent sees a warning in "View my children" and "(no cap set)" in the monthly report. A cap of **0** is different: it blocks every spend in that category.

**25. How does request approval work, and what if the parent has too little money?**
`RequestService.approve()` checks the request is PENDING and belongs to this parent, then calls the same `transfer()` with type REQUEST_PAYOUT. It marks the request APPROVED **only after** the transfer succeeds. If the parent's balance is too low, the transfer throws and the request stays PENDING (test REQ-08).

**26. What is the one-month cap raise?**
After approving, the parent is asked "Also raise FOOD cap by ₹500.00 for this month only?". A yes stores +₹500 under the key `FOOD-2026-12` in `Student.monthlyCapIncreases`, and the effective cap = base + that month's raise. Next month the key isn't found, so the normal cap applies (tests CAP-01..04).

**27. Why is `Transaction` immutable?**
The ledger is an audit trail. All fields are `final` with no setters, and the service decides the final status *before* creating the object. Nobody can edit history afterwards.

**28. Are failed attempts recorded?**
Yes. Every attempt, SUCCESS, FAILED or ROLLED_BACK, is appended to the ledger with the reason in `note`.

---

## Member C — Reports, Persistence, UI

**29. Why `Serializable`, and what exactly is saved?**
`DataStore` implements `Serializable` and holds everything: users (with wallets and inboxes), the ledger, requests and ID counters. `PersistenceService.save()` writes that **one object** with `ObjectOutputStream` inside try-with-resources, and Java saves everything it points to.

**30. When is data saved?**
After **every** menu action, because even failed attempts change data (FAILED ledger entries, wrong-PIN counters, notifications). It also saves on exit, in the `finally` block of `Main.main()`, which runs however the program ends.

**31. What if the save file is corrupt?**
`load()` catches `IOException`, `ClassNotFoundException` and `RuntimeException`. It renames the file to `wallet_data.corrupt.<timestamp>` (kept, not deleted), warns the user, and starts fresh (with the demo-data offer). If the file can't even be renamed (another program has it locked), the app stops **without saving**, so it never overwrites the real data. Missing file means first run: start fresh with no warning.

**32. How do you avoid a half-written save file?**
We write to `wallet_data.ser.tmp` first, then move it over the real file. A crash during writing leaves the old save intact.

**33. Why don't IDs repeat after a restart?**
The counters are an *instance* field of `IdGenerator`, stored inside `DataStore`, so they are saved. **Static fields are not serialized**, so static counters would restart at 1 and create duplicate IDs (test PER-02).

**34. What is the `ObjectInputFilter` for?**
Reading arbitrary classes from a file is a known Java security risk. The filter allows only our packages and basic JDK classes, with a maximum nesting depth of 50, so a tampered file is refused instead of crashing the app.

**35. Why `EnumMap` for caps?**
The keys are a fixed enum (TRAVEL, FOOD, MISC). EnumMap stores them in a small internal array, so it is faster than a HashMap, and it always iterates in enum order, which keeps reports tidy.

**36. How is history sorted and filtered?**
`ReportService.getHistory()` loops over the ledger and keeps entries that involve the user and match every non-null filter (type, category, status, from/to date). It then sorts with `NEWEST_FIRST = Comparator.comparing(Transaction::getTimestamp).thenComparing(Transaction::getTxnId).reversed()`. The ID breaks ties within the same second. The mini statement is the first 5 of that list.

**37. How does the monthly report work?**
`ReportService.getMonthlyReport(child, month)` builds a `MonthlyReport` holding numbers: per-category spent and cap (EnumMaps), total received and blocked/failed spends. `toTable()` prints an aligned table with progress bars, using `String.format("%-8s %14s ...")`. Holding numbers (not just text) lets the tests check every total.

**38. How do you stop the program crashing on bad input?**
- All input goes through `InputHelper`, which uses one `Scanner` and reads whole lines.
- Each reader loops until the format is right. For example, `parseInRange()` catches `NumberFormatException`.
- Menus catch `WalletException` and print the message.
- `Main` catches the end of input (`NoSuchElementException`) and any unexpected `RuntimeException`, prints a short message, and saves in `finally`.

The user never sees a stack trace.

**39. Why read lines instead of `scanner.nextInt()`?**
`nextInt()` throws `InputMismatchException` on letters and leaves the newline behind, which breaks the next read. Reading a full line and parsing it with `Integer.parseInt` avoids both.

**40. How is the hidden option 99 accepted but never shown?**
`InputHelper.readMenuChoice(max, secretChoice)` accepts 0..max or the secret value, and its error message only mentions 0..max. The student menu passes 0 (no secret), so 99 is rejected there.

---

## Exceptions (everyone)

**41. Checked vs unchecked exceptions — which did you use and why?**
- **Checked** exceptions (subclasses of `Exception`) must be caught or declared, so the compiler forces callers to handle them.
- **Unchecked** exceptions (subclasses of `RuntimeException`) don't have to be.

Our `WalletException` is **checked** because wrong PINs, low balance and blocked spends are expected business situations that the menu *must* handle and explain. Unchecked exceptions are left for programming bugs, which `Main` catches as a safety net.

**42. Name a custom exception and where it is thrown and caught.**
`InsufficientBalanceException` is thrown in `Wallet.debit()` (and earlier in `TransactionService.spend()`). It travels up as a `WalletException` and is caught in the menu loop (`StudentMenu.run()`), which prints "[!] Insufficient balance. Available: ₹950.00."

**43. Where did you use `finally`?**
- In `TransactionService.transfer()`, to record the transaction exactly once whether it succeeded, failed or was rolled back.
- In `Main.main()`, to always save data on exit.

**44. What would break if `Wallet` had a `setBalance()` method?**
Any code could set a negative balance or bypass the ₹2 lakh limit, and money could be created or destroyed without a ledger entry. Encapsulation in `credit()` and `debit()` is what guarantees the money rules.

---

## JavaFX desktop app (everyone)

**45. What is JavaFX?**
Java's library for desktop windows: buttons, text fields, tables, charts, CSS styling and animation. Our desktop app uses only `javafx.controls` (which brings in `javafx.graphics` and `javafx.base`), with no FXML: every screen is built in Java code.

**46. Stage vs Scene vs Node?**
The **Stage** is the window. The **Scene** is everything inside it. **Nodes** are the things in the scene, arranged as a tree: layout panes contain buttons, labels and other panes. We have one Stage and one Scene; `Router` swaps which node tree is shown.

**47. Which layout panes did you use, and why?**
- `VBox` and `HBox` for rows and columns.
- `BorderPane` for the main window (sidebar on the left, content in the centre).
- `StackPane` to draw the toast on top of the screen.
- `GridPane` for two-column cards and the category table.
- `ScrollPane` for long screens.
- A plain `Pane` for the drawn wallet, where shapes need exact positions.

**48. How does a button click reach `TransactionService`?**
`send.setOnAction(event -> send(...))` registers a lambda. When the button is clicked, JavaFX calls it on the FX thread. `send()` converts the text with `MoneyUtil.toPaise`, calls `transactions.transferToChild(parent, childId, paise, note)`, then `shell.done(...)` saves and shows a toast. The view checks no rule itself.

**49. Why is JavaFX a separate download?**
Since Java 11, JavaFX is no longer inside the JDK; it is the separate OpenJFX project. You either add the JavaFX SDK (module path plus `--add-modules`) or use a JDK that already contains it. We use **Liberica Full JDK 25**, because Windows Smart App Control blocks the unsigned DLLs of the separate SDK.

**50. What is the module path, and why does your build compile in two steps?**
The module path is where Java looks for *modules* (named groups of packages, like `javafx.controls`), just as the class path is for plain classes. Liberica has the JavaFX modules built in.
- **Step 1** compiles the core and tests with `--release 17`, so they stay Java 17 compatible.
- `--release 17` only knows the standard Java 17 modules, so **step 2** compiles `src/gui` with Liberica's own `javac`, which can see JavaFX.

**51. How does CSS work in JavaFX?**
Like web CSS, but the property names start with `-fx-` (`-fx-background-color`, `-fx-font-size`). Nodes get style classes (`card`, `note-food`) and `theme.css` styles them. *Looked-up colours* (`-night: #0c1322;` on `.root`) work like variables, so every colour is defined once.

**52. TableView and ObservableList?**
A `TableView` displays an `ObservableList` and **watches** it. Our history filters call `rows.setAll(reportService.getHistory(...))` and the table redraws itself. Each column gets its text from a lambda (`cell -> new SimpleStringProperty(...)`).

**53. What is the JavaFX Application Thread?**
The one thread that draws the window and runs every event handler. Changing the screen from another thread is not allowed. All our screen code runs there. The only other thread we start is the `autosave` thread (question 57), and it never touches the screen: when it needs to show an error it uses `Platform.runLater`, which hands the work back to the JavaFX thread.

**54. What happens on a `WalletException` in the desktop app?**
The view catches it and calls `MainShell.failed(errorLabel, e)`:
- the message (written for users by the service) appears under the form and in a red toast;
- the data is saved, because the failed attempt is in the ledger;
- the form keeps what was typed.

Any *unexpected* exception goes to the default handler: the details are printed to the terminal only, and a friendly dialog appears on screen.

**55. Why does the console app still exist?**
It is the original project and our first entry point (`app.Main`), and it has screens the desktop app doesn't need (it had registration and adding children before the desktop app did). Both use the same services, so keeping it costs nothing, and it shows that the rules don't depend on the interface.

**56. How do the two apps share the save file safely?**
Both use `PersistenceService` with `data/wallet_data.ser`: load at start, save after every change and on exit. Each app holds its data in memory, so two copies at once would overwrite each other's saves. To prevent that, both take an OS lock on `data/wallet.lock` at start, and the second copy refuses with a friendly message. The OS releases the lock automatically if a program crashes.

## Merged version: new questions

**57. Where do you use multithreading?**
`service.AutoSaver`. After every action the JavaFX thread turns the whole `DataStore` into bytes in memory (`PersistenceService.snapshot`) and calls `requestSave(bytes)`. A separate daemon thread called `autosave` waits for those bytes and writes them to the file. So the window never waits for the disk. It is a **producer / consumer**: the JavaFX thread produces snapshots, the saver thread consumes them.

**58. Why `synchronized`, `wait()` and `notifyAll()` there?**
The two threads share two fields, `pending` and `running`. Every read and write of them is inside a `synchronized` method or block on the same object, so only one thread touches them at a time. `wait()` puts the saver to sleep and **releases the lock** while it sleeps; `requestSave` stores the snapshot and calls `notifyAll()` to wake it. `wait()` and `notifyAll()` must be called while holding that lock, which is why they are inside synchronized code. `wait()` is inside a `while` loop because a thread can wake up without a reason (a "spurious wakeup").

**59. Why copy to bytes first instead of letting the saver thread save the DataStore itself?**
Because the JavaFX thread keeps changing the `DataStore`. If the saver serialized it at the same moment, it could read a list while it is being changed (`ConcurrentModificationException`) or save half an action. The snapshot is made on the same thread that makes every change, so it is always a complete, consistent copy, and the saver only ever touches its own private bytes.

**60. What if several saves are requested while one is still writing?**
Only the newest snapshot is kept (`pending = snapshot` replaces the old one). An older snapshot is already out of date, so writing it would be wasted work.

**61. How do you make sure the last change is saved when the window closes?**
`stop()` calls `ctx.shutdown()`: one last `save()`, then `AutoSaver.shutdown`, which sets `running = false`, wakes the thread, and `join()`s it (waits for it to finish, up to 5 seconds). The saver loop only stops when `running` is false **and** nothing is pending, so the last snapshot is always written first. Test AUTO-04 checks exactly this.

**62. How are receipt numbers unique without storing them?**
`PW-` + the date + the transaction ID, e.g. `PW-20261207-TXN0012`. The transaction ID is already unique (IdGenerator), so the code is too. It is worked out from the transaction each time, so there is nothing extra to save or keep in sync.

**63. How are private notes private?**
They are stored **inside each `User` object** (`Map<String, String> privateNotes`, transaction ID to text), not in the shared ledger. The parent's object simply does not contain the child's notes, so no screen can show them by mistake. `NoteService` also checks that the transaction is in the user's records (`ReportService.isVisibleTo`).

**64. What happens when a parent removes a child?**
`FamilyService.removeChild`: check the PIN, move the whole balance back to the parent (with rollback if the parent's wallet would go over the maximum, test FAM-03), close pending requests, unlink the child and delete the account. The ledger is never edited, so old entries stay; `DataStore.displayName` shows the old name as "Aarav (removed)".

**65. Paying by UPI or bank: is that real?**
No. Only the format is checked with regular expressions (`Validator.validateUpiId`, `validateAccountNumber`, `validateIfsc`). The payment is recorded as a normal `SPEND`, so balance, per-payment limit and category caps all still apply. The account number is masked to the last four digits, like on a bank statement.

**66. What is the pattern on the balance card?**
A **guilloche**, the fine line pattern printed on banknotes. `gui/Guilloche` draws a *hypotrochoid* (the path of a pen on a small circle rolling inside a bigger circle) several times, each copy turned slightly, as `Polyline`s.

