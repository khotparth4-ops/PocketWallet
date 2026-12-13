package service;

import exception.CategoryLimitExceededException;
import exception.WalletException;
import model.Category;
import model.Parent;
import model.Student;
import model.Transaction;
import model.TransactionStatus;
import model.TransactionType;
import util.IdGenerator;
import util.MoneyUtil;

import java.time.LocalDateTime;
import java.time.YearMonth;

/**
 * Builds sample data for the first run, so the app can be demonstrated straight away.
 *
 * Everything is created THROUGH the normal services (register, add money, transfer, spend, request),
 * never by poking values in directly. So the demo data obeys every rule, and the ledger, balances
 * and notifications always agree with each other.
 */
public final class DemoDataLoader {

    // Demo logins. The children's PINs are 1357 and 2468 because the app itself rejects
    // one-digit-repeated PINs such as 1111 and 2222.
    public static final String PARENT_MOBILE = "9876543210";
    public static final String PARENT_PIN = "1234";
    public static final String AARAV_MOBILE = "9123456780";
    public static final String AARAV_PIN = "1357";
    public static final String DIYA_MOBILE = "9123456781";
    public static final String DIYA_PIN = "2468";

    /** Private constructor: only static helpers here. */
    private DemoDataLoader() { }

    /**
     * Creates a new store with one parent (Rs 20,000 left in the wallet), two children with caps and
     * alerts set, this month's spending (one spend blocked by a cap), one pending request and the
     * notifications all of that produces.
     *
     * @throws WalletException only if a rule changed and the demo data no longer fits it (the tests catch this)
     */
    public static DataStore createDemoData() throws WalletException {
        DataStore store = new DataStore();
        NotificationService notifier = new NotificationService(store);
        AuthService auth = new AuthService(store, notifier);
        TransactionService tx = new TransactionService(store, notifier);
        RequestService requests = new RequestService(store, notifier, tx);

        Parent sharma = auth.registerParent("Mr Sharma", PARENT_MOBILE, PARENT_PIN);
        Student aarav = auth.addChild(sharma, "Aarav Sharma", AARAV_MOBILE, AARAV_PIN);
        Student diya = auth.addChild(sharma, "Diya Sharma", DIYA_MOBILE, DIYA_PIN);

        setLimits(auth, sharma, aarav, 2_000, 3_000, 1_000L);
        setLimits(auth, sharma, diya, 1_500, 2_500, null);   // Diya's MISC cap is left unset, to show the warning

        tx.addMoney(sharma, rupees(30_000));
        tx.transferToChild(sharma, aarav.getUserId(), rupees(8_000), "December pocket money");
        tx.transferToChild(sharma, diya.getUserId(), rupees(2_000), "December pocket money");
        // The parent now has Rs 20,000 left.

        tx.spend(aarav, Category.FOOD, "College canteen", rupees(450));
        tx.spend(aarav, Category.TRAVEL, "Metro card recharge", rupees(120));
        tx.spend(aarav, Category.FOOD, "Pizza with friends", rupees(2_000));   // FOOD now 81% used: parent alerted
        tx.spend(aarav, Category.MISC, "Stationery shop", rupees(300));
        try {
            tx.spend(aarav, Category.FOOD, "Cafe", rupees(800));   // crosses the FOOD cap
        } catch (CategoryLimitExceededException expected) {
            // Intended: the demo needs one blocked spend (recorded as FAILED, parent gets SPEND_BLOCKED).
        }

        tx.spend(diya, Category.TRAVEL, "Auto rickshaw", rupees(200));
        tx.spend(diya, Category.FOOD, "College canteen", rupees(350));
        tx.spend(diya, Category.MISC, "Books", rupees(500));   // balance drops below Rs 1,000: low-balance alert

        // Back-dated transactions from last month so the YYYY-MM month picker shows historical reports
        // and demonstrates automatic monthly cap reset without affecting current balances.
        LocalDateTime lastMonth = LocalDateTime.now().minusMonths(1);
        store.addTransaction(new Transaction(store.nextId(IdGenerator.TRANSACTION), TransactionType.ADD_MONEY,
                Transaction.BANK, sharma.getUserId(), rupees(4_000), null, TransactionStatus.SUCCESS,
                "Added from bank (simulated)", lastMonth.minusDays(2)));
        store.addTransaction(new Transaction(store.nextId(IdGenerator.TRANSACTION), TransactionType.TRANSFER_TO_CHILD,
                sharma.getUserId(), aarav.getUserId(), rupees(2_500), null, TransactionStatus.SUCCESS,
                "Last month allowance", lastMonth.minusDays(2)));
        store.addTransaction(new Transaction(store.nextId(IdGenerator.TRANSACTION), TransactionType.TRANSFER_TO_CHILD,
                sharma.getUserId(), diya.getUserId(), rupees(1_500), null, TransactionStatus.SUCCESS,
                "Last month allowance", lastMonth.minusDays(2)));
        store.addTransaction(new Transaction(store.nextId(IdGenerator.TRANSACTION), TransactionType.SPEND,
                aarav.getUserId(), "Metro monthly pass", rupees(1_200), Category.TRAVEL, TransactionStatus.SUCCESS,
                "Paid to Metro monthly pass", lastMonth.minusDays(1)));
        store.addTransaction(new Transaction(store.nextId(IdGenerator.TRANSACTION), TransactionType.SPEND,
                aarav.getUserId(), "College canteen", rupees(900), Category.FOOD, TransactionStatus.SUCCESS,
                "Paid to College canteen", lastMonth));
        store.addTransaction(new Transaction(store.nextId(IdGenerator.TRANSACTION), TransactionType.SPEND,
                aarav.getUserId(), "Lab record book", rupees(400), Category.MISC, TransactionStatus.SUCCESS,
                "Paid to Lab record book", lastMonth));
        store.addTransaction(new Transaction(store.nextId(IdGenerator.TRANSACTION), TransactionType.SPEND,
                diya.getUserId(), "Bus pass", rupees(800), Category.TRAVEL, TransactionStatus.SUCCESS,
                "Paid to Bus pass", lastMonth.minusDays(1)));
        store.addTransaction(new Transaction(store.nextId(IdGenerator.TRANSACTION), TransactionType.SPEND,
                diya.getUserId(), "Campus Cafe", rupees(700), Category.FOOD, TransactionStatus.SUCCESS,
                "Paid to Campus Cafe", lastMonth));

        // Configure recurring monthly allowances (marked paid last month so 1-click Pay Allowances is ready)
        aarav.setMonthlyAllowancePaise(rupees(3_000));
        aarav.setLastAllowancePaidMonth(YearMonth.now().minusMonths(1));
        diya.setMonthlyAllowancePaise(rupees(2_000));
        diya.setLastAllowancePaidMonth(YearMonth.now().minusMonths(1));

        requests.createRequest(aarav, rupees(500), Category.FOOD, "Extra canteen money for exam week");
        return store;
    }

    /** @return the demo logins, ready to print on screen */
    public static String loginInfo() {
        return "Demo logins (mobile / PIN):\n"
                + "  Parent   Mr Sharma      " + PARENT_MOBILE + " / " + PARENT_PIN + "\n"
                + "  Student  Aarav Sharma   " + AARAV_MOBILE + " / " + AARAV_PIN + "\n"
                + "  Student  Diya Sharma    " + DIYA_MOBILE + " / " + DIYA_PIN;
    }

    // Sets TRAVEL / FOOD / MISC caps (MISC may be null = not set) and a Rs 1,000 low-balance alert.
    private static void setLimits(AuthService auth, Parent parent, Student child,
                                  long travel, long food, Long misc) throws WalletException {
        auth.setCategoryCap(parent, child.getUserId(), Category.TRAVEL, rupees(travel));
        auth.setCategoryCap(parent, child.getUserId(), Category.FOOD, rupees(food));
        if (misc != null) {
            auth.setCategoryCap(parent, child.getUserId(), Category.MISC, rupees(misc));
        }
        auth.setLowBalanceThreshold(parent, child.getUserId(), rupees(1_000));
    }

    private static long rupees(long amount) {
        return amount * MoneyUtil.PAISE_PER_RUPEE;
    }
}
