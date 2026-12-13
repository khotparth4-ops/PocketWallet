package ui;

import javafx.animation.PauseTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

/**
 * Non-blocking bottom-right toast banner for action feedback (replaces intrusive popups).
 */
public class ToastBanner extends StackPane {

    private final Label pill = new Label();
    private final PauseTransition timer = new PauseTransition(Duration.seconds(3.2));

    public ToastBanner() {
        setPickOnBounds(false);
        setMouseTransparent(true);
        setPadding(new Insets(0, 26, 24, 0));
        StackPane.setAlignment(pill, Pos.BOTTOM_RIGHT);

        pill.getStyleClass().add("toast-pill");
        pill.setWrapText(true);
        pill.setMaxWidth(420);
        pill.setVisible(false);

        timer.setOnFinished(e -> pill.setVisible(false));
        getChildren().add(pill);
    }

    public void showSuccess(String message) {
        show(message, false);
    }

    public void showError(String message) {
        show(message, true);
    }

    private void show(String message, boolean error) {
        pill.setText(message);
        pill.getStyleClass().setAll("toast-pill");
        if (error) {
            pill.getStyleClass().add("toast-pill-error");
        }
        pill.setVisible(true);
        timer.playFromStart();
    }
}
