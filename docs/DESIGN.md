# Pocket Wallet — Design

This document explains how the app is built and **where** each Java concept is used, so every team member can point to the exact file and method in the viva.

## 1. Layers (packages)

```
 app / gui (console and JavaFX screens)  ──calls──>  service (all rules)  ──uses──>  model (data objects)
        │                                 │                              │
        └──── InputHelper reads input     └── DataStore holds everything └── Wallet guards the balance
 config: Limits, AppInfo     util: MoneyUtil, Validator, IdGenerator     exception: WalletException + 15 subclasses
```

| Package | Job | Rule it follows |
|---|---|---|
| `app` | Menus: read input, call **one** service method, print the result | Contains no business rules |
| `gui` | JavaFX desktop screens (section 8) | Contains no business rules |
| `service` | Business rules: auth, money, requests, reports, saving | Never prints to the screen |
| `model` | The data objects | `Wallet` is the only code that changes a balance |
| `exception` | One checked base class + specific errors | Each error message is written for the user |
| `config` | Every limit and the app name | Limits are never hard-coded anywhere else |
| `util` | Money conversion, validation, ID generation | Static helpers |

Because the rules live in `service`, the **same rules** apply whether an action comes from a menu, the demo loader or a test.

## 2. Class diagram

```mermaid
classDiagram
    class Notifiable {
        <<interface>>
        +addNotification(Notification)
        +getUnreadNotifications() List
        +markAllRead()
    }
    class User {
        <<abstract>>
        -userId, name, mobile, pinHash
        -failedAttempts, locked, lockedAt
        -List~Notification~ inbox
        -Wallet wallet
        +getRole()* String
        +verifyPin(pin)
        +changePin(old, new)
        #canAutoUnlock() boolean
    }
    class Parent {
        -List~String~ childIds
        +addChild(id)
        +isParentOf(id) boolean
    }
    class Student {
        -parentId
        -EnumMap~Category,Long~ monthlyCategoryCaps
        -Map~String,Long~ monthlyCapIncreases
        -long lowBalanceThreshold
        -boolean lowBalanceAlertSent
        -Set~String~ alertsSent
    }
    class Wallet {
        -long balancePaise
        +credit(paise)
        +debit(paise)
    }
    class Transaction {
        <<immutable>>
        txnId, type, from, to, amountPaise, category, status, note, timestamp
    }
    class MoneyRequest {
        requestId, studentId, parentId, amountPaise, category, reason, status, parentRemark
        +approve() +reject(remark)
    }
    class Notification
    class DataStore {
        -Map usersById
        -Map userIdByMobile
        -List~Transaction~ ledger
        -Map requestsById
        -IdGenerator idGenerator
    }
    Notifiable <|.. User
    User <|-- Parent
    User <|-- Student
    User *-- Wallet
    User *-- Notification : inbox
    DataStore o-- User
    DataStore o-- Transaction
    DataStore o-- MoneyRequest
    AuthService --> DataStore
    TransactionService --> DataStore
    RequestService --> TransactionService : approve() reuses transfer()
    ReportService --> DataStore
    ReportService ..> MonthlyReport : builds
    NotificationService ..> Notifiable : notify()
    PersistenceService ..> DataStore : save / load
```

Plain-text version:

```
                 <<interface>> Notifiable
                          ^ implements
                 <<abstract>> User  ──has──> Wallet, List<Notification> inbox
                    ^             ^
               Parent           Student (caps EnumMap, alert flags)

DataStore (Serializable) holds: users by ID, mobile -> ID, ledger List<Transaction>,
                                requests by ID, IdGenerator counters
Services: AuthService, TransactionService, RequestService (uses TransactionService),
          NotificationService, ReportService (-> MonthlyReport), PersistenceService, DemoDataLoader
UI: Main -> ConsoleUI -> ParentMenu / StudentMenu, all reading through InputHelper
```

## 3. OOP concepts: where exactly

