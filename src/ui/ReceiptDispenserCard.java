package ui;

import javafx.animation.FillTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.PauseTransition;
import javafx.animation.SequentialTransition;
import javafx.animation.TranslateTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;
import model.MoneyRequest;
import model.Transaction;
import model.TransactionType;
import model.User;
import service.ReceiptService;
import util.MoneyUtil;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Interactive desk receipt-dispenser card placed alongside the Overview wallet card.
 * Shows the latest transaction slip (or pending money requests for Parents) emerging from
 * a thermal printer slot; hovering pulls the slip out smoothly, clicking prints the full
 * animated receipt, and crisp stepper buttons feed earlier slips through the slot.
 */
public final class ReceiptDispenserCard {

    private static final double SLIP_WIDTH = 248.0;
    private static final DateTimeFormatter SLIP_TIME =
            DateTimeFormatter.ofPattern("dd MMM, HH:mm", Locale.ENGLISH);

    private ReceiptDispenserCard() {
    }

    /** Builds the Student Overview dispenser fed from the student's recent transactions. */
    public static VBox forStudent(AppContext context, User viewer, List<Transaction> recentTxns) {
        List<SlipEntry> entries = new ArrayList<>();
        if (recentTxns != null) {
            int limit = Math.min(6, recentTxns.size());
            for (int i = 0; i < limit; i++) {
                entries.add(SlipEntry.ofTransaction(recentTxns.get(i)));
            }
        }
        return build(context, viewer, entries, null, null);
    }

    /** Builds the Parent Overview dispenser with pending child requests queued first, then family slips. */
    public static VBox forParent(AppContext context, User viewer, List<MoneyRequest> pendingRequests,
                                 List<Transaction> recentFamilyTxns,
                                 Consumer<MoneyRequest> onApproveRequest, Runnable onOpenRequests) {
        List<SlipEntry> entries = new ArrayList<>();
        if (pendingRequests != null) {
            for (MoneyRequest req : pendingRequests) {
                entries.add(SlipEntry.ofRequest(req));
            }
        }
        if (recentFamilyTxns != null) {
            int limit = Math.min(6, recentFamilyTxns.size());
            for (int i = 0; i < limit; i++) {
                entries.add(SlipEntry.ofTransaction(recentFamilyTxns.get(i)));
            }
        }
        return build(context, viewer, entries, onApproveRequest, onOpenRequests);
    }

