package service;

import config.Limits;
import exception.CategoryLimitExceededException;
import exception.InsufficientBalanceException;
import exception.InvalidInputException;
import exception.TransactionFailedException;
import exception.WalletException;
import model.Category;
import model.NotificationType;
import model.PayMethod;
import model.Parent;
import model.Student;
import model.Transaction;
import model.TransactionStatus;
import model.TransactionType;
import model.User;
import util.IdGenerator;
import util.MoneyUtil;
import util.Validator;

import java.time.YearMonth;

/**
 * All money movement: adding money from the (simulated) bank, sending pocket money with rollback,
 * and student spending with monthly category caps and parent alerts.
 * EVERY attempt, successful or not, is written to the ledger.
 */
public class TransactionService {

    /**
     * DEMO / TESTING TOOL ONLY. When true, the "credit the child" step of a transfer fails on purpose,
     * so the team can show the rollback live in the viva (hidden option 99 in the parent menu).
     * Must stay false in normal use.
     */
    public static boolean simulateCreditFailure = false;

    private final DataStore store;
    private final NotificationService notifier;

    /** @param store data; @param notifier used for alerts */
    public TransactionService(DataStore store, NotificationService notifier) {
        this.store = store;
        this.notifier = notifier;
    }

    /**
     * Parent adds money to their wallet from the bank (simulated: no real bank is contacted).
     *
     * @return the SUCCESS transaction
     * @throws WalletException (InvalidAmount, TransactionLimitExceeded, WalletLimitExceeded) - a FAILED entry is recorded
     */
    public Transaction addMoney(Parent parent, long amountPaise) throws WalletException {
        try {
            Validator.checkAmount(amountPaise, Limits.MAX_ADD_MONEY_PER_TXN);
            parent.getWallet().credit(amountPaise);
        } catch (WalletException e) {
            record(TransactionType.ADD_MONEY, Transaction.BANK, parent.getUserId(), amountPaise, null,
                    TransactionStatus.FAILED, e.getMessage());
            throw e;
        }
        return record(TransactionType.ADD_MONEY, Transaction.BANK, parent.getUserId(), amountPaise, null,
                TransactionStatus.SUCCESS, "Added from bank (simulated)");
    }

    /**
     * Parent sends pocket money to their child. Atomic: either both wallets change or neither does.
     *
     * @return the SUCCESS transaction
     * @throws TransactionFailedException if the child could not be credited and the money was returned (ROLLED_BACK)
     */
    public Transaction transferToChild(Parent parent, String childId, long amountPaise, String note)
            throws WalletException {
        String cleanNote = "Pocket money";   // the note is optional
        if (note != null && !note.isBlank()) {
            try {
                cleanNote = Validator.validateText(note, "Note");
            } catch (InvalidInputException e) {
                record(TransactionType.TRANSFER_TO_CHILD, parent.getUserId(), childId, amountPaise, null,
                        TransactionStatus.FAILED, e.getMessage());
                throw e;
            }
        }
        Transaction t = transfer(parent, childId, amountPaise, cleanNote, TransactionType.TRANSFER_TO_CHILD, null);
        notifier.notify(childId, NotificationType.MONEY_RECEIVED, "You received " + MoneyUtil.format(amountPaise)
                + " from " + parent.getName() + ": " + cleanNote);
        return t;
    }

    /**
     * Pays every child's due recurring monthly allowance for the current month.
     * Stops if a transfer fails (e.g. insufficient parent balance) and leaves unpaid children due.
     *
     * @return number of children paid in this run
     */
    public int payMonthlyAllowances(Parent parent) throws WalletException {
        YearMonth now = YearMonth.now();
        int paid = 0;
        for (Student child : store.getChildren(parent)) {
            if (child.isAllowanceDueFor(now)) {
                long amount = child.getMonthlyAllowancePaise();
                transferToChild(parent, child.getUserId(), amount, "Monthly allowance (" + now + ")");
                child.setLastAllowancePaidMonth(now);
                paid++;
            }
        }
        return paid;
    }

