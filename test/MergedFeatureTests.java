import config.Limits;
import exception.AccountLockedException;
import exception.InvalidInputException;
import exception.InvalidPinException;
import exception.UnauthorizedActionException;
import exception.CategoryLimitExceededException;
import exception.WalletLimitExceededException;
import model.Category;
import model.MoneyRequest;
import model.NotificationType;
import model.Parent;
import model.PayMethod;
import model.RequestStatus;
import model.Student;
import model.Transaction;
import model.TransactionStatus;
import model.TransactionType;
import service.AuthService;
import service.AutoSaver;
import service.DataStore;
import service.FamilyService;
import service.NoteService;
import service.NotificationService;
import service.PersistenceService;
import service.ReceiptService;
import service.ReportService;
import service.RequestService;
import service.TransactionService;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Tests for the features merged in from version 5 (receipts, private notes, rename / remove child,
 * paying outside the family) and for the background AutoSaver thread.
 * Uses TestRunner's harness (test, assertEquals, assertThrows...) and is run from TestRunner.main.
 * Test IDs match docs/TEST_CASES.md.
 */
public class MergedFeatureTests {

    private static DataStore store;
    private static NotificationService notifier;
    private static AuthService auth;
    private static TransactionService tx;
    private static RequestService req;
    private static ReportService reports;
    private static ReceiptService receipts;
    private static NoteService notes;
    private static FamilyService family;
    private static Parent parent;     // Mr Sharma, 9876543210 / 1234, Rs 50,000 minus what the child got
    private static Student child;     // Aarav, 9123456780 / 1357
    private static Parent otherParent;   // a second family: Mrs Rao, 9000000001 / 4321
    private static Student otherChild;   // Kavya, 9000000002 / 2468

    /** Runs every group. */
    static void runAll() {
        receiptTests();
        noteTests();
        familyTests();
        payOutsideTests();
        autoSaverTests();
        oldSaveFileTests();
        mergedUpgradeTests();
    }

    // ===================== receipts =====================

    static void receiptTests() {
        TestRunner.test("RCP-01 receipt code is PW-<date>-<txn id> and different for every transaction", () -> {
            setup(2_000_00);
            Transaction spend = tx.spend(child, Category.FOOD, "Canteen", 120_00);
            String code = ReceiptService.receiptCode(spend);
            TestRunner.assertTrue(code.matches("PW-\\d{8}-TXN\\d{4}"), "bad code " + code);
            List<String> codes = new ArrayList<>();
            for (Transaction t : store.getLedger()) {
                String c = ReceiptService.receiptCode(t);
                TestRunner.assertTrue(!codes.contains(c), "duplicate code " + c);
                codes.add(c);
            }
        });
        TestRunner.test("RCP-02 receipt shows names, amount and status; parent sees child's; other family cannot", () -> {
            setup(2_000_00);
            Transaction spend = tx.spend(child, Category.FOOD, "Canteen", 120_00);
            String text = receipts.receiptText(spend, child);
            TestRunner.assertTrue(text.contains("Aarav") && text.contains("Canteen")
                    && text.contains("₹120.00") && text.contains("SUCCESS"), text);
            receipts.receiptText(spend, parent);   // parent may see the child's receipt
            TestRunner.assertThrows(UnauthorizedActionException.class, () -> receipts.receiptText(spend, otherParent));
            TestRunner.assertThrows(UnauthorizedActionException.class, () -> receipts.receiptText(spend, otherChild));
        });
        TestRunner.test("RCP-03 find by code: any letter case works; unknown or other family's code is refused", () -> {
            setup(2_000_00);
            Transaction spend = tx.spend(child, Category.FOOD, "Canteen", 120_00);
            String code = ReceiptService.receiptCode(spend);
            TestRunner.assertEquals(spend, receipts.findByCode(child, code.toLowerCase()));
            TestRunner.assertThrows(InvalidInputException.class, () -> receipts.findByCode(child, "PW-20000101-TXN9999"));
            TestRunner.assertThrows(InvalidInputException.class, () -> receipts.findByCode(otherChild, code));
        });
        TestRunner.test("RCP-04 save receipt writes a UTF-8 .txt file named after the code", () -> {
            setup(2_000_00);
            Transaction spend = tx.spend(child, Category.FOOD, "Canteen", 120_00);
            Path file = receipts.saveReceipt(spend, child, TestRunner.newTempFolder());
            TestRunner.assertEquals("receipt-" + ReceiptService.receiptCode(spend) + ".txt", file.getFileName().toString());
            TestRunner.assertTrue(Files.readString(file, StandardCharsets.UTF_8).contains("₹120.00"), "no amount in file");
        });
    }