| Concept | Where | What to say |
|---|---|---|
| **Encapsulation** | `model/Wallet.java`: `balancePaise` is private; only `credit()` and `debit()` change it, and both check the rules | No code anywhere can set a negative balance or go above ₹2 lakh, because there is no setter |
| | `model/User.java`: `pinHash` is private; `getInbox()` returns a read-only list | Outside code cannot read the PIN or delete messages |
| | `model/Transaction.java`: all fields `final`, no setters | A recorded transaction can never be edited (the audit trail stays honest) |
| **Inheritance** | `Parent extends User`, `Student extends User` | PIN check, lock, inbox and wallet are written once, in `User` |
| **Abstraction (abstract class)** | `model/User.java` is `abstract` with `abstract String getRole()` | A plain "User" never exists. The abstract class holds the shared fields *and* forces each subclass to say its role |
| **Polymorphism** | `getRole()` overridden in `Parent`/`Student`; called in `app/ConsoleUI.login()` to pick the menu | Same call, different answer per object |
| | `canAutoUnlock()` (default `false` in `User`, overridden to `true` in `Parent`), used by `User.verifyPin()` | Parents auto-unlock after 30 min; students wait for their parent. The `if` lives in one place |
| **Interface** | `model/Notifiable.java`, implemented by `User`; used in `service/NotificationService.notify()` | NotificationService only needs "can receive notifications", not a whole User. Any future receiver (e.g. an admin) just implements it |

**Why only one interface (no `Reportable`)?** There is only one report service and nothing else would implement `Reportable`. An interface with one implementation adds a file without adding meaning. `Notifiable` is justified because it describes a *capability* that `NotificationService` depends on.

## 4. Collections: where and why

| Collection | Where | Why this one |
|---|---|---|
| `Map<String, User>` (`LinkedHashMap`) | `DataStore.usersById` | Instant lookup by ID; remembers the order users were added |
| `Map<String, String>` (`HashMap`) | `DataStore.userIdByMobile` | Login by mobile in one step; "is this mobile taken?" is one `containsKey` |
| `List<Transaction>` (`ArrayList`) | `DataStore.ledger` | The history must keep its order; we only append |
| `Map<String, MoneyRequest>` (`LinkedHashMap`) | `DataStore.requestsById` | Find a request by ID; keeps creation order for listing |
| `EnumMap<Category, Long>` | `Student.monthlyCategoryCaps`, `MonthlyReport.spent/caps` | Keys are a fixed enum. EnumMap is backed by a small array (fast) and always iterates TRAVEL, FOOD, MISC in order |
| `Map<String, Long>` (`HashMap`) | `Student.monthlyCapIncreases` (key `"FOOD-2026-12"`) | One-month cap raises; the month in the key means next month simply finds nothing |
| `Set<String>` (`HashSet`) | `Student.alertsSent` (key `"FOOD-2026-12-80"`) | "Was this alert already sent?" is a fast `contains`; no duplicates possible |
| `List<Notification>` | `User.inbox` | Ordered inbox |
| `List<String>` | `Parent.childIds` | Stores IDs, not objects, so each Student exists once (in DataStore) |
| `Comparator` | `ReportService.NEWEST_FIRST` = `comparing(getTimestamp).thenComparing(getTxnId).reversed()` | Sort history newest first; the ID breaks ties within the same second |
| `Collections.unmodifiableList` | `DataStore.getLedger()`, `User.getInbox()`, `Parent.getChildIds()` | Callers can read but cannot change the stored lists |

## 5. Exceptions: where thrown, where caught

`WalletException extends Exception` is **checked**, so the compiler forces every caller to handle it or declare it. Menus catch it in one place (the menu loop in `ParentMenu.run()` / `StudentMenu.run()` / `ConsoleUI.run()`) and print the message. Users never see a stack trace.