    /**
     * The shared transfer steps, also used by RequestService for REQUEST_PAYOUT (package-private: same package only).
     * Steps: 1 validate -> 2 debit parent -> 3 credit child -> if 3 fails: 4 give the money back to the parent.
     */
    Transaction transfer(Parent parent, String childId, long amountPaise, String note,
                         TransactionType type, Category category) throws WalletException {
        TransactionStatus status = TransactionStatus.FAILED;
        String resultNote = note;
        boolean parentDebited = false;
        Transaction recorded = null;
        try {
            Student child = store.getChildOf(parent, childId);                       // step 1
            Validator.checkAmount(amountPaise, Limits.MAX_TRANSFER_TO_CHILD_PER_TXN);
            parent.getWallet().debit(amountPaise);                                    // step 2
            parentDebited = true;
            creditChild(child, amountPaise);                                          // step 3
            status = TransactionStatus.SUCCESS;
        } catch (WalletException | RuntimeException e) {   // "ANY reason": business errors AND unexpected bugs
            resultNote = e.getMessage();
            if (!parentDebited) {
                throw e;   // nothing moved yet, so nothing to undo
            }
            refundParent(parent, amountPaise);                                        // step 4: rollback
            status = TransactionStatus.ROLLED_BACK;
            throw new TransactionFailedException("Transfer failed and was reversed (" + e.getMessage()
                    + "). Your balance is unchanged.");
        } finally {
            // Runs on success AND on every failure path, so each attempt is recorded exactly once.
            recorded = record(type, parent.getUserId(), childId, amountPaise, category, status, resultNote);
        }
        return recorded;
    }

    /**
     * Student pays a merchant from a category, if the amount, balance and this month's cap allow it.
     *
     * @return the SUCCESS transaction
     * @throws CategoryLimitExceededException if the spend would cross the cap (parent gets SPEND_BLOCKED)
     */
    public Transaction spend(Student student, Category category, String merchantName, long amountPaise)
            throws WalletException {
        String merchant = merchantName;
        try {
            merchant = Validator.validateText(merchantName, "Merchant name");
            Validator.checkAmount(amountPaise, Limits.MAX_SPEND_PER_TXN);
            long balance = student.getWallet().getBalancePaise();
            if (amountPaise > balance) {   // checked before the cap, so a parent is not alerted for an unaffordable spend
                throw new InsufficientBalanceException("Insufficient balance. Available: "
                        + MoneyUtil.format(balance) + ".");
            }
            checkCategoryCap(student, category, merchant, amountPaise);
            student.getWallet().debit(amountPaise);
        } catch (WalletException e) {
            record(TransactionType.SPEND, student.getUserId(), merchant, amountPaise, category,
                    TransactionStatus.FAILED, e.getMessage());
            throw e;
        }
        Transaction t = record(TransactionType.SPEND, student.getUserId(), merchant, amountPaise, category,
                TransactionStatus.SUCCESS, "Paid to " + merchant);
        checkLowBalance(student);
        checkCategoryAlerts(student, category);
        return t;
    }

    /**
     * Student pays someone by shop name, mobile number, UPI ID or bank account + IFSC.
     * If paying by MOBILE to another registered PocketWallet user (e.g. a sibling or parent),
     * performs an atomic wallet-to-wallet transfer (debiting sender, crediting recipient with rollback
     * safety, counting against the sender's category cap, and notifying the recipient).
     * Otherwise performs a simulated external SPEND.
     */
    public Transaction payTo(Student student, Category category, PayMethod method, String payee, String ifsc,
                             long amountPaise) throws WalletException {
        if (method == PayMethod.MOBILE) {
            String mobile = Validator.validateMobile(payee);
            User recipient = store.findByMobile(mobile);
            if (recipient != null) {
                if (recipient.getUserId().equals(student.getUserId())) {
                    throw new InvalidInputException("You cannot send money to your own mobile number.");
                }
                return payToWallet(student, recipient, category, amountPaise);
            }
            return spend(student, category, "Mobile " + mobile, amountPaise);
        }
        String label = payeeLabel(method, payee, ifsc);   // throws before anything is recorded if badly typed
        return spend(student, category, label, amountPaise);
    }