    // ===================== private notes =====================

    static void noteTests() {
        TestRunner.test("NOTE-01 each person's note is private: the other one never sees it, not even on a receipt", () -> {
            setup(2_000_00);
            Transaction spend = tx.spend(child, Category.FOOD, "Canteen", 120_00);
            notes.setNote(child, spend.getTxnId(), "Lunch with Rohan");
            notes.setNote(parent, spend.getTxnId(), "Check if this repeats");
            TestRunner.assertEquals("Lunch with Rohan", notes.getNote(child, spend.getTxnId()));
            TestRunner.assertEquals("Check if this repeats", notes.getNote(parent, spend.getTxnId()));
            TestRunner.assertTrue(!receipts.receiptText(spend, parent).contains("Rohan"), "child's note leaked to parent");
            TestRunner.assertTrue(!receipts.receiptText(spend, child).contains("repeats"), "parent's note leaked to child");
        });
        TestRunner.test("NOTE-02 note rules: max 100 chars, blank deletes, other family and unknown IDs refused", () -> {
            setup(2_000_00);
            Transaction spend = tx.spend(child, Category.FOOD, "Canteen", 120_00);
            String id = spend.getTxnId();
            TestRunner.assertThrows(InvalidInputException.class, () -> notes.setNote(child, id, "x".repeat(101)));
            notes.setNote(child, id, "x".repeat(100));
            notes.setNote(child, id, "   ");
            TestRunner.assertEquals(null, notes.getNote(child, id));
            TestRunner.assertThrows(UnauthorizedActionException.class, () -> notes.setNote(otherParent, id, "hi"));
            TestRunner.assertThrows(InvalidInputException.class, () -> notes.setNote(child, "TXN9999", "hi"));
        });
        TestRunner.test("NOTE-03 notes survive a save and reload", () -> {
            setup(2_000_00);
            Transaction spend = tx.spend(child, Category.FOOD, "Canteen", 120_00);
            notes.setNote(child, spend.getTxnId(), "Lunch");
            PersistenceService files = new PersistenceService(TestRunner.tempSaveFile());
            files.save(store);
            DataStore loaded = files.load();
            TestRunner.assertEquals("Lunch", loaded.findByMobile("9123456780").getPrivateNote(spend.getTxnId()));
        });
    }

    // ===================== rename / remove child =====================