    private static VBox build(AppContext context, User viewer, List<SlipEntry> entries,
                              Consumer<MoneyRequest> onApproveRequest, Runnable onOpenRequests) {
        VBox card = new VBox(10);
        card.getStyleClass().add("card");
        card.setPadding(new Insets(14, 18, 12, 18));
        card.setMinWidth(300);
        card.setPrefWidth(332);
        card.setMaxWidth(360);
        card.setMinHeight(178);
        card.setMaxHeight(Double.MAX_VALUE);

        Label headerEyebrow = new Label();
        headerEyebrow.getStyleClass().add("field-label");

        Label counterLbl = new Label();
        counterLbl.getStyleClass().add("muted-text");
        counterLbl.setStyle("-fx-font-family: 'JetBrains Mono', 'Consolas', monospace; -fx-font-size: 10.5px;");

        Button prevBtn = pagerButton("\u2039", "Previous slip");
        Button nextBtn = pagerButton("\u203A", "Next slip");

        Region headSpacer = new Region();
        HBox.setHgrow(headSpacer, Priority.ALWAYS);
        HBox pagerGroup = new HBox(4, prevBtn, counterLbl, nextBtn);
        pagerGroup.setAlignment(Pos.CENTER_RIGHT);

        HBox headerRow = new HBox(8, headerEyebrow, headSpacer, pagerGroup);
        headerRow.setAlignment(Pos.CENTER_LEFT);

        // Printer slot bezel with live amber-to-green LED
        Circle statusLed = new Circle(3.5, Color.web("#22c55e"));
        StackPane slotHousing = buildSlotHousing(statusLed);
        slotHousing.setViewOrder(-1);

        // Dynamic thermal paper slip inside a clipped viewport under the slot mouth
        VBox slipCard = new VBox(5);
        slipCard.setPrefWidth(SLIP_WIDTH);
        slipCard.setMaxWidth(SLIP_WIDTH);
        slipCard.setPadding(new Insets(10, 13, 8, 13));
        slipCard.setStyle("-fx-background-color: #fffdf9; "
                + "-fx-border-color: #e4dfd4 #e4dfd4 transparent #e4dfd4; "
                + "-fx-border-width: 1px;");

        Polygon teeth = TransactionModal.buildSerratedEdge(SLIP_WIDTH, 6.0);
        VBox slipSheet = new VBox(0, slipCard, teeth);
        slipSheet.setPrefWidth(SLIP_WIDTH);
        slipSheet.setMaxWidth(SLIP_WIDTH);
        DropShadow restShadow = new DropShadow(8, 0, 3, Color.rgb(20, 29, 46, 0.13));
        DropShadow liftShadow = new DropShadow(14, 0, 6, Color.rgb(20, 29, 46, 0.22));
        slipSheet.setEffect(restShadow);

        StackPane paperViewport = new StackPane(slipSheet);
        paperViewport.setAlignment(Pos.TOP_CENTER);
        paperViewport.setPadding(new Insets(0, 6, 10, 6));
        VBox.setVgrow(paperViewport, Priority.ALWAYS);
        VBox.setMargin(paperViewport, new Insets(-8, 0, 0, 0));

        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(paperViewport.widthProperty());
        clip.heightProperty().bind(paperViewport.heightProperty());
        paperViewport.setClip(clip);

        VBox printerStage = new VBox(0, slotHousing, paperViewport);
        printerStage.setAlignment(Pos.TOP_CENTER);
        VBox.setVgrow(printerStage, Priority.ALWAYS);

        int[] activeIdx = {0};
        boolean[] hovered = {false};

        Runnable renderCurrent = () -> {
            renderSlip(context, viewer, entries, activeIdx[0], headerEyebrow, counterLbl,
                    prevBtn, nextBtn, slipCard, slipSheet, onApproveRequest, onOpenRequests);
        };
        renderCurrent.run();

        // Initial tactile feed when Overview opens
        slipSheet.setTranslateY(-24);
        PauseTransition initialDelay = new PauseTransition(Duration.millis(120));
        initialDelay.setOnFinished(e -> {
            TranslateTransition feed = new TranslateTransition(Duration.millis(420), slipSheet);
            feed.setFromY(-24);
            feed.setToY(0);
            feed.setInterpolator(Interpolator.SPLINE(0.22, 1.0, 0.36, 1.0));
            FillTransition pulse = new FillTransition(Duration.millis(460), statusLed,
                    Color.web("#f59e0b"), Color.web("#22c55e"));
            new ParallelTransition(feed, pulse).play();
        });
        initialDelay.play();

        // Hover glides the peeking slip slightly further out of the slot
        slipSheet.setOnMouseEntered(e -> {
            hovered[0] = true;
            slipSheet.setEffect(liftShadow);
            animateY(slipSheet, 5, 160);
        });
        slipSheet.setOnMouseExited(e -> {
            hovered[0] = false;
            slipSheet.setEffect(restShadow);
            animateY(slipSheet, 0, 180);
        });

        // Pager retracts current slip cleanly, swaps content, and feeds the next slip out
        Consumer<Integer> stepBy = delta -> {
            if (entries.size() <= 1) {
                return;
            }
            activeIdx[0] = (activeIdx[0] + delta + entries.size()) % entries.size();
            TranslateTransition retract = new TranslateTransition(Duration.millis(110), slipSheet);
            retract.setToY(-22);
            retract.setInterpolator(Interpolator.EASE_IN);
            retract.setOnFinished(ev -> renderCurrent.run());

            TranslateTransition dispense = new TranslateTransition(Duration.millis(250), slipSheet);
            dispense.setFromY(-22);
            dispense.setToY(hovered[0] ? 5 : 0);
            dispense.setInterpolator(Interpolator.SPLINE(0.22, 1.0, 0.36, 1.0));

            FillTransition pulse = new FillTransition(Duration.millis(320), statusLed,
                    Color.web("#f59e0b"), Color.web("#22c55e"));
            new SequentialTransition(retract, new ParallelTransition(dispense, pulse)).play();
        };

        prevBtn.setOnAction(e -> stepBy.accept(-1));
        nextBtn.setOnAction(e -> stepBy.accept(1));

        card.getChildren().addAll(headerRow, printerStage);
        UiMotion.addCardHover(card);
        return card;
    }

