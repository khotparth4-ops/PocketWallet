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
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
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
import model.PayMethod;
import model.Student;
import model.Transaction;
import model.TransactionStatus;
import model.TransactionType;
import service.MonthlyReport;
import service.ReceiptService;
import util.MoneyUtil;
import util.Validator;

/**
 * Decluttered Student dashboard in Editorial Space Cadet, Tan & Caput Mortuum style.
 */
public class StudentDashboard {

    private final AppContext context;
    private final PocketWalletApp app;
    private final Student student;
    private final BorderPane root;

    private Label balanceValueLabel;
    private Button dashBtn;
    private Button spendBtn;
    private Button reqBtn;
    private Button reportBtn;
    private Button histBtn;
    private Button inboxNavButton;
    private Button pinBtn;
    private final List<Button> navButtons = new ArrayList<>();
    private final VBox contentArea = new VBox(16);
    private final VBox rightColumn = new VBox();
    private String currentScreenTitle = "My Pocket";

    public StudentDashboard(AppContext context, PocketWalletApp app, Student student) {
        this.context = context;
        this.app = app;
        this.student = student;
        this.root = buildShell();
        showDashboardTab();
    }

    public Parent getRoot() {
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

        Label avLbl = new Label(AppContext.getInitials(student.getName()));
        avLbl.getStyleClass().add("avatar-text");
        StackPane avatar = new StackPane(avLbl);
        avatar.getStyleClass().add("avatar-circle");

        VBox profileText = new VBox(2);
        Label userLabel = new Label(student.getName());
        userLabel.getStyleClass().add("sidebar-user");
        Label roleBadge = new Label("STUDENT ACCOUNT");
        roleBadge.getStyleClass().add("role-badge");
        profileText.getChildren().addAll(userLabel, roleBadge);
        profileRow.getChildren().addAll(avatar, profileText);

        VBox balanceBox = new VBox(3);
        balanceBox.getStyleClass().add("sidebar-balance-box");
        Label balTitle = new Label("POCKET BALANCE");
        balTitle.getStyleClass().add("sidebar-balance-title");
        balanceValueLabel = new Label();
        balanceValueLabel.getStyleClass().add("sidebar-balance-value");
        balanceBox.getChildren().addAll(balTitle, balanceValueLabel);
        VBox.setMargin(balanceBox, new Insets(4, 0, 8, 0));

        dashBtn = navButton("Overview",
                "M3 3h7v7H3z M14 3h7v7h-7z M14 14h7v7h-7z M3 14h7v7H3z",
                this::showDashboardTab);
        spendBtn = navButton("Pay / Spend",
                "M2 5h20v14H2z M2 10h20",
                this::showSpendTab);
        reqBtn = navButton("Request Money",
                "M12 19V5 M7 10l5-5 5 5 M4 21h16",
                this::showRequestsTab);
        reportBtn = navButton("Monthly Report",
                "M18 20V10 M12 20V4 M6 20v-6",
                this::showReportTab);
        histBtn = navButton("History & Export",
                "M5 3h14v18l-3-2-2 2-2-2-2 2-2-2-3 2V3z M9 8h6 M9 12h6 M9 16h4",
                this::showHistoryTab);
        inboxNavButton = navButton("Notifications",
                "M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9 M13.7 21a2 2 0 0 1-3.4 0",
                this::showNotificationsTab);
        pinBtn = navButton("Change PIN",
                "M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z",
                this::showSecurityTab);

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);

        Button logoutBtn = new Button("Save & Logout");
        logoutBtn.getStyleClass().add("logout-btn");
        logoutBtn.setMaxWidth(Double.MAX_VALUE);
        logoutBtn.setOnAction(e -> {
            context.save();
            app.showLogin();
        });

        sidebar.getChildren().addAll(
                brandRow, profileRow, balanceBox,
                dashBtn, spendBtn, reqBtn, reportBtn, histBtn, inboxNavButton, pinBtn,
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
        return UiWidgets.topBar(context, student, currentScreenTitle, this::showNotificationsTab);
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
        balanceValueLabel.setText(MoneyUtil.format(student.getWallet().getBalancePaise()));
        int unread = student.getUnreadNotifications().size();
        inboxNavButton.setText(unread > 0 ? "Notifications (" + unread + ")" : "Notifications");
        if (!rightColumn.getChildren().isEmpty()) {
            rightColumn.getChildren().set(0, buildTopBar());
        }
    }