    static void familyTests() {
        TestRunner.test("FAM-01 rename: needs the parent's PIN; history shows the new name; child is told", () -> {
            setup(2_000_00);
            TestRunner.assertThrows(InvalidPinException.class,
                    () -> family.renameChild(parent, child.getUserId(), "Aarav Kumar", "9999"));
            TestRunner.assertEquals("Aarav", child.getName());
            family.renameChild(parent, child.getUserId(), "Aarav Kumar", "1234");
            TestRunner.assertEquals("Aarav Kumar", store.displayName(child.getUserId()));
            TestRunner.assertTrue(child.getInbox().stream().anyMatch(n -> n.getType() == NotificationType.ACCOUNT_UPDATED),
                    "child was not told");
            TestRunner.assertThrows(InvalidInputException.class,
                    () -> family.renameChild(parent, child.getUserId(), "Aarav Kumar", "1234"));
            TestRunner.assertThrows(InvalidInputException.class,
                    () -> family.renameChild(parent, child.getUserId(), "R2D2", "1234"));
        });
        TestRunner.test("FAM-02 remove: balance returned and recorded, account gone, mobile free, history kept", () -> {
            setup(2_000_00);
            tx.spend(child, Category.FOOD, "Canteen", 500_00);
            MoneyRequest pending = req.createRequest(child, 300_00, Category.FOOD, "Books");
            long parentBefore = parent.getWallet().getBalancePaise();
            int ledgerBefore = store.getLedger().size();
            long returned = family.removeChild(parent, child.getUserId(), "1234");
            TestRunner.assertEquals(1_500_00L, returned);
            TestRunner.assertEquals(parentBefore + 1_500_00L, parent.getWallet().getBalancePaise());
            Transaction refund = store.getLedger().get(store.getLedger().size() - 1);
            TestRunner.assertEquals(TransactionType.CHILD_REMOVED, refund.getType());
            TestRunner.assertEquals(TransactionStatus.SUCCESS, refund.getStatus());
            TestRunner.assertEquals(ledgerBefore + 1, store.getLedger().size());   // nothing deleted, one added
            TestRunner.assertEquals(null, store.getUser(child.getUserId()));
            TestRunner.assertEquals(0, parent.getChildIds().size());
            TestRunner.assertEquals(RequestStatus.REJECTED, pending.getStatus());
            TestRunner.assertEquals("Aarav (removed)", store.displayName(child.getUserId()));
            TestRunner.assertEquals(1, req.getResolvedRequests(parent).size());   // closed request still listed
            receipts.receiptText(refund, parent);   // the parent can still open the refund's receipt
            auth.addChild(parent, "Ishaan", "9123456780", "2580");   // the mobile number can be used again
        });
        TestRunner.test("FAM-03 remove is all-or-nothing: if the parent's wallet is too full, nothing changes", () -> {
            setup(0);
            for (int i = 0; i < 4; i++) {
                tx.addMoney(parent, 50_000_00);                          // parent: Rs 2,00,000 (the maximum)
            }
            tx.transferToChild(parent, child.getUserId(), 15_000_00, "");   // child Rs 15,000, parent Rs 1,85,000
            tx.addMoney(parent, 15_000_00);                               // parent full again
            int ledgerBefore = store.getLedger().size();
            TestRunner.assertThrows(WalletLimitExceededException.class,
                    () -> family.removeChild(parent, child.getUserId(), "1234"));
            TestRunner.assertEquals(15_000_00L, child.getWallet().getBalancePaise());
            TestRunner.assertEquals(Limits.MAX_WALLET_BALANCE, parent.getWallet().getBalancePaise());
            TestRunner.assertTrue(store.getUser(child.getUserId()) != null, "child was removed anyway");
            TestRunner.assertEquals(ledgerBefore, store.getLedger().size());
        });
        TestRunner.test("FAM-04 cannot rename or remove another family's child; 3 wrong PINs lock the parent", () -> {
            setup(2_000_00);
            TestRunner.assertThrows(UnauthorizedActionException.class,
                    () -> family.removeChild(parent, otherChild.getUserId(), "1234"));
            TestRunner.assertThrows(UnauthorizedActionException.class,
                    () -> family.renameChild(parent, otherChild.getUserId(), "Someone", "1234"));
            TestRunner.assertThrows(InvalidPinException.class, () -> family.removeChild(parent, child.getUserId(), "0000"));
            TestRunner.assertThrows(InvalidPinException.class, () -> family.removeChild(parent, child.getUserId(), "0000"));
            TestRunner.assertThrows(AccountLockedException.class, () -> family.removeChild(parent, child.getUserId(), "0000"));
            TestRunner.assertTrue(store.getUser(child.getUserId()) != null, "child removed despite wrong PINs");
        });
    }

    // ===================== paying outside the family =====================

