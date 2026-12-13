package ui;

import config.Limits;
import exception.WalletException;
import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.stage.FileChooser;
import javafx.util.StringConverter;
import model.Category;
import model.MoneyRequest;
import model.Notification;
import model.Parent;
import model.RequestStatus;
import model.Student;
import model.Transaction;
import model.TransactionStatus;
import model.TransactionType;
import model.User;
import service.MonthlyReport;
import service.TransactionService;
import util.MoneyUtil;
import util.Validator;

/**
 * Decluttered Parent dashboard in Editorial Space Cadet, Tan & Caput Mortuum style.
 */
public class ParentDashboard {

    private final AppContext context;
    private final PocketWalletApp app;
    private final Parent parent;
    private final BorderPane root;

    private Label balanceValueLabel;
    private Button dashboardBtn;
    private Button sendBtn;
    private Button reqBtn;
    private Button reportBtn;
    private Button historyBtn;
    private Button inboxNavButton;
    private Button securityBtn;
    private final List<Button> navButtons = new ArrayList<>();
    private final VBox contentArea = new VBox(16);
    private final VBox rightColumn = new VBox();
    private String currentScreenTitle = "Family Overview";

    public ParentDashboard(AppContext context, PocketWalletApp app, Parent parent) {
        this.context = context;
        this.app = app;
        this.parent = parent;
        this.root = buildShell();
        showDashboardTab();
    }

    public javafx.scene.Parent getRoot() {
        return root;
    }

    private BorderPane buildShell() {
        BorderPane shell = new BorderPane();

        VBox sidebar = new VBox(8);
        sidebar.getStyleClass().add("sidebar");
        sidebar.setPrefWidth(246);
        sidebar.setPadding(new Insets(22, 14, 18, 14));

        Label brand = new Label("PocketWallet");
        brand.getStyleClass().add("sidebar-brand");
        HBox brandRow = new HBox(10, UiWidgets.walletEmblem(false), brand);
        brandRow.setAlignment(Pos.CENTER_LEFT);
        brandRow.setPadding(new Insets(0, 6, 8, 6));

        HBox profileRow = new HBox(10);
        profileRow.setAlignment(Pos.CENTER_LEFT);
        profileRow.setPadding(new Insets(6, 6, 4, 6));

        Label avLbl = new Label(AppContext.getInitials(parent.getName()));
        avLbl.getStyleClass().add("avatar-text");
        StackPane avatar = new StackPane(avLbl);
        avatar.getStyleClass().add("avatar-circle");

        VBox profileText = new VBox(2);
        Label userLabel = new Label(parent.getName());
        userLabel.getStyleClass().add("sidebar-user");
        Label roleBadge = new Label("PARENT ACCOUNT");
        roleBadge.getStyleClass().add("role-badge");
        profileText.getChildren().addAll(userLabel, roleBadge);
        profileRow.getChildren().addAll(avatar, profileText);

        VBox balanceBox = new VBox(3);
        balanceBox.getStyleClass().add("sidebar-balance-box");
        Label balTitle = new Label("WALLET BALANCE");
        balTitle.getStyleClass().add("sidebar-balance-title");
        balanceValueLabel = new Label();
        balanceValueLabel.getStyleClass().add("sidebar-balance-value");
        balanceBox.getChildren().addAll(balTitle, balanceValueLabel);
        VBox.setMargin(balanceBox, new Insets(4, 0, 8, 0));

        dashboardBtn = navButton("Overview",
                "M3 3h7v7H3z M14 3h7v7h-7z M14 14h7v7h-7z M3 14h7v7H3z",
                this::showDashboardTab);
        sendBtn = navButton("Send / Limits",
                "M22 2L11 13 M22 2L15 22L11 13L2 9L22 2Z",
                () -> showTransferAndCapsTab(null));
        reqBtn = navButton("Money Requests",
                "M12 3v12 M7 10l5 5 5-5 M4 20h16",
                this::showRequestsTab);
        reportBtn = navButton("Monthly Report",
                "M18 20V10 M12 20V4 M6 20v-6",
                () -> showReportTab(null));
        historyBtn = navButton("History & Export",
                "M5 3h14v18l-3-2-2 2-2-2-2 2-2-2-3 2V3z M9 8h6 M9 12h6 M9 16h4",
                this::showHistoryTab);
        inboxNavButton = navButton("Notifications",
                "M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9 M13.7 21a2 2 0 0 1-3.4 0",
                this::showNotificationsTab);
        securityBtn = navButton("Security",
                "M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z",
                this::showSecurityTab);

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);

        Button logoutBtn = new Button("Save & Logout");
        logoutBtn.getStyleClass().add("logout-btn");
        logoutBtn.setMaxWidth(Double.MAX_VALUE);
        logoutBtn.setOnAction(e -> {
            TransactionService.simulateCreditFailure = false;
            context.save();
            app.showLogin();
        });

        sidebar.getChildren().addAll(
                brandRow, profileRow, balanceBox,
                dashboardBtn, sendBtn, reqBtn, reportBtn, historyBtn, inboxNavButton, securityBtn,
                spacer, logoutBtn);

        ScrollPane scroll = new ScrollPane(contentArea);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("content-scroll");
        contentArea.setPadding(new Insets(20, 24, 24, 24));
        VBox.setVgrow(scroll, Priority.ALWAYS);

        rightColumn.getChildren().setAll(buildTopBar(), scroll);

