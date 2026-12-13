package ui;

import javafx.animation.AnimationTimer;
import javafx.animation.Interpolator;
import javafx.animation.RotateTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Rotate;
import javafx.util.Duration;
import model.User;
import util.MoneyUtil;

import java.util.List;

/**
 * Hardware-accelerated 3D Obsidian-Titanium Vault Card shared by Parent and Student dashboards.
 * Features smooth 60fps AnimationTimer-damped 3D mouse-tracking tilt (Rotate.X/Y),
 * dynamic opposite-vector drop shadow, champagne cursor sheen, and real 180-degree 3D Y-axis flip.
 */
public final class MetalWalletCard {

    private static final Interpolator FLIP_EASE = Interpolator.SPLINE(0.22, 1.0, 0.36, 1.0);

    private MetalWalletCard() {
    }

    public static StackPane build(User owner, String eyebrowText, long balancePaise, String subtitleText,
                                  List<Button> frontActions, String backEyebrow, String backHeadline,
                                  String backDetail, List<Button> backActions) {
        StackPane cardHost = new StackPane();
        cardHost.setMaxWidth(Double.MAX_VALUE);
        cardHost.setMaxHeight(Double.MAX_VALUE);
        cardHost.setMinHeight(186);
        cardHost.setStyle("-fx-background-color: linear-gradient(to bottom right, #171b24, #0c0e14); "
                + "-fx-background-radius: 18px; "
                + "-fx-border-color: rgba(223, 192, 136, 0.38); "
                + "-fx-border-width: 1.1px; "
                + "-fx-border-radius: 18px;");

        DropShadow dynamicShadow = new DropShadow(26, 0, 10, Color.rgb(0, 0, 0, 0.42));
        cardHost.setEffect(dynamicShadow);

        // 3D tilt transforms (separate from Y-flip so tilt & flip never fight)
        Rotate tiltX = new Rotate(0, Rotate.X_AXIS);
        Rotate tiltY = new Rotate(0, Rotate.Y_AXIS);
        cardHost.getTransforms().addAll(tiltX, tiltY);

        // Clipped inner metallic sheen + subtle engraved border
        Pane sheenLayer = new Pane();
        sheenLayer.setMouseTransparent(true);
        sheenLayer.setMinSize(0, 0);
        Rectangle sheenClip = new Rectangle();
        sheenClip.setArcWidth(36);
        sheenClip.setArcHeight(36);
        sheenClip.widthProperty().bind(cardHost.widthProperty());
        sheenClip.heightProperty().bind(cardHost.heightProperty());
        sheenLayer.setClip(sheenClip);

        Circle sheenSpot = new Circle(230);
        sheenSpot.setManaged(false);
        sheenSpot.setFill(new RadialGradient(
                0, 0, 0.5, 0.5, 0.5, true, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.rgb(223, 192, 136, 0.24)),
                new Stop(0.55, Color.rgb(46, 209, 148, 0.06)),
                new Stop(1.0, Color.TRANSPARENT)
        ));
        sheenSpot.setCenterX(540);
        sheenSpot.setCenterY(40);
        sheenSpot.setOpacity(0.55);
        sheenLayer.getChildren().add(sheenSpot);

        // ---- FRONT FACE ----
        VBox frontFace = new VBox(10);
        frontFace.setPadding(new Insets(20, 26, 20, 26));
        frontFace.setAlignment(Pos.CENTER_LEFT);

        Label eyeLbl = new Label(eyebrowText);
        eyeLbl.getStyleClass().add("hero-eyebrow");

        Button toBackBtn = new Button("Card Details \u21BB");
        toBackBtn.getStyleClass().add("vault-flip-btn");

        Region topSpacer = new Region();
        HBox.setHgrow(topSpacer, Priority.ALWAYS);
        HBox frontTop = new HBox(8, eyeLbl, topSpacer, toBackBtn);
        frontTop.setAlignment(Pos.CENTER_LEFT);

        HBox balLine = new HBox(10);
        balLine.setAlignment(Pos.BASELINE_LEFT);
        Label balLbl = new Label(MoneyUtil.format(balancePaise));
        balLbl.getStyleClass().add("hero-amount");
        UiMotion.animateMoneyCountUp(balLbl, balancePaise, "");
        Label subLbl = new Label(subtitleText);
        subLbl.getStyleClass().add("hero-sub");
        balLine.getChildren().addAll(balLbl, subLbl);

        FlowPane frontActBox = new FlowPane(10, 8);
        frontActBox.setAlignment(Pos.CENTER_LEFT);
        if (frontActions != null) {
            frontActBox.getChildren().addAll(frontActions);
        }
        VBox.setMargin(frontActBox, new Insets(4, 0, 0, 0));
        frontFace.getChildren().addAll(frontTop, balLine, frontActBox);

        // ---- BACK FACE (Revealed on 180-degree 3D Y-Axis Flip) ----
        VBox backFace = new VBox(10);
        backFace.setPadding(new Insets(20, 26, 20, 26));
        backFace.setAlignment(Pos.CENTER_LEFT);
        backFace.setVisible(false);
        backFace.setManaged(false);

        Label bEye = new Label(backEyebrow != null && !backEyebrow.isBlank() ? backEyebrow : "WALLET CREDENTIALS");
        bEye.getStyleClass().add("hero-eyebrow");

