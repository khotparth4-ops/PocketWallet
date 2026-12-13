package app;

import config.AppInfo;
import exception.InvalidInputException;
import exception.WalletException;
import model.Category;
import model.Notification;
import model.Parent;
import model.Student;
import model.Transaction;
import model.TransactionStatus;
import model.TransactionType;
import model.User;
import service.AuthService;
import service.FamilyService;
import service.NoteService;
import service.ReceiptService;
import service.DataStore;
import service.PersistenceService;
import service.ReportService;
import service.RequestService;
import service.TransactionService;
import service.NotificationService;
import util.MoneyUtil;
import util.Validator;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * The main menu (register / login / exit) plus the screen pieces both role menus share:
 * the header, saving, notifications, history and PIN change.
 *
 * The menus only read input, call a service and print the result. All rules live in the services,
 * so the same rules apply whether the action comes from a menu, the demo loader or a test.
 */
public class ConsoleUI {

    private static final String LINE = "=".repeat(78);
    // Package-private: the two role menus show dates in this same format.
    static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm");
    private static final String TXN_ROW = "%-16s  %-19s  %-17s  %12s  %-6s  %-11s  %s%n";

    // Package-private: ParentMenu and StudentMenu (same package) use these shared objects directly.
    final DataStore store;
    final InputHelper input;
    final AuthService auth;
    final TransactionService transactions;
    final RequestService requests;
    final ReportService reports;
    final ReceiptService receipts;
    final NoteService notes;
    final FamilyService family;
    private final PersistenceService files;

    /** Wires the services to the loaded data. */
    public ConsoleUI(DataStore store, PersistenceService files, InputHelper input) {
        this.store = store;
        this.files = files;
        this.input = input;
        NotificationService notifier = new NotificationService(store);
        this.auth = new AuthService(store, notifier);
        this.transactions = new TransactionService(store, notifier);
        this.requests = new RequestService(store, notifier, transactions);
        this.reports = new ReportService(store);
        this.receipts = new ReceiptService(store, reports);
        this.notes = new NoteService(store, reports);
        this.family = new FamilyService(store, notifier, transactions);
    }

    /** Shows the main menu until the user chooses Save &amp; Exit. */
    public void run() {
        while (true) {
            System.out.println();
            System.out.println(LINE);
            System.out.println(" " + AppInfo.APP_NAME + " - parent-funded student wallet (simulation, no real money)");
            System.out.println(LINE);
            System.out.println("1. Register as Parent");
            System.out.println("2. Login");
            System.out.println("0. Save & Exit");
            int choice = input.readMenuChoice(2, 0);
            if (choice == 0) {
                return;   // Main saves and says goodbye
            }
            try {
                if (choice == 1) {
                    register();
                } else {
                    login();
                }
            } catch (WalletException e) {
                showError(e);
            }
            save();   // a failed login also changes data (wrong-PIN counter), so always save
        }
    }

    // ----- main menu actions -----

    private void register() throws WalletException {
        String name = input.readNonBlank("Your name: ");
        String mobile = input.readNonBlank("Mobile number (10 digits, this is your login): ");
        String pin = readNewPin("Choose a 4-digit PIN: ");
        Parent parent = auth.registerParent(name, mobile, pin);
        System.out.println("  Registered! Log in with mobile " + parent.getMobile() + ".");
    }

    private void login() throws WalletException {
        String mobile = input.readNonBlank("Mobile number: ");
        String pin = input.readPin("PIN: ");
        User user = auth.login(mobile, pin);
        System.out.println("  Welcome, " + user.getName() + "! You have " + user.getUnreadNotifications().size()
                + " unread notification(s).");
        save();
        // getRole() is POLYMORPHIC: the same call gives "PARENT" or "STUDENT" depending on the object.
        if (user.getRole().equals("PARENT")) {
            new ParentMenu(this, (Parent) user).run();
        } else {
            new StudentMenu(this, (Student) user).run();
        }
    }

    // ----- shared by both role menus -----

    /** Prints the screen header: app name, user, role, balance and unread notifications. */
    void printHeader(User user) {
        System.out.println();
        System.out.println(LINE);
        System.out.println(" " + AppInfo.APP_NAME + " | " + user.getName() + " (" + user.getRole() + ") | Balance: "
                + MoneyUtil.format(user.getWallet().getBalancePaise()) + " | Unread notifications: "
                + user.getUnreadNotifications().size());
        System.out.println(LINE);
    }

    /** Saves everything. A save problem is shown as a warning; the app keeps running. */
    void save() {
        try {
            files.save(store);
        } catch (IOException e) {
            System.out.println("  [!] Warning: could not save your data (" + e.getMessage()
                    + "). Your changes stay in memory while the app is open.");
        }
    }

    /** Prints a service error in a friendly way (never a stack trace). */
    void showError(WalletException e) {
        System.out.println("  [!] " + e.getMessage());
    }

    /** Prints a short success message. */
    void showOk(String message) {
        System.out.println("  OK: " + message);
    }

