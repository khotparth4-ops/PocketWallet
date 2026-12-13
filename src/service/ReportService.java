package service;

import config.Limits;
import model.Category;
import model.Parent;
import model.Student;
import model.Transaction;
import model.TransactionStatus;
import model.TransactionType;
import model.User;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import util.MoneyUtil;

/**
 * Read-only views of the ledger: mini statement, filtered history, monthly report.
 * Nothing here changes any data.
 */
public class ReportService {

    // Newest first. Comparator.comparing(...) builds a comparator from a getter; thenComparing breaks
    // ties (two entries in the same instant) by ID; reversed() flips oldest-first into newest-first.
    private static final Comparator<Transaction> NEWEST_FIRST =
            Comparator.comparing(Transaction::getTimestamp).thenComparing(Transaction::getTxnId).reversed();

    private final DataStore store;

    /** @param store the data to report on */
    public ReportService(DataStore store) {
        this.store = store;
    }

    /** @return the user's last Limits.MINI_STATEMENT_SIZE (5) transactions, newest first */
    public List<Transaction> getMiniStatement(User user) {
        List<Transaction> all = getHistory(user, null, null, null, null, null);
        return all.subList(0, Math.min(Limits.MINI_STATEMENT_SIZE, all.size()));
    }

    /**
     * The user's transactions that match every given filter, newest first.
     * Pass null for any filter you do not want to use.
     *
     * @param from first day to include (inclusive), or null
     * @param to   last day to include (inclusive), or null
     */
    public List<Transaction> getHistory(User user, TransactionType type, Category category,
                                        TransactionStatus status, LocalDate from, LocalDate to) {
        return getHistory(user, type, category, status, from, to, null);
    }

    /**
     * The user's transactions matching every filter plus an optional text search query
     * (matches transaction ID, receipt code, party/merchant name, or note).
     */
    public List<Transaction> getHistory(User user, TransactionType type, Category category,
                                        TransactionStatus status, LocalDate from, LocalDate to, String query) {
        String q = (query == null || query.isBlank()) ? null : query.trim().toLowerCase();
        List<Transaction> result = new ArrayList<>();
        for (Transaction t : store.getLedger()) {
            LocalDate day = t.getTimestamp().toLocalDate();
            boolean keep = involves(t, user.getUserId())
                    && (type == null || t.getType() == type)
                    && (category == null || t.getCategory() == category)
                    && (status == null || t.getStatus() == status)
                    && (from == null || !day.isBefore(from))
                    && (to == null || !day.isAfter(to))
                    && (q == null || matchesQuery(t, q));
            if (keep) {
                result.add(t);
            }
        }
        result.sort(NEWEST_FIRST);
        return result;
    }

    /**
     * Exports a list of transactions to a UTF-8 CSV file.
     */
    public void exportHistoryCsv(List<Transaction> txns, Path file) throws IOException {
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
        StringBuilder sb = new StringBuilder();
        sb.append("Txn ID,Receipt No,Date,Type,From,To/Merchant,Category,Amount,Status,Details\n");
        for (Transaction t : txns) {
            sb.append(csv(t.getTxnId())).append(',')
              .append(csv(ReceiptService.receiptCode(t))).append(',')
              .append(csv(t.getTimestamp().format(fmt))).append(',')
              .append(csv(t.getType().name())).append(',')
              .append(csv(partyLabel(t.getFromUserId()))).append(',')
              .append(csv(partyLabel(t.getToUserId()))).append(',')
              .append(csv(t.getCategory() == null ? "-" : t.getCategory().name())).append(',')
              .append(csv(MoneyUtil.format(t.getAmountPaise()))).append(',')
              .append(csv(t.getStatus().name())).append(',')
              .append(csv(t.getNote() == null ? "" : t.getNote())).append('\n');
        }
        if (file.getParent() != null) {
            Files.createDirectories(file.getParent());
        }
        Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
    }