    static void payOutsideTests() {
        TestRunner.test("PAY-01 pay by UPI: recorded as a spend and counted against the category cap", () -> {
            setup(2_000_00);
            auth.setCategoryCap(parent, child.getUserId(), Category.FOOD, 300_00);
            Transaction t = tx.payTo(child, Category.FOOD, PayMethod.UPI, " Canteen@OkAxis ", null, 200_00);
            TestRunner.assertEquals("UPI canteen@okaxis", t.getToUserId());
            TestRunner.assertEquals(TransactionType.SPEND, t.getType());
            TestRunner.assertThrows(CategoryLimitExceededException.class,
                    () -> tx.payTo(child, Category.FOOD, PayMethod.UPI, "shop@okicici", null, 200_00));
        });
        TestRunner.test("PAY-02 pay by bank: account masked to last 4 digits; bad IFSC refused and NOT recorded", () -> {
            setup(2_000_00);
            Transaction t = tx.payTo(child, Category.MISC, PayMethod.BANK, "123456785678", "sbin0001234", 100_00);
            TestRunner.assertEquals("Bank XXXX5678 SBIN0001234", t.getToUserId());
            int before = store.getLedger().size();
            long balance = child.getWallet().getBalancePaise();
            TestRunner.assertThrows(InvalidInputException.class,
                    () -> tx.payTo(child, Category.MISC, PayMethod.BANK, "123456785678", "SBIN1001234", 100_00));
            TestRunner.assertThrows(InvalidInputException.class,
                    () -> tx.payTo(child, Category.MISC, PayMethod.BANK, "12345", "SBIN0001234", 100_00));
            TestRunner.assertEquals(before, store.getLedger().size());
            TestRunner.assertEquals(balance, child.getWallet().getBalancePaise());
        });
        TestRunner.test("PAY-03 pay by mobile: outside numbers and PocketWallet-to-PocketWallet transfers work; self-pay refused", () -> {
            setup(2_000_00);
            TestRunner.assertEquals("Mobile 9988776655",
                    tx.payTo(child, Category.TRAVEL, PayMethod.MOBILE, "9988776655", null, 50_00).getToUserId());
            long parentBefore = parent.getWallet().getBalancePaise();
            long childBefore = child.getWallet().getBalancePaise();
            Transaction w2w = tx.payTo(child, Category.MISC, PayMethod.MOBILE, "9876543210", null, 150_00);
            TestRunner.assertEquals(TransactionType.WALLET_TRANSFER, w2w.getType());
            TestRunner.assertEquals(parent.getUserId(), w2w.getToUserId());
            TestRunner.assertEquals(parentBefore + 150_00, parent.getWallet().getBalancePaise());
            TestRunner.assertEquals(childBefore - 150_00, child.getWallet().getBalancePaise());
            TestRunner.assertThrows(InvalidInputException.class,
                    () -> tx.payTo(child, Category.TRAVEL, PayMethod.MOBILE, child.getMobile(), null, 50_00));
            TestRunner.assertThrows(InvalidInputException.class,
                    () -> tx.payTo(child, Category.TRAVEL, PayMethod.MOBILE, "1234567890", null, 50_00));
        });
        TestRunner.test("PAY-04 bad UPI IDs refused; shop names still work like before", () -> {
            setup(2_000_00);
            for (String bad : new String[] {"canteen", "@okaxis", "can teen@okaxis", "canteen@ok1"}) {
                TestRunner.assertThrows(InvalidInputException.class,
                        () -> tx.payTo(child, Category.FOOD, PayMethod.UPI, bad, null, 10_00));
            }
            TestRunner.assertEquals("College canteen",
                    tx.payTo(child, Category.FOOD, PayMethod.MERCHANT, "College canteen", null, 10_00).getToUserId());
        });
    }

    // ===================== background auto-save thread =====================