    private static void renderSlip(AppContext context, User viewer, List<SlipEntry> entries, int idx,
                                   Label headerEyebrow, Label counterLbl,
                                   Button prevBtn, Button nextBtn,
                                   VBox slipCard, VBox slipSheet,
                                   Consumer<MoneyRequest> onApproveRequest, Runnable onOpenRequests) {
        slipCard.getChildren().clear();

        if (entries.isEmpty()) {
            headerEyebrow.setText("RECEIPT DISPENSER");
            counterLbl.setText("0 / 0");
            prevBtn.setDisable(true);
            nextBtn.setDisable(true);
            slipSheet.setStyle("-fx-cursor: default;");
            slipSheet.setOnMouseClicked(null);

            Label ready = new Label("POCKETWALLET  \u00b7  READY");
            ready.setStyle("-fx-font-family: 'JetBrains Mono', 'Consolas', monospace; -fx-font-size: 9.5px; -fx-text-fill: #78716c;");
            Label title = new Label("No slips dispensed yet");
            title.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #25344f;");
            Label sub = new Label("Your latest payment or transfer appears here.");
            sub.setStyle("-fx-font-size: 11px; -fx-text-fill: #617891;");
            sub.setWrapText(true);
            slipCard.getChildren().addAll(ready, title, sub);
            return;
        }

        boolean multi = entries.size() > 1;
        prevBtn.setDisable(!multi);
        nextBtn.setDisable(!multi);
        counterLbl.setText((idx + 1) + " / " + entries.size());

        SlipEntry entry = entries.get(idx);
        if (entry.request != null) {
            MoneyRequest req = entry.request;
            headerEyebrow.setText("PENDING REQUEST");
            slipSheet.setStyle("-fx-cursor: hand;");
            slipSheet.setOnMouseClicked(e -> {
                if (onOpenRequests != null) {
                    onOpenRequests.run();
                }
            });

            Label idLbl = new Label(req.getRequestId());
            idLbl.setStyle("-fx-font-family: 'JetBrains Mono', 'Consolas', monospace; -fx-font-size: 9.5px; -fx-text-fill: #78716c;");
            Region sp = new Region();
            HBox.setHgrow(sp, Priority.ALWAYS);
            Label badge = new Label("PENDING");
            badge.setStyle("-fx-background-color: #f8ebd8; -fx-text-fill: #a64b08; "
                    + "-fx-font-size: 9px; -fx-font-weight: bold; -fx-padding: 1.5 6 1.5 6; -fx-background-radius: 999px;");
            HBox topRow = new HBox(6, idLbl, sp, badge);
            topRow.setAlignment(Pos.CENTER_LEFT);

            String childName = context.resolvePartyName(req.getStudentId());
            Label headline = new Label(childName + " asks for " + MoneyUtil.format(req.getAmountPaise()));
            headline.setStyle("-fx-font-size: 13.5px; -fx-font-weight: bold; -fx-text-fill: #1c1917;");
            headline.setWrapText(true);

            String reasonSnippet = req.getReason() == null ? "" : req.getReason();
            if (reasonSnippet.length() > 36) {
                reasonSnippet = reasonSnippet.substring(0, 33) + "...";
            }
            Label meta = new Label(AppContext.categoryLabel(req.getCategory())
                    + (reasonSnippet.isBlank() ? "" : "  \u00b7  " + reasonSnippet));
            meta.setStyle("-fx-font-size: 11px; -fx-text-fill: #57534e;");

            Button approveBtn = new Button("Approve & Print  \u2197");
            approveBtn.setStyle("-fx-background-color: #25344f; -fx-text-fill: #faf7f2; "
                    + "-fx-font-size: 10.5px; -fx-font-weight: bold; -fx-padding: 4 10 4 10; "
                    + "-fx-background-radius: 999px; -fx-cursor: hand;");
            approveBtn.setOnAction(e -> {
                e.consume();
                if (onApproveRequest != null) {
                    onApproveRequest.accept(req);
                }
            });

            Button reviewBtn = new Button("Review");
            reviewBtn.setStyle("-fx-background-color: transparent; -fx-border-color: #d6d0c4; "
                    + "-fx-border-radius: 999px; -fx-background-radius: 999px; -fx-text-fill: #4a5b73; "
                    + "-fx-font-size: 10.5px; -fx-font-weight: bold; -fx-padding: 3.5 9 3.5 9; -fx-cursor: hand;");
            reviewBtn.setOnAction(e -> {
                e.consume();
                if (onOpenRequests != null) {
                    onOpenRequests.run();
                }
            });

            HBox actRow = new HBox(6, approveBtn, reviewBtn);
            actRow.setAlignment(Pos.CENTER_LEFT);
            VBox.setMargin(actRow, new Insets(2, 0, 0, 0));

            slipCard.getChildren().addAll(topRow, headline, meta, actRow);
            return;
        }

        // Standard Transaction receipt slip
        Transaction txn = entry.transaction;
        headerEyebrow.setText(idx == 0 ? "LATEST SLIP" : "RECENT SLIP");
        slipSheet.setStyle("-fx-cursor: hand;");
        slipSheet.setOnMouseClicked(e -> TransactionModal.showPrinted(context, viewer, txn));
        Tooltip.install(slipSheet, new Tooltip("Click to print full receipt & add private note"));

        Label codeLbl = new Label(ReceiptService.receiptCode(txn));
        codeLbl.setStyle("-fx-font-family: 'JetBrains Mono', 'Consolas', monospace; -fx-font-size: 9.5px; "
                + "-fx-font-weight: bold; -fx-text-fill: #57534e;");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Label timeLbl = new Label(txn.getTimestamp().format(SLIP_TIME));
        timeLbl.setStyle("-fx-font-family: 'JetBrains Mono', 'Consolas', monospace; -fx-font-size: 9.5px; -fx-text-fill: #78716c;");
        HBox topRow = new HBox(6, codeLbl, sp, timeLbl);
        topRow.setAlignment(Pos.CENTER_LEFT);

        boolean incoming = txn.getType() == TransactionType.ADD_MONEY
                || viewer.getUserId().equals(txn.getToUserId());
        String sign = incoming ? "+" : "-";
        Label amtLbl = new Label(sign + MoneyUtil.format(txn.getAmountPaise()));
        amtLbl.setStyle("-fx-font-size: 17px; -fx-font-weight: bold; -fx-text-fill: "
                + (incoming ? "#2d6a4f;" : "#1c1917;"));

        String headlineText = UiWidgets.transactionHeadline(context, viewer, txn);
        String catPart = txn.getCategory() != null ? "  \u00b7  " + context.categoryLabel(txn) : "";
        Label partyLbl = new Label(headlineText + catPart);
        partyLbl.setStyle("-fx-font-size: 11.5px; -fx-font-weight: bold; -fx-text-fill: #44403c;");

        Label cueLbl = new Label("Click slip to print receipt  \u2197");
        cueLbl.setStyle("-fx-font-family: 'JetBrains Mono', 'Consolas', monospace; -fx-font-size: 9.5px; -fx-text-fill: #632024;");
        VBox.setMargin(cueLbl, new Insets(2, 0, 0, 0));

        slipCard.getChildren().addAll(topRow, amtLbl, partyLbl, cueLbl);
    }

