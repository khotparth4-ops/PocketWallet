package app;

import config.Limits;
import exception.WalletException;
import model.Category;
import model.MoneyRequest;
import model.PayMethod;
import model.Student;
import model.Transaction;
import service.ReceiptService;
import util.MoneyUtil;

import java.util.List;

/**
 * The student's menu. Each option reads input, calls ONE service method and prints the result.
 */
class StudentMenu {

    private static final int LAST_OPTION = 9;

    private final ConsoleUI ui;
    private final Student student;

    /** @param student the logged-in student */
    StudentMenu(ConsoleUI ui, Student student) {
        this.ui = ui;
        this.student = student;
    }

    /** Shows the menu until the student logs out (or their account gets locked). */
    void run() {
        while (true) {
            ui.printHeader(student);
            printOptions();
            int choice = ui.input.readMenuChoice(LAST_OPTION, 0);   // 0 = no secret option for students
            if (choice == 0) {
                System.out.println("  Logged out.");
                return;
            }
            try {
                handle(choice);
            } catch (WalletException e) {
                ui.showError(e);
            }
            ui.save();   // after EVERY action: even failed attempts change data (ledger, PIN counter)
            if (student.isLocked()) {   // e.g. 3 wrong PINs while changing the PIN
                System.out.println("  Your account is locked, so you have been logged out. Ask your parent to unlock it.");
                return;
            }
        }
    }

    private void printOptions() {
        String row = " %-34s %s%n";
        System.out.printf(row, "1. Balance and this month's usage", "5. Mini statement (last "
                + Limits.MINI_STATEMENT_SIZE + ")");
        System.out.printf(row, "2. Pay (shop, mobile, UPI or bank)", "6. Full history (with filters)");
        System.out.printf(row, "3. Request money", "7. Notifications");
        System.out.printf(row, "4. My requests", "8. Change PIN");
        System.out.printf(row, "9. Find a receipt / private note", "");
        System.out.println(" 0. Logout");
    }

    private void handle(int choice) throws WalletException {
        switch (choice) {
            case 1 -> showUsage();
            case 2 -> spend();
            case 3 -> requestMoney();
            case 4 -> showMyRequests();
            case 5 -> ui.printTransactions("Mini statement (newest first)", ui.reports.getMiniStatement(student));
            case 6 -> ui.showHistory(student);
            case 7 -> ui.showNotifications(student);
            case 8 -> ui.changePin(student);
            case 9 -> ui.receiptAndNote(student);
            default -> System.out.println("  Unknown option.");   // cannot happen: readMenuChoice checks the range
        }
    }

    // ----- options -----

    private void showUsage() {
        System.out.println("  Balance: " + MoneyUtil.format(student.getWallet().getBalancePaise()));
        System.out.println(ui.reports.getCategoryUsage(student).toTable());
    }

    private void spend() throws WalletException {
        Category category = Category.values()[ui.input.readOption("Spend on:", Category.values(), false)];
        String[] labels = new String[PayMethod.values().length];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = PayMethod.values()[i].getLabel();
        }
        PayMethod method = PayMethod.values()[ui.input.readOption("Pay by:", labels, false)];
        String payee = ui.input.readNonBlank(switch (method) {
            case MOBILE -> "Mobile number: ";
            case UPI -> "UPI ID (e.g. canteen@okaxis): ";
            case BANK -> "Account number: ";
            default -> "Paying to (shop/merchant name): ";
        });
        String ifsc = (method == PayMethod.BANK) ? ui.input.readNonBlank("IFSC (e.g. SBIN0001234): ") : null;
        long amount = ui.input.readAmount("Amount (max " + MoneyUtil.format(Limits.MAX_SPEND_PER_TXN) + "): ");
        Transaction t = ui.transactions.payTo(student, category, method, payee, ifsc, amount);
        ui.showOk("Paid " + MoneyUtil.format(amount) + " to " + t.getToUserId() + ". Receipt "
                + ReceiptService.receiptCode(t) + ". Balance left: "
                + MoneyUtil.format(student.getWallet().getBalancePaise()));
    }

    private void requestMoney() throws WalletException {
        long amount = ui.input.readAmount("Amount to ask for (max "
                + MoneyUtil.format(Limits.MAX_TRANSFER_TO_CHILD_PER_TXN) + "): ");
        Category category = Category.values()[ui.input.readOption("For which category?", Category.values(), false)];
        String reason = ui.input.readNonBlank("Reason: ");
        MoneyRequest request = ui.requests.createRequest(student, amount, category, reason);
        ui.showOk("Request " + request.getRequestId() + " sent to your parent.");
    }

    private void showMyRequests() {
        List<MoneyRequest> mine = ui.requests.getRequestsOf(student);
        if (mine.isEmpty()) {
            System.out.println("  You have not made any requests yet.");
            return;
        }
        for (MoneyRequest r : mine) {
            String remark = (r.getParentRemark() == null) ? "" : " | parent: \"" + r.getParentRemark() + "\"";
            System.out.println("  " + r.getRequestId() + " | " + r.getCreatedAt().format(ConsoleUI.TIME_FORMAT) + " | "
                    + MoneyUtil.format(r.getAmountPaise()) + " | " + r.getCategory() + " | " + r.getStatus()
                    + " | \"" + r.getReason() + "\"" + remark);
        }
    }
}
