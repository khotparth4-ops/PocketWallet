package app;

import config.Limits;
import exception.WalletException;
import model.Category;
import model.MoneyRequest;
import model.Parent;
import model.Student;
import service.TransactionService;
import util.MoneyUtil;

import java.util.List;

/**
 * The parent's menu. Each option reads input, calls ONE service method and prints the result.
 */
class ParentMenu {

    /**
     * HIDDEN DEMO / TESTING OPTION: typing 99 (never listed on screen) switches the simulated transfer
     * failure on or off, so the rollback can be shown live in the viva. Not a real feature.
     */
    private static final int DEMO_OPTION = 99;
    private static final int LAST_OPTION = 18;

    private final ConsoleUI ui;
    private final Parent parent;

    /** @param parent the logged-in parent */
    ParentMenu(ConsoleUI ui, Parent parent) {
        this.ui = ui;
        this.parent = parent;
    }

    /** Shows the menu until the parent logs out (or their account gets locked). */
    void run() {
        while (true) {
            ui.printHeader(parent);
            printOptions();
            int choice = ui.input.readMenuChoice(LAST_OPTION, DEMO_OPTION);
            if (choice == 0) {
                TransactionService.simulateCreditFailure = false;   // demo switch never outlives the demo session
                System.out.println("  Logged out.");
                return;
            }
            try {
                handle(choice);
            } catch (WalletException e) {
                ui.showError(e);
            }
            ui.save();   // after EVERY action: even failed attempts change data (ledger, PIN counter)
            if (parent.isLocked()) {   // e.g. 3 wrong PINs while changing the PIN
                System.out.println("  Your account is locked, so you have been logged out.");
                return;
            }
        }
    }

    private void printOptions() {
        String row = " %-34s %s%n";
        System.out.printf(row, "1. View balance", "8. Money requests (approve/reject)");
        System.out.printf(row, "2. Add money (from bank)", "9. Notifications");
        System.out.printf(row, "3. Add child", "10. Child's transaction history");
        System.out.printf(row, "4. View my children", "11. Monthly report for a child");
        System.out.printf(row, "5. Send pocket money to child", "12. Unlock a child's account");
        System.out.printf(row, "6. Set category caps for a child", "13. My transaction history");
        System.out.printf(row, "7. Set low-balance alert for child", "14. Change PIN");
        System.out.printf(row, "15. Rename a child", "17. Find a receipt / private note");
        System.out.printf(row, "16. Remove a child's account", "18. Monthly allowances (set / pay)");
        System.out.println(" 0. Logout");
    }

    // Arrow-style switch (Java 14+): each case runs one method, no "break" needed.
    private void handle(int choice) throws WalletException {
        switch (choice) {
            case 1 -> System.out.println("  Balance: " + MoneyUtil.format(parent.getWallet().getBalancePaise()));
            case 2 -> addMoney();
            case 3 -> addChild();
            case 4 -> viewChildren();
            case 5 -> sendPocketMoney();
            case 6 -> setCap();
            case 7 -> setLowBalanceAlert();
            case 8 -> moneyRequests();
            case 9 -> ui.showNotifications(parent);
            case 10 -> childHistory();
            case 11 -> monthlyReport();
            case 12 -> unlockChild();
            case 13 -> ui.showHistory(parent);
            case 14 -> ui.changePin(parent);
            case 15 -> renameChild();
            case 16 -> removeChild();
            case 17 -> ui.receiptAndNote(parent);
            case 18 -> monthlyAllowances();
            case DEMO_OPTION -> toggleDemoFailure();
            default -> System.out.println("  Unknown option.");   // cannot happen: readMenuChoice checks the range
        }
    }

    // ----- options -----

    private void addMoney() throws WalletException {
        long amount = ui.input.readAmount("Amount to add from bank (simulated, max "
                + MoneyUtil.format(Limits.MAX_ADD_MONEY_PER_TXN) + "): ");
        ui.transactions.addMoney(parent, amount);
        ui.showOk("Added " + MoneyUtil.format(amount) + ". New balance: "
                + MoneyUtil.format(parent.getWallet().getBalancePaise()));
    }

    private void addChild() throws WalletException {
        String name = ui.input.readNonBlank("Child's name: ");
        String mobile = ui.input.readNonBlank("Child's mobile (10 digits, their login): ");
        String pin = ui.readNewPin("Child's first 4-digit PIN: ");
        Student child = ui.auth.addChild(parent, name, mobile, pin);
        ui.showOk("Account created for " + child.getName() + ". They log in with " + child.getMobile()
                + " and the PIN you chose. Set their caps with option 6.");
    }

