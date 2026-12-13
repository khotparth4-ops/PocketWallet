package ui;

import exception.AccountLockedException;
import exception.WalletException;
import java.util.Optional;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.VBox;
import model.User;

/**
 * Helper for confirmation dialogs, transaction PIN verification, and critical alerts,
 * styled with ThemeManager.
 */
public final class AlertHelper {

    private AlertHelper() {
    }

    public static void showSuccess(String title, String message) {
        show(Alert.AlertType.INFORMATION, title, message);
    }

    public static void showError(String title, String message) {
        show(Alert.AlertType.ERROR, title, message);
    }

    public static boolean confirm(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, message, ButtonType.YES, ButtonType.NO);
        alert.setTitle(title);
        alert.setHeaderText(null);
        styleDialog(alert.getDialogPane());
        Optional<ButtonType> result = alert.showAndWait();
        return result.isPresent() && result.get() == ButtonType.YES;
    }

    /**
     * Prompts the logged-in user to confirm a payment or money transfer with their 4-digit PIN.
     * Wrong PINs decrement remaining attempts and persist immediately; locking the account
     * notifies the parent (for students) and signs the user out cleanly.
     *
     * @return true if the PIN was verified, false if cancelled or locked out
     */
    public static boolean confirmTransactionPin(AppContext context, PocketWalletApp app,
                                                User user, String actionSummary) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Confirm Payment with PIN");
        dialog.setHeaderText(null);

        Label eyebrow = new Label("SECURITY VERIFICATION");
        eyebrow.getStyleClass().add("field-label");

        Label summaryLbl = new Label(actionSummary);
        summaryLbl.getStyleClass().add("section-title");
        summaryLbl.setWrapText(true);

        Label hintLbl = new Label("Enter your 4-digit wallet PIN to authorize this transaction.");
        hintLbl.getStyleClass().add("muted-text");
        hintLbl.setWrapText(true);

        PasswordField pinField = new PasswordField();
        pinField.setPromptText("\u2022 \u2022 \u2022 \u2022");
        pinField.setAlignment(Pos.CENTER);
        pinField.setStyle("-fx-font-family: 'JetBrains Mono', 'Consolas', monospace; "
                + "-fx-font-size: 18px; -fx-padding: 10 14 10 14;");

        Label errorLbl = new Label();
        errorLbl.getStyleClass().add("error-text");
        errorLbl.setWrapText(true);

        VBox box = new VBox(9, eyebrow, summaryLbl, hintLbl, pinField, errorLbl);
        box.setPadding(new Insets(14, 16, 6, 16));
        box.setPrefWidth(360);

        dialog.getDialogPane().setContent(box);
        ButtonType confirmType = new ButtonType("Verify & Proceed", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(confirmType, ButtonType.CANCEL);
        styleDialog(dialog.getDialogPane());

        Button confirmBtn = (Button) dialog.getDialogPane().lookupButton(confirmType);
        confirmBtn.getStyleClass().add("primary-btn");
        confirmBtn.setDefaultButton(true);

        boolean[] verified = {false};
        confirmBtn.addEventFilter(ActionEvent.ACTION, ev -> {
            errorLbl.setText("");
            String rawPin = pinField.getText();
            if (rawPin == null || rawPin.isBlank()) {
                errorLbl.setText("Please enter your 4-digit PIN.");
                UiMotion.shakeNode(box);
                ev.consume();
                return;
            }
            try {
                context.getAuthService().verifyTransactionPin(user, rawPin);
                context.save();
                verified[0] = true;
            } catch (AccountLockedException ex) {
                context.save();
                dialog.close();
                app.showLogin();
                context.getToast().showError(ex.getMessage());
            } catch (WalletException ex) {
                context.save();
                errorLbl.setText(ex.getMessage());
                pinField.clear();
                pinField.requestFocus();
                UiMotion.shakeNode(box);
                ev.consume();
            }
        });

        dialog.setOnShown(ev -> Platform.runLater(pinField::requestFocus));
        dialog.showAndWait();
        return verified[0];
    }

    public static void styleDialog(DialogPane pane) {
        ThemeManager.apply(pane);
    }

    private static void show(Alert.AlertType type, String title, String message) {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        styleDialog(alert.getDialogPane());
        alert.showAndWait();
    }
}