    // ==================== TAB 1: BALANCED 2-COLUMN BENTO OVERVIEW ====================
    private void showDashboardTab() {
        setActiveNav(dashBtn);
        setScreenHeader("My Pocket");
        contentArea.getChildren().clear();

        MonthlyReport usage = context.getReportService().getCategoryUsage(student);
        java.util.Map<Category, Long> catTotals = new java.util.EnumMap<>(Category.class);
        for (Category c : Category.values()) {
            catTotals.put(c, usage.getSpent(c));
        }

        // -------- TOP BENTO ROW: Brushed-Metal Flip Card (~58%) + Cashflow Scrubber (~42%) --------
        java.util.List<Button> frontBtns = new java.util.ArrayList<>();
        frontBtns.add(MetalWalletCard.ctaButton("Pay Merchant  \u2192", this::showSpendTab));
        frontBtns.add(MetalWalletCard.ghostButton("Request Money", this::showRequestsTab));

        long daysLeftInMonth = Math.max(1, YearMonth.now().lengthOfMonth() - java.time.LocalDate.now().getDayOfMonth() + 1);
        long dailyPacePaise = student.getWallet().getBalancePaise() / daysLeftInMonth;
        java.util.List<Button> backBtns = new java.util.ArrayList<>();
        backBtns.add(MetalWalletCard.ctaButton("Pay / Spend", this::showSpendTab));
        backBtns.add(MetalWalletCard.ghostButton("Monthly Report", this::showReportTab));

        StackPane hero = MetalWalletCard.build(
                student,
                "MY POCKET  \u00b7  " + YearMonth.now(),
                student.getWallet().getBalancePaise(),
                "available to spend",
                frontBtns,
                "POCKET CARD  \u00b7  " + student.getName().toUpperCase(),
                MoneyUtil.format(dailyPacePaise) + " / day pace",
                "For the next " + daysLeftInMonth + (daysLeftInMonth == 1 ? " day" : " days")
                        + "  \u00b7  Spent " + MoneyUtil.format(usage.getTotalSpent()) + " this month",
                backBtns);
        HBox.setHgrow(hero, Priority.ALWAYS);

        List<Transaction> recentTxns = context.getReportService().getMiniStatement(student);
        VBox dispenser = ReceiptDispenserCard.forStudent(context, student, recentTxns);
        HBox topRow = new HBox(16, hero, dispenser);
        topRow.setAlignment(Pos.TOP_LEFT);

        // -------- MAIN 2-COLUMN BENTO: Category Limits (~50%) | Recent Activity (~50%) --------
        VBox catPanel = new VBox(10);
        catPanel.getStyleClass().add("card");
        catPanel.setPadding(new Insets(18, 20, 18, 20));
        catPanel.setPrefWidth(420);
        HBox.setHgrow(catPanel, Priority.ALWAYS);

        HBox catHead = new HBox(10);
        catHead.setAlignment(Pos.CENTER_LEFT);
        Label catTitle = new Label("Category Limits");
        catTitle.getStyleClass().add("section-title");
        Region catSp = new Region();
        HBox.setHgrow(catSp, Priority.ALWAYS);
        Label catHint = new Label("Click a category to pay");
        catHint.getStyleClass().add("muted-text");
        catHead.getChildren().addAll(catTitle, catSp, catHint);
        catPanel.getChildren().add(catHead);

        for (Category c : Category.values()) {
            VBox tile = new VBox(8);
            tile.getStyleClass().add("bento-tile");
            tile.setPadding(new Insets(12, 14, 12, 14));
            tile.setStyle("-fx-cursor: hand;");

            Long cap = usage.getCap(c);
            long spent = usage.getSpent(c);
            Integer pct = usage.getPercentUsed(c);
            int pctVal = pct == null ? 0 : pct;

            HBox rowTop = new HBox(8);
            rowTop.setAlignment(Pos.CENTER_LEFT);

            Region swatch = new Region();
            swatch.setMinSize(10, 10);
            swatch.setMaxSize(10, 10);
            swatch.getStyleClass().add("swatch-" + c.name().toLowerCase());

            Label catName = new Label(AppContext.categoryLabel(c));
            catName.getStyleClass().add("card-title");

            Region sp = new Region();
            HBox.setHgrow(sp, Priority.ALWAYS);

            String remText;
            if (cap == null) {
                remText = MoneyUtil.format(spent) + " spent";
            } else {
                long rem = Math.max(0L, cap - spent);
                remText = rem == 0
                        ? "Limit reached"
                        : MoneyUtil.format(rem) + " left  \u00b7  " + MoneyUtil.format(cap) + " cap";
            }
            Label amtLbl = new Label(remText);
            amtLbl.getStyleClass().add("muted-text");

            Label pctBadge = new Label(cap == null ? "No Cap" : (pctVal + "%"));
            pctBadge.getStyleClass().add(pctVal >= 100
                    ? "badge-danger"
                    : (pctVal >= Limits.NEAR_LIMIT_PERCENT ? "badge-warn" : "badge-success"));

            rowTop.getChildren().addAll(swatch, catName, sp, amtLbl, pctBadge);

            ProgressBar bar = new ProgressBar(0.0);
            bar.setMaxWidth(Double.MAX_VALUE);
            bar.getStyleClass().add("bar-" + c.name().toLowerCase());
            UiMotion.animateProgressBar(bar, cap == null ? 0.0 : Math.min(1.0, pctVal / 100.0));

            tile.setOnMouseClicked(e -> showSpendTab(c));
            javafx.scene.control.Tooltip.install(tile,
                    new javafx.scene.control.Tooltip("Click to pay under " + AppContext.categoryLabel(c)));
            tile.getChildren().addAll(rowTop, bar);
            UiMotion.addTileHover(tile, bar);
            catPanel.getChildren().add(tile);
        }

        List<String> customCats = context.getDataStore().getCustomCategories(student);
        if (!customCats.isEmpty()) {
            javafx.scene.layout.FlowPane catFooter = new javafx.scene.layout.FlowPane(8, 6);
            catFooter.setAlignment(Pos.CENTER_LEFT);
            for (String customName : customCats) {
                Button customChip = new Button(customName);
                customChip.getStyleClass().add("quick-amt-pill");
                UiMotion.addPressBounce(customChip);
                customChip.setOnAction(e -> showSpendTab(Category.MISC));
                catFooter.getChildren().add(customChip);
            }
            catPanel.getChildren().add(catFooter);
        }

        VBox activityPanel = new VBox(10);
        activityPanel.getStyleClass().add("card");
        activityPanel.setPadding(new Insets(18, 18, 14, 18));
        activityPanel.setPrefWidth(420);
        HBox.setHgrow(activityPanel, Priority.ALWAYS);

        HBox miniHeader = new HBox(10);
        miniHeader.setAlignment(Pos.CENTER_LEFT);
        Label miniTitle = new Label("Recent Activity");
        miniTitle.getStyleClass().add("section-title");
        Region sp2 = new Region();
        HBox.setHgrow(sp2, Priority.ALWAYS);
        Button histShortcut = new Button("Full History  \u2192");
        histShortcut.getStyleClass().add("link-btn");
        histShortcut.setOnAction(e -> showHistoryTab());
        miniHeader.getChildren().addAll(miniTitle, sp2, histShortcut);

        List<Transaction> preview = recentTxns.size() > 5 ? recentTxns.subList(0, 5) : recentTxns;
        VBox recentRows = UiWidgets.recentActivityRows(context, student, preview, "No transactions yet.");
        activityPanel.getChildren().addAll(miniHeader, recentRows);
        UiMotion.addCardHover(catPanel);
        UiMotion.addCardHover(activityPanel);

        HBox mainBento = new HBox(16, catPanel, activityPanel);
        mainBento.setAlignment(Pos.TOP_LEFT);

        contentArea.getChildren().addAll(topRow, mainBento);
        UiMotion.staggerChildrenIn(contentArea);
    }

