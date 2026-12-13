package ui;

import exception.WalletException;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import javafx.animation.FadeTransition;
import javafx.animation.FillTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.TranslateTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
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
import javafx.stage.DirectoryChooser;
import javafx.util.Duration;
import model.Transaction;
import model.TransactionStatus;
import model.TransactionType;
import model.User;
import service.ReceiptService;
import util.MoneyUtil;

/**
 * Animated thermal receipt-printer modal for transactions. Plays a slide-out print animation
 * automatically when triggered by a new live transaction (`showPrinted`), or opens cleanly for
 * archived history rows (`show`) with a replay button.
 */
public final class TransactionModal {

    private static final DateTimeFormatter PRINT_DATE =
            DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.ENGLISH);
    private static final double PAPER_WIDTH = 276.0;
    private static final double TOOTH_HEIGHT = 8.0;

    private TransactionModal() {
    }

    /** Opens the receipt viewer with the thermal printer slide-out animation. */
    public static void show(AppContext context, User viewer, Transaction txn) {
        showInternal(context, viewer, txn, true);
    }

    /** Opens the receipt modal and immediately plays the thermal printer slide-out animation. */
    public static void showPrinted(AppContext context, User viewer, Transaction txn) {
        showInternal(context, viewer, txn, true);
    }

    private static void showInternal(AppContext context, User viewer, Transaction txn, boolean animateOnOpen) {
        if (txn == null || viewer == null) {
            return;
        }
        try {
            // Validate visibility through ReceiptService before rendering anything.
            context.getReceiptService().receiptText(txn, viewer);
        } catch (WalletException ex) {
            context.getToast().showError(ex.getMessage());
            return;
        }

        String code = ReceiptService.receiptCode(txn);
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Receipt \u2022 " + code);
        dialog.setHeaderText(null);

        Circle statusLed = new Circle(4.5, Color.web("#22c55e"));
        StackPane printerHousing = buildPrinterHousing(statusLed);

        Label yourNoteValue = new Label();
        HBox yourNoteRow = buildReceiptRow("YOUR NOTE", yourNoteValue);
        String existingNote = context.getNoteService().getNote(viewer, txn.getTxnId());
        syncNoteRow(yourNoteRow, yourNoteValue, existingNote);

        VBox paperSheet = buildPaperSheet(context, txn, code, yourNoteRow);
        if (animateOnOpen) {
            paperSheet.setOpacity(0);
        }

        // Clip paper cleanly right at the printer slit mouth so it emerges from inside the slot.
        StackPane paperViewport = new StackPane(paperSheet);
        paperViewport.setAlignment(Pos.TOP_CENTER);
        paperViewport.setPadding(new Insets(0, 12, 16, 12));
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(paperViewport.widthProperty());
        clip.heightProperty().bind(paperViewport.heightProperty());
        paperViewport.setClip(clip);
        VBox.setMargin(paperViewport, new Insets(-10, 0, 0, 0));

        VBox printerStage = new VBox(0, printerHousing, paperViewport);
        printerStage.setAlignment(Pos.TOP_CENTER);
        printerHousing.setViewOrder(-1); // keep printer front bezel above the emerging paper edge

        // Compact private-note & export toolbar underneath the printed receipt
        Label noteLbl = new Label("PRIVATE NOTE (ONLY VISIBLE TO YOU)");
        noteLbl.getStyleClass().add("field-label");

        TextField noteField = new TextField(existingNote == null ? "" : existingNote);
        noteField.setPromptText("Up to 100 chars (leave blank to clear)");
        HBox.setHgrow(noteField, Priority.ALWAYS);

        Button saveNoteBtn = new Button("Save Note");
        saveNoteBtn.getStyleClass().add("primary-btn");

        Label statusLbl = new Label();
        statusLbl.getStyleClass().add("muted-text");

        Runnable doSaveNote = () -> {
            try {
                context.getNoteService().setNote(viewer, txn.getTxnId(), noteField.getText());
                context.save();
                syncNoteRow(yourNoteRow, yourNoteValue, noteField.getText());
                statusLbl.getStyleClass().setAll("muted-text");
                statusLbl.setText(noteField.getText().isBlank() ? "Private note cleared." : "Private note saved.");
            } catch (WalletException ex) {
                statusLbl.getStyleClass().setAll("error-text");
                statusLbl.setText(ex.getMessage());
            }
        };
        saveNoteBtn.setOnAction(e -> doSaveNote.run());
        noteField.setOnAction(e -> doSaveNote.run());

        ParallelTransition[] activeAnim = new ParallelTransition[1];

        Button replayBtn = new Button("Replay Print");
        replayBtn.getStyleClass().add("ghost-btn");
        replayBtn.setOnAction(e -> playPrintAnimation(paperSheet, statusLed, activeAnim));

        Button exportBtn = new Button("Save .txt");
        exportBtn.getStyleClass().add("ghost-btn");
        exportBtn.setOnAction(e -> {
            DirectoryChooser chooser = new DirectoryChooser();
            chooser.setTitle("Choose Folder to Save Receipt");
            File dir = chooser.showDialog(dialog.getDialogPane().getScene().getWindow());
            if (dir == null) {
                return;
            }
            try {
                Path saved = context.getReceiptService().saveReceipt(txn, viewer, dir.toPath());
                statusLbl.getStyleClass().setAll("muted-text");
                statusLbl.setText("Saved receipt: " + saved.getFileName());
            } catch (IOException | WalletException ex) {
                statusLbl.getStyleClass().setAll("error-text");
                statusLbl.setText("Could not save receipt: " + ex.getMessage());
            }
        });

        HBox toolsRow = new HBox(8, exportBtn, replayBtn);
        toolsRow.setAlignment(Pos.CENTER_LEFT);

        VBox body = new VBox(10,
                printerStage,
                noteLbl,
                new HBox(8, noteField, saveNoteBtn),
                toolsRow,
                statusLbl);
        body.setPadding(new Insets(14, 18, 8, 18));
        body.setPrefWidth(390);

        dialog.getDialogPane().setContent(body);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        ThemeManager.apply(dialog.getDialogPane());

        if (animateOnOpen) {
            dialog.setOnShown(ev -> playPrintAnimation(paperSheet, statusLed, activeAnim));
        }
        dialog.showAndWait();
    }

    private static StackPane buildPrinterHousing(Circle led) {
        Region housingBg = new Region();
        housingBg.setPrefSize(332, 46);
        housingBg.setMaxSize(332, 46);
        housingBg.setStyle(
                "-fx-background-color: #24272d; -fx-background-radius: 14px; "
                        + "-fx-border-color: #3a3f48; -fx-border-radius: 14px; -fx-border-width: 1px;");
        housingBg.setEffect(new DropShadow(10, 0, 4, Color.rgb(0, 0, 0, 0.25)));

        Region slit = new Region();
        slit.setPrefSize(PAPER_WIDTH + 14, 9);
        slit.setMaxSize(PAPER_WIDTH + 14, 9);
        slit.setStyle("-fx-background-color: #0e1013; -fx-background-radius: 5px;");
        StackPane.setAlignment(slit, Pos.BOTTOM_CENTER);
        StackPane.setMargin(slit, new Insets(0, 0, 8, 0));

        StackPane.setAlignment(led, Pos.TOP_RIGHT);
        StackPane.setMargin(led, new Insets(10, 14, 0, 0));

        StackPane housing = new StackPane(housingBg, slit, led);
        housing.setPrefSize(332, 46);
        housing.setMaxSize(332, 46);
        return housing;
    }

    private static VBox buildPaperSheet(AppContext context, Transaction txn, String code, HBox yourNoteRow) {
        VBox card = new VBox(8);
        card.setPrefWidth(PAPER_WIDTH);
        card.setMaxWidth(PAPER_WIDTH);
        card.setPadding(new Insets(14, 16, 12, 16));
        card.setStyle(
                "-fx-background-color: #fffdf9; "
                        + "-fx-border-color: #e4dfd4 #e4dfd4 transparent #e4dfd4; "
                        + "-fx-border-width: 1px;");

        HBox topRow = new HBox();
        topRow.setAlignment(Pos.CENTER_LEFT);
        Label brand = new Label("POCKETWALLET");
        brand.setStyle("-fx-font-family: 'JetBrains Mono', 'Consolas', monospace; -fx-font-size: 11px; "
                + "-fx-font-weight: bold; -fx-text-fill: #18181b;");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label badge = new Label(txn.getStatus().name());
        badge.setStyle(statusBadgeStyle(txn.getStatus()));
        topRow.getChildren().addAll(brand, spacer, badge);

        Label amountLbl = new Label(MoneyUtil.format(txn.getAmountPaise()));
        amountLbl.setStyle("-fx-font-family: 'Inter', 'Segoe UI', sans-serif; -fx-font-size: 22px; "
                + "-fx-font-weight: bold; -fx-text-fill: #111827;");

        Label typeLbl = new Label(typeText(txn));
        typeLbl.setStyle("-fx-font-size: 11.5px; -fx-font-weight: bold; -fx-text-fill: #57534e;");

        VBox rows = new VBox(5);
        rows.getChildren().addAll(
                buildReceiptRow("RECEIPT", new Label(code)),
                buildReceiptRow("DATE", new Label(txn.getTimestamp().format(PRINT_DATE))),
                buildReceiptRow("FROM", new Label(context.resolvePartyName(txn.getFromUserId()))),
                buildReceiptRow("TO", new Label(context.resolvePartyName(txn.getToUserId())))
        );
        if (txn.getCategory() != null) {
            rows.getChildren().add(buildReceiptRow("CATEGORY", new Label(context.categoryLabel(txn))));
        }
        if (txn.getNote() != null && !txn.getNote().isBlank()) {
            rows.getChildren().add(buildReceiptRow("DETAILS", new Label(txn.getNote())));
        }
        rows.getChildren().add(yourNoteRow);

        VBox paperBody = new VBox(8,
                topRow,
                dashedLine(),
                amountLbl,
                typeLbl,
                dashedLine(),
                rows,
                dashedLine(),
                buildBarcodeStrip(code));
        card.getChildren().setAll(paperBody);

        Polygon serrated = buildSerratedEdge(PAPER_WIDTH, TOOTH_HEIGHT);
        VBox sheet = new VBox(0, card, serrated);
        sheet.setPrefWidth(PAPER_WIDTH);
        sheet.setMaxWidth(PAPER_WIDTH);
        sheet.setEffect(new DropShadow(12, 0, 5, Color.rgb(0, 0, 0, 0.16)));
        return sheet;
    }

    private static HBox buildReceiptRow(String key, Label valLbl) {
        Label keyLbl = new Label(key);
        keyLbl.setStyle("-fx-font-family: 'JetBrains Mono', 'Consolas', monospace; -fx-font-size: 10.5px; -fx-text-fill: #78716c;");
        keyLbl.setMinWidth(68);

        valLbl.setStyle("-fx-font-family: 'JetBrains Mono', 'Consolas', monospace; -fx-font-size: 11px; "
                + "-fx-font-weight: bold; -fx-text-fill: #1c1917;");
        valLbl.setWrapText(true);
        valLbl.setMaxWidth(PAPER_WIDTH - 110);
        valLbl.setAlignment(Pos.CENTER_RIGHT);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox row = new HBox(8, keyLbl, spacer, valLbl);
        row.setAlignment(Pos.TOP_LEFT);
        return row;
    }

    private static void syncNoteRow(HBox row, Label valLbl, String note) {
        boolean hasNote = note != null && !note.isBlank();
        valLbl.setText(hasNote ? note.trim() : "");
        row.setVisible(hasNote);
        row.setManaged(hasNote);
    }

    private static Separator dashedLine() {
        Separator sep = new Separator();
        sep.setStyle("-fx-border-style: dashed; -fx-border-width: 1 0 0 0; "
                + "-fx-border-color: #d6d0c4; -fx-background-color: transparent;");
        sep.setPadding(new Insets(1, 0, 1, 0));
        return sep;
    }

    static Polygon buildSerratedEdge(double width, double toothHeight) {
        Polygon poly = new Polygon();
        poly.getPoints().addAll(0.0, 0.0, width, 0.0);
        int teeth = 20;
        double step = width / teeth;
        for (int i = teeth; i >= 1; i--) {
            double midX = (i - 0.5) * step;
            double leftX = (i - 1) * step;
            poly.getPoints().addAll(midX, toothHeight, leftX, 0.0);
        }
        poly.setFill(Color.web("#fffdf9"));
        poly.setStroke(Color.web("#e4dfd4"));
        poly.setStrokeWidth(0.75);
        return poly;
    }

    private static HBox buildBarcodeStrip(String code) {
        HBox bars = new HBox(2);
        bars.setAlignment(Pos.CENTER);
        bars.setPadding(new Insets(2, 0, 0, 0));
        int hash = Math.abs(code.hashCode());
        for (int i = 0; i < 34; i++) {
            int bit = (hash + i * 31) % 3;
            double w = bit == 0 ? 1.5 : (bit == 1 ? 2.5 : 3.5);
            Rectangle bar = new Rectangle(w, 16, Color.web("#292524"));
            bars.getChildren().add(bar);
        }
        return bars;
    }

    private static void playPrintAnimation(VBox paperSheet, Circle statusLed, ParallelTransition[] activeAnim) {
        if (activeAnim[0] != null) {
            activeAnim[0].stop();
        }
        paperSheet.applyCss();
        paperSheet.layout();
        double height = paperSheet.getHeight() > 20 ? paperSheet.getHeight() : paperSheet.prefHeight(PAPER_WIDTH);
        double startY = -(height + 12);

        paperSheet.setTranslateY(startY);
        paperSheet.setOpacity(1);

        TranslateTransition feed = new TranslateTransition(Duration.millis(880), paperSheet);
        feed.setFromY(startY);
        feed.setToY(0);
        feed.setInterpolator(Interpolator.SPLINE(0.22, 1.0, 0.36, 1.0));

        FadeTransition fade = new FadeTransition(Duration.millis(220), paperSheet);
        fade.setFromValue(0.35);
        fade.setToValue(1.0);

        FillTransition ledPulse = new FillTransition(Duration.millis(880), statusLed,
                Color.web("#f59e0b"), Color.web("#22c55e"));

        activeAnim[0] = new ParallelTransition(feed, fade, ledPulse);
        activeAnim[0].playFromStart();
    }

    private static String statusBadgeStyle(TransactionStatus status) {
        String bg;
        String fg;
        if (status == TransactionStatus.SUCCESS) {
            bg = "#dcfce7";
            fg = "#166534";
        } else if (status == TransactionStatus.ROLLED_BACK) {
            bg = "#fef3c7";
            fg = "#92400e";
        } else {
            bg = "#fee2e2";
            fg = "#991b1b";
        }
        return "-fx-background-color: " + bg + "; -fx-text-fill: " + fg
                + "; -fx-font-size: 9.5px; -fx-font-weight: bold; -fx-padding: 2 7 2 7; -fx-background-radius: 999px;";
    }

    private static String typeText(Transaction txn) {
        switch (txn.getType()) {
            case ADD_MONEY:
                return "Top-Up from Bank";
            case TRANSFER_TO_CHILD:
                return "Pocket Money Transfer";
            case REQUEST_PAYOUT:
                return "Approved Request Payout";
            case CHILD_REMOVED:
                return "Returned Child Balance";
            case WALLET_TRANSFER:
                return txn.getCategory() == null ? "Wallet Transfer"
                        : AppContext.categoryLabel(txn.getCategory()) + " Wallet Transfer";
            default:
                return txn.getCategory() == null ? "Payment" : AppContext.categoryLabel(txn.getCategory()) + " Payment";
        }
    }
}