    private void viewChildren() {
        List<Student> children = ui.store.getChildren(parent);
        if (children.isEmpty()) {
            System.out.println("  You have no children yet. Add one with option 3.");
            return;
        }
        for (Student c : children) {
            System.out.println("  " + c.getName() + " | mobile " + c.getMobile() + " | balance "
                    + MoneyUtil.format(c.getWallet().getBalancePaise()) + " | "
                    + (c.isLocked() ? "LOCKED" : "active") + " | low-balance alert below "
                    + MoneyUtil.format(c.getLowBalanceThreshold()) + (c.getLowBalanceThreshold() == 0 ? " (off)" : ""));
            StringBuilder caps = new StringBuilder("     Monthly caps:");
            StringBuilder warnings = new StringBuilder();
            for (Category cat : Category.values()) {
                Long cap = c.getCap(cat);
                caps.append("  ").append(cat).append(" ").append(cap == null ? "not set" : MoneyUtil.format(cap));
                if (cap == null) {
                    warnings.append("\n     [!] Warning: no ").append(cat).append(" cap set, so ").append(cat)
                            .append(" spending is not limited.");
                }
            }
            System.out.println(caps.toString() + warnings);
        }
    }

    private void sendPocketMoney() throws WalletException {
        Student child = chooseChild();
        if (child == null) {
            return;
        }
        long amount = ui.input.readAmount("Amount to send (max "
                + MoneyUtil.format(Limits.MAX_TRANSFER_TO_CHILD_PER_TXN) + "): ");
        String note = ui.input.readLine("Note (optional, press Enter to skip): ");
        ui.transactions.transferToChild(parent, child.getUserId(), amount, note);
        ui.showOk("Sent " + MoneyUtil.format(amount) + " to " + child.getName() + ". Your balance: "
                + MoneyUtil.format(parent.getWallet().getBalancePaise()));
    }

    private void setCap() throws WalletException {
        Student child = chooseChild();
        if (child == null) {
            return;
        }
        Category category = Category.values()[ui.input.readOption("Category:", Category.values(), false)];
        long cap = ui.input.readAmount("Monthly " + category + " cap (0 = no spending allowed): ");
        ui.auth.setCategoryCap(parent, child.getUserId(), category, cap);
        ui.showOk(child.getName() + "'s monthly " + category + " cap is now " + MoneyUtil.format(cap) + ".");
    }

    private void setLowBalanceAlert() throws WalletException {
        Student child = chooseChild();
        if (child == null) {
            return;
        }
        long threshold = ui.input.readAmount("Alert me when the balance falls below (0 = off): ");
        ui.auth.setLowBalanceThreshold(parent, child.getUserId(), threshold);
        ui.showOk("Low-balance alert for " + child.getName() + " set to " + MoneyUtil.format(threshold) + ".");
    }

    private void moneyRequests() throws WalletException {
        List<MoneyRequest> pending = ui.requests.getPendingRequests(parent);
        if (pending.isEmpty()) {
            System.out.println("  No pending requests.");
            return;
        }
        for (MoneyRequest r : pending) {
            System.out.println("  " + r.getRequestId() + " | " + ui.store.getUser(r.getStudentId()).getName() + " | "
                    + MoneyUtil.format(r.getAmountPaise()) + " | " + r.getCategory() + " | \"" + r.getReason()
                    + "\" | " + r.getCreatedAt().format(ConsoleUI.TIME_FORMAT));
        }
        String requestId = ui.input.readLine("Request ID to approve/reject (press Enter to go back): ");
        if (requestId.isEmpty()) {
            return;
        }
        int action = ui.input.readOption("What do you want to do?", new String[] {"Approve", "Reject"}, false);
        if (action == 0) {
            approve(requestId);
        } else {
            ui.requests.reject(parent, requestId, ui.input.readNonBlank("Reason for rejecting: "));
            ui.showOk("Request rejected. Your child has been told why.");
        }
    }