    /**
     * Atomic wallet-to-wallet payment from a student to another PocketWallet user (sibling, friend, or parent).
     * Enforces per-payment limits, balance, and monthly category caps, and rolls back automatically if crediting fails.
     */
    private Transaction payToWallet(Student sender, User recipient, Category category, long amountPaise)
            throws WalletException {
        TransactionStatus status = TransactionStatus.FAILED;
        String resultNote = "Paid to " + recipient.getName();
        boolean senderDebited = false;
        Transaction recorded = null;
        try {
            Validator.checkAmount(amountPaise, Limits.MAX_SPEND_PER_TXN);
            long balance = sender.getWallet().getBalancePaise();
            if (amountPaise > balance) {
                throw new InsufficientBalanceException("Insufficient balance. Available: "
                        + MoneyUtil.format(balance) + ".");
            }
            checkCategoryCap(sender, category, recipient.getName(), amountPaise);
            sender.getWallet().debit(amountPaise);
            senderDebited = true;
            if (simulateCreditFailure) {
                throw new TransactionFailedException("simulated failure while crediting recipient wallet");
            }
            recipient.getWallet().credit(amountPaise);
            if (recipient instanceof Student) {
                Student recStudent = (Student) recipient;
                if (recStudent.getWallet().getBalancePaise() >= recStudent.getLowBalanceThreshold()) {
                    recStudent.setLowBalanceAlertSent(false);
                }
            }
            status = TransactionStatus.SUCCESS;
        } catch (WalletException | RuntimeException e) {
            resultNote = e.getMessage();
            if (!senderDebited) {
                throw e;
            }
            refund(sender.getWallet(), amountPaise);
            status = TransactionStatus.ROLLED_BACK;
            throw new TransactionFailedException("Transfer failed and was reversed (" + e.getMessage()
                    + "). Your balance is unchanged.");
        } finally {
            recorded = record(TransactionType.WALLET_TRANSFER, sender.getUserId(), recipient.getUserId(),
                    amountPaise, category, status, resultNote);
        }
        notifier.notify(recipient.getUserId(), NotificationType.MONEY_RECEIVED,
                "You received " + MoneyUtil.format(amountPaise) + " from " + sender.getName() + ".");
        checkLowBalance(sender);
        checkCategoryAlerts(sender, category);
        return recorded;
    }

    /**
     * Turns what the student typed into the display label for the payee, e.g. "UPI canteen@okaxis"
     * or "Diya Sharma (9123456781)" for a PocketWallet mobile number.
     * Account numbers are masked (only the last 4 digits are kept), like on a real bank statement.
     */
    public String payeeLabel(PayMethod method, String payee, String ifsc) throws InvalidInputException {
        if (method == null) {
            throw new InvalidInputException("Choose how you want to pay.");
        }
        switch (method) {
            case MOBILE: {
                String mobile = Validator.validateMobile(payee);
                User owner = store.findByMobile(mobile);
                if (owner != null) {
                    return owner.getName() + " (" + mobile + ")";
                }
                return "Mobile " + mobile;
            }
            case UPI:
                return "UPI " + Validator.validateUpiId(payee);
            case BANK: {
                String account = Validator.validateAccountNumber(payee);
                String code = Validator.validateIfsc(ifsc);
                return "Bank XXXX" + account.substring(account.length() - 4) + " " + code;
            }
            default:
                return Validator.validateText(payee, "Paid to");
        }
    }

    /**
     * Moves ALL of a child's balance back to the parent (used when the parent removes the child's account).
     * Same rollback idea as transfer(): if the parent cannot receive it, the child gets it back and nothing changes.
     *
     * @return the amount moved in paise (0 if the child had nothing; then nothing is recorded)
     * @throws WalletLimitExceededException if the parent's wallet would go over the maximum balance
     */
    long returnBalanceToParent(Parent parent, Student child) throws WalletException {
        long amount = child.getWallet().getBalancePaise();
        if (amount == 0) {
            return 0;
        }
        child.getWallet().debit(amount);
        try {
            parent.getWallet().credit(amount);
        } catch (WalletException e) {
            refund(child.getWallet(), amount);   // undo step 1: the child keeps the money
            throw e;
        }
        record(TransactionType.CHILD_REMOVED, child.getUserId(), parent.getUserId(), amount, null,
                TransactionStatus.SUCCESS, "Balance returned when " + child.getName() + "'s account was removed");
        return amount;
    }

    // ----- cap and alert rules -----