| Exception | Thrown in | Example |
|---|---|---|
| `InvalidPinException` | `User.verifyPin()` | Wrong PIN, attempts left |
| `AccountLockedException` | `User.verifyPin()` | 3rd wrong PIN, or already locked |
| `InsufficientBalanceException` | `Wallet.debit()`, `TransactionService.spend()` | Spend more than the balance |
| `CategoryLimitExceededException` | `TransactionService.checkCategoryCap()` | Spend crosses the monthly FOOD cap |
| `TransactionLimitExceededException` | `Validator.checkAmount()` | Add ₹60,000 (limit ₹50,000) |
| `WalletLimitExceededException` | `Wallet.credit()` | Balance would pass ₹2,00,000 |
| `InvalidAmountException` | `MoneyUtil.toPaise()`, `Validator`, `Wallet` | `10.555`, `-5`, `0` |
| `InvalidInputException` | `Validator`, `User.changePin()`, `AuthService`, `RequestService`, `ConsoleUI.readNewPin()` | Name with digits, PINs don't match |
| `UserNotFoundException` | `AuthService.login()` | Unknown mobile |
| `DuplicateUserException` | `AuthService.checkNewMobile()` | Mobile already registered |
| `UnauthorizedActionException` | `DataStore.getChildOf()`, `RequestService.findOwnRequest()` | Acting on another parent's child |
| `RequestNotFoundException` | `RequestService.findOwnRequest()` | Unknown request ID |
| `InvalidRequestStateException` | `MoneyRequest.approve()/reject()/markCapRaised()` | Approving twice |
| `TransactionFailedException` | `TransactionService.transfer()` | Credit failed, money returned (ROLLED_BACK) |
| `ChildLimitExceededException` | `Parent.addChild()` | 6th child |

Built-in exceptions handled:

| Built-in | Where caught | Why |
|---|---|---|
| `NumberFormatException` | `InputHelper.parseInRange()` | Letters or decimals typed for a menu number. (We read whole lines and parse them ourselves, so `Scanner.nextInt()`'s `InputMismatchException` can never happen. That also avoids its classic "leftover newline" bug.) |
| `DateTimeParseException` | `Validator.parseDate()`, `InputHelper.readMonth()` | `32-01-2026`, `13-2026` |
| `IOException`, `ClassNotFoundException` | `PersistenceService.load()` | Damaged or unreadable save file |
| `IOException` | `ConsoleUI.save()` (warns), `Main.main()` (unreadable *and* locked file: stop without saving) | Disk problems never crash the app or destroy data |
| `NoSuchElementException` | `Main.main()` | Input ended (Ctrl+Z / end of piped input): save and exit |
| `RuntimeException` | `Main.main()` (safety net), `TransactionService.transfer()` (any failure after the debit is rolled back) | Never a stack trace; never lost money |

**`finally` used meaningfully:**
- `TransactionService.transfer()`: the `finally` block records the transaction exactly once, whether it was SUCCESS, FAILED or ROLLED_BACK.
- `Main.main()`: the `finally` block saves the data however the program ends.

## 6. Key design decisions

### Money as `long` paise (not `double` rupees)
`double` cannot hold most decimals exactly: `0.1 + 0.2 = 0.30000000000000004`. Over many transactions those errors add up and balances stop matching. We store whole **paise in a `long`** (₹1 = 100 paise), so every sum is exact. `MoneyUtil.toPaise("250.50")` gives `25050`, and `MoneyUtil.format(25050)` gives `₹250.50`. Conversion happens only at input and display. `toPaise` allows at most 9 digits before the point, so the value can never overflow a `long`.

### Transfer with rollback (atomic)
`TransactionService.transfer()`:
1. Validate: the child is this parent's, and the amount is within limits.
2. Debit the parent.
3. Credit the child.
4. If step 3 fails **for any reason** (business error or unexpected bug), credit the parent back, record the transaction as **ROLLED_BACK** with the reason, and throw `TransactionFailedException`.

`finally` records the attempt in every case. The result is that money is never created or destroyed: either both wallets change or neither does. You can show this live with hidden option 99 (`simulateCreditFailure`), and tests TRF-05 and TRF-06 check it. Approving a request reuses the same `transfer()` (type `REQUEST_PAYOUT`), and the request is only marked APPROVED if the transfer succeeds.

### Monthly caps computed from the ledger
`DataStore.getSpent(studentId, category, month)` adds up the student's **successful SPEND** entries for that category whose timestamp falls in that `YearMonth`. The cap check is `spent + amount > cap`, which means the spend is blocked. Because the month is part of the question, caps "reset" on the 1st of every month **with no reset code and no scheduled job**. Last month's spending simply is not in this month's sum (test SPD-06).

### Alerts without spam
- **Low balance:** `Student.lowBalanceAlertSent` becomes `true` when the alert fires. It is cleared only when money comes in and the balance is back at or above the threshold, so the alert fires once per "dip".
- **80% / 100% of a cap:** sent alerts are remembered in `Student.alertsSent` with keys like `FOOD-2026-12-80`. The month in the key means next month starts clean, again with no reset code. Jumping straight to 100% marks the 80% one too.
- *Known limitation:* if a parent raises a cap after the 100% alert was sent, a second 100% alert is not sent that month.

### One-month cap raise
After approving a request, the parent is asked: *"Also raise FOOD cap by ₹500.00 for this month only? (y/n)"*. A yes stores `+50000` paise under key `FOOD-2026-12` in `Student.monthlyCapIncreases`. `getEffectiveCap()` = base cap + that month's raise, so in January the key is not found and the normal cap applies.

### "Cap not set"
A missing cap means no limit (only the ₹5,000 per-spend limit applies). The parent sees a warning in "View my children" and "(no cap set)" in the monthly report. No notification is sent.

### PIN lock
The 3rd wrong PIN in a row locks the account (`User.verifyPin`). A wrong *old* PIN while changing the PIN also counts. A correct PIN resets the counter.
- **Parents** auto-unlock 30 minutes after locking (`Limits.PARENT_AUTO_UNLOCK_MINUTES`).
- **Students** stay locked until their parent unlocks them (parent menu option 12). The student *and* the parent are notified when a student account locks.

PINs are never stored. Each PIN is salted with a random 16-byte salt per user and hashed with **PBKDF2-HMAC-SHA256** (60,000 rounds, from `javax.crypto`, no extra library). The salt means two users with the same PIN get different hashes; the many rounds make every guess slow. Save files from before this change stored `String.valueOf(pin.hashCode())`: those PINs still work, and are re-hashed the new way on the user's next correct login (`User.usesOldPinFormat()`).

### Saving (persistence)
`DataStore implements Serializable` holds everything, so `PersistenceService.save()` writes **one object** with `ObjectOutputStream` (try-with-resources).
- **Safe write:** the data goes to a `.tmp` file first, which is then moved over the old save, so a crash mid-write cannot leave a half-written file.
- **When it saves:** after **every** menu action (even failed attempts change data: FAILED ledger entries, wrong-PIN counters) and on exit (`finally` in `Main`).
- **ID counters:** they are an *instance* field of `IdGenerator` inside `DataStore`, so they are saved too. Static fields are not serialized, so static counters would restart at 1 after every restart.
- **Damaged file:** it is renamed to `wallet_data.corrupt.<timestamp>`, the user is warned, and the app starts fresh. If the file cannot even be renamed (locked by another program), the app stops **without saving**, so it never overwrites real data with an empty store.
- **Tamper safety:** an `ObjectInputFilter` allows only our own packages and basic JDK classes, with a maximum nesting depth of 50.

### Demo data
`DemoDataLoader.createDemoData()` builds the demo **through the normal services**, so it obeys every rule and the balances, ledger and notifications always agree (test DEMO-03: wallets + spending = money added).

## 7. Limits (`config/Limits.java`, simulated)

| Constant | Value |
|---|---|
| MAX_ADD_MONEY_PER_TXN | ₹50,000 |
| MAX_WALLET_BALANCE | ₹2,00,000 |
| MAX_TRANSFER_TO_CHILD_PER_TXN | ₹15,000 (also the maximum for a money request) |
| MAX_SPEND_PER_TXN | ₹5,000 |
| MIN_AMOUNT | ₹1 |
| MAX_PIN_ATTEMPTS | 3 |
| PARENT_AUTO_UNLOCK_MINUTES | 30 |
| NEAR_LIMIT_PERCENT | 80 |
| MINI_STATEMENT_SIZE | 5 |
| MAX_CHILDREN_PER_PARENT | 5 |
| Name length / free-text length | 2–40 / 1–50 characters |

## 8. JavaFX front end (`src/gui`)

The desktop app is a **second front end** on the same services and the same save file. It contains **no business rules**: a view reads what was typed, calls one service method, and shows the result. So one rule change (for example a limit in `Limits.java`) changes both front ends at once, and the 131 tests cover the desktop app's rules without opening a window.

### Stage, Scene and the node tree

```
Stage (the window, given to PocketWalletApp.start)
 └─ Scene (one for the whole app, styled by theme.css)
     └─ StackPane (root, owned by Router)
         ├─ current screen:  LoginView (HBox)   or   MainShell (BorderPane)
         │                                            ├─ left:   sidebar (VBox: logo, nav Buttons with SVGPath icons + badges, Log out)
         │                                            └─ center: VBox ─ top bar (HBox: title, date, bell)
         │                                                          └─ ScrollPane ─ the screen (VBox of cards)
         └─ Toast (Label, always on top)
```

`Router` swaps the bottom layer (login and main window). `MainShell` swaps the screen inside the `ScrollPane`.

### Layout panes used

| Pane | Where | Why |
|---|---|---|
| `HBox` / `VBox` | rows and columns everywhere; `NoteRow`, cards | simplest one-direction layouts |
| `BorderPane` | `MainShell` | ready-made left and center areas |
| `StackPane` | root (screen + toast), avatar (circle + letter), bell (icon + red dot) | draws children on top of each other |
| `GridPane` | `TwoColumns`, the category table in `ReportView` | rows and columns |
| `ScrollPane` | the main content | long screens scroll; `fitToWidth` so only vertically |
| `Pane` | the drawn wallet on the login screen | exact x/y positions for shapes |

`TwoColumns extends GridPane` listens to its own width. Below about 690px of content (a window narrower than about 1000px) it rearranges its cards into one column.

### Inheritance in the GUI

Every screen and component **extends a JavaFX class** and only adds what is special about it:
- `NoteRow extends HBox`, and `LoginView extends HBox`;
- `BalanceCard`, `StatTile`, `RequestCard`, `ActivityList` and all the screens extend `VBox`;
- `MainShell extends BorderPane`, and `TwoColumns extends GridPane`;
- `Toast extends Label`, and `RaiseLimitDialog extends Dialog<ButtonType>`;
- `PocketWalletApp extends Application`.

Because a `NoteRow` *is an* `HBox`, any layout accepts it like any other node.

### Event handling

Event handlers are **lambdas**: `button.setOnAction(event -> send(...))`. Pressing Enter in a text field fires its `onAction`, so the same lambda is attached to the field too. (On the login screen the Log in button is the *default button* instead.) Listeners (`property.addListener(...)`) react to changes, such as the Move-money toggle and the width of `TwoColumns`.

**How a click reaches the rules (Send pocket money):**
1. The button's lambda calls `ParentHomeView.send()`.
2. `send()` converts the text with `MoneyUtil.toPaise("1,000")` and calls `TransactionService.transferToChild(...)`.
3. On success, `MainShell.done("Sent ₹1,000.00 to Aarav")` saves, rebuilds the screen and shows the toast.
4. On a `WalletException`, `MainShell.failed(errorLabel, e)` shows the message under the form and in a red toast, and saves. The typed text stays in the form.

### CSS theme

All colours, radii and font sizes are in **`src/gui/theme.css`**. Colours are *looked-up colours*, defined once on `.root` (`-night: #24204f;`, `-food: #e8a93a;` …) and used by name everywhere else.

Fonts: Bahnschrift (headings and money) and Segoe UI (text), both shipped with Windows 10/11. The design is an ink-blue "banknote" look: the balance card is printed in intaglio indigo with a **guilloche** rosette (`gui/Guilloche`, a hypotrochoid drawn as `Polyline`s), and the wallet number is printed like a note's serial number.

The only animations are the toast fading in and, once, the landing page's rosette turning into place. The signature element is the **note row**: 10 small notes per category, where the filled ones = `MonthlyReport.notesLeft()` = `ceil(left × 10 / limit)`.

### Application lifecycle and the FX thread

`launch()` makes JavaFX call **`start(stage)`**, which:
1. locks `data/wallet.lock`, and refuses with a dialog if another copy is running;
2. loads the save file, with a warning dialog if it was damaged, or the demo-data Yes/No question if there is none;
3. shows the landing page (`WelcomeView`), which leads to sign-up or login.

Closing the window makes JavaFX call **`stop()`**, which saves one last time, waits for the `autosave` thread to finish writing, and releases the lock.

Every event handler runs on the single **JavaFX Application Thread**. The one extra thread is `autosave` (see *Merged version* below); it only receives finished byte snapshots and never touches the data objects or the screen. A `TableView` shows an `ObservableList`, which the history filters refill.

### Never a stack trace

Expected problems are `WalletException`s, shown in plain words. A default uncaught-exception handler catches any bug: it prints the stack trace **to the terminal only**, saves, and shows a friendly dialog.

### Security review (GUI)

Threat model: a local, offline, single-user desktop app. The realistic risk is another person at the same computer.

| Area | Finding | Status |
|---|---|---|
| Login | The PIN is typed in a `PasswordField` and cleared after a wrong attempt. Empty fields are rejected before the service is called, so they never count as a wrong PIN. Wrong attempts are saved at once, so restarting doesn't reset the lock counter. | OK |
| Authorization | Screens are chosen by the user's class (`Parent` / `Student`). Every action passes the logged-in user to a service that checks ownership (`getChildOf`). | OK |
| Save file | Read through an `ObjectInputFilter` (only our classes, depth limit). Damaged files are moved aside, never deleted. | OK |
| Lock file | OS file lock, released automatically if the app crashes. A leftover `wallet.lock` never blocks a start (tested). | OK |
| Errors | No stack traces on screen. Messages contain no PINs or file contents. | OK |
| Rollback demo | A visible switch (parent only), never saved, reset on log out. | OK (demo tool) |
| Demo logins | Listed on the login screen only when the demo family is in the data. | Fixed in G5 |
| Amounts | `1,5` is rejected, because it could mean ₹1.50 or ₹15. Commas must group digits and end in a group of 3. | Fixed in G5 |
| PIN storage | Was `String.hashCode()` (unsalted, instant to reverse). Now salted PBKDF2, 60,000 rounds; old saves upgrade on the next correct login. A 4-digit PIN still has only 10,000 values, so someone holding the file could still try them all, but it now takes minutes per user instead of a split second. | Fixed after G6 (residual risk in REPORT §9) |
| Idle session | Nobody is logged out automatically on a shared computer. | Known limitation |

## 9. Team ownership

| Member | Area | Files |
|---|---|---|
| **A** — Accounts & Auth | Users, login, PIN lock, notifications, demo data | `User`, `Parent`, `Student`, `Notifiable`, `Notification`, `NotificationType`, `AuthService`, `NotificationService`, `DemoDataLoader`, `Validator`, `IdGenerator`, `AppInfo`, auth/validation exceptions (`InvalidPin`, `AccountLocked`, `UserNotFound`, `DuplicateUser`, `ChildLimitExceeded`, `InvalidInput`, `Unauthorized`) |
| **B** — Transactions & Requests | Money movement, caps, alerts, requests | `Limits`, `MoneyUtil`, `Wallet`, `Transaction`, `MoneyRequest`, `Category`, `TransactionType`, `TransactionStatus`, `RequestStatus`, `TransactionService`, `RequestService`, money/request exceptions (`InsufficientBalance`, `CategoryLimitExceeded`, `TransactionLimitExceeded`, `WalletLimitExceeded`, `InvalidAmount`, `TransactionFailed`, `RequestNotFound`, `InvalidRequestState`), `WalletException` |
| **C** — History, Reports, Persistence & UI | Reports, saving, everything on screen | `DataStore`, `ReportService`, `MonthlyReport`, `PersistenceService`, `Main`, `ConsoleUI`, `ParentMenu`, `StudentMenu`, `InputHelper`, `TestRunner` harness, run/test scripts |

**Desktop app (`src/gui`):**
- **A:** `LoginView`, `StudentHomeView`, `AskMoneyView`, `AlertsView`.
- **B:** `ParentHomeView`, `ParentRequestsView`, `RequestCard`, `RaiseLimitDialog`, comma amounts in `MoneyUtil`.
- **C:** `PocketWalletApp`, `AppContext`, `Router`, `Theme`, `theme.css`, `MainShell`, `ReportView`, `NoteRow`, `BalanceCard`, `StatTile`, `ActivityList`, `Toast`, `Icons`, `Forms`, `TwoColumns`, the `gui` and `find-fx-jdk` scripts, `MonthlyReport.notesLeft` / `headline` / `getTotalLeftInLimits`, and `ReportService.getFamilyActivity`.

Every member must still be able to explain the **whole** flow (the viva is individual). See `VIVA_PREP.md`.

## Merged version (best of versions 5, 6 and 7)

| New class | Package | Job |
|---|---|---|
| `FamilyService` | service | Rename a child; remove a child's account (balance returned with rollback, pending requests closed, history kept) |
| `ReceiptService` | service | Receipt code `PW-<date>-<txn id>`, printable receipt, find by code, save as `.txt` |
| `NoteService` | service | Each user's private note on a transaction (stored in that `User`, never in the ledger) |
| `AutoSaver` | service | Background `autosave` thread: producer / consumer with `synchronized`, `wait()`, `notifyAll()`, `join()` |
| `PayMethod` | model | MERCHANT, MOBILE, UPI, BANK (format-checked only, simulated) |
| `WelcomeView`, `SignUpView`, `FamilyView`, `TransactionDialog`, `Guilloche` | gui | Landing page, sign-up, family screen, receipt + note dialog, banknote pattern |

Changed: `User` (name can change; private notes map), `Parent.removeChild`, `DataStore` (`removeUser`, `displayName`, `findTransaction`), `TransactionService` (`payTo`, `payeeLabel`, `returnBalanceToParent`), `ReportService.isVisibleTo` (the one "who may see this transaction" rule), `PersistenceService` (`snapshot` + `writeSnapshot`; `save` uses both), `Validator` (note, UPI, account number, IFSC), new enum values `TransactionType.CHILD_REMOVED` and `NotificationType.ACCOUNT_UPDATED`.

**Saving with a thread:**

```
JavaFX thread                                   autosave thread
-------------                                   ---------------
user clicks Pay
TransactionService.payTo(...)    (changes data)
ctx.save():
  bytes = PersistenceService.snapshot(store)
  saver.requestSave(bytes)  --- pending = bytes; notifyAll() --->  wakes up in takeNext()
returns at once, window stays responsive                           files.writeSnapshot(bytes)
                                                                   (temp file, then move)
                                                                   wait() for the next snapshot
window closes -> stop() -> ctx.shutdown():
  last save(), saver.shutdown(5000)  --- running = false; notifyAll() --->  writes what is pending, ends
  join() waits for it  <------------------------------------------------  thread finished
```

**Old save files:** the new fields (`User.privateNotes`, `DataStore.removedUserNames`) are not `final` and are created on first use when they are `null`, so a `wallet_data.ser` from version 7 still loads (test OLD-01). `name` lost its `final` too; Java serialization accepts that change.