    private static StackPane buildSlotHousing(Circle led) {
        Region housingBg = new Region();
        housingBg.setPrefHeight(24);
        housingBg.setMinHeight(24);
        housingBg.setMaxHeight(24);
        housingBg.setMaxWidth(Double.MAX_VALUE);
        housingBg.setStyle("-fx-background-color: linear-gradient(to bottom, #263147, #192233); "
                + "-fx-background-radius: 9px; "
                + "-fx-border-color: rgba(213, 184, 147, 0.32); -fx-border-radius: 9px;");

        Region slit = new Region();
        slit.setPrefSize(SLIP_WIDTH + 10, 6);
        slit.setMaxSize(SLIP_WIDTH + 10, 6);
        slit.setStyle("-fx-background-color: #0b0f17; -fx-background-radius: 4px;");
        StackPane.setAlignment(slit, Pos.BOTTOM_CENTER);
        StackPane.setMargin(slit, new Insets(0, 0, 5, 0));

        StackPane.setAlignment(led, Pos.CENTER_RIGHT);
        StackPane.setMargin(led, new Insets(0, 10, 2, 0));

        StackPane housing = new StackPane(housingBg, slit, led);
        housing.setPrefHeight(24);
        housing.setMinHeight(24);
        housing.setMaxHeight(24);
        housing.setMaxWidth(Double.MAX_VALUE);
        return housing;
    }

    private static Button pagerButton(String symbol, String tip) {
        Button b = new Button(symbol);
        b.getStyleClass().add("icon-btn");
        b.setStyle("-fx-padding: 1 7 2 7; -fx-font-size: 13px; -fx-background-radius: 999px; -fx-border-radius: 999px;");
        UiMotion.addPressBounce(b);
        Tooltip.install(b, new Tooltip(tip));
        return b;
    }

    private static void animateY(StackPane target, double toY, double ms) {
        TranslateTransition tt = new TranslateTransition(Duration.millis(ms), target);
        tt.setToY(toY);
        tt.setInterpolator(Interpolator.EASE_OUT);
        tt.play();
    }

    private static void animateY(VBox target, double toY, double ms) {
        TranslateTransition tt = new TranslateTransition(Duration.millis(ms), target);
        tt.setToY(toY);
        tt.setInterpolator(Interpolator.EASE_OUT);
        tt.play();
    }

    private static final class SlipEntry {
        final Transaction transaction;
        final MoneyRequest request;

        private SlipEntry(Transaction transaction, MoneyRequest request) {
            this.transaction = transaction;
            this.request = request;
        }

        static SlipEntry ofTransaction(Transaction txn) {
            return new SlipEntry(txn, null);
        }

        static SlipEntry ofRequest(MoneyRequest req) {
            return new SlipEntry(null, req);
        }
    }
}