    // ==================== TAB 2: PAY / SPEND ====================
    private void showSpendTab() {
        showSpendTab(null);
    }

    private void showSpendTab(Category preselected) {
        setActiveNav(spendBtn);
        setScreenHeader("Pay / Spend");
        contentArea.getChildren().clear();

        HBox spendRow = new HBox(16);
        spendRow.setAlignment(Pos.TOP_LEFT);

        VBox formCard = new VBox(11);
        formCard.getStyleClass().add("card");
        formCard.setPadding(new Insets(22));
        formCard.setPrefWidth(480);
        HBox.setHgrow(formCard, Priority.ALWAYS);

        Label title = new Label("Make a Payment");
        title.getStyleClass().add("section-title");

        Category[] selectedCat = {preselected != null ? preselected : Category.values()[0]};
        String[] selectedCustom = {null};
        FlowPane catPillBar = new FlowPane(8, 8);
        catPillBar.setPrefWrapLength(440);

        ComboBox<PayMethod> methodBox = new ComboBox<>(FXCollections.observableArrayList(PayMethod.values()));
        methodBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(PayMethod m) { return m == null ? "" : m.getLabel(); }
            @Override
            public PayMethod fromString(String s) { return null; }
        });
        methodBox.getSelectionModel().selectFirst();
        methodBox.setMaxWidth(Double.MAX_VALUE);

        Label payeeLbl = new Label("Paid To");
        TextField payeeField = new TextField();
        Label ifscLbl = new Label("IFSC Code");
        TextField ifscField = new TextField();
        ifscField.setPromptText("SBIN0001234");
        VBox ifscBox = new VBox(5, ifscLbl, ifscField);

        TextField amountField = new TextField();
        amountField.setPromptText("0.00");
        HBox quickAmt = UiWidgets.quickAmountRow(amountField, 50, 100, 250, 500, 1000);
        Label errLbl = new Label();
        errLbl.getStyleClass().add("error-text");
        errLbl.setWrapText(true);

        // Single clean Summary & Limit Impact Right Card
        VBox summaryCard = new VBox(12);
        summaryCard.getStyleClass().add("card");
        summaryCard.setPadding(new Insets(22));
        summaryCard.setPrefWidth(320);
        summaryCard.setMinWidth(260);
        HBox.setHgrow(summaryCard, Priority.ALWAYS);

        Label sumTitle = new Label("Payment Summary");
        sumTitle.getStyleClass().add("section-title");
        Label sumToTitle = new Label("PAYING");
        sumToTitle.getStyleClass().add("field-label");
        Label sumToLbl = new Label();
        sumToLbl.getStyleClass().add("card-title");
        sumToLbl.setWrapText(true);
        Label sumAmt = new Label("\u20B90.00");
        sumAmt.getStyleClass().add("metric-value");

        VBox limitBox = new VBox(6);
        limitBox.getStyleClass().add("bento-tile");
        limitBox.setPadding(new Insets(12));
        Label impactTitle = new Label("MONTHLY CATEGORY LIMIT");
        impactTitle.getStyleClass().add("field-label");
        Label impactSummary = new Label();
        impactSummary.getStyleClass().add("muted-text");
        impactSummary.setWrapText(true);
        ProgressBar impactBar = new ProgressBar(0.0);
        impactBar.setMaxWidth(Double.MAX_VALUE);
        limitBox.getChildren().addAll(impactTitle, impactSummary, impactBar);

        Label balanceAfterLbl = new Label();
        balanceAfterLbl.getStyleClass().add("muted-text");
        summaryCard.getChildren().addAll(sumTitle, sumAmt, sumToTitle, sumToLbl, limitBox, balanceAfterLbl);

        MonthlyReport usage = context.getReportService().getCategoryUsage(student);

        Runnable syncPreview = () -> {
            Category effectiveCapCat = selectedCustom[0] != null ? Category.MISC : selectedCat[0];
            String displayCat = selectedCustom[0] != null
                    ? selectedCustom[0]
                    : AppContext.categoryLabel(selectedCat[0]);
            PayMethod pm = methodBox.getValue();
            String methodLabel = pm == PayMethod.MERCHANT ? "Shop" : (pm == null ? "Pay" : pm.getLabel());
            String rawPayee = payeeField.getText() == null ? "" : payeeField.getText().trim();
            String payeeTxt = rawPayee.isBlank() ? "(enter recipient)" : rawPayee;
            if (pm == PayMethod.MOBILE && !rawPayee.isBlank()) {
                model.User matched = context.getDataStore().findByMobile(rawPayee);
                if (matched != null) {
                    payeeTxt = matched.getUserId().equals(student.getUserId())
                            ? "Your own number (not allowed)"
                            : matched.getName() + " (PocketWallet)";
                }
            }
            long paise = safeParsePaise(amountField.getText());
            sumAmt.setText(MoneyUtil.format(paise));
            sumToLbl.setText(payeeTxt + "  \u00b7  " + displayCat + " (" + methodLabel + ")");

            long remBal = student.getWallet().getBalancePaise() - paise;
            balanceAfterLbl.setText(remBal < 0
                    ? "Exceeds wallet balance"
                    : "Wallet after payment: " + MoneyUtil.format(remBal));
            balanceAfterLbl.getStyleClass().setAll(remBal < 0 ? "error-text" : "muted-text");

            impactBar.getStyleClass().setAll("progress-bar", "bar-" + effectiveCapCat.name().toLowerCase());
            Long cap = usage.getCap(effectiveCapCat);
            long already = usage.getSpent(effectiveCapCat);
            String capPrefix = selectedCustom[0] != null ? "Uses Misc limit: " : "";
            if (cap == null) {
                impactSummary.setText(capPrefix + "No monthly cap  \u00b7  " + MoneyUtil.format(already) + " spent");
                impactBar.setProgress(0.0);
            } else if (cap <= 0) {
                impactSummary.setText(AppContext.categoryLabel(effectiveCapCat) + " spending blocked (\u20B90 cap)");
                impactBar.setProgress(1.0);
            } else {
                long projected = already + paise;
                double ratio = Math.min(1.0, projected / (double) cap);
                int pct = (int) Math.round((projected * 100.0) / cap);
                impactSummary.setText(capPrefix + MoneyUtil.format(projected) + " / " + MoneyUtil.format(cap) + " (" + pct + "%)");
                impactBar.setProgress(ratio);
            }
        };

        Runnable[] rebuildCatPills = new Runnable[1];
        rebuildCatPills[0] = () -> {
            catPillBar.getChildren().clear();
            for (Category c : Category.values()) {
                boolean active = (selectedCustom[0] == null && c == selectedCat[0]);
                Region dot = new Region();
                dot.setMinSize(9, 9);
                dot.setMaxSize(9, 9);
                dot.getStyleClass().add("swatch-" + c.name().toLowerCase());
                if (active) {
                    dot.setStyle("-fx-background-color: #e3caa9; -fx-background-radius: 3px;");
                }
                Button pill = new Button(AppContext.categoryLabel(c), dot);
                pill.setGraphicTextGap(7);
                pill.getStyleClass().setAll(active ? "cat-pill-active" : "cat-pill");
                UiMotion.addPressBounce(pill);
                pill.setOnAction(ev -> {
                    selectedCustom[0] = null;
                    selectedCat[0] = c;
                    rebuildCatPills[0].run();
                });
                catPillBar.getChildren().add(pill);
            }
            for (String customName : context.getDataStore().getCustomCategories(student)) {
                boolean active = customName.equals(selectedCustom[0]);
                Region dot = new Region();
                dot.setMinSize(9, 9);
                dot.setMaxSize(9, 9);
                dot.getStyleClass().add("swatch-misc");
                if (active) {
                    dot.setStyle("-fx-background-color: #e3caa9; -fx-background-radius: 3px;");
                }
                Button cPill = new Button(customName, dot);
                cPill.setGraphicTextGap(7);
                cPill.getStyleClass().setAll(active ? "cat-pill-active" : "cat-pill");
                UiMotion.addPressBounce(cPill);
                cPill.setOnAction(ev -> {
                    selectedCustom[0] = customName;
                    selectedCat[0] = Category.MISC;
                    rebuildCatPills[0].run();
                });
                catPillBar.getChildren().add(cPill);
            }
            Button addCatBtn = new Button("+ New Category");
            addCatBtn.getStyleClass().add("quick-amt-pill");
            UiMotion.addPressBounce(addCatBtn);
            addCatBtn.setOnAction(ev -> {
                TextInputDialog dlg = new TextInputDialog();
                dlg.setTitle("New Category");
                dlg.setHeaderText("Add a custom spending category");
                dlg.setContentText("Category name:");
                ThemeManager.apply(dlg.getDialogPane());
                dlg.showAndWait().ifPresent(raw -> {
                    try {
                        String created = context.getDataStore().addCustomCategory(student, raw);
                        context.save();
                        selectedCustom[0] = created;
                        selectedCat[0] = Category.MISC;
                        rebuildCatPills[0].run();
                        context.getToast().showSuccess("Added category: " + created);
                    } catch (WalletException ex) {
                        context.getToast().showError(ex.getMessage());
                    }
                });
            });
            catPillBar.getChildren().add(addCatBtn);
            syncPreview.run();
        };
        rebuildCatPills[0].run();

        Runnable syncMethod = () -> {
            PayMethod m = methodBox.getValue();
            boolean isBank = m == PayMethod.BANK;
            ifscBox.setVisible(isBank);
            ifscBox.setManaged(isBank);
            switch (m) {
                case MOBILE:
                    payeeLbl.setText("Mobile Number");
                    payeeField.setPromptText("10-digit number");
                    break;
                case UPI:
                    payeeLbl.setText("UPI ID");
                    payeeField.setPromptText("name@upi");
                    break;
                case BANK:
                    payeeLbl.setText("Account Number");
                    payeeField.setPromptText("9-18 digits");
                    break;
                default:
                    payeeLbl.setText("Merchant Name");
                    payeeField.setPromptText("e.g. College Canteen");
                    break;
            }
            syncPreview.run();
        };
        methodBox.setOnAction(e -> syncMethod.run());
        syncMethod.run();

        payeeField.textProperty().addListener((obs, o, n) -> syncPreview.run());
        amountField.textProperty().addListener((obs, o, n) -> syncPreview.run());

        Button payBtn = new Button("Pay Now  \u2192");
        payBtn.getStyleClass().add("primary-btn");
        payBtn.setMaxWidth(Double.MAX_VALUE);
        UiMotion.addPressBounce(payBtn);

        payBtn.setOnAction(e -> {
            errLbl.setText("");
            try {
                long paise = MoneyUtil.toPaise(amountField.getText());
                String payeeSummary = context.getTransactionService().payeeLabel(
                        methodBox.getValue(), payeeField.getText(), ifscField.getText());
                if (methodBox.getValue() == PayMethod.MOBILE
                        && student.getMobile().equals(payeeField.getText().trim())) {
                    throw new exception.InvalidInputException("You cannot send money to your own mobile number.");
                }
                if (!AlertHelper.confirmTransactionPin(context, app, student,
                        "Pay " + MoneyUtil.format(paise) + " to " + payeeSummary)) {
                    return;
                }
                Category backingCat = selectedCustom[0] != null ? Category.MISC : selectedCat[0];
                Transaction t = context.getTransactionService().payTo(
                        student, backingCat, methodBox.getValue(),
                        payeeField.getText(), ifscField.getText(), paise);
                if (selectedCustom[0] != null) {
                    context.getDataStore().setCustomCategoryForTxn(t.getTxnId(), selectedCustom[0]);
                }
                context.save();
                refreshHeader();
                payeeField.clear();
                ifscField.clear();
                amountField.clear();
                context.getToast().showSuccess("Paid " + MoneyUtil.format(paise) + " \u2022 "
                        + ReceiptService.receiptCode(t));
                showDashboardTab();
                TransactionModal.showPrinted(context, student, t);
            } catch (WalletException ex) {
                context.save();
                errLbl.setText(ex.getMessage());
                UiMotion.shakeNode(formCard);
            }
        });

        Label catHeading = new Label("SPENDING CATEGORY");
        catHeading.getStyleClass().add("field-label");
        Label methodHeading = new Label("PAY VIA");
        methodHeading.getStyleClass().add("field-label");
        payeeLbl.getStyleClass().add("field-label");
        ifscLbl.getStyleClass().add("field-label");
        Label amtHeading = new Label("AMOUNT (\u20B9)");
        amtHeading.getStyleClass().add("field-label");

        formCard.getChildren().addAll(
                title,
                new VBox(5, catHeading, catPillBar),
                new VBox(5, methodHeading, methodBox),
                new VBox(5, payeeLbl, payeeField),
                ifscBox,
                new VBox(5, amtHeading, amountField, quickAmt),
                payBtn, errLbl);
        spendRow.getChildren().addAll(formCard, summaryCard);
        contentArea.getChildren().add(spendRow);
        UiMotion.staggerChildrenIn(spendRow);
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

    // ==================== TAB 3: REQUEST MONEY ====================
    private void showRequestsTab() {
        showRequestsTab(null);
    }

    private void showRequestsTab(Category preselectCat) {
        setActiveNav(reqBtn);
        setScreenHeader("Request Money");
        contentArea.getChildren().clear();

        VBox formCard = new VBox(10);
        formCard.getStyleClass().add("card");
        formCard.setPadding(new Insets(20));
        formCard.setMaxWidth(520);

        Label formTitle = new Label("Ask Parent for Extra Money");
        formTitle.getStyleClass().add("section-title");

        ComboBox<Category> catBox = new ComboBox<>(FXCollections.observableArrayList(Category.values()));
        catBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(Category c) { return AppContext.categoryLabel(c); }
            @Override
            public Category fromString(String s) { return null; }
        });
        if (preselectCat != null) {
            catBox.setValue(preselectCat);
        } else {
            catBox.getSelectionModel().selectFirst();
        }
        catBox.setMaxWidth(Double.MAX_VALUE);

        TextField amtField = new TextField();
        amtField.setPromptText("Amount in \u20B9 (max " + MoneyUtil.format(Limits.MAX_TRANSFER_TO_CHILD_PER_TXN) + ")");
        HBox quickAmt = UiWidgets.quickAmountRow(amtField, 200, 500, 1000, 2000);

        TextField reasonField = new TextField();
        reasonField.setPromptText("Why do you need it? (e.g. Bus pass renewal)");

        Label errLbl = new Label();
        errLbl.getStyleClass().add("error-text");
        errLbl.setWrapText(true);

        Button sendReqBtn = new Button("Send Request");
        sendReqBtn.getStyleClass().add("primary-btn");
        sendReqBtn.setMaxWidth(Double.MAX_VALUE);
        sendReqBtn.setOnAction(e -> {
            errLbl.setText("");
            try {
                long paise = MoneyUtil.toPaise(amtField.getText());
                MoneyRequest req = context.getRequestService().createRequest(
                        student, paise, catBox.getValue(), reasonField.getText());
                context.save();
                amtField.clear();
                reasonField.clear();
                context.getToast().showSuccess("Sent request " + req.getRequestId() + ".");
                showRequestsTab();
            } catch (WalletException ex) {
                errLbl.setText(ex.getMessage());
            }
        });
        formCard.getChildren().addAll(
                formTitle,
                new Label("Category"), catBox,
                new Label("Amount (\u20B9)"), amtField, quickAmt,
                new Label("Reason"), reasonField,
                sendReqBtn, errLbl);

        Label histTitle = new Label("My Past & Pending Requests");
        histTitle.getStyleClass().add("section-title");

        TableView<MoneyRequest> reqTable = new TableView<>();
        AppContext.applyTableResize(reqTable);
        reqTable.setPrefHeight(260);

        TableColumn<MoneyRequest, String> idCol = new TableColumn<>("REQ ID");
        idCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getRequestId()));
        TableColumn<MoneyRequest, String> catCol = new TableColumn<>("CATEGORY");
        catCol.setCellValueFactory(c -> new SimpleStringProperty(AppContext.categoryLabel(c.getValue().getCategory())));
        TableColumn<MoneyRequest, String> amtCol = new TableColumn<>("AMOUNT");
        amtCol.setCellValueFactory(c -> new SimpleStringProperty(MoneyUtil.format(c.getValue().getAmountPaise())));
        TableColumn<MoneyRequest, String> reasonCol = new TableColumn<>("REASON");
        reasonCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getReason()));
        TableColumn<MoneyRequest, String> statusCol = new TableColumn<>("STATUS");
        statusCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getStatus().name()));
        statusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    Label pill = new Label(item);
                    pill.getStyleClass().add("APPROVED".equals(item)
                            ? "badge-success"
                            : ("PENDING".equals(item) ? "badge-warn" : "badge-danger"));
                    setGraphic(pill);
                    setText(null);
                }
            }
        });
        TableColumn<MoneyRequest, String> remarkCol = new TableColumn<>("PARENT REMARK");
        remarkCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getParentRemark() == null ? "-" : c.getValue().getParentRemark()));

        TableColumn<MoneyRequest, String> rcptCol = new TableColumn<>("RECEIPT");
        rcptCol.setCellValueFactory(c -> {
            Transaction payout = context.findPayoutTransaction(c.getValue());
            return new SimpleStringProperty(payout == null ? "-" : ReceiptService.receiptCode(payout));
        });

        reqTable.getColumns().add(idCol);
        reqTable.getColumns().add(catCol);
        reqTable.getColumns().add(amtCol);
        reqTable.getColumns().add(reasonCol);
        reqTable.getColumns().add(statusCol);
        reqTable.getColumns().add(remarkCol);
        reqTable.getColumns().add(rcptCol);
        reqTable.setItems(FXCollections.observableArrayList(
                context.getRequestService().getRequestsOf(student)));

        reqTable.setRowFactory(tv -> {
            javafx.scene.control.TableRow<MoneyRequest> row = new javafx.scene.control.TableRow<>();
            javafx.scene.control.Tooltip tip = new javafx.scene.control.Tooltip("Click approved row to print receipt");
            row.itemProperty().addListener((obs, oldItem, newItem) -> {
                Transaction payout = newItem == null ? null : context.findPayoutTransaction(newItem);
                row.setStyle(payout != null ? "-fx-cursor: hand;" : "");
                row.setTooltip(payout != null ? tip : null);
            });
            row.setOnMouseClicked(ev -> {
                if (ev.getButton() == javafx.scene.input.MouseButton.PRIMARY
                        && ev.getClickCount() == 1 && !row.isEmpty()) {
                    Transaction payout = context.findPayoutTransaction(row.getItem());
                    if (payout != null) {
                        TransactionModal.showPrinted(context, student, payout);
                    }
                }
            });
            return row;
        });

        contentArea.getChildren().addAll(formCard, histTitle, reqTable);
    }

    // ==================== TAB 4: MONTHLY REPORT ====================
    private void showReportTab() {
        setActiveNav(reportBtn);
        setScreenHeader("My Monthly Report");
        contentArea.getChildren().clear();

        HBox controls = new HBox(10);
        controls.setAlignment(Pos.CENTER_LEFT);
        TextField monthField = new TextField(YearMonth.now().toString());
        monthField.setPrefWidth(115);
        Button loadBtn = new Button("Generate");
        loadBtn.getStyleClass().add("primary-btn");
        Button lastMonthBtn = new Button("Last Month");
        lastMonthBtn.getStyleClass().add("ghost-btn");
        Button thisMonthBtn = new Button("This Month");
        thisMonthBtn.getStyleClass().add("ghost-btn");
        controls.getChildren().addAll(new Label("Month (YYYY-MM):"), monthField, loadBtn, lastMonthBtn, thisMonthBtn);

        VBox reportBody = new VBox(16);
        Runnable renderReport = () -> {
            reportBody.getChildren().clear();
            YearMonth month;
            try {
                month = YearMonth.parse(monthField.getText().trim());
            } catch (Exception ex) {
                context.getToast().showError("Enter month in YYYY-MM format (e.g. 2026-12).");
                return;
            }

            MonthlyReport summary = context.getReportService().getMonthlyReport(student, month);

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

    // ==================== TAB 5: FULL HISTORY ====================
    private void showHistoryTab() {
        setActiveNav(histBtn);
        setScreenHeader("Full History & Export");
        contentArea.getChildren().clear();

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
        startField.setPrefWidth(125);
        TextField endField = new TextField();
        endField.setPromptText("To dd-MM-yyyy");
        endField.setPrefWidth(125);
        TextField searchField = new TextField();
        searchField.setPromptText("Search merchant / note / receipt / ID");
        HBox.setHgrow(searchField, Priority.ALWAYS);

        Button filterBtn = new Button("Apply Filters");
        filterBtn.getStyleClass().add("primary-btn");
        Button resetBtn = new Button("Reset");
        resetBtn.getStyleClass().add("ghost-btn");
        Button csvBtn = new Button("Export CSV");
        csvBtn.getStyleClass().add("ghost-btn");

        HBox filterBar1 = new HBox(8, typeBox, catBox, statusBox, startField, endField);
        filterBar1.setAlignment(Pos.CENTER_LEFT);
        HBox filterBar2 = new HBox(8, searchField, filterBtn, resetBtn, csvBtn);
        filterBar2.setAlignment(Pos.CENTER_LEFT);

        TableView<Transaction> table = UiWidgets.transactionTable(context, student);
        table.setPrefHeight(420);

        Runnable loadRows = () -> {
            try {
                LocalDate start = startField.getText().trim().isEmpty() ? null : Validator.parseDate(startField.getText());
                LocalDate end = endField.getText().trim().isEmpty() ? null : Validator.parseDate(endField.getText());
                if (start != null && end != null) {
                    Validator.checkDateRange(start, end);
                }
                List<Transaction> rows = context.getReportService().getHistory(
                        student, typeBox.getValue(), catBox.getValue(), statusBox.getValue(),
                        start, end, searchField.getText());
                table.setItems(FXCollections.observableArrayList(rows));
            } catch (WalletException ex) {
                context.getToast().showError(ex.getMessage());
            }
        };

        filterBtn.setOnAction(e -> loadRows.run());
        searchField.setOnAction(e -> loadRows.run());
        resetBtn.setOnAction(e -> {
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
        chooser.setInitialFileName("my-pocketwallet-history.csv");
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
        Label title = new Label("Alerts & Updates");
        title.getStyleClass().add("section-title");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button markReadBtn = new Button("Mark All as Read");
        markReadBtn.getStyleClass().add("ghost-btn");
        markReadBtn.setOnAction(e -> {
            student.markAllRead();
            context.save();
            refreshHeader();
            context.getToast().showSuccess("All notifications marked as read.");
            showNotificationsTab();
        });
        header.getChildren().addAll(title, spacer, markReadBtn);
        contentArea.getChildren().add(header);

        List<Notification> items = new ArrayList<>(student.getInbox());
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

    // ==================== TAB 7: SECURITY ====================
    private void showSecurityTab() {
        setActiveNav(pinBtn);
        setScreenHeader("Account Security");
        contentArea.getChildren().clear();

        VBox pinCard = new VBox(10);
        pinCard.getStyleClass().add("card");
        pinCard.setPadding(new Insets(20));
        pinCard.setMaxWidth(450);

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
                context.getAuthService().changePin(student, oldPin.getText(), newPin.getText());
                context.save();
                oldPin.clear();
                newPin.clear();
                confirmPin.clear();
                context.getToast().showSuccess("PIN updated.");
            } catch (WalletException ex) {
                context.save();
                if (student.isLocked()) {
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