    // Blocks the spend if this month's spending + this amount would cross the cap. No cap set = no limit.
    private void checkCategoryCap(Student student, Category category, String merchant, long amountPaise)
            throws CategoryLimitExceededException {
        YearMonth month = YearMonth.now();
        Long cap = student.getEffectiveCap(category, month);
        if (cap == null) {
            return;   // parent has not set a cap yet; they see a "cap not set" warning in their menu instead
        }
        long spent = store.getSpent(student.getUserId(), category, month);
        if (spent + amountPaise > cap) {
            long remaining = Math.max(0, cap - spent);
            notifier.notify(student.getParentId(), NotificationType.SPEND_BLOCKED, student.getName()
                    + " tried to spend " + MoneyUtil.format(amountPaise) + " on " + category + " at " + merchant
                    + ". Blocked: only " + MoneyUtil.format(remaining) + " left of the monthly cap.");
            throw new CategoryLimitExceededException("Blocked: this crosses your " + category
                    + " limit for this month. Remaining allowance: " + MoneyUtil.format(remaining) + ".");
        }
    }

    // Alerts the parent ONCE when the balance drops below the threshold. The flag is cleared again
    // when money comes in and the balance is back at or above the threshold (see creditChild).
    private void checkLowBalance(Student student) {
        long threshold = student.getLowBalanceThreshold();
        long balance = student.getWallet().getBalancePaise();
        if (threshold > 0 && balance < threshold && !student.isLowBalanceAlertSent()) {
            notifier.notify(student.getParentId(), NotificationType.LOW_BALANCE, student.getName()
                    + "'s balance is low: " + MoneyUtil.format(balance) + " (alert level "
                    + MoneyUtil.format(threshold) + ").");
            student.setLowBalanceAlertSent(true);
        }
    }

    // Sends the 80% and 100% alerts at most once per category per month.
    // The alert key holds the month ("FOOD-2026-12-80"), so next month starts with no alerts sent.
    private void checkCategoryAlerts(Student student, Category category) {
        YearMonth month = YearMonth.now();
        Long cap = student.getEffectiveCap(category, month);
        if (cap == null || cap == 0) {
            return;   // no cap, or a 0 cap (nothing can be spent, so there is nothing to warn about)
        }
        long spent = store.getSpent(student.getUserId(), category, month);
        long percent = spent * 100 / cap;
        String key = Student.monthKey(category, month);
        if (percent >= 100 && !student.wasAlerted(key + "-100")) {
            notifier.notify(student.getParentId(), NotificationType.CATEGORY_LIMIT_REACHED, student.getName()
                    + " has used 100% of the " + category + " cap (" + MoneyUtil.format(cap) + ") this month.");
            student.markAlerted(key + "-100");
            student.markAlerted(key + "-80");   // jumping straight to 100% makes the 80% warning pointless
        } else if (percent >= Limits.NEAR_LIMIT_PERCENT && !student.wasAlerted(key + "-80")) {
            notifier.notify(student.getParentId(), NotificationType.CATEGORY_NEAR_LIMIT, student.getName()
                    + " has used " + percent + "% of the " + category + " cap this month ("
                    + MoneyUtil.format(spent) + " of " + MoneyUtil.format(cap) + ").");
            student.markAlerted(key + "-80");
        }
    }

    // ----- helpers -----

    // Step 3 of a transfer. Also re-arms the low-balance alert once the balance has recovered.
    private void creditChild(Student child, long amountPaise) throws WalletException {
        if (simulateCreditFailure) {
            throw new TransactionFailedException("simulated failure while crediting the child's wallet - demo mode");
        }
        child.getWallet().credit(amountPaise);
        if (child.getWallet().getBalancePaise() >= child.getLowBalanceThreshold()) {
            child.setLowBalanceAlertSent(false);
        }
    }

    // Step 4 of a transfer: put the money back. This cannot fail: the same amount was in this wallet
    // a moment ago, so it is positive and cannot push the balance above the maximum.
    private void refundParent(Parent parent, long amountPaise) {
        refund(parent.getWallet(), amountPaise);
    }

    // Puts money back into the wallet it was just taken from. Cannot fail for the same reason as above.
    private static void refund(model.Wallet wallet, long amountPaise) {
        try {
            wallet.credit(amountPaise);
        } catch (WalletException impossible) {
            throw new IllegalStateException("Rollback failed: " + impossible.getMessage());
        }
    }

    // Creates a transaction with the next ID and appends it to the ledger.
    private Transaction record(TransactionType type, String from, String to, long amountPaise,
                               Category category, TransactionStatus status, String note) {
        Transaction t = new Transaction(store.nextId(IdGenerator.TRANSACTION), type, from, to,
                amountPaise, category, status, note);
        store.addTransaction(t);
        return t;
    }
}