    private boolean matchesQuery(Transaction t, String q) {
        return t.getTxnId().toLowerCase().contains(q)
                || ReceiptService.receiptCode(t).toLowerCase().contains(q)
                || partyLabel(t.getFromUserId()).toLowerCase().contains(q)
                || partyLabel(t.getToUserId()).toLowerCase().contains(q)
                || (t.getNote() != null && t.getNote().toLowerCase().contains(q));
    }

    private String partyLabel(String id) {
        return Transaction.BANK.equals(id) ? "Bank (simulated)" : store.displayName(id);
    }

    private static String csv(String value) {
        String safe = (value == null) ? "" : value.replace("\"", "\"\"");
        return "\"" + safe + "\"";
    }

    /**
     * Builds a child's report for one month: per category spent / cap / remaining / % used,
     * total spent, total received from the parent, and how many spends were blocked or failed.
     */
    public MonthlyReport getMonthlyReport(Student child, YearMonth month) {
        MonthlyReport report = new MonthlyReport(child.getName(), month);
        for (Category c : Category.values()) {
            report.setCategory(c, store.getSpent(child.getUserId(), c, month), child.getEffectiveCap(c, month));
        }
        long received = 0;
        int failedSpends = 0;
        for (Transaction t : store.getLedger()) {
            if (!YearMonth.from(t.getTimestamp()).equals(month)) {
                continue;
            }
            if (isMoneyReceived(t, child.getUserId())) {
                received += t.getAmountPaise();
            } else if ((t.getType() == TransactionType.SPEND || t.getType() == TransactionType.WALLET_TRANSFER)
                    && t.getStatus() == TransactionStatus.FAILED
                    && child.getUserId().equals(t.getFromUserId())) {
                failedSpends++;
            }
        }
        report.setTotalReceived(received);
        report.setFailedSpends(failedSpends);
        return report;
    }

    /** @return this month's report, used for the student's dashboard (spent / cap / remaining per category) */
    public MonthlyReport getCategoryUsage(Student student) {
        return getMonthlyReport(student, YearMonth.now());
    }

    /**
     * The whole family's latest transactions for the parent's home screen: the parent's own top-ups and
     * transfers plus every child's spends, newest first. Never includes another family.
     *
     * @param limit the most entries to return
     */
    public List<Transaction> getFamilyActivity(Parent parent, int limit) {
        List<Transaction> result = new ArrayList<>();
        for (Transaction t : store.getLedger()) {
            if (involvesFamily(t, parent)) {
                result.add(t);
            }
        }
        result.sort(NEWEST_FIRST);
        return result.subList(0, Math.min(limit, result.size()));
    }

    /**
     * Who may see a transaction: the people in it, and a parent for their children's transactions.
     * Receipts, notes and the history screens all use this ONE rule, so they always agree.
     */
    public boolean isVisibleTo(User viewer, Transaction t) {
        if (involves(t, viewer.getUserId())) {
            return true;
        }
        return viewer instanceof Parent && involvesFamily(t, (Parent) viewer);
    }

    // ----- helpers -----

    private boolean involvesFamily(Transaction t, Parent parent) {
        if (involves(t, parent.getUserId())) {
            return true;
        }
        for (String childId : parent.getChildIds()) {
            if (involves(t, childId)) {
                return true;
            }
        }
        return false;
    }

    // True if the user sent or received this transaction. For a SPEND the "to" is a merchant name,
    // so only the sender counts (a merchant named like a user ID must not leak into that user's history).
    private boolean involves(Transaction t, String userId) {
        if (userId.equals(t.getFromUserId())) {
            return true;
        }
        return t.getType() != TransactionType.SPEND && userId.equals(t.getToUserId());
    }

    // A successful incoming payment (pocket money, approved request, or wallet transfer) into this child's wallet.
    private boolean isMoneyReceived(Transaction t, String childId) {
        boolean incomingPayment = t.getType() == TransactionType.TRANSFER_TO_CHILD
                || t.getType() == TransactionType.REQUEST_PAYOUT
                || t.getType() == TransactionType.WALLET_TRANSFER;
        return incomingPayment && t.getStatus() == TransactionStatus.SUCCESS && childId.equals(t.getToUserId());
    }
}