    // Approves, then offers the one-month cap raise for that request's category.
    private void approve(String requestId) throws WalletException {
        String remark = ui.input.readLine("Approval note (optional, press Enter to skip): ");
        ui.requests.approve(parent, requestId, remark);
        MoneyRequest request = ui.store.getRequest(requestId.trim().toUpperCase());
        Student child = (Student) ui.store.getUser(request.getStudentId());
        ui.showOk("Approved. " + MoneyUtil.format(request.getAmountPaise()) + " sent to " + child.getName() + ".");
        if (child.getCap(request.getCategory()) == null) {
            return;   // no cap in that category, so there is nothing to raise
        }
        String question = "Also raise " + request.getCategory() + " cap by " + MoneyUtil.format(request.getAmountPaise())
                + " for this month only? (y/n): ";
        if (ui.input.readYesNo(question)) {
            ui.requests.raiseCapForApprovedRequest(parent, request.getRequestId());
            ui.showOk(request.getCategory() + " cap raised for this month only. Next month it goes back to "
                    + MoneyUtil.format(child.getCap(request.getCategory())) + ".");
        }
    }

    private void childHistory() throws WalletException {
        Student child = chooseChild();
        if (child != null) {
            ui.showHistory(child);
        }
    }

    private void monthlyReport() {
        Student child = chooseChild();
        if (child != null) {
            System.out.println(ui.reports.getMonthlyReport(child,
                    ui.input.readMonth("Month (MM-yyyy, press Enter for this month): ")).toTable());
        }
    }

    private void unlockChild() throws WalletException {
        Student child = chooseChild();
        if (child != null) {
            ui.auth.unlockChild(parent, child.getUserId());
            ui.showOk(child.getName() + "'s account is unlocked.");
        }
    }

    // HIDDEN DEMO TOOL (option 99): makes the next transfers fail at the "credit child" step.
    private void toggleDemoFailure() {
        TransactionService.simulateCreditFailure = !TransactionService.simulateCreditFailure;
        System.out.println("  [DEMO] Simulated transfer failure is now "
                + (TransactionService.simulateCreditFailure ? "ON: transfers will fail and be rolled back."
                : "OFF: transfers work normally."));
    }

    private void renameChild() throws WalletException {
        Student child = chooseChild();
        if (child == null) {
            return;
        }
        String newName = ui.input.readNonBlank("New name for " + child.getName() + ": ");
        String pin = ui.input.readPin("Your PIN, to confirm: ");
        ui.family.renameChild(parent, child.getUserId(), newName, pin);
        ui.showOk("Renamed to " + child.getName() + ". Old history shows the new name.");
    }

    private void removeChild() throws WalletException {
        Student child = chooseChild();
        if (child == null) {
            return;
        }
        System.out.println("  " + MoneyUtil.format(child.getWallet().getBalancePaise()) + " in " + child.getName()
                + "'s wallet will come back to yours. Their history stays. This cannot be undone.");
        if (!ui.input.readYesNo("Remove " + child.getName() + "'s account? (y/n): ")) {
            return;
        }
        String pin = ui.input.readPin("Your PIN, to confirm: ");
        long returned = ui.family.removeChild(parent, child.getUserId(), pin);
        ui.showOk(child.getName() + "'s account was removed. " + MoneyUtil.format(returned)
                + " returned to your wallet.");
    }

    private void monthlyAllowances() throws WalletException {
        int action = ui.input.readOption("Monthly allowances:",
                new String[] {"Set a child's monthly allowance", "Pay all due allowances for this month"}, false);
        if (action == 0) {
            Student child = chooseChild();
            if (child == null) {
                return;
            }
            long amount = ui.input.readAmount("Monthly allowance (0 = turn off, max "
                    + MoneyUtil.format(Limits.MAX_TRANSFER_TO_CHILD_PER_TXN) + "): ");
            ui.auth.setMonthlyAllowance(parent, child.getUserId(), amount);
            ui.showOk(amount == 0 ? "Monthly allowance turned off for " + child.getName() + "."
                    : child.getName() + "'s monthly allowance set to " + MoneyUtil.format(amount) + ".");
        } else {
            int paid = ui.transactions.payMonthlyAllowances(parent);
            ui.showOk(paid == 0 ? "All configured allowances are already paid for this month."
                    : "Paid monthly allowance to " + paid + " child(ren).");
        }
    }

    // Lists the children and returns the chosen one, or null if there are none or the parent picks 0 (back).
    private Student chooseChild() {
        List<Student> children = ui.store.getChildren(parent);
        if (children.isEmpty()) {
            System.out.println("  You have no children yet. Add one with option 3.");
            return null;
        }
        for (int i = 0; i < children.size(); i++) {
            System.out.println("  " + (i + 1) + ". " + children.get(i).getName());
        }
        int choice = ui.input.readInt("Choose a child (0 = back): ", 0, children.size());
        return (choice == 0) ? null : children.get(choice - 1);
    }
}