        Button toFrontBtn = new Button("Back to Balance \u21BA");
        toFrontBtn.getStyleClass().add("vault-flip-btn");

        Region backSpacer = new Region();
        HBox.setHgrow(backSpacer, Priority.ALWAYS);
        HBox backTop = new HBox(8, bEye, backSpacer, toFrontBtn);
        backTop.setAlignment(Pos.CENTER_LEFT);

        String serial = owner != null ? owner.getUserId() + "  ·  " + owner.getMobile() : "WALLET-ID";
        Label bHead = new Label(backHeadline != null && !backHeadline.isBlank() ? backHeadline : serial);
        bHead.getStyleClass().add("hero-amount");
        bHead.setStyle("-fx-font-size: 22px;");

        Label bDetail = new Label(backDetail != null && !backDetail.isBlank()
                ? backDetail
                : "Wallet Holder: " + (owner != null ? owner.getName() : "Member") + "  ·  " + serial);
        bDetail.getStyleClass().add("hero-sub");
        bDetail.setWrapText(true);

        FlowPane backActBox = new FlowPane(10, 8);
        backActBox.setAlignment(Pos.CENTER_LEFT);
        if (backActions != null && !backActions.isEmpty()) {
            backActBox.getChildren().addAll(backActions);
        }
        backFace.getChildren().addAll(backTop, bHead, bDetail, backActBox);

        // 3D 180-degree flip controller
        final boolean[] showingBack = {false};
        final boolean[] flipping = {false};

        Runnable triggerFlip = () -> {
            if (flipping[0]) {
                return;
            }
            flipping[0] = true;
            RotateTransition half1 = new RotateTransition(Duration.millis(170), cardHost);
            half1.setAxis(Rotate.Y_AXIS);
            half1.setFromAngle(0);
            half1.setToAngle(90);
            half1.setInterpolator(Interpolator.EASE_IN);

            half1.setOnFinished(ev -> {
                showingBack[0] = !showingBack[0];
                frontFace.setVisible(!showingBack[0]);
                frontFace.setManaged(!showingBack[0]);
                backFace.setVisible(showingBack[0]);
                backFace.setManaged(showingBack[0]);

                RotateTransition half2 = new RotateTransition(Duration.millis(210), cardHost);
                half2.setAxis(Rotate.Y_AXIS);
                half2.setFromAngle(-90);
                half2.setToAngle(0);
                half2.setInterpolator(FLIP_EASE);
                half2.setOnFinished(ev2 -> flipping[0] = false);
                half2.play();
            });
            half1.play();
        };

        toBackBtn.setOnAction(e -> triggerFlip.run());
        toFrontBtn.setOnAction(e -> triggerFlip.run());

        // Smooth 60fps AnimationTimer-damped 3D pointer tilt + opposite-vector shadow
        final double[] targetRx = {0.0};
        final double[] targetRy = {0.0};

        cardHost.setOnMouseMoved(e -> {
            double w = Math.max(1.0, cardHost.getWidth());
            double h = Math.max(1.0, cardHost.getHeight());
            double nx = (e.getX() / w - 0.5) * 2.0;
            double ny = (e.getY() / h - 0.5) * 2.0;
            targetRy[0] = Math.max(-1.0, Math.min(1.0, nx)) * 6.5;
            targetRx[0] = Math.max(-1.0, Math.min(1.0, -ny)) * 5.0;

            sheenSpot.setCenterX(e.getX());
            sheenSpot.setCenterY(e.getY());
            sheenSpot.setOpacity(0.95);
        });
        cardHost.setOnMouseExited(e -> {
            targetRx[0] = 0.0;
            targetRy[0] = 0.0;
            sheenSpot.setOpacity(0.45);
        });

        AnimationTimer tiltTimer = new AnimationTimer() {
            private double curRx = 0.0;
            private double curRy = 0.0;

            @Override
            public void handle(long now) {
                if (cardHost.getScene() == null) {
                    return;
                }
                double w = cardHost.getWidth();
                double h = cardHost.getHeight();
                if (w > 0 && h > 0) {
                    tiltX.setPivotX(w * 0.5);
                    tiltX.setPivotY(h * 0.5);
                    tiltY.setPivotX(w * 0.5);
                    tiltY.setPivotY(h * 0.5);
                }
                curRx += (targetRx[0] - curRx) * 0.14;
                curRy += (targetRy[0] - curRy) * 0.14;
                tiltX.setAngle(curRx);
                tiltY.setAngle(curRy);

                dynamicShadow.setOffsetX(-curRy * 1.9);
                dynamicShadow.setOffsetY(10.0 + curRx * 1.6);
            }
        };
        cardHost.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null) {
                tiltTimer.start();
            } else {
                tiltTimer.stop();
            }
        });

        cardHost.getChildren().addAll(sheenLayer, frontFace, backFace);
        return cardHost;
    }

    public static Button ctaButton(String text, Runnable action) {
        Button b = new Button(text);
        b.getStyleClass().add("hero-cta");
        UiMotion.addPressBounce(b);
        b.setOnAction(e -> action.run());
        return b;
    }

    public static Button ghostButton(String text, Runnable action) {
        Button b = new Button(text);
        b.getStyleClass().add("hero-ghost");
        UiMotion.addPressBounce(b);
        b.setOnAction(e -> action.run());
        return b;
    }
}
