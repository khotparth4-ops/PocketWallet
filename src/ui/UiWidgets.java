package ui;

import exception.WalletException;
import java.util.List;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.ListChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.chart.PieChart;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import model.Category;
import model.Transaction;
import model.TransactionStatus;
import model.TransactionType;
import model.User;
import service.MonthlyReport;
import service.ReceiptService;
import util.MoneyUtil;

/**
 * Shared UI building blocks: Space Cadet & Tan emblem, top bar with receipt search & theme toggle,
 * sleek progress rows, quick-amount chips, and shared transaction table.
 */
public final class UiWidgets {

    private UiWidgets() {
    }

    /** Clean geometric wallet emblem in Space Cadet, Slate Gray, Tan & Caput Mortuum. */
    public static Pane walletEmblem(boolean large) {
        Pane logo = new Pane();
        double w = large ? 168 : 34;
        double h = large ? 132 : 28;
        logo.setPrefSize(w, h);
        logo.setMinSize(w, h);
        logo.setMaxSize(w, h);

        if (large) {
            Rectangle card = new Rectangle(32, 8, 92, 50);
            card.setArcWidth(16);
            card.setArcHeight(16);
            card.setRotate(-8);
            card.setFill(Color.web("#617891"));

            Rectangle body = new Rectangle(10, 28, 128, 90);
            body.setArcWidth(28);
            body.setArcHeight(28);
            body.setFill(Color.web("#25344f"));
            body.setStroke(Color.web("#d5b893"));
            body.setStrokeWidth(7.0);

            Rectangle clasp = new Rectangle(102, 55, 50, 36);
            clasp.setArcWidth(18);
            clasp.setArcHeight(18);
            clasp.setFill(Color.web("#632024"));

            Circle dot = new Circle(119, 73, 7.5, Color.web("#faf7f2"));
            logo.getChildren().addAll(card, body, clasp, dot);
        } else {
            Rectangle card = new Rectangle(6, 1, 20, 11);
            card.setArcWidth(4);
            card.setArcHeight(4);
            card.setRotate(-8);
            card.setFill(Color.web("#617891"));

            Rectangle body = new Rectangle(1, 6, 28, 20);
            body.setArcWidth(7);
            body.setArcHeight(7);
            body.setFill(Color.web("#25344f"));
            body.setStroke(Color.web("#d5b893"));
            body.setStrokeWidth(1.8);

            Rectangle clasp = new Rectangle(21, 12, 11, 8);
            clasp.setArcWidth(5);
            clasp.setArcHeight(5);
            clasp.setFill(Color.web("#632024"));

            Circle dot = new Circle(25, 16, 1.8, Color.web("#faf7f2"));
            logo.getChildren().addAll(card, body, clasp, dot);
        }
        return logo;
    }

    public static SVGPath svgIcon(String pathData, String strokeHex) {
        SVGPath svg = new SVGPath();
        svg.setContent(pathData);
        svg.setFill(Color.TRANSPARENT);
        svg.setStroke(Color.web(strokeHex));
        svg.setStrokeWidth(2.0);
        svg.setStrokeLineCap(StrokeLineCap.ROUND);
        svg.setStrokeLineJoin(StrokeLineJoin.ROUND);
        svg.setScaleX(0.72);
        svg.setScaleY(0.72);
        return svg;
    }

    /** Shared top bar: screen title, receipt quick-finder, Dark/Light theme toggle, and unread bell. */
    public static HBox topBar(AppContext context, User user, String pageTitle, Runnable onOpenAlerts) {
        Label title = new Label(pageTitle);
        title.getStyleClass().add("top-bar-title");

        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);

        HBox receiptFind = UiMotion.animatedSearchBar(
                "Find receipt (PW-...)",
                "Type PW-YYYYMMDD-TXN & Enter",
                query -> {
                    try {
                        Transaction found = context.getReceiptService().findByCode(user, query);
                        TransactionModal.showPrinted(context, user, found);
                        return true;
                    } catch (WalletException ex) {
                        context.getToast().showError(ex.getMessage());
                        return false;
                    }
                });

        Node themeSwitch = UiMotion.themeToggleSwitch();
        Button bellBtn = UiMotion.notificationBellButton(user.getUnreadNotifications().size(), onOpenAlerts);

