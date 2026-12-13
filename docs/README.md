# Pocket Wallet — Parent-Funded Student Wallet

A **UPI-style digital wallet for college students, funded by their parents**. It is a Core Java app with **two front ends on the same rules and the same save file**: a **JavaFX desktop app** and the original **console app**. It was built for the CA-2 Core Java mini project (topic: *Digital Wallet Application – add money, transfer money, check wallet balance and maintain transaction history*).

> **Simulation only.** No real money, bank, UPI, SMS or push notifications are involved. "Add money from bank" is simulated, and notifications go to an in-app inbox. The idea is inspired by NPCI's *UPI Circle* (delegated payments with limits set by the primary user) and by RBI's prepaid wallet (PPI) rules. Our limits are *inspired by* those rules, not legally accurate.

## What it does

- **Parent:** registers, adds money to their wallet (simulated bank), creates up to 5 child accounts, sends pocket money, sets monthly **category caps** (TRAVEL / FOOD / MISC) and a **low-balance alert** per child, approves or rejects **money requests**, sees each child's history and **monthly report**, and unlocks a locked child.
- **Student:** spends from their own wallet by category. A spend that would cross a cap is **blocked**. The student can request money, see their requests, mini statement, full history and notifications.
- **Alerts to the parent:** low balance (once, until the balance recovers), 80% and 100% of a category cap (once per category per month), blocked spend, new request, child's account locked.
- **Safety:** a transfer is **atomic with rollback**, every attempt (including failed and rolled-back ones) is recorded, the account locks after 3 wrong PINs, and the data is **saved to a file** after every action and on exit.

## What this merged version adds

This version keeps all of version 7.0 and adds the best features of version 5, a background save thread and a new design:

- **Receipts:** every transaction has a receipt number like `PW-20261207-TXN0012`. Click any row in the activity list or the history table to open its receipt; save it as a `.txt` file, or type the number in the **Find receipt** box at the top of every screen.
- **Private notes:** each person can write their own note (up to 100 characters) on a transaction. Nobody else sees it, not even the parent.
- **Family screen (parent):** add a child, rename a child, or remove a child's account. Removing returns the child's whole balance to the parent and keeps the old history, shown as "Name (removed)". Both rename and remove ask for the parent's PIN again.
- **Pay outside the family (student):** pay a shop by name, or pay by mobile number, UPI ID, or bank account + IFSC. Only the **format** is checked; nothing real is contacted. It still counts as a spend, so balance, per-payment limit and category caps apply.
- **Sign-up and landing page:** the desktop app now opens on a landing page and can create a new family account; it no longer needs the console app for that.
- **Background saving (multithreading):** the desktop app copies its data into memory on the JavaFX thread and a separate `autosave` thread writes it to disk (`service.AutoSaver`, producer / consumer with `wait()` / `notifyAll()`).
- **New look:** an ink-blue "banknote" design with a guilloche pattern (the fine line pattern printed on real notes), drawn with JavaFX shapes.
- **JavaFX 11 or newer:** the desktop app no longer uses any JavaFX 20+ only feature, so it also builds with older JavaFX SDKs.

The console app has the same new options (parent: 15-17, student: 2 and 9).

## Requirements

- **Console app and tests:** JDK 17 or newer (tested with JDK 25). Check with `java -version` and `javac -version`.
- **Desktop app:** a JDK with **JavaFX built in**. We use **BellSoft Liberica JDK 25, "Full JDK" package**; `setup.bat` downloads it for you (below). The scripts also use it for the console app and tests when no other JDK is installed.
- No other libraries, no Maven/Gradle, no database, no internet while running.

## How to run it (Windows)

1. **Clone the repo:** `git clone https://github.com/khotparth4-ops/student-wallet.git`
   (or GitHub → **Code** → **Download ZIP**, then unzip it).
2. **Double-click `setup.bat`** in the project folder.

That's it. `setup.bat`:
- checks for `C:\liberica-jdk-25-full\bin\java.exe`;
- if it is missing, downloads the latest **BellSoft Liberica JDK 25 "Full"** (it includes JavaFX; about 350 MB, a few minutes) from BellSoft's official release list, checks the download's SHA-1 checksum, and unzips it to `C:\liberica-jdk-25-full`;
- checks that Java runs, then builds and starts the desktop app.

You don't need any other Java installed. Next time, double-click `setup.bat` or `gui.bat`; neither downloads anything again. If the download fails, `setup.bat` says so and prints the manual steps below.

### Manual setup (if `setup.bat` can't download)

1. Go to **https://bell-sw.com/pages/downloads/** and choose: **JDK 25**, **Windows**, **x86 64-bit**, package **Full JDK**, **ZIP**.
2. Unzip it and rename the folder so that this file exists: `C:\liberica-jdk-25-full\bin\java.exe`
   (or unzip it anywhere and set a user environment variable `FX_JDK` to that folder).
3. Double-click **`gui.bat`**. It builds everything and opens the window.

`gui.bat` finds the JDK by itself (first `FX_JDK`, then `C:\liberica-jdk-25-full`). If it can't find one, it prints these steps instead of a Java error. On Mac or Linux, download the same package for your system, then run `./gui.sh` (it also looks in `~/liberica-jdk-25-full`).

