package service;

import exception.InvalidInputException;
import exception.UnauthorizedActionException;
import model.Transaction;
import model.User;
import util.MoneyUtil;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Receipts for ledger entries. Every transaction has a receipt code such as PW-20261207-TXN0042:
 * "PW", the date, and the transaction ID. The ID is already unique, so the code is unique too and never
 * has to be stored: it is worked out from the transaction each time (nothing extra to save or keep in sync).
 */
public class ReceiptService {

    private static final DateTimeFormatter CODE_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter PRINT_DATE =
            DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.ENGLISH);
    private static final String LINE = "====================================";

    private final DataStore store;
    private final ReportService reports;

    /** @param reports gives the "who may see this transaction" rule */
    public ReceiptService(DataStore store, ReportService reports) {
        this.store = store;
        this.reports = reports;
    }

    /** @return the receipt code, e.g. PW-20261207-TXN0042 */
    public static String receiptCode(Transaction t) {
        return "PW-" + t.getTimestamp().format(CODE_DATE) + "-" + t.getTxnId();
    }

    /**
     * Finds a transaction by its receipt code (upper or lower case), only among those the viewer may see.
     *
     * @throws InvalidInputException if no visible transaction has that code
     */
    public Transaction findByCode(User viewer, String code) throws InvalidInputException {
        String wanted = (code == null) ? "" : code.trim().toUpperCase();
        for (Transaction t : store.getLedger()) {
            if (receiptCode(t).equals(wanted) && reports.isVisibleTo(viewer, t)) {
                return t;
            }
        }
        throw new InvalidInputException("No receipt " + wanted + " in your records.");
    }

    /**
     * The printable receipt. The viewer's own private note is included; nobody else's ever is.
     *
     * @throws UnauthorizedActionException if the viewer may not see this transaction
     */
    public String receiptText(Transaction t, User viewer) throws UnauthorizedActionException {
        if (!reports.isVisibleTo(viewer, t)) {
            throw new UnauthorizedActionException("That transaction is not in your records.");
        }
        StringBuilder sb = new StringBuilder();   // builds the text piece by piece without making many Strings
        sb.append(LINE).append('\n')
          .append("        POCKET WALLET RECEIPT\n")
          .append("   (simulated, no real money moved)\n")
          .append(LINE).append('\n');
        row(sb, "Receipt no", receiptCode(t));
        row(sb, "Date", t.getTimestamp().format(PRINT_DATE));
        row(sb, "Type", typeText(t));
        row(sb, "From", partyName(t.getFromUserId()));
        row(sb, "To", partyName(t.getToUserId()));
        row(sb, "Amount", MoneyUtil.format(t.getAmountPaise()));
        row(sb, "Status", t.getStatus().name());
        if (t.getNote() != null && !t.getNote().isBlank()) {
            row(sb, "Details", t.getNote());
        }
        String myNote = viewer.getPrivateNote(t.getTxnId());
        if (myNote != null) {
            row(sb, "Your note", myNote);
        }
        sb.append(LINE).append('\n');
        return sb.toString();
    }

    /**
     * Saves the receipt as a UTF-8 text file in the given folder, e.g. receipt-PW-20261207-TXN0042.txt.
     *
     * @return the file that was written
     * @throws IOException if the file cannot be written (the screen shows the message; the app keeps running)
     */
    public Path saveReceipt(Transaction t, User viewer, Path folder) throws IOException, UnauthorizedActionException {
        String text = receiptText(t, viewer);   // checks visibility BEFORE anything is written
        Files.createDirectories(folder);
        Path file = folder.resolve("receipt-" + receiptCode(t) + ".txt");
        Files.writeString(file, text, StandardCharsets.UTF_8);
        return file;
    }

    // "BANK" for top-ups; a user ID becomes the user's name; a spend's "to" is already a shop / payee name.
    private String partyName(String id) {
        if (Transaction.BANK.equals(id)) {
            return "Bank (simulated)";
        }
        return store.displayName(id);
    }

    private static String typeText(Transaction t) {
        switch (t.getType()) {
            case ADD_MONEY: return "Top up from bank";
            case TRANSFER_TO_CHILD: return "Pocket money";
            case REQUEST_PAYOUT: return "Approved money request";
            case CHILD_REMOVED: return "Balance returned (account removed)";
            case WALLET_TRANSFER: return "Wallet transfer";
            default:
                if (t.getCategory() == null) {
                    return "Payment";
                }
                String c = t.getCategory().name();
                return c.charAt(0) + c.substring(1).toLowerCase() + " payment";   // e.g. "Food payment"
        }
    }

    private static void row(StringBuilder sb, String label, String value) {
        sb.append(String.format("%-11s: %s%n", label, value));
    }
}
