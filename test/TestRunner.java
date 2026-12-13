import app.InputHelper;
import config.Limits;
import exception.AccountLockedException;
import exception.CategoryLimitExceededException;
import exception.ChildLimitExceededException;
import exception.DuplicateUserException;
import exception.InsufficientBalanceException;
import exception.InvalidAmountException;
import exception.InvalidInputException;
import exception.InvalidPinException;
import exception.InvalidRequestStateException;
import exception.RequestNotFoundException;
import exception.TransactionFailedException;
import exception.TransactionLimitExceededException;
import exception.UnauthorizedActionException;
import exception.UserNotFoundException;
import exception.WalletLimitExceededException;
import model.Category;
import model.MoneyRequest;
import model.Notification;
import model.NotificationType;
import model.Parent;
import model.RequestStatus;
import model.Student;
import model.Transaction;
import model.TransactionStatus;
import model.TransactionType;
import model.User;
import model.Wallet;
import service.AuthService;
import service.DataStore;
import service.DemoDataLoader;
import service.MonthlyReport;
import service.NotificationService;
import service.PersistenceService;
import service.ReportService;
import service.RequestService;
import service.TransactionService;
import util.IdGenerator;
import util.MoneyUtil;
import util.Validator;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;
import java.util.NoSuchElementException;
import java.util.Scanner;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.IOException;
import java.io.ObjectOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * Plain-Java test harness (no JUnit: the project must use core Java only).
 *
 * Each test prints PASS or FAIL. At the end a summary is printed, and the program exits with
 * code 1 if anything failed, so scripts (and the examiner) can see success at a glance.
 * Tests build fresh objects in memory and never touch the real save file.
 * Test IDs (MON-01, VAL-01...) match the tables in docs/TEST_CASES.md.
 */
public class TestRunner {

    private static int passed = 0;
    private static int failed = 0;

    /** A piece of test code that may throw. Lets us pass a block of code as a lambda: () -> { ... }. */
    interface TestBody {
        void run() throws Exception;
    }

    /** Runs every test group, prints the summary and sets the exit code. */
    public static void main(String[] args) {
        moneyUtilTests();
        validatorTests();
        walletTests();
        userTests();
        studentAndRequestTests();
        authTests();
        addMoneyAndTransferTests();
        spendTests();
        alertTests();
        requestServiceTests();
        capRaiseTests();
        reportTests();
        persistenceTests();
        persistenceTamperTests();
        demoDataTests();
        inputHelperTests();
        MergedFeatureTests.runAll();   // receipts, notes, rename / remove child, outside payments, AutoSaver

        System.out.println();
        System.out.println("TOTAL: " + (passed + failed) + "   PASSED: " + passed + "   FAILED: " + failed);
        deleteTempFolders();
        System.exit(failed == 0 ? 0 : 1);
    }

    // ===================== Phase 1: utilities =====================

    static void moneyUtilTests() {
        test("MON-01 '250.50' -> 25050 paise", () -> assertEquals(25050L, MoneyUtil.toPaise("250.50")));
        test("MON-02 '250.5' -> 25050 paise (one decimal = tens of paise)",
                () -> assertEquals(25050L, MoneyUtil.toPaise("250.5")));
        test("MON-03 ' 250 ' (spaces) -> 25000 paise", () -> assertEquals(25000L, MoneyUtil.toPaise(" 250 ")));
        test("MON-04 3 decimals '10.555' rejected",
                () -> assertThrows(InvalidAmountException.class, () -> MoneyUtil.toPaise("10.555")));
        test("MON-05 letters 'abc' rejected",
                () -> assertThrows(InvalidAmountException.class, () -> MoneyUtil.toPaise("abc")));
        test("MON-06 negative '-5' rejected",
                () -> assertThrows(InvalidAmountException.class, () -> MoneyUtil.toPaise("-5")));
        test("MON-07 empty input rejected",
                () -> assertThrows(InvalidAmountException.class, () -> MoneyUtil.toPaise("")));
        test("MON-08 huge number '12345678901' rejected",
                () -> assertThrows(InvalidAmountException.class, () -> MoneyUtil.toPaise("12345678901")));
        test("MON-09 format 125050 -> '₹1,250.50'",
                () -> assertEquals("₹1,250.50", MoneyUtil.format(125050)));
        test("MON-10 format 5 -> '₹0.05'", () -> assertEquals("₹0.05", MoneyUtil.format(5)));
        test("MON-11 commas: '1,000' -> 100000 paise, Indian '1,00,000.50' -> 10000050",
                () -> {
                    assertEquals(1_000_00L, MoneyUtil.toPaise("1,000"));
                    assertEquals(1_00_000_50L, MoneyUtil.toPaise("1,00,000.50"));
                });
        test("MON-12 badly placed commas ',100', '100,', '1,,0', '1,5', '1,00.5' rejected", () -> {
            assertThrows(InvalidAmountException.class, () -> MoneyUtil.toPaise("1,5"));   // decimal comma: never guess
            assertThrows(InvalidAmountException.class, () -> MoneyUtil.toPaise("1,00.5"));
            assertThrows(InvalidAmountException.class, () -> MoneyUtil.toPaise(",100"));
            assertThrows(InvalidAmountException.class, () -> MoneyUtil.toPaise("100,"));
            assertThrows(InvalidAmountException.class, () -> MoneyUtil.toPaise("1,,0"));
        });
        test("MON-13 commas cannot sneak past the size limit: '1,000,000,000' rejected",
                () -> assertThrows(InvalidAmountException.class, () -> MoneyUtil.toPaise("1,000,000,000")));
        test("IDG-01 IDs count up per prefix", () -> {
            IdGenerator ids = new IdGenerator();
            assertEquals("TXN0001", ids.next("TXN"));
            assertEquals("TXN0002", ids.next("TXN"));
            assertEquals("REQ0001", ids.next("REQ"));
        });
    }