    static void autoSaverTests() {
        TestRunner.test("AUTO-01 a requested save reaches the disk and loads back", () -> {
            setup(2_000_00);
            PersistenceService files = new PersistenceService(TestRunner.tempSaveFile());
            AutoSaver saver = new AutoSaver(files, e -> { });
            saver.requestSave(PersistenceService.snapshot(store));
            saver.shutdown(5_000);
            TestRunner.assertEquals(2_000_00L, files.load().findByMobile("9123456780").getWallet().getBalancePaise());
            TestRunner.assertTrue(!saver.isAlive(), "saver thread still running after shutdown");
        });
        TestRunner.test("AUTO-02 a snapshot is a frozen copy: later changes do not leak into it", () -> {
            setup(2_000_00);
            byte[] before = PersistenceService.snapshot(store);
            tx.spend(child, Category.FOOD, "Canteen", 500_00);   // happens AFTER the snapshot
            PersistenceService files = new PersistenceService(TestRunner.tempSaveFile());
            files.writeSnapshot(before);
            TestRunner.assertEquals(2_000_00L, files.load().findByMobile("9123456780").getWallet().getBalancePaise());
        });
        TestRunner.test("AUTO-03 8 threads x 50 requests at once: no crash, newest data kept, thread stops", () -> {
            setup(2_000_00);
            PersistenceService files = new PersistenceService(TestRunner.tempSaveFile());
            AtomicInteger errors = new AtomicInteger();
            AutoSaver saver = new AutoSaver(files, e -> errors.incrementAndGet());
            byte[] snap = PersistenceService.snapshot(store);
            List<Thread> producers = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                Thread p = new Thread(() -> {
                    for (int j = 0; j < 50; j++) {
                        saver.requestSave(snap);
                    }
                });
                producers.add(p);
                p.start();
            }
            for (Thread p : producers) {
                p.join();
            }
            saver.shutdown(10_000);
            TestRunner.assertEquals(0, errors.get());
            TestRunner.assertTrue(saver.getSavesWritten() >= 1 && saver.getSavesWritten() <= 400,
                    "writes: " + saver.getSavesWritten());
            TestRunner.assertTrue(files.load() != null, "file not loadable");
            TestRunner.assertTrue(!saver.isAlive(), "saver thread still running");
        });
        TestRunner.test("AUTO-04 shutdown right after a request still writes it (no lost last change)", () -> {
            setup(2_000_00);
            PersistenceService files = new PersistenceService(TestRunner.tempSaveFile());
            AutoSaver saver = new AutoSaver(files, e -> { });
            tx.spend(child, Category.FOOD, "Canteen", 700_00);
            saver.requestSave(PersistenceService.snapshot(store));
            saver.shutdown(5_000);
            TestRunner.assertEquals(1_300_00L, files.load().findByMobile("9123456780").getWallet().getBalancePaise());
            TestRunner.assertThrows(IllegalStateException.class, () -> saver.requestSave(new byte[0]));
        });
        TestRunner.test("AUTO-05 a failed write is reported to onError, and the thread keeps going", () -> {
            Path folder = TestRunner.newTempFolder();
            Path blocker = folder.resolve("data");
            Files.writeString(blocker, "a FILE where the data FOLDER should be");
            PersistenceService files = new PersistenceService(blocker.resolve("wallet_data.ser"));
            List<IOException> errors = new java.util.concurrent.CopyOnWriteArrayList<>();
            AutoSaver saver = new AutoSaver(files, errors::add);
            setup(0);
            saver.requestSave(PersistenceService.snapshot(store));
            saver.shutdown(5_000);
            TestRunner.assertEquals(1, errors.size());
            TestRunner.assertEquals(0, saver.getSavesWritten());
        });
    }

    // ===================== save files from the older version =====================

    static void oldSaveFileTests() {
        TestRunner.test("OLD-01 save files written before notes / removed-names existed still load and work", () -> {
            setup(2_000_00);
            Transaction spend = tx.spend(child, Category.FOOD, "Canteen", 120_00);
            // An old file has no value for the new fields, so after loading they are null. Simulate that:
            java.lang.reflect.Field notesField = model.User.class.getDeclaredField("privateNotes");
            notesField.setAccessible(true);
            notesField.set(child, null);
            java.lang.reflect.Field namesField = DataStore.class.getDeclaredField("removedUserNames");
            namesField.setAccessible(true);
            namesField.set(store, null);
            TestRunner.assertEquals(null, child.getPrivateNote(spend.getTxnId()));
            notes.setNote(child, spend.getTxnId(), "Works");
            TestRunner.assertEquals("Aarav", store.displayName(child.getUserId()));
            family.removeChild(parent, child.getUserId(), "1234");
            TestRunner.assertEquals("Aarav (removed)", store.displayName(child.getUserId()));
        });
    }

    // ===================== merged upgrade features =====================

    static void mergedUpgradeTests() {
        TestRunner.test("REQ-REM-01 approving a request with optional remark notifies child; blank stays null", () -> {
            setup(0);
            tx.addMoney(parent, 5_000_00);
            MoneyRequest r1 = req.createRequest(child, 400_00, Category.FOOD, "Lunch");
            req.approve(parent, r1.getRequestId(), "Spend wisely");
            TestRunner.assertEquals("Spend wisely", r1.getParentRemark());
            TestRunner.assertTrue(child.getInbox().stream().anyMatch(
                    n -> n.getType() == NotificationType.REQUEST_APPROVED && n.getMessage().contains("Spend wisely")),
                    "approval remark missing from notification");

            MoneyRequest r2 = req.createRequest(child, 200_00, Category.MISC, "Pens");
            req.approve(parent, r2.getRequestId(), "   ");
            TestRunner.assertEquals(null, r2.getParentRemark());
        });
        TestRunner.test("ALW-01 monthly allowances pay once per month and skip already-paid children", () -> {
            setup(0);
            tx.addMoney(parent, 10_000_00);
            auth.setMonthlyAllowance(parent, child.getUserId(), 1_500_00);
            TestRunner.assertEquals(1, tx.payMonthlyAllowances(parent));
            TestRunner.assertEquals(1_500_00L, child.getWallet().getBalancePaise());
            TestRunner.assertEquals(0, tx.payMonthlyAllowances(parent));   // second call in same month does nothing
            TestRunner.assertEquals(1_500_00L, child.getWallet().getBalancePaise());
        });
        TestRunner.test("HIST-01 search query filters by merchant/receipt and exports CSV", () -> {
            setup(2_000_00);
            Transaction s1 = tx.spend(child, Category.FOOD, "Campus Canteen", 120_00);
            tx.spend(child, Category.TRAVEL, "Metro Station", 80_00);
            List<Transaction> byMerchant = reports.getHistory(child, null, null, null, null, null, "metro");
            TestRunner.assertEquals(1, byMerchant.size());
            List<Transaction> byReceipt = reports.getHistory(child, null, null, null, null, null,
                    ReceiptService.receiptCode(s1));
            TestRunner.assertEquals(1, byReceipt.size());
            TestRunner.assertEquals(s1, byReceipt.get(0));

            Path csv = TestRunner.newTempFolder().resolve("export.csv");
            reports.exportHistoryCsv(reports.getHistory(child, null, null, null, null, null), csv);
            String content = Files.readString(csv, StandardCharsets.UTF_8);
            TestRunner.assertTrue(content.contains("Receipt No") && content.contains("Campus Canteen"),
                    "CSV missing expected content");
        });
        TestRunner.test("AUTH-UNLOCK-NTF unlocking a child notifies the child's inbox", () -> {
            setup(0);
            for (int i = 0; i < 3; i++) {
                try {
                    auth.login(child.getMobile(), "9999");
                } catch (Exception ignored) { }
            }
            TestRunner.assertTrue(child.isLocked(), "expected child to be locked");
            auth.unlockChild(parent, child.getUserId());
            TestRunner.assertTrue(child.getInbox().stream().anyMatch(
                    n -> n.getType() == NotificationType.ACCOUNT_UPDATED && n.getMessage().contains("unlocked")),
                    "unlock notification not sent");
        });
    }

    // ===================== fixture =====================

    // Fresh store, two families, and the services. The first family's child gets childPaise from the parent.
    private static void setup(long childPaise) throws Exception {
        store = new DataStore();
        notifier = new NotificationService(store);
        auth = new AuthService(store, notifier);
        tx = new TransactionService(store, notifier);
        req = new RequestService(store, notifier, tx);
        reports = new ReportService(store);
        receipts = new ReceiptService(store, reports);
        notes = new NoteService(store, reports);
        family = new FamilyService(store, notifier, tx);
        parent = auth.registerParent("Mr Sharma", "9876543210", "1234");
        child = auth.addChild(parent, "Aarav", "9123456780", "1357");
        otherParent = auth.registerParent("Mrs Rao", "9000000001", "4321");
        otherChild = auth.addChild(otherParent, "Kavya", "9000000002", "2468");
        if (childPaise > 0) {
            tx.addMoney(parent, 50_000_00);
            tx.transferToChild(parent, child.getUserId(), childPaise, "Pocket money");
        }
    }
}