**Why Liberica and not the separate JavaFX SDK from gluonhq.com?** Since Java 11, JavaFX is no longer part of the normal JDK and has to be added. The usual way is the separate "JavaFX SDK". On Windows 11 with **Smart App Control** switched on, Windows blocks that SDK's DLL files because they are not digitally signed, and the window never opens ("no suitable pipeline found"). Liberica Full JDK ships JavaFX inside the JDK with **signed** DLLs, so it works without switching off any Windows protection. Please don't switch off Smart App Control just for this project.

**Fonts:** the design uses two fonts that come with Windows 10 and 11: **Bahnschrift** for headings and money figures, and **Segoe UI** for text. Nothing has to be downloaded. On a computer without them, JavaFX uses its default font and everything still works.

**In VS Code:** the Run and Debug panel has two launch configurations, **Pocket Wallet (JavaFX)** and **Pocket Wallet (console)**. The JavaFX one uses `C:/liberica-jdk-25-full/bin/java.exe`. If you unzipped somewhere else, change `javaExec` in `.vscode/launch.json`.

## Run it

| | Windows | Mac / Linux |
|---|---|---|
| First time: get Java + start the desktop app | `setup.bat` | (download by hand, see above) |
| Build + start the **desktop app** | `gui.bat` | `./gui.sh` |
| Build + start the console app | `run.bat` | `./run.sh` |
| Build + run all tests | `test.bat` | `./test.sh` |
| Build only | `build.bat` | `./build.sh` |

Run the scripts from the project folder. **Don't run the desktop app and the console app at the same time.** They share the save file, so the second one refuses to start with a clear message (it checks the lock file `data/wallet.lock`). `build.bat` still builds the console app and tests on a computer without the JavaFX JDK; it just skips the desktop app. If an old Java (for example Java 8) is first on your PATH, set `JAVA_HOME` to a JDK 17+ folder; the scripts use `%JAVA_HOME%\bin` / `$JAVA_HOME/bin` when it is set.

**By hand (any terminal):**

```
javac --release 17 -encoding UTF-8 -d out -sourcepath src src/app/Main.java
java -Dstdout.encoding=UTF-8 -cp out app.Main
```

On Windows run `chcp 65001` first so the ₹ sign shows correctly (`run.bat` does this for you).

**In VS Code** (Extension Pack for Java): open the project folder, open `src/app/Main.java` and click **Run** above `main`. To run the tests, open `test/TestRunner.java` and click **Run**. Alternatively, use the scripts in the integrated terminal.

## First run and demo logins

With no save file, the app asks **"Load demo data?"** (the desktop app shows a Yes/No window, the console app asks `y/n`). Answer yes to get:

| Role | Name | Mobile (login) | PIN |
|---|---|---|---|
| Parent | Mr Sharma | 9876543210 | 1234 |
| Student | Aarav Sharma | 9123456780 | 1357 |
| Student | Diya Sharma | 9123456781 | 2468 |

The demo already contains this month's spending, one **blocked** spend, a FOOD **80% alert**, a **low-balance** alert for Diya, a **pending request** from Aarav, and Diya's MISC cap left **not set** (so you can see the warning).

*Why 1357/2468 and not 1111/2222:* the app rejects PINs made of one repeated digit, so 1111 would not pass its own rule.

## Where data is kept

`data/wallet_data.ser` (created automatically, ignored by git). Delete it to start again from scratch. If the file is damaged, the app renames it to `wallet_data.corrupt.<date-time>`, warns you and starts fresh. It never crashes because of the file.

## Rollback demo (viva only)

In the **desktop app**, log in as the parent and open **Requests & controls**: the **Rollback demo** card has an On/Off switch. In the **console app**, type **`99`** in the parent menu (it is not listed). Both use the same switch. This switches **simulated transfer failure** on or off. While it is on, a transfer fails at the "credit the child" step and is **rolled back**: both balances stay the same and the history shows a `ROLLED_BACK` entry. It switches itself off when the parent logs out. This is a **demo/testing tool**, not a real feature.

## Project layout

```
src/gui/        PocketWalletApp (desktop entry point), WelcomeView (landing page), SignUpView, LoginView,
                FamilyView, TransactionDialog (receipt + note), Guilloche, other screens, theme.css   (JavaFX)
src/app/        Main, ConsoleUI, ParentMenu, StudentMenu, InputHelper   (console screens)
src/model/      User (abstract), Parent, Student, Wallet, Transaction, MoneyRequest, Notification, Notifiable + enums
                (incl. PayMethod)
src/service/    DataStore, AuthService, TransactionService, RequestService, NotificationService,
                ReportService, MonthlyReport, PersistenceService, DemoDataLoader,
                FamilyService, ReceiptService, NoteService, AutoSaver   (all business rules)
src/exception/  WalletException (checked base) + 15 specific exceptions
src/config/     Limits (every limit), AppInfo (app name)
src/util/       MoneyUtil, Validator, IdGenerator
test/           TestRunner + MergedFeatureTests (plain-Java test harness, 152 tests)
docs/           this README, DESIGN, TEST_CASES, REPORT, VIVA_PREP, SCREENSHOTS_CHECKLIST
```

See [DESIGN.md](DESIGN.md) for how it works and [TEST_CASES.md](TEST_CASES.md) for the tests.