        HBox bar = new HBox(10, title, gap, receiptFind, themeSwitch, bellBtn);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("top-bar");
        return bar;
    }

    /** Sleek single-line category progress row (replaces chunky segmented blocks). */
    public static VBox compactCategoryBar(MonthlyReport report, Category category) {
        Long cap = report.getCap(category);
        long spent = report.getSpent(category);
        Integer pct = report.getPercentUsed(category);
        int pctVal = pct == null ? 0 : pct;

        Label name = new Label(AppContext.categoryLabel(category));
        name.getStyleClass().add("card-title");

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Label right;
        if (cap == null) {
            right = new Label(MoneyUtil.format(spent) + " spent  \u2022  No cap");
            right.getStyleClass().add("muted-text");
        } else {
            right = new Label(MoneyUtil.format(spent) + " / " + MoneyUtil.format(cap)
                    + "  (" + pctVal + "%)");
            right.getStyleClass().add("muted-text");
        }

        HBox header = new HBox(8, name, sp, right);
        header.setAlignment(Pos.CENTER_LEFT);

        ProgressBar bar = new ProgressBar(0.0);
        bar.setMaxWidth(Double.MAX_VALUE);
        bar.getStyleClass().add("bar-" + category.name().toLowerCase());
        UiMotion.animateProgressBar(bar, cap == null ? 0.0 : Math.min(1.0, pctVal / 100.0));

        return new VBox(5, header, bar);
    }

    /** Clickable quick-amount pills that populate a rupee input field in 1 click. */
    public static HBox quickAmountRow(TextField target, long... rupeeValues) {
        HBox row = new HBox(6);
        row.setAlignment(Pos.CENTER_LEFT);
        for (long amt : rupeeValues) {
            Button pill = new Button("\u20B9" + amt);
            pill.getStyleClass().add("quick-amt-pill");
            UiMotion.addPressBounce(pill);
            pill.setOnAction(e -> {
                target.setText(String.valueOf(amt));
                UiMotion.pulseNode(target);
            });
            row.getChildren().add(pill);
        }
        return row;
    }

    /** Shared transaction table with receipt codes, resolved names, status pills, and double-click receipt modal. */
    public static TableView<Transaction> transactionTable(AppContext context, User viewer) {
        TableView<Transaction> table = new TableView<>();
        AppContext.applyTableResize(table);

        TableColumn<Transaction, String> rcptCol = new TableColumn<>("RECEIPT");
        rcptCol.setCellValueFactory(c -> new SimpleStringProperty(ReceiptService.receiptCode(c.getValue())));

        TableColumn<Transaction, String> timeCol = new TableColumn<>("DATE / TIME");
        timeCol.setCellValueFactory(c -> new SimpleStringProperty(AppContext.formatTime(c.getValue().getTimestamp())));

        TableColumn<Transaction, String> typeCol = new TableColumn<>("TYPE");
        typeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getType().name()));

        TableColumn<Transaction, String> partyCol = new TableColumn<>("FROM \u2192 TO");
        partyCol.setCellValueFactory(c -> {
            Transaction t = c.getValue();
            String to = t.getType() == TransactionType.SPEND
                    ? t.getToUserId()
                    : context.resolvePartyName(t.getToUserId());
            return new SimpleStringProperty(context.resolvePartyName(t.getFromUserId()) + " \u2192 " + to);
        });

        TableColumn<Transaction, String> catCol = new TableColumn<>("CATEGORY");
        catCol.setCellValueFactory(c -> new SimpleStringProperty(context.categoryLabel(c.getValue())));

        TableColumn<Transaction, String> amtCol = new TableColumn<>("AMOUNT");
        amtCol.setCellValueFactory(c -> new SimpleStringProperty(MoneyUtil.format(c.getValue().getAmountPaise())));

        TableColumn<Transaction, String> statusCol = new TableColumn<>("STATUS");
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
                    pill.getStyleClass().add("SUCCESS".equals(item)
                            ? "badge-success"
                            : ("ROLLED_BACK".equals(item) ? "badge-warn" : "badge-danger"));
                    setGraphic(pill);
                    setText(null);
                }
            }
        });

        TableColumn<Transaction, String> noteCol = new TableColumn<>("DETAILS");
        noteCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getNote()));

        table.getColumns().add(rcptCol);
        table.getColumns().add(timeCol);
        table.getColumns().add(typeCol);
        table.getColumns().add(partyCol);
        table.getColumns().add(catCol);
        table.getColumns().add(amtCol);
        table.getColumns().add(statusCol);
        table.getColumns().add(noteCol);

        table.setRowFactory(tv -> {
            TableRow<Transaction> row = new TableRow<>();
            Tooltip tip = new Tooltip("Click row to open receipt");
            row.itemProperty().addListener((obs, oldItem, newItem) -> {
                row.setStyle(newItem == null ? "" : "-fx-cursor: hand;");
                row.setTooltip(newItem == null ? null : tip);
            });
            row.setOnMouseClicked(ev -> {
                if (ev.getButton() == javafx.scene.input.MouseButton.PRIMARY
                        && ev.getClickCount() == 1 && !row.isEmpty()) {
                    TransactionModal.show(context, viewer, row.getItem());
                }
            });
            return row;
        });
        table.setOnKeyPressed(ev -> {
            Transaction sel = table.getSelectionModel().getSelectedItem();
            if (ev.getCode() == KeyCode.ENTER && sel != null) {
                TransactionModal.show(context, viewer, sel);
            }
        });
        return table;
    }

    public static VBox kpiCard(String label, String value, String styleClass) {
        VBox box = new VBox(5);
        box.getStyleClass().add(styleClass);
        box.setPadding(new Insets(16));
        HBox.setHgrow(box, Priority.ALWAYS);
        Label l = new Label(label);
        l.getStyleClass().add("field-label");
        Label v = new Label(value);
        v.getStyleClass().add("metric-value");
        box.getChildren().addAll(l, v);
        UiMotion.addCardHover(box);
        return box;
    }

    /** Attaches a custom PieChart slice CSS class and re-applies if JavaFX resets slice style classes. */
    public static void applySliceClass(PieChart.Data slice, String styleClass) {
        Runnable bind = () -> {
            Node node = slice.getNode();
            if (node == null) {
                return;
            }
            if (!node.getStyleClass().contains(styleClass)) {
                node.getStyleClass().add(styleClass);
            }
            node.getStyleClass().addListener((ListChangeListener<String>) c -> {
                if (!node.getStyleClass().contains(styleClass)) {
                    Platform.runLater(() -> {
                        if (!node.getStyleClass().contains(styleClass)) {
                            node.getStyleClass().add(styleClass);
                        }
                    });
                }
            });
        };
        if (slice.getNode() != null) {
            bind.run();
        }
        slice.nodeProperty().addListener((obs, oldNode, newNode) -> {
            if (newNode != null) {
                bind.run();
            }
        });
    }

    /** Concise single-line headline describing a transaction for activity rows and receipt slips. */
    public static String transactionHeadline(AppContext context, Transaction t) {
        return transactionHeadline(context, null, t);
    }

    /** Viewer-aware transaction headline (shows "From <sender>" when viewer received a wallet transfer). */
    public static String transactionHeadline(AppContext context, User viewer, Transaction t) {
        String headline;
        if (t.getType() == TransactionType.SPEND) {
            headline = t.getToUserId();
        } else if (t.getType() == TransactionType.ADD_MONEY) {
            headline = "Bank Top-Up";
        } else if (t.getType() == TransactionType.TRANSFER_TO_CHILD) {
            headline = "To " + context.resolvePartyName(t.getToUserId());
        } else if (t.getType() == TransactionType.REQUEST_PAYOUT) {
            headline = "Request \u2022 " + context.resolvePartyName(t.getToUserId());
        } else if (t.getType() == TransactionType.WALLET_TRANSFER) {
            if (viewer != null && viewer.getUserId().equals(t.getToUserId())) {
                headline = "From " + context.resolvePartyName(t.getFromUserId());
            } else {
                headline = "To " + context.resolvePartyName(t.getToUserId());
            }
        } else {
            headline = "Balance Returned";
        }
        if (t.getType() == TransactionType.SPEND && t.getNote() != null && !t.getNote().isBlank()
                && !headline.equalsIgnoreCase(t.getNote())) {
            headline = headline + " \u00b7 " + t.getNote();
        }
        return headline;
    }

    /** Builds scannable clickable activity rows inside a container (zero nested card borders). */
    public static VBox recentActivityRows(AppContext context, User viewer, List<Transaction> txns, String emptyMsg) {
        VBox box = new VBox(2);
        if (txns == null || txns.isEmpty()) {
            Label empty = new Label(emptyMsg);
            empty.getStyleClass().add("muted-text");
            empty.setPadding(new Insets(12, 6, 12, 6));
            box.getChildren().add(empty);
            return box;
        }

        for (Transaction t : txns) {
            Region dot = new Region();
            dot.setMinSize(9, 9);
            dot.setMaxSize(9, 9);
            if (t.getCategory() != null) {
                dot.getStyleClass().add("swatch-" + t.getCategory().name().toLowerCase());
            } else {
                dot.getStyleClass().add(t.getType() == TransactionType.ADD_MONEY ? "swatch-cap" : "swatch-spent");
            }

            String headline = transactionHeadline(context, viewer, t);

            Label titleLbl = new Label(headline);
            titleLbl.getStyleClass().add("activity-title");
            titleLbl.setMaxWidth(Double.MAX_VALUE);

            String who = t.getType() == TransactionType.SPEND ? context.resolvePartyName(t.getFromUserId()) + " \u00b7 " : "";
            String cat = t.getCategory() != null ? context.categoryLabel(t) + " \u00b7 " : "";
            Label subLbl = new Label(who + cat + AppContext.formatTime(t.getTimestamp()));
            subLbl.getStyleClass().add("muted-text");
            subLbl.setMaxWidth(Double.MAX_VALUE);

            VBox info = new VBox(2, titleLbl, subLbl);
            info.setMinWidth(0);
            HBox.setHgrow(info, Priority.ALWAYS);

            boolean incoming = t.getType() == TransactionType.ADD_MONEY
                    || viewer.getUserId().equals(t.getToUserId());
            String prefix = incoming ? "+" : "-";
            Label amtLbl = new Label(prefix + MoneyUtil.format(t.getAmountPaise()));
            amtLbl.getStyleClass().add(incoming ? "amt-positive" : "amt-default");

            HBox rightBox = new HBox(8);
            rightBox.setAlignment(Pos.CENTER_RIGHT);
            rightBox.setMinWidth(Region.USE_PREF_SIZE);
            if (t.getStatus() != TransactionStatus.SUCCESS) {
                Label st = new Label(t.getStatus().name());
                st.getStyleClass().add(t.getStatus() == TransactionStatus.ROLLED_BACK ? "badge-warn" : "badge-danger");
                rightBox.getChildren().add(st);
            }
            Label receiptCue = new Label("\u2197");
            receiptCue.getStyleClass().add("muted-text");
            rightBox.getChildren().addAll(amtLbl, receiptCue);

            HBox row = new HBox(11, dot, info, rightBox);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("activity-row");
            Tooltip.install(row, new Tooltip("Click to print receipt"));
            UiMotion.addRowHover(row, receiptCue);
            row.setOnMouseClicked(ev -> TransactionModal.showPrinted(context, viewer, t));
            box.getChildren().add(row);
        }
        return box;
    }

    /** Calm, scannable recent activity card (replaces full 8-column table on Overview tabs). */
    public static VBox recentActivityCard(AppContext context, User viewer, List<Transaction> txns, String emptyMsg) {
        VBox card = recentActivityRows(context, viewer, txns, emptyMsg);
        card.getStyleClass().add("card");
        card.setPadding(new Insets(8));
        return card;
    }

    /** Clean, interactive top-right spending overview card with proportional category segments. */
    public static VBox monthlySpendingCard(long totalSpent, java.util.Map<Category, Long> catTotals,
                                           String subtitleText, Runnable onOpenReport) {
        VBox card = new VBox(11);
        card.getStyleClass().add("card");
        card.setPadding(new Insets(20, 22, 18, 22));
        card.setPrefWidth(340);
        HBox.setHgrow(card, Priority.ALWAYS);

        HBox head = new HBox(8);
        head.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("This Month's Spending");
        title.getStyleClass().add("section-title");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Button rptBtn = new Button("Report  \u2192");
        rptBtn.getStyleClass().add("link-btn");
        rptBtn.setOnAction(e -> onOpenReport.run());
        head.getChildren().addAll(title, sp, rptBtn);

        HBox amtRow = new HBox(10);
        amtRow.setAlignment(Pos.BASELINE_LEFT);
        Label totalLbl = new Label(MoneyUtil.format(totalSpent));
        totalLbl.getStyleClass().add("metric-value");
        UiMotion.animateMoneyCountUp(totalLbl, totalSpent, "");
        Label subLbl = new Label(subtitleText);
        subLbl.getStyleClass().add("muted-text");
        amtRow.getChildren().addAll(totalLbl, subLbl);

        Label focusLbl = new Label(totalSpent > 0
                ? "Hover a bar to inspect category"
                : "No spending logged yet this month");
        focusLbl.getStyleClass().add("muted-text");

        // Proportional interactive category pill bar
        HBox segBar = new HBox(4);
        segBar.setAlignment(Pos.CENTER_LEFT);
        segBar.setMinHeight(12);
        segBar.setPrefHeight(12);
        segBar.setMaxWidth(Double.MAX_VALUE);

        HBox legendRow = new HBox(14);
        legendRow.setAlignment(Pos.CENTER_LEFT);

        if (totalSpent <= 0) {
            Region emptyTrack = new Region();
            emptyTrack.setPrefHeight(10);
            emptyTrack.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(emptyTrack, Priority.ALWAYS);
            emptyTrack.setStyle("-fx-background-color: -track-bg; -fx-background-radius: 999px;");
            segBar.getChildren().add(emptyTrack);
            for (Category c : Category.values()) {
                legendRow.getChildren().add(legendSwatch("swatch-" + c.name().toLowerCase(), AppContext.categoryLabel(c)));
            }
        } else {
            double totalWidthBudget = 290.0;
            for (Category c : Category.values()) {
                long amt = catTotals.getOrDefault(c, 0L);
                String catName = AppContext.categoryLabel(c);
                int pct = (int) Math.round((amt * 100.0) / totalSpent);

                HBox swatchChip = legendSwatch("swatch-" + c.name().toLowerCase(), catName + " " + pct + "%");
                swatchChip.setStyle("-fx-cursor: hand;");
                legendRow.getChildren().add(swatchChip);

                if (amt > 0) {
                    Region seg = new Region();
                    seg.setMinHeight(11);
                    seg.setPrefHeight(11);
                    seg.setMinWidth(18);
                    double weight = Math.max(0.08, amt / (double) totalSpent);
                    seg.setPrefWidth(totalWidthBudget * weight);
                    HBox.setHgrow(seg, Priority.ALWAYS);
                    seg.getStyleClass().add("swatch-" + c.name().toLowerCase());
                    seg.setStyle("-fx-background-radius: 999px; -fx-cursor: hand;");

                    Runnable onHover = () -> {
                        seg.setScaleY(1.35);
                        seg.setScaleX(1.02);
                        focusLbl.setText(catName + "  \u00b7  " + MoneyUtil.format(amt) + " (" + pct + "% of spend)");
                    };
                    Runnable onExit = () -> {
                        seg.setScaleY(1.0);
                        seg.setScaleX(1.0);
                        focusLbl.setText("Hover a bar to inspect category");
                    };
                    seg.setOnMouseEntered(e -> onHover.run());
                    seg.setOnMouseExited(e -> onExit.run());
                    seg.setOnMouseClicked(e -> onOpenReport.run());
                    swatchChip.setOnMouseEntered(e -> onHover.run());
                    swatchChip.setOnMouseExited(e -> onExit.run());
                    swatchChip.setOnMouseClicked(e -> onOpenReport.run());
                    Tooltip.install(seg, new Tooltip(catName + ": " + MoneyUtil.format(amt) + " (" + pct + "%)"));
                    segBar.getChildren().add(seg);
                }
            }
        }

        card.getChildren().addAll(head, amtRow, segBar, focusLbl, legendRow);
        UiMotion.addCardHover(card);
        return card;
    }

    /** Shared legend swatch chip for charts. */
    public static HBox legendSwatch(String styleClass, String text) {
        Region dot = new Region();
        dot.setMinSize(10, 10);
        dot.setMaxSize(10, 10);
        dot.getStyleClass().add(styleClass);
        Label lbl = new Label(text);
        lbl.getStyleClass().add("muted-text");
        HBox box = new HBox(6, dot, lbl);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }
}
