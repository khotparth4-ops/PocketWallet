package ui;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import javafx.application.Platform;
import javafx.scene.control.TableView;
import model.Category;
import model.Transaction;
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

/**
 * Shared application context holding DataStore, all backend services, ToastBanner,
 * and the background AutoSaver thread.
 */
public class AppContext {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm");

    private final DataStore dataStore;
    private final PersistenceService persistenceService;
    private final AutoSaver autoSaver;
    private final ToastBanner toast;
    private final NotificationService notificationService;
    private final AuthService authService;
    private final TransactionService transactionService;
    private final RequestService requestService;
    private final ReportService reportService;
    private final ReceiptService receiptService;
    private final NoteService noteService;
    private final FamilyService familyService;

    public AppContext(DataStore dataStore, PersistenceService persistenceService, ToastBanner toast) {
        this.dataStore = dataStore;
        this.persistenceService = persistenceService;
        this.toast = toast;
        this.notificationService = new NotificationService(dataStore);
        this.authService = new AuthService(dataStore, notificationService);
        this.transactionService = new TransactionService(dataStore, notificationService);
        this.requestService = new RequestService(dataStore, notificationService, transactionService);
        this.reportService = new ReportService(dataStore);
        this.receiptService = new ReceiptService(dataStore, reportService);
        this.noteService = new NoteService(dataStore, reportService);
        this.familyService = new FamilyService(dataStore, notificationService, transactionService);
        this.autoSaver = new AutoSaver(persistenceService, error -> {
            System.err.println("[WARN] Background save failed: " + error.getMessage());
            Platform.runLater(() -> toast.showError("Save failed: " + error.getMessage()));
        });
    }

    public DataStore getDataStore() {
        return dataStore;
    }

    public ToastBanner getToast() {
        return toast;
    }

    public AuthService getAuthService() {
        return authService;
    }

    public TransactionService getTransactionService() {
        return transactionService;
    }

    public RequestService getRequestService() {
        return requestService;
    }

    public ReportService getReportService() {
        return reportService;
    }

    public ReceiptService getReceiptService() {
        return receiptService;
    }

    public NoteService getNoteService() {
        return noteService;
    }

    public FamilyService getFamilyService() {
        return familyService;
    }

    public void save() {
        try {
            autoSaver.requestSave(PersistenceService.snapshot(dataStore));
        } catch (IOException | IllegalStateException e) {
            toast.showError("Could not snapshot data: " + e.getMessage());
        }
    }

    public void shutdown() {
        save();
        autoSaver.shutdown(5_000);
        persistenceService.unlock();
    }

    public String resolvePartyName(String idOrName) {
        if (idOrName == null) {
            return "-";
        }
        if (Transaction.BANK.equals(idOrName)) {
            return "Linked Bank";
        }
        return dataStore.displayName(idOrName);
    }

    public static String formatTime(LocalDateTime time) {
        return time == null ? "-" : time.format(TIME_FMT);
    }

    public static String categoryLabel(Category category) {
        if (category == null) {
            return "-";
        }
        String n = category.name();
        return n.charAt(0) + n.substring(1).toLowerCase();
    }

    public String categoryLabel(Transaction t) {
        if (t == null || t.getCategory() == null) {
            return "-";
        }
        String custom = dataStore.getCustomCategoryForTxn(t.getTxnId());
        return custom != null ? custom : categoryLabel(t.getCategory());
    }

    /** Finds the REQUEST_PAYOUT ledger transaction created when a MoneyRequest was approved. */
    public Transaction findPayoutTransaction(model.MoneyRequest req) {
        if (req == null || req.getStatus() != model.RequestStatus.APPROVED) {
            return null;
        }
        String expectedNote = "Request " + req.getRequestId();
        for (Transaction t : dataStore.getLedger()) {
            if (t.getType() == model.TransactionType.REQUEST_PAYOUT
                    && t.getStatus() == model.TransactionStatus.SUCCESS
                    && expectedNote.equals(t.getNote())) {
                return t;
            }
        }
        return null;
    }

    public static <T> void applyTableResize(TableView<T> table) {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
    }

    public static String getInitials(String fullName) {
        if (fullName == null || fullName.trim().isEmpty()) {
            return "PW";
        }
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        }
        return ("" + parts[0].charAt(0) + parts[parts.length - 1].charAt(0)).toUpperCase();
    }
}