    /** Shows the inbox newest first, marking unseen ones [NEW], then marks them all as read. */
    void showNotifications(User user) {
        List<Notification> inbox = user.getInbox();
        if (inbox.isEmpty()) {
            System.out.println("  No notifications yet.");
            return;
        }
        for (int i = inbox.size() - 1; i >= 0; i--) {   // backwards, so the newest is on top
            Notification n = inbox.get(i);
            System.out.println((n.isRead() ? "      " : "[NEW] ") + n);
        }
        user.markAllRead();
    }

    /** Asks for optional filters (type, category, status, date range, search) and prints/exports history. */
    void showHistory(User user) throws InvalidInputException {
        TransactionType type = null;
        Category category = null;
        TransactionStatus status = null;
        LocalDate from = null;
        LocalDate to = null;
        String query = null;
        if (input.readYesNo("Apply filters? (y/n): ")) {
            int t = input.readOption("Transaction type:", TransactionType.values(), true);
            type = (t < 0) ? null : TransactionType.values()[t];
            int c = input.readOption("Category:", Category.values(), true);
            category = (c < 0) ? null : Category.values()[c];
            int s = input.readOption("Status:", TransactionStatus.values(), true);
            status = (s < 0) ? null : TransactionStatus.values()[s];
            from = input.readDateOrBlank("From date (dd-MM-yyyy, blank = no start): ");
            to = input.readDateOrBlank("To date (dd-MM-yyyy, blank = no end): ");
            if (from != null && to != null) {
                Validator.checkDateRange(from, to);
            }
            String q = input.readLine("Search text (merchant, ID or note; blank = all): ");
            query = q.isBlank() ? null : q;
        }
        List<Transaction> rows = reports.getHistory(user, type, category, status, from, to, query);
        printTransactions("History of " + user.getName() + " (newest first)", rows);
        if (!rows.isEmpty() && input.readYesNo("Export these " + rows.size() + " rows to CSV? (y/n): ")) {
            Path out = Paths.get("data", "history-" + user.getUserId().toLowerCase() + ".csv");
            try {
                reports.exportHistoryCsv(rows, out);
                showOk("Saved CSV to " + out);
            } catch (IOException e) {
                System.out.println("  [!] Could not write CSV (" + e.getMessage() + ").");
            }
        }
    }

    /**
     * Finds a receipt by its code (shown in every history table), prints it, and lets the user write,
     * change or delete their own private note on it.
     */
    void receiptAndNote(User user) throws WalletException {
        String code = input.readLine("Receipt no. (e.g. PW-20261207-TXN0012, press Enter to go back): ");
        if (code.isBlank()) {
            return;
        }
        Transaction t = receipts.findByCode(user, code);
        System.out.print(receipts.receiptText(t, user));
        String note = input.readLine("Your private note (Enter = keep it, \"-\" = delete it): ");
        if (note.isBlank()) {
            return;
        }
        notes.setNote(user, t.getTxnId(), note.trim().equals("-") ? "" : note);
        showOk(note.trim().equals("-") ? "Note deleted." : "Note saved. Only you can see it.");
    }

    /** Prints transactions as an aligned table. */
    void printTransactions(String title, List<Transaction> list) {
        System.out.println(title + ":");
        if (list.isEmpty()) {
            System.out.println("  No transactions found.");
            return;
        }
        System.out.printf(TXN_ROW, "Date", "Receipt no.", "Type", "Amount", "Cat.", "Status", "Details");
        for (Transaction t : list) {
            String category = (t.getCategory() == null) ? "-" : t.getCategory().toString();
            System.out.printf(TXN_ROW, t.getTimestamp().format(TIME_FORMAT), ReceiptService.receiptCode(t), t.getType(),
                    MoneyUtil.format(t.getAmountPaise()), category, t.getStatus(), details(t));
        }
    }

    /** Asks for the old PIN and a new PIN (twice) and changes it. */
    void changePin(User user) throws WalletException {
        String oldPin = input.readPin("Current PIN: ");
        String newPin = readNewPin("New 4-digit PIN: ");
        auth.changePin(user, oldPin, newPin);
        showOk("PIN changed.");
    }

    /** Reads a new PIN twice so a typing mistake does not lock the user out. */
    String readNewPin(String prompt) throws InvalidInputException {
        String pin = input.readPin(prompt);
        if (!pin.equals(input.readPin("Type the same PIN again: "))) {
            throw new InvalidInputException("The two PINs do not match. Nothing was changed.");
        }
        return pin;
    }

    // Who the money went to/came from, plus the note when it adds something.
    private String details(Transaction t) {
        if (t.getType() == TransactionType.SPEND) {
            String merchant = "at " + t.getToUserId();
            return (t.getStatus() == TransactionStatus.SUCCESS) ? merchant : merchant + " - " + t.getNote();
        }
        if (t.getType() == TransactionType.ADD_MONEY) {
            return t.getNote();
        }
        return nameOf(t.getFromUserId()) + " -> " + nameOf(t.getToUserId()) + " - " + t.getNote();
    }

    private String nameOf(String userId) {
        return store.displayName(userId);   // shows "Name (removed)" for a removed child
    }
}