    static void validatorTests() {
        test("VAL-01 name is trimmed", () -> assertEquals("Aarav Sharma", Validator.validateName("  Aarav Sharma ")));
        test("VAL-19 control characters (e.g. an escape code) in free text rejected", () -> assertThrows(
                InvalidInputException.class, () -> Validator.validateText("Books\u001B[2J", "Reason")));
        test("VAL-18 repeated inner spaces in a name become one",
                () -> assertEquals("Ravi Kumar", Validator.validateName("Ravi   Kumar")));
        test("VAL-02 name with digits rejected",
                () -> assertThrows(InvalidInputException.class, () -> Validator.validateName("Aarav2")));
        test("VAL-03 1-letter name rejected",
                () -> assertThrows(InvalidInputException.class, () -> Validator.validateName("A")));
        test("VAL-04 valid mobile accepted", () -> assertEquals("9876543210", Validator.validateMobile("9876543210")));
        test("VAL-05 mobile starting with 5 rejected",
                () -> assertThrows(InvalidInputException.class, () -> Validator.validateMobile("5876543210")));
        test("VAL-06 short mobile rejected",
                () -> assertThrows(InvalidInputException.class, () -> Validator.validateMobile("98765")));
        test("VAL-07 valid PIN accepted", () -> assertEquals("4821", Validator.validatePin("4821")));
        test("VAL-08 PIN '1111' (same digit) rejected",
                () -> assertThrows(InvalidInputException.class, () -> Validator.validatePin("1111")));
        test("VAL-09 PIN with a letter rejected",
                () -> assertThrows(InvalidInputException.class, () -> Validator.validatePin("12a4")));
        test("VAL-10 amount 0 rejected", () -> assertThrows(InvalidAmountException.class,
                () -> Validator.checkAmount(0, Limits.MAX_SPEND_PER_TXN)));
        test("VAL-11 amount above per-txn limit rejected", () -> assertThrows(TransactionLimitExceededException.class,
                () -> Validator.checkAmount(Limits.MAX_SPEND_PER_TXN + 1, Limits.MAX_SPEND_PER_TXN)));
        test("VAL-12 amount exactly at limit accepted",
                () -> Validator.checkAmount(Limits.MAX_SPEND_PER_TXN, Limits.MAX_SPEND_PER_TXN));
        test("VAL-13 date '05-12-2026' parsed",
                () -> assertEquals(LocalDate.of(2026, 12, 5), Validator.parseDate("05-12-2026")));
        test("VAL-14 impossible date '31-02-2026' rejected",
                () -> assertThrows(InvalidInputException.class, () -> Validator.parseDate("31-02-2026")));
        test("VAL-15 start date after end date rejected", () -> assertThrows(InvalidInputException.class,
                () -> Validator.checkDateRange(LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 1))));
        test("VAL-16 blank and 51-character text rejected", () -> {
            assertThrows(InvalidInputException.class, () -> Validator.validateText("   ", "Reason"));
            assertThrows(InvalidInputException.class, () -> Validator.validateText("x".repeat(51), "Reason"));
        });
        test("VAL-17 cap above max wallet balance rejected", () -> assertThrows(InvalidAmountException.class,
                () -> Validator.checkCapOrThreshold(Limits.MAX_WALLET_BALANCE + 1)));
    }

    // ===================== Phase 1: models =====================

    static void walletTests() {
        test("WAL-01 credit then debit updates balance", () -> {
            Wallet w = new Wallet("WAL0001", "USR0001");
            w.credit(10_000);
            w.debit(2_550);
            assertEquals(7_450L, w.getBalancePaise());
        });
        test("WAL-02 debit more than balance rejected, balance unchanged", () -> {
            Wallet w = new Wallet("WAL0001", "USR0001");
            w.credit(1_000);
            assertThrows(InsufficientBalanceException.class, () -> w.debit(1_001));
            assertEquals(1_000L, w.getBalancePaise());
        });
        test("WAL-03 credit above max wallet balance rejected, balance unchanged", () -> {
            Wallet w = new Wallet("WAL0001", "USR0001");
            w.credit(Limits.MAX_WALLET_BALANCE);
            assertThrows(WalletLimitExceededException.class, () -> w.credit(1));
            assertEquals(Limits.MAX_WALLET_BALANCE, w.getBalancePaise());
        });
        test("WAL-04 credit of 0 and negative rejected", () -> {
            Wallet w = new Wallet("WAL0001", "USR0001");
            assertThrows(InvalidAmountException.class, () -> w.credit(0));
            assertThrows(InvalidAmountException.class, () -> w.credit(-500));
        });
    }

    static void userTests() {
        test("USR-01 correct PIN accepted and resets wrong attempts", () -> {
            Parent p = newParent();
            assertThrows(InvalidPinException.class, () -> p.verifyPin("9999"));
            p.verifyPin("1234");
            assertEquals(0, p.getFailedAttempts());
        });
        test("USR-02 3rd wrong PIN locks; then even the correct PIN is refused", () -> {
            Parent p = newParent();
            assertThrows(InvalidPinException.class, () -> p.verifyPin("0001"));
            assertThrows(InvalidPinException.class, () -> p.verifyPin("0002"));
            assertThrows(AccountLockedException.class, () -> p.verifyPin("0003"));
            assertTrue(p.isLocked(), "account should be locked");
            assertThrows(AccountLockedException.class, () -> p.verifyPin("1234"));
        });
        test("USR-03 unlock allows login again", () -> {
            Parent p = newParent();
            for (int i = 0; i < Limits.MAX_PIN_ATTEMPTS; i++) {
                assertThrows(Exception.class, () -> p.verifyPin("0000"));
            }
            p.unlock();
            p.verifyPin("1234");
            assertTrue(!p.isLocked(), "account should be unlocked");
        });
        test("USR-04 change PIN: same-as-old rejected, new PIN works, old PIN fails", () -> {
            Parent p = newParent();
            assertThrows(InvalidInputException.class, () -> p.changePin("1234", "1234"));
            p.changePin("1234", "4821");
            p.verifyPin("4821");
            assertThrows(InvalidPinException.class, () -> p.verifyPin("1234"));
        });
        test("USR-05 unread notifications and mark all read", () -> {
            Parent p = newParent();
            p.addNotification(new Notification("NTF0001", p.getUserId(), NotificationType.REQUEST_RECEIVED, "hi"));
            assertEquals(1, p.getUnreadNotifications().size());
            p.markAllRead();
            assertEquals(0, p.getUnreadNotifications().size());
            assertEquals(1, p.getInbox().size());
        });
        test("USR-06 PIN hash is salted: same PIN, different hash, and never the PIN itself", () -> {
            Parent a = newParent();
            Parent b = newParent();
            String hashA = (String) userField("pinHash").get(a);
            assertTrue(!hashA.equals(userField("pinHash").get(b)), "same PIN must give different hashes");
            assertTrue(!hashA.contains("1234") && !hashA.equals(String.valueOf("1234".hashCode())),
                    "hash must not reveal the PIN");
        });
        test("USR-07 old unsalted save: correct PIN still works and is upgraded; wrong PIN still fails", () -> {
            Parent p = newParent();
            userField("pinSalt").set(p, null);   // make it look like a user from an old save file
            userField("pinHash").set(p, String.valueOf("1234".hashCode()));
            assertTrue(p.usesOldPinFormat(), "should start in the old format");
            assertThrows(InvalidPinException.class, () -> p.verifyPin("9999"));
            p.verifyPin("1234");
            assertTrue(!p.usesOldPinFormat(), "correct login should upgrade the hash");
            p.verifyPin("1234");
            assertThrows(InvalidPinException.class, () -> p.verifyPin("9999"));
        });
        test("PAR-01 6th child rejected", () -> {
            Parent p = newParent();
            for (int i = 1; i <= Limits.MAX_CHILDREN_PER_PARENT; i++) {
                p.addChild("USR10" + i);
            }
            assertThrows(ChildLimitExceededException.class, () -> p.addChild("USR199"));
            assertTrue(p.isParentOf("USR101"), "first child should be linked");
        });
    }

    static void studentAndRequestTests() {
        test("STU-01 cap not set -> effective cap is null (no cap)", () -> {
            Student s = newStudent();
            assertEquals(null, s.getEffectiveCap(Category.FOOD, YearMonth.of(2026, 12)));
        });
        test("STU-02 one-month cap raise applies only to that month", () -> {
            Student s = newStudent();
            s.setCap(Category.FOOD, 2_000_00);
            s.addCapIncrease(Category.FOOD, YearMonth.of(2026, 12), 500_00);
            assertEquals(2_500_00L, s.getEffectiveCap(Category.FOOD, YearMonth.of(2026, 12)));
            assertEquals(2_000_00L, s.getEffectiveCap(Category.FOOD, YearMonth.of(2027, 1)));
            assertEquals(null, s.getEffectiveCap(Category.TRAVEL, YearMonth.of(2026, 12)));  // TRAVEL never set
        });
        test("REQ-01 approve works once; second approve and later reject rejected", () -> {
            MoneyRequest r = new MoneyRequest("REQ0001", "USR0002", "USR0001", 500_00, Category.FOOD, "Canteen");
            r.approve();
            assertEquals(RequestStatus.APPROVED, r.getStatus());
            assertThrows(InvalidRequestStateException.class, r::approve);
            assertThrows(InvalidRequestStateException.class, () -> r.reject("no"));
        });
    }

    // ===================== Phase 2: data, notifications, accounts =====================

    static void authTests() {
        test("AUTH-01 register parent: stored, found by mobile, empty wallet", () -> {
            setup();
            assertEquals("PARENT", store.findByMobile("9876543210").getRole());
            assertEquals(0L, parent.getWallet().getBalancePaise());
        });
        test("AUTH-02 duplicate mobile rejected", () -> {
            setup();
            assertThrows(DuplicateUserException.class, () -> auth.registerParent("Other", "9876543210", "4821"));
        });
        test("AUTH-03 invalid mobile and weak PIN rejected at registration", () -> {
            setup();
            assertThrows(InvalidInputException.class, () -> auth.registerParent("Other", "5876543210", "4821"));
            assertThrows(InvalidInputException.class, () -> auth.registerParent("Other", "9000000001", "1111"));
        });
        test("AUTH-04 add child: linked both ways", () -> {
            setup();
            assertTrue(parent.isParentOf(child.getUserId()), "parent should list the child");
            assertEquals(parent.getUserId(), child.getParentId());
        });
        test("AUTH-05 6th child rejected and NOT stored", () -> {
            setup();   // setup already adds 1 child
            for (int i = 2; i <= Limits.MAX_CHILDREN_PER_PARENT; i++) {
                auth.addChild(parent, "Kid", "912345670" + i, "1357");
            }
            assertThrows(ChildLimitExceededException.class, () -> auth.addChild(parent, "Extra", "9000000009", "1357"));
            assertTrue(!store.isMobileTaken("9000000009"), "rejected child must not be stored");
        });
        test("AUTH-06 login: correct PIN works, wrong PIN and unknown mobile rejected", () -> {
            setup();
            assertEquals(parent, auth.login("9876543210", "1234"));
            assertThrows(InvalidPinException.class, () -> auth.login("9876543210", "9999"));
            assertThrows(UserNotFoundException.class, () -> auth.login("9000000000", "1234"));
        });
        test("AUTH-07 child locks after 3 wrong PINs; child AND parent notified once", () -> {
            setup();
            lockByWrongPins(child.getMobile());
            assertTrue(child.isLocked(), "child should be locked");
            assertThrows(AccountLockedException.class, () -> auth.login(child.getMobile(), "1357"));
            assertEquals(1, countInbox(child, NotificationType.ACCOUNT_LOCKED));
            assertEquals(1, countInbox(parent, NotificationType.ACCOUNT_LOCKED));
        });
        test("AUTH-08 parent unlocks child, child can log in", () -> {
            setup();
            lockByWrongPins(child.getMobile());
            auth.unlockChild(parent, child.getUserId());
            assertEquals(child, auth.login(child.getMobile(), "1357"));
        });
        test("AUTH-09 unlocking another parent's child rejected", () -> {
            setup();
            Parent other = auth.registerParent("Other Parent", "9000000001", "4821");
            lockByWrongPins(child.getMobile());
            assertThrows(UnauthorizedActionException.class, () -> auth.unlockChild(other, child.getUserId()));
        });
        test("AUTH-10 locked parent: still locked at 29 min, unlocked at 30 min", () -> {
            setup();
            LocalDateTime t = LocalDateTime.of(2026, 12, 1, 10, 0);
            lockAt(parent, t);
            assertThrows(AccountLockedException.class, () -> parent.verifyPin("1234", t.plusMinutes(29)));
            parent.verifyPin("1234", t.plusMinutes(30));
            assertTrue(!parent.isLocked(), "parent should be unlocked after 30 minutes");
        });
        test("AUTH-11 after auto-unlock, wrong-PIN counter starts fresh", () -> {
            setup();
            LocalDateTime t = LocalDateTime.of(2026, 12, 1, 10, 0);
            lockAt(parent, t);
            assertThrows(InvalidPinException.class, () -> parent.verifyPin("0001", t.plusMinutes(31)));
            assertEquals(1, parent.getFailedAttempts());
            assertTrue(!parent.isLocked(), "one wrong PIN after unlock must not lock again");
        });
        test("AUTH-12 locked STUDENT does not auto-unlock, even after a day", () -> {
            setup();
            LocalDateTime t = LocalDateTime.of(2026, 12, 1, 10, 0);
            lockAt(child, t);
            assertThrows(AccountLockedException.class, () -> child.verifyPin("1357", t.plusDays(1)));
        });
        test("AUTH-13 change PIN through the service", () -> {
            setup();
            auth.changePin(parent, "1234", "4821");
            assertEquals(parent, auth.login("9876543210", "4821"));
        });
        test("AUTH-14 set caps and threshold for own child; invalid value and other's child rejected", () -> {
            setup();
            auth.setCategoryCap(parent, child.getUserId(), Category.FOOD, 2_000_00);
            auth.setLowBalanceThreshold(parent, child.getUserId(), 500_00);
            assertEquals(2_000_00L, child.getCap(Category.FOOD));
            assertEquals(500_00L, child.getLowBalanceThreshold());
            assertThrows(InvalidAmountException.class, () -> auth.setCategoryCap(parent, child.getUserId(),
                    Category.FOOD, Limits.MAX_WALLET_BALANCE + 1));
            Parent other = auth.registerParent("Other Parent", "9000000001", "4821");
            assertThrows(UnauthorizedActionException.class,
                    () -> auth.setCategoryCap(other, child.getUserId(), Category.FOOD, 100));
        });
        test("NTF-01 notification lands unread in the right inbox with an ID", () -> {
            setup();
            notifier.notify(parent.getUserId(), NotificationType.REQUEST_RECEIVED, "hello");
            assertEquals(1, parent.getUnreadNotifications().size());
            assertEquals("NTF0001", parent.getInbox().get(0).getId());
            assertEquals(0, child.getInbox().size());
        });
    }

    // ===================== Phase 3: money =====================

    static void addMoneyAndTransferTests() {
        test("ADD-01 add money: wallet credited, SUCCESS entry from BANK", () -> {
            setup();
            tx.addMoney(parent, 10_000_00);
            assertEquals(10_000_00L, parent.getWallet().getBalancePaise());
            assertEquals(TransactionStatus.SUCCESS, lastTxn().getStatus());
            assertEquals(Transaction.BANK, lastTxn().getFromUserId());
        });
        test("ADD-02 add 0 and negative rejected; FAILED entries recorded", () -> {
            setup();
            assertThrows(InvalidAmountException.class, () -> tx.addMoney(parent, 0));
            assertThrows(InvalidAmountException.class, () -> tx.addMoney(parent, -500));
            assertEquals(TransactionStatus.FAILED, lastTxn().getStatus());
            assertEquals(2, store.getLedger().size());
            assertEquals(0L, parent.getWallet().getBalancePaise());
        });
        test("ADD-03 add above Rs 50,000 per-txn limit rejected", () -> {
            setup();
            assertThrows(TransactionLimitExceededException.class,
                    () -> tx.addMoney(parent, Limits.MAX_ADD_MONEY_PER_TXN + 1));
        });
        test("ADD-04 add that would pass the Rs 2 lakh wallet max rejected, balance unchanged", () -> {
            setup();
            for (int i = 0; i < 4; i++) {
                tx.addMoney(parent, 50_000_00);   // now exactly at the 2 lakh maximum
            }
            assertThrows(WalletLimitExceededException.class, () -> tx.addMoney(parent, 1_00));
            assertEquals(Limits.MAX_WALLET_BALANCE, parent.getWallet().getBalancePaise());
        });
        test("TRF-01 transfer: parent debited, child credited, child notified", () -> {
            setup();
            tx.addMoney(parent, 10_000_00);
            tx.transferToChild(parent, child.getUserId(), 3_000_00, "Pocket money");
            assertEquals(7_000_00L, parent.getWallet().getBalancePaise());
            assertEquals(3_000_00L, child.getWallet().getBalancePaise());
            assertEquals(1, countInbox(child, NotificationType.MONEY_RECEIVED));
        });
        test("TRF-02 transfer to someone else's child rejected, nothing moves", () -> {
            setup();
            Parent other = auth.registerParent("Other Parent", "9000000001", "4821");
            tx.addMoney(other, 10_000_00);
            assertThrows(UnauthorizedActionException.class,
                    () -> tx.transferToChild(other, child.getUserId(), 1_000_00, ""));
            assertEquals(10_000_00L, other.getWallet().getBalancePaise());
            assertEquals(TransactionStatus.FAILED, lastTxn().getStatus());
        });
        test("TRF-03 transfer more than parent balance rejected", () -> {
            setup();
            tx.addMoney(parent, 500_00);
            assertThrows(InsufficientBalanceException.class,
                    () -> tx.transferToChild(parent, child.getUserId(), 600_00, ""));
            assertEquals(500_00L, parent.getWallet().getBalancePaise());
        });
        test("TRF-04 transfer above Rs 15,000 per-txn limit rejected", () -> {
            setup();
            tx.addMoney(parent, 20_000_00);
            assertThrows(TransactionLimitExceededException.class, () -> tx.transferToChild(parent,
                    child.getUserId(), Limits.MAX_TRANSFER_TO_CHILD_PER_TXN + 1, ""));
        });
        test("TRF-05 ROLLBACK (simulated credit failure): both balances unchanged, entry ROLLED_BACK", () -> {
            setup();
            tx.addMoney(parent, 10_000_00);
            TransactionService.simulateCreditFailure = true;
            try {
                assertThrows(TransactionFailedException.class,
                        () -> tx.transferToChild(parent, child.getUserId(), 2_000_00, ""));
            } finally {
                TransactionService.simulateCreditFailure = false;   // never leak demo mode into other tests
            }
            assertEquals(10_000_00L, parent.getWallet().getBalancePaise());
            assertEquals(0L, child.getWallet().getBalancePaise());
            assertEquals(TransactionStatus.ROLLED_BACK, lastTxn().getStatus());
            assertEquals(0, countInbox(child, NotificationType.MONEY_RECEIVED));
        });
        test("TRF-06 ROLLBACK (real cause): child wallet near max, money returns to parent", () -> {
            setup();
            child.getWallet().credit(Limits.MAX_WALLET_BALANCE - 100_00);   // test shortcut: child almost full
            tx.addMoney(parent, 10_000_00);
            assertThrows(TransactionFailedException.class,
                    () -> tx.transferToChild(parent, child.getUserId(), 500_00, ""));
            assertEquals(10_000_00L, parent.getWallet().getBalancePaise());
            assertEquals(Limits.MAX_WALLET_BALANCE - 100_00, child.getWallet().getBalancePaise());
            assertEquals(TransactionStatus.ROLLED_BACK, lastTxn().getStatus());
        });
        test("TRF-07 note longer than 50 characters rejected and recorded as FAILED", () -> {
            setup();
            tx.addMoney(parent, 1_000_00);
            assertThrows(InvalidInputException.class,
                    () -> tx.transferToChild(parent, child.getUserId(), 100_00, "x".repeat(51)));
            assertEquals(TransactionStatus.FAILED, lastTxn().getStatus());
        });
    }

    static void spendTests() {
        test("SPD-01 valid spend: balance reduced, SUCCESS entry with merchant and category", () -> {
            fundedChild(2_000_00);
            tx.spend(child, Category.FOOD, "Canteen", 150_50);
            assertEquals(1_849_50L, child.getWallet().getBalancePaise());
            assertEquals("Canteen", lastTxn().getToUserId());
            assertEquals(Category.FOOD, lastTxn().getCategory());
        });
        test("SPD-02 spend over cap BLOCKED: FAILED entry, parent gets SPEND_BLOCKED, balance unchanged", () -> {
            fundedChild(5_000_00);
            auth.setCategoryCap(parent, child.getUserId(), Category.FOOD, 1_000_00);
            tx.spend(child, Category.FOOD, "Canteen", 900_00);
            assertThrows(CategoryLimitExceededException.class, () -> tx.spend(child, Category.FOOD, "Cafe", 200_00));
            assertEquals(TransactionStatus.FAILED, lastTxn().getStatus());
            assertEquals(1, countInbox(parent, NotificationType.SPEND_BLOCKED));
            assertEquals(4_100_00L, child.getWallet().getBalancePaise());
        });
        test("SPD-03 spend EXACTLY up to the cap allowed", () -> {
            fundedChild(5_000_00);
            auth.setCategoryCap(parent, child.getUserId(), Category.TRAVEL, 1_000_00);
            tx.spend(child, Category.TRAVEL, "Metro", 1_000_00);
            assertEquals(TransactionStatus.SUCCESS, lastTxn().getStatus());
        });
        test("SPD-04 spend above Rs 5,000 per-txn limit rejected", () -> {
            fundedChild(10_000_00);
            assertThrows(TransactionLimitExceededException.class,
                    () -> tx.spend(child, Category.MISC, "Shop", Limits.MAX_SPEND_PER_TXN + 1));
        });
        test("SPD-05 spend more than balance rejected; parent NOT sent SPEND_BLOCKED", () -> {
            fundedChild(100_00);
            auth.setCategoryCap(parent, child.getUserId(), Category.FOOD, 50_00);
            assertThrows(InsufficientBalanceException.class, () -> tx.spend(child, Category.FOOD, "Cafe", 200_00));
            assertEquals(0, countInbox(parent, NotificationType.SPEND_BLOCKED));
        });
        test("SPD-06 monthly cap ignores LAST month's spending", () -> {
            fundedChild(5_000_00);
            auth.setCategoryCap(parent, child.getUserId(), Category.FOOD, 1_000_00);
            LocalDateTime lastMonth = YearMonth.now().minusMonths(1).atDay(15).atTime(12, 0);
            store.addTransaction(new Transaction(store.nextId(IdGenerator.TRANSACTION), TransactionType.SPEND,
                    child.getUserId(), "Cafe", 1_000_00, Category.FOOD, TransactionStatus.SUCCESS, "old", lastMonth));
            tx.spend(child, Category.FOOD, "Canteen", 1_000_00);   // full cap available again this month
            assertEquals(TransactionStatus.SUCCESS, lastTxn().getStatus());
        });
        test("SPD-07 no cap set: spending allowed (only per-txn limit applies)", () -> {
            fundedChild(5_000_00);
            tx.spend(child, Category.MISC, "Bookshop", 4_000_00);
            assertEquals(1_000_00L, child.getWallet().getBalancePaise());
        });
        test("SPD-08 cap of 0 blocks every spend in that category", () -> {
            fundedChild(1_000_00);
            auth.setCategoryCap(parent, child.getUserId(), Category.MISC, 0);
            assertThrows(CategoryLimitExceededException.class, () -> tx.spend(child, Category.MISC, "Shop", 1_00));
        });
        test("SPD-09 blank merchant name rejected and recorded as FAILED", () -> {
            fundedChild(1_000_00);
            assertThrows(InvalidInputException.class, () -> tx.spend(child, Category.FOOD, "   ", 10_00));
            assertEquals(TransactionStatus.FAILED, lastTxn().getStatus());
        });
    }

    static void alertTests() {
        test("ALR-01 low-balance alert: fires once, re-arms after top-up, fires again", () -> {
            fundedChild(1_000_00);
            auth.setLowBalanceThreshold(parent, child.getUserId(), 500_00);
            tx.spend(child, Category.FOOD, "Cafe", 600_00);    // 400 left: below 500 -> alert
            tx.spend(child, Category.FOOD, "Cafe", 100_00);    // 300 left: still below, no 2nd alert
            assertEquals(1, countInbox(parent, NotificationType.LOW_BALANCE));
            tx.transferToChild(parent, child.getUserId(), 1_000_00, "");   // 1300: recovered, re-armed
            tx.spend(child, Category.FOOD, "Cafe", 1_000_00);  // 300 left: alert again
            assertEquals(2, countInbox(parent, NotificationType.LOW_BALANCE));
        });
        test("ALR-02 80% alert fires once per category per month", () -> {
            fundedChild(5_000_00);
            auth.setCategoryCap(parent, child.getUserId(), Category.FOOD, 1_000_00);
            tx.spend(child, Category.FOOD, "Cafe", 800_00);    // 80%
            tx.spend(child, Category.FOOD, "Cafe", 100_00);    // 90%, no 2nd alert
            assertEquals(1, countInbox(parent, NotificationType.CATEGORY_NEAR_LIMIT));
            assertEquals(0, countInbox(parent, NotificationType.CATEGORY_LIMIT_REACHED));
        });
        test("ALR-03 100% alert fires once; jumping straight to 100% sends no 80% alert", () -> {
            fundedChild(5_000_00);
            auth.setCategoryCap(parent, child.getUserId(), Category.TRAVEL, 1_000_00);
            tx.spend(child, Category.TRAVEL, "Metro", 1_000_00);   // 0% -> 100%
            assertEquals(1, countInbox(parent, NotificationType.CATEGORY_LIMIT_REACHED));
            assertEquals(0, countInbox(parent, NotificationType.CATEGORY_NEAR_LIMIT));
            assertThrows(CategoryLimitExceededException.class, () -> tx.spend(child, Category.TRAVEL, "Bus", 1_00));
            assertEquals(1, countInbox(parent, NotificationType.CATEGORY_LIMIT_REACHED));
        });
    }

    // ===================== Phase 4: requests and reports =====================

    static void requestServiceTests() {
        test("REQ-02 create request: PENDING, parent gets REQUEST_RECEIVED", () -> {
            setup();
            MoneyRequest r = req.createRequest(child, 500_00, Category.FOOD, "Canteen this week");
            assertEquals(RequestStatus.PENDING, r.getStatus());
            assertEquals(1, countInbox(parent, NotificationType.REQUEST_RECEIVED));
        });
        test("REQ-03 create with 0 amount, blank reason, or above Rs 15,000 rejected", () -> {
            setup();
            assertThrows(InvalidAmountException.class, () -> req.createRequest(child, 0, Category.FOOD, "x"));
            assertThrows(InvalidInputException.class, () -> req.createRequest(child, 100_00, Category.FOOD, " "));
            assertThrows(TransactionLimitExceededException.class, () -> req.createRequest(child,
                    Limits.MAX_TRANSFER_TO_CHILD_PER_TXN + 1, Category.FOOD, "Laptop"));
            assertEquals(0, store.getRequests().size());
        });
        test("REQ-04 approve: money moves, APPROVED, REQUEST_PAYOUT entry with category, student notified", () -> {
            setup();
            tx.addMoney(parent, 5_000_00);
            MoneyRequest r = req.createRequest(child, 500_00, Category.TRAVEL, "Train ticket");
            req.approve(parent, r.getRequestId());
            assertEquals(RequestStatus.APPROVED, r.getStatus());
            assertEquals(500_00L, child.getWallet().getBalancePaise());
            assertEquals(TransactionType.REQUEST_PAYOUT, lastTxn().getType());
            assertEquals(Category.TRAVEL, lastTxn().getCategory());
            assertEquals(1, countInbox(child, NotificationType.REQUEST_APPROVED));
        });
        test("REQ-05 reject: REJECTED with remark, no money moves, student notified", () -> {
            setup();
            tx.addMoney(parent, 5_000_00);
            MoneyRequest r = req.createRequest(child, 500_00, Category.MISC, "Game");
            req.reject(parent, r.getRequestId(), "Not this month");
            assertEquals(RequestStatus.REJECTED, r.getStatus());
            assertEquals("Not this month", r.getParentRemark());
            assertEquals(5_000_00L, parent.getWallet().getBalancePaise());
            assertEquals(1, countInbox(child, NotificationType.REQUEST_REJECTED));
        });
        test("REQ-06 approving twice rejected; money sent only once", () -> {
            setup();
            tx.addMoney(parent, 5_000_00);
            MoneyRequest r = req.createRequest(child, 500_00, Category.FOOD, "Canteen");
            req.approve(parent, r.getRequestId());
            assertThrows(InvalidRequestStateException.class, () -> req.approve(parent, r.getRequestId()));
            assertEquals(500_00L, child.getWallet().getBalancePaise());
        });
        test("REQ-07 another parent cannot approve this child's request", () -> {
            setup();
            Parent other = auth.registerParent("Other Parent", "9000000001", "4821");
            tx.addMoney(other, 5_000_00);
            MoneyRequest r = req.createRequest(child, 500_00, Category.FOOD, "Canteen");
            assertThrows(UnauthorizedActionException.class, () -> req.approve(other, r.getRequestId()));
            assertEquals(RequestStatus.PENDING, r.getStatus());
        });
        test("REQ-08 approve with too little parent balance: request stays PENDING", () -> {
            setup();
            tx.addMoney(parent, 100_00);
            MoneyRequest r = req.createRequest(child, 500_00, Category.FOOD, "Canteen");
            assertThrows(InsufficientBalanceException.class, () -> req.approve(parent, r.getRequestId()));
            assertEquals(RequestStatus.PENDING, r.getStatus());
            assertEquals(0L, child.getWallet().getBalancePaise());
        });
        test("REQ-09 unknown request ID rejected", () -> {
            setup();
            assertThrows(RequestNotFoundException.class, () -> req.approve(parent, "REQ9999"));
        });
        test("REQ-10 pending list shows only this parent's PENDING requests", () -> {
            setup();
            tx.addMoney(parent, 5_000_00);
            MoneyRequest a = req.createRequest(child, 100_00, Category.FOOD, "a");
            req.createRequest(child, 200_00, Category.FOOD, "b");
            req.approve(parent, a.getRequestId());
            Parent other = auth.registerParent("Other Parent", "9000000001", "4821");
            assertEquals(1, req.getPendingRequests(parent).size());
            assertEquals(0, req.getPendingRequests(other).size());
        });
        test("REQ-11 resolved requests: only this parent's decided ones, newest decision first", () -> {
            setup();
            tx.addMoney(parent, 5_000_00);
            MoneyRequest a = req.createRequest(child, 100_00, Category.FOOD, "a");
            MoneyRequest b = req.createRequest(child, 200_00, Category.FOOD, "b");
            req.createRequest(child, 300_00, Category.FOOD, "still pending");
            req.approve(parent, a.getRequestId());
            Thread.sleep(5);   // so the two decisions get different times
            req.reject(parent, b.getRequestId(), "no");
            List<MoneyRequest> resolved = req.getResolvedRequests(parent);
            assertEquals(2, resolved.size());
            assertEquals(b.getRequestId(), resolved.get(0).getRequestId());
            Parent other = auth.registerParent("Other Parent", "9000000001", "4821");
            assertEquals(0, req.getResolvedRequests(other).size());
        });
    }

    static void capRaiseTests() {
        test("CAP-01 approve + YES raise: cap goes up this month, the spend now allowed", () -> {
            fundedChild(2_000_00);
            auth.setCategoryCap(parent, child.getUserId(), Category.FOOD, 1_000_00);
            tx.spend(child, Category.FOOD, "Canteen", 1_000_00);          // cap fully used
            MoneyRequest r = req.createRequest(child, 500_00, Category.FOOD, "Exam week snacks");
            req.approve(parent, r.getRequestId());
            req.raiseCapForApprovedRequest(parent, r.getRequestId());
            assertEquals(1_500_00L, child.getEffectiveCap(Category.FOOD, YearMonth.now()));
            tx.spend(child, Category.FOOD, "Canteen", 500_00);
            assertEquals(TransactionStatus.SUCCESS, lastTxn().getStatus());
        });
        test("CAP-02 approve + NO raise: money arrives but the cap still blocks the spend", () -> {
            fundedChild(2_000_00);
            auth.setCategoryCap(parent, child.getUserId(), Category.FOOD, 1_000_00);
            tx.spend(child, Category.FOOD, "Canteen", 1_000_00);
            MoneyRequest r = req.createRequest(child, 500_00, Category.FOOD, "Exam week snacks");
            req.approve(parent, r.getRequestId());
            assertEquals(1_000_00L, child.getEffectiveCap(Category.FOOD, YearMonth.now()));
            assertThrows(CategoryLimitExceededException.class, () -> tx.spend(child, Category.FOOD, "Cafe", 500_00));
        });
        test("CAP-03 raise does NOT carry into next month", () -> {
            setup();
            tx.addMoney(parent, 5_000_00);
            auth.setCategoryCap(parent, child.getUserId(), Category.FOOD, 1_000_00);
            MoneyRequest r = req.createRequest(child, 500_00, Category.FOOD, "Snacks");
            req.approve(parent, r.getRequestId());
            req.raiseCapForApprovedRequest(parent, r.getRequestId());
            assertEquals(1_000_00L, child.getEffectiveCap(Category.FOOD, YearMonth.now().plusMonths(1)));
        });
        test("CAP-04 raise twice, raise on PENDING, raise with no cap set: all rejected", () -> {
            setup();
            tx.addMoney(parent, 5_000_00);
            MoneyRequest pending = req.createRequest(child, 100_00, Category.FOOD, "a");
            assertThrows(InvalidInputException.class,      // no FOOD cap set yet
                    () -> req.raiseCapForApprovedRequest(parent, pending.getRequestId()));
            auth.setCategoryCap(parent, child.getUserId(), Category.FOOD, 1_000_00);
            assertThrows(InvalidRequestStateException.class,
                    () -> req.raiseCapForApprovedRequest(parent, pending.getRequestId()));
            req.approve(parent, pending.getRequestId());
            req.raiseCapForApprovedRequest(parent, pending.getRequestId());
            assertThrows(InvalidRequestStateException.class,
                    () -> req.raiseCapForApprovedRequest(parent, pending.getRequestId()));
            assertEquals(1_100_00L, child.getEffectiveCap(Category.FOOD, YearMonth.now()));
        });
    }

    static void reportTests() {
        test("RPT-01 mini statement: last 5, newest first", () -> {
            fundedChild(5_000_00);   // child's ledger so far: 1 transfer in
            for (int i = 1; i <= 6; i++) {
                tx.spend(child, Category.MISC, "Shop " + i, i * 1_00);
            }
            List<Transaction> mini = reports.getMiniStatement(child);
            assertEquals(5, mini.size());
            assertEquals("Shop 6", mini.get(0).getToUserId());
            assertEquals("Shop 2", mini.get(4).getToUserId());
        });
        test("RPT-02 history filters: by type, category and status", () -> {
            fundedChild(5_000_00);
            auth.setCategoryCap(parent, child.getUserId(), Category.FOOD, 100_00);
            tx.spend(child, Category.FOOD, "Cafe", 50_00);
            tx.spend(child, Category.TRAVEL, "Metro", 30_00);
            assertThrows(CategoryLimitExceededException.class, () -> tx.spend(child, Category.FOOD, "Cafe", 90_00));
            assertEquals(3, reports.getHistory(child, TransactionType.SPEND, null, null, null, null).size());
            assertEquals(2, reports.getHistory(child, null, Category.FOOD, null, null, null).size());
            assertEquals(1, reports.getHistory(child, null, null, TransactionStatus.FAILED, null, null).size());
            assertEquals(1, reports.getHistory(child, TransactionType.TRANSFER_TO_CHILD, null, null, null, null).size());
        });
        test("RPT-03 history date range includes both end days, excludes outside days", () -> {
            setup();
            LocalDateTime d1 = LocalDateTime.of(2026, 11, 10, 9, 0);
            LocalDateTime d2 = LocalDateTime.of(2026, 11, 20, 9, 0);
            LocalDateTime d3 = LocalDateTime.of(2026, 11, 30, 23, 59);
            for (LocalDateTime d : List.of(d1, d2, d3)) {
                store.addTransaction(new Transaction(store.nextId(IdGenerator.TRANSACTION), TransactionType.SPEND,
                        child.getUserId(), "Cafe", 10_00, Category.FOOD, TransactionStatus.SUCCESS, "", d));
            }
            List<Transaction> range = reports.getHistory(child, null, null, null,
                    LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 30));
            assertEquals(2, range.size());
            assertEquals(d3, range.get(0).getTimestamp());
        });
        test("RPT-04 history never shows another user's transactions", () -> {
            fundedChild(1_000_00);
            Student sister = auth.addChild(parent, "Diya", "9123456781", "2468");
            tx.transferToChild(parent, sister.getUserId(), 300_00, "");
            assertEquals(1, reports.getHistory(sister, null, null, null, null, null).size());
            assertEquals(1, reports.getHistory(child, null, null, null, null, null).size());
        });
        test("RPT-05 monthly report totals: spent, cap, remaining, %, received, blocked", () -> {
            fundedChild(3_000_00);
            auth.setCategoryCap(parent, child.getUserId(), Category.FOOD, 1_000_00);
            tx.spend(child, Category.FOOD, "Cafe", 400_00);
            tx.spend(child, Category.TRAVEL, "Metro", 250_00);
            assertThrows(CategoryLimitExceededException.class, () -> tx.spend(child, Category.FOOD, "Cafe", 700_00));
            MonthlyReport m = reports.getMonthlyReport(child, YearMonth.now());
            assertEquals(400_00L, m.getSpent(Category.FOOD));
            assertEquals(600_00L, m.getRemaining(Category.FOOD));
            assertEquals(40, m.getPercentUsed(Category.FOOD));
            assertEquals(null, m.getCap(Category.TRAVEL));
            assertEquals(650_00L, m.getTotalSpent());
            assertEquals(3_000_00L, m.getTotalReceived());
            assertEquals(1, m.getFailedSpends());
        });
        test("RPT-06 last month's report ignores this month", () -> {
            fundedChild(1_000_00);
            tx.spend(child, Category.FOOD, "Cafe", 100_00);
            MonthlyReport last = reports.getMonthlyReport(child, YearMonth.now().minusMonths(1));
            assertEquals(0L, last.getTotalSpent());
            assertEquals(0L, last.getTotalReceived());
        });
        test("RPT-07 progress bar text", () -> {
            assertEquals("[#####-----] 50%", MonthlyReport.progressBar(50));
            assertEquals("[##########] 130%", MonthlyReport.progressBar(130));
        });
        test("RPT-08 notes left = ceil(left*10/cap): full 10, any money left >= 1, empty 0, no cap null", () -> {
            fundedChild(3_000_00);
            auth.setCategoryCap(parent, child.getUserId(), Category.FOOD, 1_000_00);
            auth.setCategoryCap(parent, child.getUserId(), Category.TRAVEL, 500_00);
            assertEquals(10, reports.getMonthlyReport(child, YearMonth.now()).notesLeft(Category.FOOD));
            tx.spend(child, Category.FOOD, "Cafe", 999_00);     // Rs 1 of Rs 1,000 left -> still 1 note
            tx.spend(child, Category.TRAVEL, "Metro", 500_00);  // nothing left -> 0 notes
            MonthlyReport m = reports.getMonthlyReport(child, YearMonth.now());
            assertEquals(1, m.notesLeft(Category.FOOD));
            assertEquals(0, m.notesLeft(Category.TRAVEL));
            assertEquals(null, m.notesLeft(Category.MISC));
        });
        test("RPT-09 total left in limits adds only the categories that have a cap", () -> {
            fundedChild(3_000_00);
            auth.setCategoryCap(parent, child.getUserId(), Category.FOOD, 1_000_00);
            auth.setCategoryCap(parent, child.getUserId(), Category.TRAVEL, 500_00);
            tx.spend(child, Category.FOOD, "Cafe", 300_00);
            tx.spend(child, Category.MISC, "Shop", 900_00);   // no MISC cap: not counted
            assertEquals(1_200_00L, reports.getMonthlyReport(child, YearMonth.now()).getTotalLeftInLimits());
        });
        test("RPT-10 family activity: parent's and children's transactions, newest first, never other families", () -> {
            fundedChild(1_000_00);                                // ADD_MONEY + TRANSFER_TO_CHILD
            tx.spend(child, Category.FOOD, "Cafe", 100_00);       // the child's spend counts too
            Parent other = auth.registerParent("Mrs Rao", "9000000001", "4321");
            tx.addMoney(other, 500_00);                           // another family: must not appear
            List<Transaction> activity = reports.getFamilyActivity(parent, 10);
            assertEquals(3, activity.size());
            assertEquals(TransactionType.SPEND, activity.get(0).getType());
            assertEquals(TransactionType.ADD_MONEY, activity.get(2).getType());
        });
        test("RPT-11 family activity stops at the requested size", () -> {
            fundedChild(1_000_00);
            for (int i = 0; i < 4; i++) {
                tx.spend(child, Category.FOOD, "Cafe", 10_00);
            }
            assertEquals(3, reports.getFamilyActivity(parent, 3).size());
        });
        test("RPT-12 headline names the biggest category: 'Aarav has spent ₹450.00 this month, mostly on food'", () -> {
            fundedChild(1_000_00);
            tx.spend(child, Category.FOOD, "Cafe", 300_00);
            tx.spend(child, Category.TRAVEL, "Metro", 150_00);
            assertEquals("Aarav has spent ₹450.00 this month, mostly on food",
                    reports.getMonthlyReport(child, YearMonth.now()).headline());
        });
        test("RPT-13 headline with no spending, and for a past month", () -> {
            setup();
            assertEquals("Aarav has not spent anything this month",
                    reports.getMonthlyReport(child, YearMonth.now()).headline());
            YearMonth march = YearMonth.of(2026, 3);
            assertEquals("Aarav did not spend anything in March 2026",
                    reports.getMonthlyReport(child, march).headline());
        });
    }

    // ===================== Phase 5: persistence and demo data =====================

    static void persistenceTests() {
        test("PER-01 save -> load keeps balances, ledger, requests, inbox and settings", () -> {
            fundedChild(1_000_00);
            auth.setCategoryCap(parent, child.getUserId(), Category.FOOD, 500_00);
            tx.spend(child, Category.FOOD, "Canteen", 100_00);
            req.createRequest(child, 200_00, Category.FOOD, "Books");
            PersistenceService files = new PersistenceService(tempSaveFile());
            files.save(store);
            DataStore loaded = files.load();
            Student loadedChild = (Student) loaded.findByMobile("9123456780");
            assertEquals(child.getWallet().getBalancePaise(), loadedChild.getWallet().getBalancePaise());
            assertEquals(parent.getWallet().getBalancePaise(),
                    loaded.findByMobile("9876543210").getWallet().getBalancePaise());
            assertEquals(store.getLedger().size(), loaded.getLedger().size());
            assertEquals(1, loaded.getRequests().size());
            assertEquals(parent.getInbox().size(), loaded.findByMobile("9876543210").getInbox().size());
            assertEquals(500_00L, loadedChild.getCap(Category.FOOD));
        });
        test("PER-02 ID counters survive a restart: no repeated IDs", () -> {
            setup();
            tx.addMoney(parent, 100_00);   // TXN0001
            PersistenceService files = new PersistenceService(tempSaveFile());
            files.save(store);
            DataStore loaded = files.load();
            assertEquals("TXN0002", loaded.nextId(IdGenerator.TRANSACTION));
            assertEquals("USR0003", loaded.nextId(IdGenerator.USER));   // parent and child used 0001, 0002
        });
        test("PER-03 PIN and login still work after loading", () -> {
            setup();
            PersistenceService files = new PersistenceService(tempSaveFile());
            files.save(store);
            DataStore loadedStore = files.load();
            AuthService loadedAuth = new AuthService(loadedStore, new NotificationService(loadedStore));
            assertEquals("PARENT", loadedAuth.login("9876543210", "1234").getRole());
            assertThrows(InvalidPinException.class, () -> loadedAuth.login("9876543210", "9999"));
        });
        test("PER-04 no save file -> load returns null with no warning (first run)", () -> {
            PersistenceService files = new PersistenceService(tempSaveFile());
            assertTrue(!files.saveFileExists(), "file should not exist yet");
            assertEquals(null, files.load());
            assertEquals(null, files.getLoadWarning());
        });
        test("PER-05 corrupt file -> renamed to .corrupt.<time>, warning given, starts fresh", () -> {
            Path file = tempSaveFile();
            PersistenceService files = new PersistenceService(file);
            Files.writeString(file, "this is not a save file");
            assertEquals(null, files.load());
            assertTrue(files.getLoadWarning() != null, "a warning should be given");
            assertTrue(!Files.exists(file), "damaged file should have been moved");
            assertEquals(1L, countFiles(file.getParent(), "wallet_data.corrupt."));
        });
        test("PER-06 file holding the wrong kind of object is treated as corrupt", () -> {
            Path file = tempSaveFile();
            PersistenceService files = new PersistenceService(file);
            try (ObjectOutputStream out = new ObjectOutputStream(Files.newOutputStream(file))) {
                out.writeObject("just a String");
            }
            assertEquals(null, files.load());
            assertTrue(files.getLoadWarning() != null, "a warning should be given");
        });
        test("PER-07 save creates the data folder and replaces the old save", () -> {
            setup();
            Path file = newTempFolder().resolve("data").resolve("wallet_data.ser");
            PersistenceService files = new PersistenceService(file);
            files.save(store);
            tx.addMoney(parent, 100_00);
            files.save(store);
            assertEquals(100_00L, files.load().findByMobile("9876543210").getWallet().getBalancePaise());
            assertEquals(0L, countFiles(file.getParent(), "wallet_data.ser.tmp"));   // temp file moved, not left behind
        });
        test("PER-09 lock file: a second copy is refused; after unlock it can start", () -> {
            Path file = tempSaveFile();
            PersistenceService first = new PersistenceService(file);
            PersistenceService second = new PersistenceService(file);
            assertTrue(first.lockForThisProgram(), "first copy should get the lock");
            assertTrue(!second.lockForThisProgram(), "second copy must be refused");
            first.unlock();
            assertTrue(!Files.exists(file.resolveSibling("wallet.lock")), "lock file removed on normal exit");
            assertTrue(second.lockForThisProgram(), "after unlock the next copy can start");
            second.unlock();
        });
    }

    static void persistenceTamperTests() {
        test("PER-08 tampered file with very deep nesting is refused, not a crash", () -> {
            List<Object> deep = new java.util.ArrayList<>();
            List<Object> inner = deep;
            for (int i = 0; i < 200; i++) {   // 200 lists, each inside the previous one
                List<Object> next = new java.util.ArrayList<>();
                inner.add(next);
                inner = next;
            }
            Path file = tempSaveFile();
            try (ObjectOutputStream out = new ObjectOutputStream(Files.newOutputStream(file))) {
                out.writeObject(deep);
            }
            PersistenceService files = new PersistenceService(file);
            assertEquals(null, files.load());
            assertTrue(files.getLoadWarning() != null, "a warning should be given");
        });
    }

    static void demoDataTests() {
        test("DEMO-01 demo logins work and the parent has Rs 20,000", () -> {
            DataStore demo = DemoDataLoader.createDemoData();
            AuthService demoAuth = new AuthService(demo, new NotificationService(demo));
            User sharma = demoAuth.login(DemoDataLoader.PARENT_MOBILE, DemoDataLoader.PARENT_PIN);
            assertEquals(20_000_00L, sharma.getWallet().getBalancePaise());
            assertEquals(2, ((Parent) sharma).getChildIds().size());
            assertEquals("STUDENT", demoAuth.login(DemoDataLoader.AARAV_MOBILE, DemoDataLoader.AARAV_PIN).getRole());
            assertEquals("STUDENT", demoAuth.login(DemoDataLoader.DIYA_MOBILE, DemoDataLoader.DIYA_PIN).getRole());
        });
        test("DEMO-02 demo has a blocked spend, a pending request and parent alerts", () -> {
            DataStore demo = DemoDataLoader.createDemoData();
            Parent sharma = (Parent) demo.findByMobile(DemoDataLoader.PARENT_MOBILE);
            long blocked = demo.getLedger().stream()   // stream: count ledger entries matching the condition
                    .filter(t -> t.getType() == TransactionType.SPEND && t.getStatus() == TransactionStatus.FAILED)
                    .count();
            assertEquals(1L, blocked);
            assertEquals(1, new RequestService(demo, null, null).getPendingRequests(sharma).size());
            assertEquals(1, countInbox(sharma, NotificationType.SPEND_BLOCKED));
            assertEquals(1, countInbox(sharma, NotificationType.CATEGORY_NEAR_LIMIT));
            assertEquals(1, countInbox(sharma, NotificationType.LOW_BALANCE));
            assertEquals(1, countInbox(sharma, NotificationType.REQUEST_RECEIVED));
        });
        test("DEMO-03 no money created or lost: wallets + spending = money added", () -> {
            DataStore demo = DemoDataLoader.createDemoData();
            long wallets = 0;
            for (String mobile : new String[] {"9876543210", "9123456780", "9123456781"}) {
                wallets += demo.findByMobile(mobile).getWallet().getBalancePaise();
            }
            long added = 0;
            long spent = 0;
            for (Transaction t : demo.getLedger()) {
                if (t.getStatus() == TransactionStatus.SUCCESS && t.getType() == TransactionType.ADD_MONEY) {
                    added += t.getAmountPaise();
                } else if (t.getStatus() == TransactionStatus.SUCCESS && t.getType() == TransactionType.SPEND) {
                    spent += t.getAmountPaise();
                }
            }
            assertEquals(added, wallets + spent);
        });
        test("DEMO-04 Diya's MISC cap is left unset (shows the 'cap not set' warning)", () -> {
            Student diya = (Student) DemoDataLoader.createDemoData().findByMobile(DemoDataLoader.DIYA_MOBILE);
            assertEquals(null, diya.getCap(Category.MISC));
            assertEquals(1_500_00L, diya.getCap(Category.TRAVEL));
        });
    }

    // A save-file path inside a new, empty temporary folder: tests never touch the real data/ folder.
    static Path tempSaveFile() throws IOException {
        return newTempFolder().resolve("wallet_data.ser");
    }

    // Every temporary folder the tests create, so deleteTempFolders() can remove them all at the end.
    private static final List<Path> tempFolders = new java.util.ArrayList<>();

    // Creates an empty temporary folder and remembers it for clean-up.
    static Path newTempFolder() throws IOException {
        Path folder = Files.createTempDirectory("pocket-wallet-test");
        tempFolders.add(folder);
        return folder;
    }

    // Deletes the tests' temporary folders. Files.walk lists a folder and everything inside it; sorting in
    // reverse puts the files before their folder, because a folder can only be deleted once it is empty.
    private static void deleteTempFolders() {
        for (Path folder : tempFolders) {
            try (Stream<Path> paths = Files.walk(folder)) {
                paths.sorted(java.util.Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
            } catch (IOException e) {
                System.out.println("Note: could not delete temp folder " + folder);
            }
        }
    }

    // How many files in the folder have names starting with the prefix.
    private static long countFiles(Path folder, String namePrefix) throws IOException {
        try (Stream<Path> files = Files.list(folder)) {   // stream of the folder's entries, closed by the try
            return files.filter(f -> f.getFileName().toString().startsWith(namePrefix)).count();
        }
    }

    // ===================== Phase 7: input readers (the "never crash on bad typing" promise) =====================

    static void inputHelperTests() {
        test("INP-01 menu choice: letters, out-of-range and blank re-prompt; secret 99 accepted", () -> quiet(() -> {
            assertEquals(99, typed("abc\n15\n\n99\n").readMenuChoice(14, 99));
            assertEquals(3, typed("99\n-1\n3\n").readMenuChoice(8, 0));   // students have no secret option
        }));
        test("INP-02 whole number: decimals and int overflow re-prompt", () -> quiet(() ->
                assertEquals(2, typed("1.5\n2147483648\n2\n").readInt("", 1, 3))));
        test("INP-03 amount: 3 decimals, negative, letters re-prompt; then paise returned", () -> quiet(() ->
                assertEquals(25050L, typed("10.555\n-5\nabc\n250.50\n").readAmount(""))));
        test("INP-04 PIN, yes/no and date readers re-prompt on bad input", () -> quiet(() -> {
            assertEquals("4826", typed("12a4\n48\n4826\n").readPin(""));
            assertEquals(true, typed("maybe\nYES\n").readYesNo(""));
            assertEquals(LocalDate.of(2026, 12, 5), typed("32-01-2026\n05-12-2026\n").readDateOrBlank(""));
            assertEquals(null, typed("\n").readDateOrBlank(""));
        }));
        test("INP-05 input that ends mid-prompt throws NoSuchElementException (Main saves and exits)",
                () -> quiet(() -> assertThrows(NoSuchElementException.class, () -> typed("abc\n").readInt("", 1, 3))));
    }

    // An InputHelper that reads the given text instead of the keyboard (each \n is one Enter press).
    private static InputHelper typed(String text) {
        return new InputHelper(new Scanner(text));
    }

    // Runs code with System.out switched off, so the readers' prompts and hints do not clutter the test report.
    private static void quiet(TestBody body) throws Exception {
        PrintStream real = System.out;
        System.setOut(new PrintStream(OutputStream.nullOutputStream()));
        try {
            body.run();
        } finally {
            System.setOut(real);   // always restore, even if the test fails
        }
    }

    // ===================== fixture =====================

    // A fresh in-memory "world" for each service test. Never touches the save file.
    private static DataStore store;
    private static NotificationService notifier;
    private static AuthService auth;
    private static TransactionService tx;
    private static RequestService req;
    private static ReportService reports;
    private static Parent parent;     // Mr Sharma, mobile 9876543210, PIN 1234, wallet empty
    private static Student child;     // Aarav, mobile 9123456780, PIN 1357, wallet empty

    /** Builds a new empty store + services, one parent and one child. Called at the start of each service test. */
    static void setup() throws Exception {
        store = new DataStore();
        notifier = new NotificationService(store);
        auth = new AuthService(store, notifier);
        parent = auth.registerParent("Mr Sharma", "9876543210", "1234");
        child = auth.addChild(parent, "Aarav", "9123456780", "1357");
        tx = new TransactionService(store, notifier);
        req = new RequestService(store, notifier, tx);
        reports = new ReportService(store);
    }

    // setup() + the parent sends the child this much (parent keeps Rs 50,000 minus it).
    private static void fundedChild(long amountPaise) throws Exception {
        setup();
        tx.addMoney(parent, 50_000_00);
        while (amountPaise > 0) {   // a transfer is capped at Rs 15,000, so send in chunks
            long chunk = Math.min(amountPaise, Limits.MAX_TRANSFER_TO_CHILD_PER_TXN);
            tx.transferToChild(parent, child.getUserId(), chunk, "");
            amountPaise -= chunk;
        }
    }

    // The newest ledger entry.
    private static Transaction lastTxn() {
        return store.getLedger().get(store.getLedger().size() - 1);
    }

    // Enters wrong PINs at login until the account locks (the last one throws AccountLockedException).
    private static void lockByWrongPins(String mobile) {
        for (int i = 0; i < Limits.MAX_PIN_ATTEMPTS; i++) {
            assertThrows(Exception.class, () -> auth.login(mobile, "0000"));
        }
    }

    // Locks a user at a chosen time, so tests can "travel" forward in time.
    private static void lockAt(User user, LocalDateTime time) {
        for (int i = 0; i < Limits.MAX_PIN_ATTEMPTS; i++) {
            assertThrows(Exception.class, () -> user.verifyPin("0000", time));
        }
    }

    // How many notifications of one type are in a user's inbox.
    private static int countInbox(User user, NotificationType type) {
        int count = 0;
        for (Notification n : user.getInbox()) {
            if (n.getType() == type) {
                count++;
            }
        }
        return count;
    }

    // ===================== helpers =====================

    private static Parent newParent() {
        return new Parent("USR0001", "Mr Sharma", "9876543210", "1234", new Wallet("WAL0001", "USR0001"));
    }

    private static Student newStudent() {
        return new Student("USR0002", "Aarav", "9123456780", "1357", new Wallet("WAL0002", "USR0002"), "USR0001");
    }

    // ===================== harness =====================

    /** Runs one test and prints PASS or FAIL. Any failed assert or unexpected exception is a FAIL. */
    // Reads a private field of User; only tests do this, to check what is stored.
    static java.lang.reflect.Field userField(String name) throws Exception {
        java.lang.reflect.Field f = model.User.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    static void test(String name, TestBody body) {
        try {
            body.run();
            passed++;
            System.out.println("PASS  " + name);
        } catch (Throwable t) {   // Throwable, so AssertionError (an Error, not an Exception) is caught too
            failed++;
            System.out.println("FAIL  " + name + "  ->  " + t.getMessage());
        }
    }

    /** Fails unless expected equals actual. Use 25L (not 25) when comparing with a long, or Integer != Long. */
    static void assertEquals(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError("expected <" + expected + "> but was <" + actual + ">");
        }
    }

    /** Fails with the message unless the condition is true. */
    static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /**
     * Passes only if the body throws the expected exception type (or a subclass of it).
     * "Class<? extends Exception>" means "the class object of Exception or any of its subclasses".
     */
    static void assertThrows(Class<? extends Exception> expected, TestBody body) {
        try {
            body.run();
        } catch (Exception e) {
            if (expected.isInstance(e)) {
                return;
            }
            throw new AssertionError("expected " + expected.getSimpleName() + " but got " + e);
        }
        throw new AssertionError("expected " + expected.getSimpleName() + " but nothing was thrown");
    }
}