        shell.setLeft(sidebar);
        shell.setCenter(rightColumn);
        refreshHeader();
        return shell;
    }

    private HBox buildTopBar() {
        return UiWidgets.topBar(context, parent, currentScreenTitle, this::showNotificationsTab);
    }

    private void setScreenHeader(String title) {
        currentScreenTitle = title;
        if (!rightColumn.getChildren().isEmpty()) {
            rightColumn.getChildren().set(0, buildTopBar());
        }
    }

    private Button navButton(String text, String svgPathData, Runnable action) {
        StackPane iconBox = new StackPane(UiWidgets.svgIcon(svgPathData, "#617891"));
        iconBox.setMinSize(18, 18);
        iconBox.setPrefSize(18, 18);
        iconBox.setMaxSize(18, 18);

        Button btn = new Button(text, iconBox);
        btn.getStyleClass().add("nav-btn");
        btn.setGraphicTextGap(10);
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setAlignment(Pos.CENTER_LEFT);
        btn.setOnAction(e -> {
            refreshHeader();
            action.run();
        });
        navButtons.add(btn);
        UiMotion.addNavHover(btn);
        return btn;
    }

    private void setActiveNav(Button active) {
        for (Button b : navButtons) {
            boolean isActive = (b == active);
            b.getStyleClass().setAll(isActive ? "nav-btn-active" : "nav-btn");
            if (b.getGraphic() instanceof StackPane sp && !sp.getChildren().isEmpty()
                    && sp.getChildren().get(0) instanceof SVGPath svg) {
                svg.setStroke(Color.web(isActive ? "#632024" : "#617891"));
            }
        }
    }

    private void refreshHeader() {
        balanceValueLabel.setText(MoneyUtil.format(parent.getWallet().getBalancePaise()));
        int unread = parent.getUnreadNotifications().size();
        inboxNavButton.setText(unread > 0 ? "Notifications (" + unread + ")" : "Notifications");
        int pendingCount = context.getRequestService().getPendingRequests(parent).size();
        reqBtn.setText(pendingCount > 0 ? "Money Requests (" + pendingCount + ")" : "Money Requests");
        if (!rightColumn.getChildren().isEmpty()) {
            rightColumn.getChildren().set(0, buildTopBar());
        }
    }

    private List<Student> getChildren() {
        return context.getDataStore().getChildren(parent);
    }

    private void configureChildCombo(ComboBox<Student> combo) {
        combo.setConverter(new StringConverter<>() {
            @Override
            public String toString(Student s) {
                return s == null ? "" : s.getName();
            }

            @Override
            public Student fromString(String str) {
                return null;
            }
        });
    }

    // ==================== TAB 1: BALANCED 2-COLUMN BENTO OVERVIEW ====================
    private void showDashboardTab() {
        setActiveNav(dashboardBtn);
        setScreenHeader("Family Overview");
        contentArea.getChildren().clear();

        List<Student> children = getChildren();
        long dueTotal = 0L;
        int dueCount = 0;
        long totalFamilySpent = 0L;
        long totalChildrenHold = 0L;
        YearMonth nowMonth = YearMonth.now();
        for (Student s : children) {
            totalChildrenHold += s.getWallet().getBalancePaise();
            if (s.isAllowanceDueFor(nowMonth)) {
                dueTotal += s.getMonthlyAllowancePaise();
                dueCount++;
            }
            MonthlyReport r = context.getReportService().getMonthlyReport(s, nowMonth);
            for (Category c : Category.values()) {
                totalFamilySpent += r.getSpent(c);
            }
        }
        int pendingCount = context.getRequestService().getPendingRequests(parent).size();

        // -------- TOP BENTO ROW: Brushed-Metal Flip Card (~58%) + Cashflow Scrubber (~42%) --------
        java.util.List<Button> frontBtns = new java.util.ArrayList<>();
        frontBtns.add(MetalWalletCard.ctaButton("+ Add Money", this::openAddMoneyDialog));
        frontBtns.add(MetalWalletCard.ghostButton("Send Money", () -> showTransferAndCapsTab(null)));
        if (dueCount > 0) {
            final long dueAmountSnapshot = dueTotal;
            frontBtns.add(MetalWalletCard.ghostButton("Pay Allowances", () -> {
                if (!AlertHelper.confirmTransactionPin(context, app, parent,
                        "Pay " + MoneyUtil.format(dueAmountSnapshot) + " in monthly allowances")) {
                    return;
                }
                try {
                    int paid = context.getTransactionService().payMonthlyAllowances(parent);
                    context.save();
                    refreshHeader();
                    context.getToast().showSuccess("Paid allowance to " + paid + (paid == 1 ? " child." : " children."));
                    showDashboardTab();
                } catch (WalletException ex) {
                    context.save();
                    refreshHeader();
                    context.getToast().showError(ex.getMessage());
                }
            }));
        }

        java.util.List<Button> backBtns = new java.util.ArrayList<>();
        backBtns.add(MetalWalletCard.ctaButton("Monthly Report", () -> showReportTab(null)));
        backBtns.add(MetalWalletCard.ghostButton(
                pendingCount > 0 ? "Requests (" + pendingCount + ")" : "Send / Limits",
                pendingCount > 0 ? this::showRequestsTab : () -> showTransferAndCapsTab(null)));

        StackPane hero = MetalWalletCard.build(
                parent,
                "FAMILY WALLET  \u00b7  " + children.size() + (children.size() == 1 ? " CHILD" : " CHILDREN"),
                parent.getWallet().getBalancePaise(),
                "available to allocate",
                frontBtns,
                "FAMILY CARD  \u00b7  " + parent.getName().toUpperCase(),
                MoneyUtil.format(totalChildrenHold) + " held by children",
                MoneyUtil.format(totalFamilySpent) + " family spend this month"
                        + (dueCount > 0 ? "  \u00b7  " + MoneyUtil.format(dueTotal) + " allowance due" : ""),
                backBtns);
        HBox.setHgrow(hero, Priority.ALWAYS);

        List<MoneyRequest> pendingReqs = context.getRequestService().getPendingRequests(parent);
        List<Transaction> recentFamily = context.getReportService().getFamilyActivity(parent, 6);
        VBox dispenser = ReceiptDispenserCard.forParent(
                context, parent, pendingReqs, recentFamily,
                req -> approveRequestFlow(req, null, null, this::showDashboardTab),
                this::showRequestsTab);
        HBox topRow = new HBox(16, hero, dispenser);
        topRow.setAlignment(Pos.TOP_LEFT);

        // -------- MAIN 2-COLUMN BENTO: Linked Children (~52%) | Recent Activity (~48%) --------
        VBox childrenPanel = new VBox(12);
        childrenPanel.getStyleClass().add("card");
        childrenPanel.setPadding(new Insets(18, 20, 18, 20));
        childrenPanel.setPrefWidth(440);
        HBox.setHgrow(childrenPanel, Priority.ALWAYS);

        HBox childrenHeader = new HBox(10);
        childrenHeader.setAlignment(Pos.CENTER_LEFT);
        Label childrenHeading = new Label("Linked Children");
        childrenHeading.getStyleClass().add("section-title");
        Region chSp = new Region();
        HBox.setHgrow(chSp, Priority.ALWAYS);
        Button addChildBtn = new Button("+ Add Child");
        addChildBtn.getStyleClass().add("ghost-btn");
        UiMotion.addPressBounce(addChildBtn);
        addChildBtn.setOnAction(e -> openAddChildDialog());
        childrenHeader.getChildren().addAll(childrenHeading, chSp, addChildBtn);

        VBox childrenList = new VBox(10);
        if (children.isEmpty()) {
            Label empty = new Label("No children added yet. Click \"+ Add Child\" to create one.");
            empty.getStyleClass().add("muted-text");
            empty.setPadding(new Insets(12, 4, 12, 4));
            childrenList.getChildren().add(empty);
        } else {
            for (Student child : children) {
                childrenList.getChildren().add(buildChildCard(child));
            }
        }
        childrenPanel.getChildren().addAll(childrenHeader, childrenList);

        VBox activityPanel = new VBox(10);
        activityPanel.getStyleClass().add("card");
        activityPanel.setPadding(new Insets(18, 18, 14, 18));
        activityPanel.setPrefWidth(400);
        HBox.setHgrow(activityPanel, Priority.ALWAYS);

        HBox actHeader = new HBox(10);
        actHeader.setAlignment(Pos.CENTER_LEFT);
        Label actTitle = new Label("Recent Activity");
        actTitle.getStyleClass().add("section-title");
        Region actSp = new Region();
        HBox.setHgrow(actSp, Priority.ALWAYS);
        Button allHistoryBtn = new Button("All History  \u2192");
        allHistoryBtn.getStyleClass().add("link-btn");
        allHistoryBtn.setOnAction(e -> showHistoryTab());
        actHeader.getChildren().addAll(actTitle, actSp, allHistoryBtn);

        VBox recentRows = UiWidgets.recentActivityRows(
                context, parent, recentFamily.size() > 5 ? recentFamily.subList(0, 5) : recentFamily,
                "No family activity yet.");
        activityPanel.getChildren().addAll(actHeader, recentRows);
        UiMotion.addCardHover(childrenPanel);
        UiMotion.addCardHover(activityPanel);

        HBox mainBento = new HBox(16, childrenPanel, activityPanel);
        mainBento.setAlignment(Pos.TOP_LEFT);

        contentArea.getChildren().addAll(topRow, mainBento);
        UiMotion.staggerChildrenIn(contentArea);
    }

    private VBox buildChildCard(Student child) {
        VBox tile = new VBox(10);
        tile.getStyleClass().add("bento-tile");
        tile.setPadding(new Insets(14, 16, 14, 16));

        HBox top = new HBox(11);
        top.setAlignment(Pos.CENTER_LEFT);

        Label avLbl = new Label(AppContext.getInitials(child.getName()));
        avLbl.getStyleClass().add("avatar-text");
        StackPane av = new StackPane(avLbl);
        av.getStyleClass().add("avatar-circle");

        MonthlyReport report = context.getReportService().getMonthlyReport(child, YearMonth.now());
        long cappedSpent = 0L;
        long cappedTotal = 0L;
        long totalSpent = report.getTotalSpent();
        for (Category c : Category.values()) {
            Long cap = report.getCap(c);
            if (cap != null) {
                cappedTotal += cap;
                cappedSpent += report.getSpent(c);
            }
        }
        String limitText = cappedTotal > 0
                ? MoneyUtil.format(cappedSpent) + " / " + MoneyUtil.format(cappedTotal)
                + " caps (" + Math.round((cappedSpent * 100.0) / cappedTotal) + "%)"
                : MoneyUtil.format(totalSpent) + " spent  \u00b7  No caps set";

        VBox info = new VBox(2);
        Label nameLbl = new Label(child.getName());
        nameLbl.getStyleClass().add("card-title");
        Label limitSub = new Label(limitText);
        limitSub.getStyleClass().add("muted-text");
        info.getChildren().addAll(nameLbl, limitSub);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        VBox rightMeta = new VBox(3);
        rightMeta.setAlignment(Pos.CENTER_RIGHT);
        Label balLbl = new Label(MoneyUtil.format(child.getWallet().getBalancePaise()));
        balLbl.getStyleClass().add("card-title");
        rightMeta.getChildren().add(balLbl);
        if (child.isLocked()) {
            Label statusBadge = new Label("LOCKED");
            statusBadge.getStyleClass().add("badge-danger");
            rightMeta.getChildren().add(statusBadge);
        } else {
            Label balCap = new Label("balance");
            balCap.getStyleClass().add("muted-text");
            rightMeta.getChildren().add(balCap);
        }

        top.getChildren().addAll(av, info, spacer, rightMeta);

        ProgressBar overallBar = new ProgressBar(0.0);
        overallBar.setMaxWidth(Double.MAX_VALUE);
        double ratio = cappedTotal <= 0 ? 0.0 : Math.min(1.0, cappedSpent / (double) cappedTotal);
        overallBar.getStyleClass().add(ratio >= 0.85 ? "bar-food" : "bar-travel");
        UiMotion.animateProgressBar(overallBar, ratio);

        HBox actions = new HBox(8);
        actions.setAlignment(Pos.CENTER_LEFT);

        Button quickSendBtn = new Button("Send");
        quickSendBtn.getStyleClass().add("ghost-btn");
        UiMotion.addPressBounce(quickSendBtn);
        quickSendBtn.setOnAction(e -> showTransferAndCapsTab(child));

        Button viewRptBtn = new Button("Report");
        viewRptBtn.getStyleClass().add("ghost-btn");
        UiMotion.addPressBounce(viewRptBtn);
        viewRptBtn.setOnAction(e -> showReportTab(child));

        Region actSp = new Region();
        HBox.setHgrow(actSp, Priority.ALWAYS);

        MenuButton moreMenu = new MenuButton("\u22EF");
        moreMenu.getStyleClass().add("ghost-menu");
        MenuItem renameItem = new MenuItem("Rename");
        renameItem.setOnAction(e -> openRenameChildDialog(child));
        moreMenu.getItems().add(renameItem);
        if (child.isLocked()) {
            MenuItem unlockItem = new MenuItem("Unlock Account");
            unlockItem.setOnAction(e -> {
                try {
                    context.getAuthService().unlockChild(parent, child.getUserId());
                    context.save();
                    context.getToast().showSuccess(child.getName() + " unlocked.");
                    showDashboardTab();
                } catch (WalletException ex) {
                    context.getToast().showError(ex.getMessage());
                }
            });
            moreMenu.getItems().add(unlockItem);
        }
        MenuItem removeItem = new MenuItem("Remove Child...");
        removeItem.setOnAction(e -> openRemoveChildDialog(child));
        moreMenu.getItems().add(removeItem);

        actions.getChildren().addAll(quickSendBtn, viewRptBtn, actSp, moreMenu);
        tile.getChildren().addAll(top, overallBar, actions);
        UiMotion.addTileHover(tile, overallBar);
        return tile;
    }

    private void openAddMoneyDialog() {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Add Money from Bank");
        dialog.setHeaderText("Bank top-up (max " + MoneyUtil.format(Limits.MAX_ADD_MONEY_PER_TXN) + " per transfer)");

        TextField amountField = new TextField();
        amountField.setPromptText("Amount in \u20B9");
        HBox quickPills = UiWidgets.quickAmountRow(amountField, 1000, 2500, 5000, 10000);
        PasswordField pinField = new PasswordField();
        pinField.setPromptText("Confirm with your 4-digit PIN");
        Label error = new Label();
        error.getStyleClass().add("error-text");
        error.setWrapText(true);

        VBox box = new VBox(10,
                new Label("Amount (\u20B9)"), amountField, quickPills,
                new Label("Your 4-Digit PIN"), pinField,
                error);
        box.setPadding(new Insets(10));
        box.setPrefWidth(380);
        dialog.getDialogPane().setContent(box);
        ButtonType okType = new ButtonType("Add to Wallet", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(okType, ButtonType.CANCEL);
        ThemeManager.apply(dialog.getDialogPane());

        long[] added = new long[1];
        Transaction[] createdTxn = new Transaction[1];
        Button okBtn = (Button) dialog.getDialogPane().lookupButton(okType);
        okBtn.addEventFilter(javafx.event.ActionEvent.ACTION, ev -> {
            try {
                long paise = MoneyUtil.toPaise(amountField.getText());
                context.getAuthService().verifyTransactionPin(parent, pinField.getText());
                createdTxn[0] = context.getTransactionService().addMoney(parent, paise);
                added[0] = paise;
                context.save();
                refreshHeader();
            } catch (WalletException ex) {
                context.save();
                error.setText(ex.getMessage());
                pinField.clear();
                if (parent.isLocked()) {
                    dialog.close();
                    app.showLogin();
                    context.getToast().showError(ex.getMessage());
                    return;
                }
                ev.consume();
            }
        });

        dialog.showAndWait().ifPresent(res -> {
            if (res == okType) {
                context.getToast().showSuccess("Added " + MoneyUtil.format(added[0]) + " to wallet.");
                showDashboardTab();
                TransactionModal.showPrinted(context, parent, createdTxn[0]);
            }
        });
    }

    private void openAddChildDialog() {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Create Child Wallet");
        dialog.setHeaderText("Students log in with their own mobile number and 4-digit PIN.");

        TextField nameField = new TextField();
        nameField.setPromptText("Child's full name");
        TextField mobileField = new TextField();
        mobileField.setPromptText("10-digit mobile");
        PasswordField pinField = new PasswordField();
        pinField.setPromptText("Initial 4-digit PIN");
        Label error = new Label();
        error.getStyleClass().add("error-text");
        error.setWrapText(true);

        VBox box = new VBox(10,
                new Label("Full Name"), nameField,
                new Label("Mobile Number"), mobileField,
                new Label("Initial PIN"), pinField,
                error);
        box.setPadding(new Insets(10));
        box.setPrefWidth(390);
        dialog.getDialogPane().setContent(box);
        ButtonType okType = new ButtonType("Create Wallet", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(okType, ButtonType.CANCEL);
        ThemeManager.apply(dialog.getDialogPane());

        String[] createdName = new String[1];
        Button okBtn = (Button) dialog.getDialogPane().lookupButton(okType);
        okBtn.addEventFilter(javafx.event.ActionEvent.ACTION, ev -> {
            try {
                Student s = context.getAuthService().addChild(
                        parent, nameField.getText(), mobileField.getText(), pinField.getText());
                createdName[0] = s.getName();
                context.save();
            } catch (WalletException ex) {
                error.setText(ex.getMessage());
                ev.consume();
            }
        });

        dialog.showAndWait().ifPresent(res -> {
            if (res == okType) {
                context.getToast().showSuccess(createdName[0] + "'s wallet is ready.");
                showDashboardTab();
            }
        });
    }

    private void openRenameChildDialog(Student child) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Rename " + child.getName());
        dialog.setHeaderText("Old ledger history will automatically display the new name.");

        TextField newName = new TextField(child.getName());
        newName.setPromptText("New full name");
        PasswordField pinField = new PasswordField();
        pinField.setPromptText("Confirm with your 4-digit PIN");
        Label error = new Label();
        error.getStyleClass().add("error-text");
        error.setWrapText(true);

        VBox box = new VBox(10,
                new Label("New Name"), newName,
                new Label("Your PIN"), pinField,
                error);
        box.setPadding(new Insets(10));
        box.setPrefWidth(380);
        dialog.getDialogPane().setContent(box);
        ButtonType okType = new ButtonType("Rename", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(okType, ButtonType.CANCEL);
        ThemeManager.apply(dialog.getDialogPane());

        Button okBtn = (Button) dialog.getDialogPane().lookupButton(okType);
        okBtn.addEventFilter(javafx.event.ActionEvent.ACTION, ev -> {
            try {
                context.getFamilyService().renameChild(parent, child.getUserId(), newName.getText(), pinField.getText());
                context.save();
            } catch (WalletException ex) {
                context.save();
                error.setText(ex.getMessage());
                pinField.clear();
                if (parent.isLocked()) {
                    dialog.close();
                    app.showLogin();
                    context.getToast().showError(ex.getMessage());
                    return;
                }
                ev.consume();
            }
        });

        dialog.showAndWait().ifPresent(res -> {
            if (res == okType) {
                context.getToast().showSuccess("Renamed to " + child.getName() + ".");
                showDashboardTab();
            }
        });
    }

    private void openRemoveChildDialog(Student child) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Remove " + child.getName() + "?");
        dialog.setHeaderText(MoneyUtil.format(child.getWallet().getBalancePaise())
                + " will be returned to your wallet. Old history is preserved.");

        PasswordField pinField = new PasswordField();
        pinField.setPromptText("Confirm with your 4-digit PIN");
        Label error = new Label();
        error.getStyleClass().add("error-text");
        error.setWrapText(true);

        VBox box = new VBox(10, new Label("Your PIN"), pinField, error);
        box.setPadding(new Insets(10));
        box.setPrefWidth(380);
        dialog.getDialogPane().setContent(box);
        ButtonType okType = new ButtonType("Remove Account", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(okType, ButtonType.CANCEL);
        ThemeManager.apply(dialog.getDialogPane());

        long[] returned = new long[1];
        Button okBtn = (Button) dialog.getDialogPane().lookupButton(okType);
        okBtn.addEventFilter(javafx.event.ActionEvent.ACTION, ev -> {
            try {
                returned[0] = context.getFamilyService().removeChild(parent, child.getUserId(), pinField.getText());
                context.save();
                refreshHeader();
            } catch (WalletException ex) {
                context.save();
                error.setText(ex.getMessage());
                pinField.clear();
                if (parent.isLocked()) {
                    dialog.close();
                    app.showLogin();
                    context.getToast().showError(ex.getMessage());
                    return;
                }
                ev.consume();
            }
        });

        dialog.showAndWait().ifPresent(res -> {
            if (res == okType) {
                context.getToast().showSuccess(child.getName() + " removed. "
                        + MoneyUtil.format(returned[0]) + " returned.");
                showDashboardTab();
            }
        });
    }

    // ==================== TAB 2: SEND MONEY & LIMITS ====================
    private void showTransferAndCapsTab(Student preselectedChild) {
        setActiveNav(sendBtn);
        setScreenHeader("Send Money and Limits");
        contentArea.getChildren().clear();

        List<Student> children = getChildren();
        if (children.isEmpty()) {
            VBox empty = new VBox(new Label("Add a child account first from Overview."));
            empty.getStyleClass().add("card");
            empty.setPadding(new Insets(18));
            contentArea.getChildren().add(empty);
            return;
        }

        Student initialChild = (preselectedChild != null && children.contains(preselectedChild))
                ? preselectedChild : children.get(0);
        Student[] selectedChild = {initialChild};

        // Top child switcher + selected child's pocket balance chip
        HBox childSwitchBar = new HBox(6);
        childSwitchBar.getStyleClass().add("segmented-bar");
        childSwitchBar.setAlignment(Pos.CENTER_LEFT);
        Button[] switchBtns = new Button[children.size()];

        HBox topSelectorRow = new HBox(childSwitchBar);
        topSelectorRow.setAlignment(Pos.CENTER_LEFT);

        HBox row = new HBox(16);
        row.setAlignment(Pos.TOP_LEFT);

        // -------- LEFT COLUMN: Send Pocket Money + Recent Transfers to Child --------
        VBox leftCol = new VBox(14);
        HBox.setHgrow(leftCol, Priority.ALWAYS);
        leftCol.setPrefWidth(410);

        VBox transferCard = new VBox(12);
        transferCard.getStyleClass().add("card");
        transferCard.setPadding(new Insets(20, 22, 20, 22));

        Label tTitle = new Label("Send to " + initialChild.getName());
        tTitle.getStyleClass().add("section-title");

        TextField amtField = new TextField();
        amtField.setPromptText("0.00");
        HBox quickAmt = UiWidgets.quickAmountRow(amtField, 500, 1000, 2000, 5000);

        TextField noteField = new TextField();
        noteField.setPromptText("Optional note");

        Label afterSendLbl = new Label();
        afterSendLbl.getStyleClass().add("muted-text");

        VBox recentChildCard = new VBox(8);
        recentChildCard.getStyleClass().add("card");
        recentChildCard.setPadding(new Insets(16, 18, 12, 18));
        Label recentTitle = new Label("Recent to " + initialChild.getName());
        recentTitle.getStyleClass().add("card-title");
        VBox recentChildRowsHost = new VBox();
        recentChildCard.getChildren().addAll(recentTitle, recentChildRowsHost);

        Runnable syncRecentToChild = () -> {
            Student s = selectedChild[0];
            recentTitle.setText("Recent to " + s.getName());
            List<Transaction> allToChild = context.getReportService().getHistory(
                    s, TransactionType.TRANSFER_TO_CHILD, null, null, null, null);
            List<Transaction> subset = allToChild.size() > 3 ? allToChild.subList(0, 3) : allToChild;
            recentChildRowsHost.getChildren().setAll(
                    UiWidgets.recentActivityRows(context, parent, subset, "No transfers to " + s.getName() + " yet."));
        };

        Runnable syncBalanceHint = () -> {
            Student target = selectedChild[0];
            long paise = safeParsePaise(amtField.getText());
            long myAfter = parent.getWallet().getBalancePaise() - paise;
            if (paise > parent.getWallet().getBalancePaise()) {
                afterSendLbl.setText("Exceeds wallet balance (" + MoneyUtil.format(parent.getWallet().getBalancePaise()) + ")");
                afterSendLbl.getStyleClass().setAll("error-text");
            } else {
                afterSendLbl.setText("Your wallet after send: " + MoneyUtil.format(myAfter));
                afterSendLbl.getStyleClass().setAll("muted-text");
            }
        };
        amtField.textProperty().addListener((obs, o, n) -> syncBalanceHint.run());

        Label txError = new Label();
        txError.getStyleClass().add("error-text");
        txError.setWrapText(true);

        Button transferBtn = new Button("Send Money  \u2192");
        transferBtn.getStyleClass().add("primary-btn");
        transferBtn.setMaxWidth(Double.MAX_VALUE);
        UiMotion.addPressBounce(transferBtn);
        transferBtn.setOnAction(e -> {
            txError.setText("");
            Student child = selectedChild[0];
            try {
                long paise = MoneyUtil.toPaise(amtField.getText());
                if (!AlertHelper.confirmTransactionPin(context, app, parent,
                        "Send " + MoneyUtil.format(paise) + " to " + child.getName())) {
                    return;
                }
                Transaction txn = context.getTransactionService().transferToChild(
                        parent, child.getUserId(), paise, noteField.getText());
                context.save();
                refreshHeader();
                amtField.clear();
                noteField.clear();
                syncBalanceHint.run();
                syncRecentToChild.run();
                for (int i = 0; i < children.size(); i++) {
                    if (children.get(i).equals(child)) {
                        switchBtns[i].setText(child.getName() + "  \u00b7  "
                                + MoneyUtil.format(child.getWallet().getBalancePaise()));
                    }
                }
                context.getToast().showSuccess("Sent " + MoneyUtil.format(paise) + " to " + child.getName() + ".");
                TransactionModal.showPrinted(context, parent, txn);
            } catch (WalletException ex) {
                context.save();
                refreshHeader();
                txError.setText(ex.getMessage());
                UiMotion.shakeNode(transferCard);
            }
        });
        transferCard.getChildren().addAll(
                tTitle,
                labeledInputBox("AMOUNT (\u20B9)", amtField), quickAmt,
                labeledInputBox("NOTE", noteField),
                afterSendLbl, transferBtn, txError);
        leftCol.getChildren().addAll(transferCard, recentChildCard);

        // -------- RIGHT COLUMN: Monthly Limits --------
        VBox capsCard = new VBox(8);
        capsCard.getStyleClass().add("card");
        capsCard.setPadding(new Insets(20, 22, 20, 22));
        HBox.setHgrow(capsCard, Priority.ALWAYS);
        capsCard.setPrefWidth(430);

        Label cTitle = new Label(initialChild.getName() + "'s Limits");
        cTitle.getStyleClass().add("section-title");

        TextField travelField = new TextField();
        TextField foodField = new TextField();
        TextField miscField = new TextField();
        TextField lowBalField = new TextField();
        TextField allowanceField = new TextField();
        Label travelSpentLbl = new Label();
        Label foodSpentLbl = new Label();
        Label miscSpentLbl = new Label();
        Label raiseHint = new Label();
        raiseHint.getStyleClass().add("muted-text");
        raiseHint.setWrapText(true);
        Label capError = new Label();
        capError.getStyleClass().add("error-text");
        capError.setWrapText(true);

        VBox travelRow = buildInteractiveCapRow(Category.TRAVEL, travelField, travelSpentLbl);
        VBox foodRow = buildInteractiveCapRow(Category.FOOD, foodField, foodSpentLbl);
        VBox miscRow = buildInteractiveCapRow(Category.MISC, miscField, miscSpentLbl);

        Runnable loadChildState = () -> {
            Student s = selectedChild[0];
            tTitle.setText("Send to " + s.getName());
            cTitle.setText(s.getName() + "'s Limits");
            syncBalanceHint.run();
            syncRecentToChild.run();

            travelField.setText(paiseToInput(s.getCap(Category.TRAVEL)));
            foodField.setText(paiseToInput(s.getCap(Category.FOOD)));
            miscField.setText(paiseToInput(s.getCap(Category.MISC)));
            lowBalField.setText(paiseToInput(s.getLowBalanceThreshold()));
            allowanceField.setText(paiseToInput(s.getMonthlyAllowancePaise()));

            MonthlyReport rep = context.getReportService().getCategoryUsage(s);
            travelSpentLbl.setText("Spent " + MoneyUtil.format(rep.getSpent(Category.TRAVEL)));
            foodSpentLbl.setText("Spent " + MoneyUtil.format(rep.getSpent(Category.FOOD)));
            miscSpentLbl.setText("Spent " + MoneyUtil.format(rep.getSpent(Category.MISC)));

            YearMonth now = YearMonth.now();
            StringBuilder raises = new StringBuilder();
            for (Category c : Category.values()) {
                Long base = s.getCap(c);
                Long eff = s.getEffectiveCap(c, now);
                if (base != null && eff != null && !eff.equals(base)) {
                    if (raises.length() > 0) raises.append("  \u00b7  ");
                    raises.append(AppContext.categoryLabel(c)).append(" raised this month to ").append(MoneyUtil.format(eff));
                }
            }
            raiseHint.setText(raises.toString());
            raiseHint.setVisible(!raises.isEmpty());
            raiseHint.setManaged(!raises.isEmpty());
        };

        Runnable syncSwitchBar = () -> {
            for (int i = 0; i < children.size(); i++) {
                boolean active = children.get(i).equals(selectedChild[0]);
                switchBtns[i].getStyleClass().setAll(active ? "seg-btn-active" : "seg-btn");
            }
        };

        for (int i = 0; i < children.size(); i++) {
            Student child = children.get(i);
            Button btn = new Button(child.getName() + "  \u00b7  " + MoneyUtil.format(child.getWallet().getBalancePaise()));
            btn.setOnAction(e -> {
                if (child.equals(selectedChild[0])) {
                    return;
                }
                selectedChild[0] = child;
                syncSwitchBar.run();
                loadChildState.run();
                javafx.animation.FadeTransition ft = new javafx.animation.FadeTransition(
                        javafx.util.Duration.millis(180), row);
                ft.setFromValue(0.72);
                ft.setToValue(1.0);
                ft.play();
            });
            switchBtns[i] = btn;
            childSwitchBar.getChildren().add(btn);
        }
        syncSwitchBar.run();
        loadChildState.run();

        HBox alertCol = new HBox(12,
                labeledInputBox("LOW BALANCE ALERT (\u20B9)", lowBalField),
                labeledInputBox("MONTHLY ALLOWANCE (\u20B9)", allowanceField));
        VBox.setMargin(alertCol, new Insets(6, 0, 4, 0));

        Button saveCapsBtn = new Button("Save Limits");
        saveCapsBtn.getStyleClass().add("secondary-btn");
        saveCapsBtn.setMaxWidth(Double.MAX_VALUE);
        UiMotion.addPressBounce(saveCapsBtn);
        saveCapsBtn.setOnAction(e -> {
            capError.setText("");
            Student s = selectedChild[0];
            try {
                if (!travelField.getText().trim().isEmpty()) {
                    context.getAuthService().setCategoryCap(
                            parent, s.getUserId(), Category.TRAVEL, MoneyUtil.toPaise(travelField.getText()));
                }
                if (!foodField.getText().trim().isEmpty()) {
                    context.getAuthService().setCategoryCap(
                            parent, s.getUserId(), Category.FOOD, MoneyUtil.toPaise(foodField.getText()));
                }
                if (!miscField.getText().trim().isEmpty()) {
                    context.getAuthService().setCategoryCap(
                            parent, s.getUserId(), Category.MISC, MoneyUtil.toPaise(miscField.getText()));
                }
                long threshold = lowBalField.getText().trim().isEmpty() ? 0 : MoneyUtil.toPaise(lowBalField.getText());
                context.getAuthService().setLowBalanceThreshold(parent, s.getUserId(), threshold);
                long allowance = allowanceField.getText().trim().isEmpty() ? 0 : MoneyUtil.toPaise(allowanceField.getText());
                context.getAuthService().setMonthlyAllowance(parent, s.getUserId(), allowance);
                context.save();
                loadChildState.run();
                context.getToast().showSuccess("Saved limits for " + s.getName() + ".");
            } catch (WalletException ex) {
                capError.setText(ex.getMessage());
                UiMotion.shakeNode(capsCard);
            }
        });

        capsCard.getChildren().addAll(
                cTitle,
                travelRow, foodRow, miscRow,
                alertCol, raiseHint, saveCapsBtn, capError);

        row.getChildren().addAll(leftCol, capsCard);
        contentArea.getChildren().addAll(topSelectorRow, row);
        UiMotion.staggerChildrenIn(row);
    }

    private VBox buildInteractiveCapRow(Category category, TextField field, Label spentLbl) {
        Region dot = new Region();
        dot.setMinSize(9, 9);
        dot.setMaxSize(9, 9);
        dot.getStyleClass().add("swatch-" + category.name().toLowerCase());

        Label catLbl = new Label(AppContext.categoryLabel(category));
        catLbl.getStyleClass().add("card-title");

        spentLbl.getStyleClass().add("muted-text");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        field.setPrefWidth(88);
        field.setPromptText("No limit");
        HBox top = new HBox(8, dot, catLbl, sp, spentLbl, field);
        top.setAlignment(Pos.CENTER_LEFT);

        Slider slider = new Slider(0, 10000, 0);
        slider.setBlockIncrement(100);
        boolean[] syncing = {false};

        slider.valueProperty().addListener((obs, o, n) -> {
            if (syncing[0]) {
                return;
            }
            syncing[0] = true;
            long snapped = Math.round(n.doubleValue() / 50.0) * 50L;
            field.setText(String.valueOf(snapped));
            syncing[0] = false;
        });

        field.textProperty().addListener((obs, o, n) -> {
            if (syncing[0]) {
                return;
            }
            syncing[0] = true;
            long paise = safeParsePaise(n);
            double rupees = Math.min(10000.0, paise / 100.0);
            slider.setValue(rupees);
            syncing[0] = false;
        });

        VBox box = new VBox(6, top, slider);
        box.setPadding(new Insets(8, 2, 10, 2));
        box.setStyle("-fx-border-color: transparent transparent -border-subtle transparent; -fx-border-width: 0 0 1 0;");
        return box;
    }

    private VBox labeledInputBox(String title, TextField field) {
        Label l = new Label(title);
        l.getStyleClass().add("field-label");
        VBox box = new VBox(4, l, field);
        HBox.setHgrow(box, Priority.ALWAYS);
        return box;
    }

    private static long safeParsePaise(String raw) {
        if (raw == null || raw.isBlank()) {
            return 0L;
        }
        try {
            return Math.max(0L, MoneyUtil.toPaise(raw));
        } catch (WalletException ex) {
            return 0L;
        }
    }

    private String paiseToInput(Long paise) {
        if (paise == null) {
            return "";
        }
        long whole = paise / 100;
        long rem = paise % 100;
        return rem == 0 ? String.valueOf(whole) : String.format("%d.%02d", whole, rem);
    }

    // ==================== TAB 3: MONEY REQUESTS (INLINE CARDS) ====================
    private void showRequestsTab() {
        setActiveNav(reqBtn);
        setScreenHeader("Money Requests");
        contentArea.getChildren().clear();

        Label pendingTitle = new Label("Waiting for Your Decision");
        pendingTitle.getStyleClass().add("section-title");
        contentArea.getChildren().add(pendingTitle);

        List<MoneyRequest> pending = context.getRequestService().getPendingRequests(parent);
        if (pending.isEmpty()) {
            VBox emptyCard = new VBox(new Label("All caught up! No pending money requests right now."));
            emptyCard.getStyleClass().add("card");
            emptyCard.setPadding(new Insets(20));
            contentArea.getChildren().add(emptyCard);
        } else {
            for (MoneyRequest req : pending) {
                contentArea.getChildren().add(buildInlineRequestCard(req));
            }
        }

        List<MoneyRequest> resolved = context.getRequestService().getResolvedRequests(parent);
        if (!resolved.isEmpty()) {
            Label histTitle = new Label("Resolved Requests");
            histTitle.getStyleClass().add("section-title");
            VBox.setMargin(histTitle, new Insets(8, 0, 0, 0));
            contentArea.getChildren().add(histTitle);
            for (MoneyRequest r : resolved) {
                HBox card = new HBox(14);
                card.getStyleClass().add("card");
                card.setPadding(new Insets(14, 18, 14, 18));
                card.setAlignment(Pos.CENTER_LEFT);

                String who = context.resolvePartyName(r.getStudentId());
                String extra = r.getParentRemark() == null ? "" : "  \u2022  Note: " + r.getParentRemark();
                if (r.isCapRaised()) {
                    extra += "  \u2022  Cap raised this month";
                }
                VBox info = new VBox(4,
                        new Label(who + " \u2014 " + MoneyUtil.format(r.getAmountPaise())
                                + " (" + AppContext.categoryLabel(r.getCategory()) + ")"),
                        new Label(r.getRequestId() + "  \u2022  \"" + r.getReason() + "\"  \u2022  "
                                + AppContext.formatTime(r.getResolvedAt()) + extra));
                info.getChildren().get(0).getStyleClass().add("card-title");
                info.getChildren().get(1).getStyleClass().add("muted-text");

                Region sp = new Region();
                HBox.setHgrow(sp, Priority.ALWAYS);
                Label pill = new Label(r.getStatus().name());
                pill.getStyleClass().add(r.getStatus() == RequestStatus.APPROVED ? "badge-success" : "badge-danger");
                card.getChildren().addAll(info, sp, pill);
                Transaction payout = context.findPayoutTransaction(r);
                if (payout != null) {
                    Button rcptBtn = new Button("Receipt  \u2197");
                    rcptBtn.getStyleClass().add("ghost-btn");
                    UiMotion.addPressBounce(rcptBtn);
                    rcptBtn.setOnAction(ev -> TransactionModal.showPrinted(context, parent, payout));
                    card.getChildren().add(rcptBtn);
                }
                contentArea.getChildren().add(card);
            }
        }
    }

    private void approveRequestFlow(MoneyRequest req, String remark, Label errLbl, Runnable onSuccessView) {
        if (errLbl != null) {
            errLbl.setText("");
        }
        String studentName = context.resolvePartyName(req.getStudentId());
        if (!AlertHelper.confirmTransactionPin(context, app, parent,
                "Approve " + MoneyUtil.format(req.getAmountPaise()) + " for " + studentName)) {
            return;
        }
        try {
            Transaction payout = context.getRequestService().approve(parent, req.getRequestId(), remark);
            Student child = (Student) context.getDataStore().getUser(req.getStudentId());
            String msg = "Approved " + MoneyUtil.format(req.getAmountPaise()) + " for " + studentName + ".";
            if (child != null && child.getCap(req.getCategory()) != null) {
                boolean raise = AlertHelper.confirm(
                        "Raise Monthly Cap?",
                        "Also raise " + child.getName() + "'s " + AppContext.categoryLabel(req.getCategory())
                                + " cap by " + MoneyUtil.format(req.getAmountPaise()) + " for this month only?");
                if (raise) {
                    context.getRequestService().raiseCapForApprovedRequest(parent, req.getRequestId());
                    msg = "Approved & raised " + AppContext.categoryLabel(req.getCategory()) + " cap this month.";
                }
            }
            context.save();
            refreshHeader();
            context.getToast().showSuccess(msg);
            if (onSuccessView != null) {
                onSuccessView.run();
            }
            TransactionModal.showPrinted(context, parent, payout);
        } catch (WalletException ex) {
            context.save();
            refreshHeader();
            if (errLbl != null) {
                errLbl.setText(ex.getMessage());
            } else {
                context.getToast().showError(ex.getMessage());
            }
        }
    }

    private VBox buildInlineRequestCard(MoneyRequest req) {
        VBox card = new VBox(10);
        card.getStyleClass().add("card");
        card.setPadding(new Insets(18));

        String studentName = context.resolvePartyName(req.getStudentId());
        HBox top = new HBox(10);
        top.setAlignment(Pos.CENTER_LEFT);
        Label head = new Label(studentName + " asked for " + MoneyUtil.format(req.getAmountPaise()));
        head.getStyleClass().add("card-title");
        Label catPill = new Label(AppContext.categoryLabel(req.getCategory()));
        catPill.getStyleClass().add("badge-info");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Label whenLbl = new Label(req.getRequestId() + "  \u2022  " + AppContext.formatTime(req.getCreatedAt()));
        whenLbl.getStyleClass().add("muted-text");
        top.getChildren().addAll(head, catPill, sp, whenLbl);

        Label reasonLbl = new Label("Reason: \"" + req.getReason() + "\"");
        reasonLbl.getStyleClass().add("muted-text");
        reasonLbl.setWrapText(true);

        TextField noteField = new TextField();
        noteField.setPromptText("Note (optional on Approve, required on Reject)");
        HBox.setHgrow(noteField, Priority.ALWAYS);

        Label errLbl = new Label();
        errLbl.getStyleClass().add("error-text");
        errLbl.setWrapText(true);

        Button approveBtn = new Button("Approve & Pay");
        approveBtn.getStyleClass().add("primary-btn");
        approveBtn.setOnAction(e -> approveRequestFlow(req, noteField.getText(), errLbl, this::showRequestsTab));

        Button rejectBtn = new Button("Reject");
        rejectBtn.getStyleClass().add("danger-btn");
        rejectBtn.setOnAction(e -> {
            errLbl.setText("");
            try {
                context.getRequestService().reject(parent, req.getRequestId(), noteField.getText());
                context.save();
                refreshHeader();
                context.getToast().showSuccess("Rejected " + req.getRequestId() + ".");
                showRequestsTab();
            } catch (WalletException ex) {
                errLbl.setText(ex.getMessage());
            }
        });

        HBox actionRow = new HBox(10, noteField, approveBtn, rejectBtn);
        actionRow.setAlignment(Pos.CENTER_LEFT);
        card.getChildren().addAll(top, reasonLbl, actionRow, errLbl);
        return card;
    }

    // ==================== TAB 4: MONTHLY REPORT ====================
    private void showReportTab(Student preselected) {
        setActiveNav(reportBtn);
        setScreenHeader("Monthly Spending Report");
        contentArea.getChildren().clear();

        List<Student> children = getChildren();
        if (children.isEmpty()) {
            VBox empty = new VBox(new Label("Add a child account first."));
            empty.getStyleClass().add("card");
            empty.setPadding(new Insets(18));
            contentArea.getChildren().add(empty);
            return;
        }

        HBox controls = new HBox(10);
        controls.setAlignment(Pos.CENTER_LEFT);
        ComboBox<Student> childPicker = new ComboBox<>(FXCollections.observableArrayList(children));
        configureChildCombo(childPicker);
        if (preselected != null && children.contains(preselected)) {
            childPicker.setValue(preselected);
        } else {
            childPicker.getSelectionModel().selectFirst();
        }

        TextField monthField = new TextField(YearMonth.now().toString());
        monthField.setPrefWidth(115);
        Button loadBtn = new Button("Generate");
        loadBtn.getStyleClass().add("primary-btn");
        Button lastMonthBtn = new Button("Last Month");
        lastMonthBtn.getStyleClass().add("ghost-btn");
        Button thisMonthBtn = new Button("This Month");
        thisMonthBtn.getStyleClass().add("ghost-btn");

        controls.getChildren().addAll(new Label("Child:"), childPicker,
                new Label("Month (YYYY-MM):"), monthField, loadBtn, lastMonthBtn, thisMonthBtn);

        VBox reportBody = new VBox(16);
        Runnable renderReport = () -> {
            reportBody.getChildren().clear();
            Student child = childPicker.getValue();
            if (child == null) {
                return;
            }
            YearMonth month;
            try {
                month = YearMonth.parse(monthField.getText().trim());
            } catch (Exception ex) {
                context.getToast().showError("Enter month in YYYY-MM format (e.g. 2026-12).");
                return;
            }

            MonthlyReport summary = context.getReportService().getMonthlyReport(child, month);

            Label headline = new Label(summary.headline());
            headline.getStyleClass().add("page-title");
            headline.setWrapText(true);

            HBox metrics = new HBox(14,
                    UiWidgets.kpiCard("TOTAL RECEIVED", MoneyUtil.format(summary.getTotalReceived()), "bento-primary"),
                    UiWidgets.kpiCard("TOTAL SPENT", MoneyUtil.format(summary.getTotalSpent()), "bento-travel"),
                    UiWidgets.kpiCard("BLOCKED SPENDS", String.valueOf(summary.getFailedSpends()), "bento-food"));

            PieChart pieChart = new PieChart();
            pieChart.setTitle("Spending Breakdown (\u20B9)");
            pieChart.setAnimated(false);
            pieChart.setLegendVisible(false);
            pieChart.setLabelsVisible(false);
            pieChart.setPrefHeight(250);

            for (Category c : Category.values()) {
                double rupees = summary.getSpent(c) / 100.0;
                if (rupees > 0) {
                    PieChart.Data slice = new PieChart.Data(AppContext.categoryLabel(c), rupees);
                    pieChart.getData().add(slice);
                    UiWidgets.applySliceClass(slice, "pie-" + c.name().toLowerCase());
                }
            }
            if (pieChart.getData().isEmpty()) {
                PieChart.Data emptySlice = new PieChart.Data("No Spending Yet", 1);
                pieChart.getData().add(emptySlice);
                UiWidgets.applySliceClass(emptySlice, "pie-empty");
            }
            HBox pieLegend = new HBox(14,
                    UiWidgets.legendSwatch("swatch-travel", "Travel (" + MoneyUtil.format(summary.getSpent(Category.TRAVEL)) + ")"),
                    UiWidgets.legendSwatch("swatch-food", "Food (" + MoneyUtil.format(summary.getSpent(Category.FOOD)) + ")"),
                    UiWidgets.legendSwatch("swatch-misc", "Misc (" + MoneyUtil.format(summary.getSpent(Category.MISC)) + ")"));
            pieLegend.setAlignment(Pos.CENTER);

            CategoryAxis xAxis = new CategoryAxis();
            NumberAxis yAxis = new NumberAxis();
            yAxis.setLabel("Amount (\u20B9)");
            BarChart<String, Number> barChart = new BarChart<>(xAxis, yAxis);
            barChart.setTitle("Spent vs Monthly Cap (\u20B9)");
            barChart.setAnimated(false);
            barChart.setLegendVisible(false);
            barChart.setPrefHeight(250);

            XYChart.Series<String, Number> spentSeries = new XYChart.Series<>();
            XYChart.Series<String, Number> capSeries = new XYChart.Series<>();

            for (Category c : Category.values()) {
                String cat = AppContext.categoryLabel(c);
                spentSeries.getData().add(new XYChart.Data<>(cat, summary.getSpent(c) / 100.0));
                Long cap = summary.getCap(c);
                capSeries.getData().add(new XYChart.Data<>(cat, cap == null ? 0.0 : cap / 100.0));
            }
            barChart.getData().add(spentSeries);
            barChart.getData().add(capSeries);

            HBox barLegend = new HBox(18,
                    UiWidgets.legendSwatch("swatch-spent", "Spent"),
                    UiWidgets.legendSwatch("swatch-cap", "Monthly Cap"));
            barLegend.setAlignment(Pos.CENTER);

            VBox pieCard = new VBox(8, pieChart, pieLegend);
            Label pieHint = new Label("Hover a slice or legend");
            pieHint.getStyleClass().add("muted-text");
            pieHint.setAlignment(Pos.CENTER);
            pieHint.setMaxWidth(Double.MAX_VALUE);
            pieCard.getChildren().add(1, pieHint);
            pieCard.getStyleClass().add("card");
            pieCard.setPadding(new Insets(14));
            HBox.setHgrow(pieCard, Priority.ALWAYS);
            UiMotion.enhancePieChart(pieChart, pieHint, "Hover a slice or legend", pieLegend);
            UiMotion.addCardHover(pieCard);

            VBox barCard = new VBox(8, barChart, barLegend);
            barCard.getStyleClass().add("card");
            barCard.setPadding(new Insets(14));
            HBox.setHgrow(barCard, Priority.ALWAYS);
            UiMotion.enhanceBarChart(barChart, "Spent", "Monthly Cap");
            UiMotion.addCardHover(barCard);

            HBox chartsRow = new HBox(14, pieCard, barCard);

            VBox breakdownCard = new VBox(12);
            breakdownCard.getStyleClass().add("card");
            breakdownCard.setPadding(new Insets(18));
            Label bTitle = new Label("Category Allowance Usage");
            bTitle.getStyleClass().add("section-title");
            breakdownCard.getChildren().add(bTitle);
            for (Category c : Category.values()) {
                breakdownCard.getChildren().add(UiWidgets.compactCategoryBar(summary, c));
            }

            reportBody.getChildren().addAll(headline, metrics, chartsRow, breakdownCard);
            UiMotion.staggerChildrenIn(reportBody);
        };

        loadBtn.setOnAction(e -> renderReport.run());
        childPicker.setOnAction(e -> renderReport.run());
        lastMonthBtn.setOnAction(e -> {
            monthField.setText(YearMonth.now().minusMonths(1).toString());
            renderReport.run();
        });
        thisMonthBtn.setOnAction(e -> {
            monthField.setText(YearMonth.now().toString());
            renderReport.run();
        });
        renderReport.run();
        contentArea.getChildren().addAll(controls, reportBody);
    }

    // ==================== TAB 5: TRANSACTION HISTORY ====================
    private void showHistoryTab() {
        setActiveNav(historyBtn);
        setScreenHeader("Transaction History & Export");
        contentArea.getChildren().clear();

        List<User> subjects = new ArrayList<>();
        subjects.add(parent);
        subjects.addAll(getChildren());

        ComboBox<User> accountPicker = new ComboBox<>(FXCollections.observableArrayList(subjects));
        accountPicker.setConverter(new StringConverter<>() {
            @Override
            public String toString(User u) { return u == null ? "" : u.getName() + " (" + u.getRole() + ")"; }
            @Override
            public User fromString(String s) { return null; }
        });
        accountPicker.getSelectionModel().selectFirst();

        ComboBox<TransactionType> typeBox = new ComboBox<>();
        typeBox.getItems().add(null);
        typeBox.getItems().addAll(TransactionType.values());
        typeBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(TransactionType t) { return t == null ? "All Types" : t.name(); }
            @Override
            public TransactionType fromString(String s) { return null; }
        });

        ComboBox<Category> catBox = new ComboBox<>();
        catBox.getItems().add(null);
        catBox.getItems().addAll(Category.values());
        catBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(Category c) { return c == null ? "All Categories" : AppContext.categoryLabel(c); }
            @Override
            public Category fromString(String s) { return null; }
        });

        ComboBox<TransactionStatus> statusBox = new ComboBox<>();
        statusBox.getItems().add(null);
        statusBox.getItems().addAll(TransactionStatus.values());
        statusBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(TransactionStatus s) { return s == null ? "All Statuses" : s.name(); }
            @Override
            public TransactionStatus fromString(String s) { return null; }
        });

        TextField startField = new TextField();
        startField.setPromptText("From dd-MM-yyyy");
        startField.setPrefWidth(120);
        TextField endField = new TextField();
        endField.setPromptText("To dd-MM-yyyy");
        endField.setPrefWidth(120);
        TextField searchField = new TextField();
        searchField.setPromptText("Search merchant / note / receipt / ID");
        HBox.setHgrow(searchField, Priority.ALWAYS);

        Button filterBtn = new Button("Apply Filters");
        filterBtn.getStyleClass().add("primary-btn");
        Button resetBtn = new Button("Reset");
        resetBtn.getStyleClass().add("ghost-btn");
        Button csvBtn = new Button("Export CSV");
        csvBtn.getStyleClass().add("ghost-btn");

        HBox filterBar1 = new HBox(8, accountPicker, typeBox, catBox, statusBox, startField, endField);
        filterBar1.setAlignment(Pos.CENTER_LEFT);
        HBox filterBar2 = new HBox(8, searchField, filterBtn, resetBtn, csvBtn);
        filterBar2.setAlignment(Pos.CENTER_LEFT);

        TableView<Transaction> table = UiWidgets.transactionTable(context, parent);
        VBox.setVgrow(table, Priority.ALWAYS);
        table.setPrefHeight(430);

        Runnable loadRows = () -> {
            try {
                LocalDate start = startField.getText().trim().isEmpty() ? null : Validator.parseDate(startField.getText());
                LocalDate end = endField.getText().trim().isEmpty() ? null : Validator.parseDate(endField.getText());
                if (start != null && end != null) {
                    Validator.checkDateRange(start, end);
                }
                List<Transaction> rows = context.getReportService().getHistory(
                        accountPicker.getValue(),
                        typeBox.getValue(),
                        catBox.getValue(),
                        statusBox.getValue(),
                        start,
                        end,
                        searchField.getText());
                table.setItems(FXCollections.observableArrayList(rows));
            } catch (WalletException ex) {
                context.getToast().showError(ex.getMessage());
            }
        };

        filterBtn.setOnAction(e -> loadRows.run());
        searchField.setOnAction(e -> loadRows.run());
        accountPicker.setOnAction(e -> loadRows.run());
        resetBtn.setOnAction(e -> {
            accountPicker.getSelectionModel().selectFirst();
            typeBox.getSelectionModel().selectFirst();
            catBox.getSelectionModel().selectFirst();
            statusBox.getSelectionModel().selectFirst();
            startField.clear();
            endField.clear();
            searchField.clear();
            loadRows.run();
        });
        csvBtn.setOnAction(e -> exportCsv(table.getItems()));
        loadRows.run();

        Label tip = new Label("Click any transaction row (or press Enter) to open its Receipt & Private Note.");
        tip.getStyleClass().add("muted-text");

        contentArea.getChildren().addAll(filterBar1, filterBar2, table, tip);
    }

    private void exportCsv(List<Transaction> items) {
        if (items == null || items.isEmpty()) {
            context.getToast().showError("No transactions to export.");
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export Transaction History (CSV)");
        chooser.setInitialFileName("pocketwallet-history.csv");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV Files (*.csv)", "*.csv"));
        File file = chooser.showSaveDialog(root.getScene().getWindow());
        if (file == null) {
            return;
        }
        try {
            context.getReportService().exportHistoryCsv(new ArrayList<>(items), file.toPath());
            context.getToast().showSuccess("Exported " + items.size() + " rows to " + file.getName());
        } catch (IOException ex) {
            context.getToast().showError("Export failed: " + ex.getMessage());
        }
    }

    // ==================== TAB 6: NOTIFICATIONS ====================
    private void showNotificationsTab() {
        setActiveNav(inboxNavButton);
        setScreenHeader("Inbox Notifications");
        contentArea.getChildren().clear();

        HBox header = new HBox(12);
        header.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("Alerts & Activity Feed");
        title.getStyleClass().add("section-title");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button markReadBtn = new Button("Mark All as Read");
        markReadBtn.getStyleClass().add("ghost-btn");
        markReadBtn.setOnAction(e -> {
            parent.markAllRead();
            context.save();
            refreshHeader();
            context.getToast().showSuccess("All notifications marked as read.");
            showNotificationsTab();
        });
        header.getChildren().addAll(title, spacer, markReadBtn);
        contentArea.getChildren().add(header);

        List<Notification> items = new ArrayList<>(parent.getInbox());
        Collections.reverse(items);
        if (items.isEmpty()) {
            VBox empty = new VBox(new Label("No notifications yet."));
            empty.getStyleClass().add("card");
            empty.setPadding(new Insets(18));
            contentArea.getChildren().add(empty);
            return;
        }
        for (Notification n : items) {
            VBox card = new VBox(6);
            card.getStyleClass().add(n.isRead() ? "card" : "card-unread");
            card.setPadding(new Insets(14, 18, 14, 18));

            HBox top = new HBox(8);
            top.setAlignment(Pos.CENTER_LEFT);
            if (!n.isRead()) {
                Label newBadge = new Label("NEW");
                newBadge.getStyleClass().add("badge-info");
                top.getChildren().add(newBadge);
            }
            Label meta = new Label(n.getType().name() + "  \u2022  " + AppContext.formatTime(n.getTimestamp()));
            meta.getStyleClass().add("muted-text");
            top.getChildren().add(meta);

            Label msg = new Label(n.getMessage());
            msg.setWrapText(true);
            msg.getStyleClass().add("card-title");
            card.getChildren().addAll(top, msg);
            contentArea.getChildren().add(card);
        }
    }

    // ==================== TAB 7: SECURITY & PIN ====================
    private void showSecurityTab() {
        setActiveNav(securityBtn);
        setScreenHeader("Security & PIN");
        contentArea.getChildren().clear();

        VBox pinCard = new VBox(10);
        pinCard.getStyleClass().add("card");
        pinCard.setPadding(new Insets(20));
        pinCard.setMaxWidth(480);

        Label pinTitle = new Label("Change My PIN");
        pinTitle.getStyleClass().add("section-title");
        PasswordField oldPin = new PasswordField();
        oldPin.setPromptText("Current 4-digit PIN");
        PasswordField newPin = new PasswordField();
        newPin.setPromptText("New 4-digit PIN (not all identical digits)");
        PasswordField confirmPin = new PasswordField();
        confirmPin.setPromptText("Confirm new 4-digit PIN");
        Label pinError = new Label();
        pinError.getStyleClass().add("error-text");
        pinError.setWrapText(true);

        Button changeBtn = new Button("Update PIN");
        changeBtn.getStyleClass().add("primary-btn");
        changeBtn.setOnAction(e -> {
            pinError.setText("");
            if (!newPin.getText().equals(confirmPin.getText())) {
                pinError.setText("The two new PINs do not match.");
                return;
            }
            try {
                context.getAuthService().changePin(parent, oldPin.getText(), newPin.getText());
                context.save();
                oldPin.clear();
                newPin.clear();
                confirmPin.clear();
                context.getToast().showSuccess("PIN updated.");
            } catch (WalletException ex) {
                context.save();
                if (parent.isLocked()) {
                    TransactionService.simulateCreditFailure = false;
                    app.showLogin();
                    context.getToast().showError(ex.getMessage());
                    return;
                }
                oldPin.clear();
                pinError.setText(ex.getMessage());
            }
        });
        pinCard.getChildren().addAll(pinTitle, oldPin, newPin, confirmPin, changeBtn, pinError);
        contentArea.getChildren().add(pinCard);
    }
}
