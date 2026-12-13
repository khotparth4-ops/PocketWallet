package ui;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ParallelTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

/**
 * Launch splash overlay where fanned colored wallet cards fold and morph
 * directly into the PocketWallet logo, then glide seamlessly onto the login
 * screen's emblem and wordmark position (shared-element handoff).
 */
public final class SplashOverlay {

    private SplashOverlay() {
    }

    public static void playOn(StackPane host, Node loginLogoTarget, Node loginBrandTarget) {
        if (host == null) {
            return;
        }

        if (loginLogoTarget != null) {
            loginLogoTarget.setOpacity(0);
        }
        if (loginBrandTarget != null) {
            loginBrandTarget.setOpacity(0);
        }

        Region bgMask = new Region();
        bgMask.setStyle("-fx-background-color: #25344f;");

        Pane logoStage = new Pane();
        logoStage.setPrefSize(168, 130);
        logoStage.setMinSize(168, 130);
        logoStage.setMaxSize(168, 130);

        // Card 1 (Tan card): fans at top, tucks away into wallet pocket
        Rectangle extraCard = new Rectangle(24, -18, 108, 56);
        extraCard.setArcWidth(16);
        extraCard.setArcHeight(16);
        extraCard.setRotate(-14);
        extraCard.setFill(Color.web("#d5b893"));
        extraCard.setOpacity(0);

        // Card 2 (Slate Gray card): fans higher, folds into logo card slot (32, 8, 92x50, -8deg)
        Rectangle skyCard = new Rectangle(18, -6, 112, 58);
        skyCard.setArcWidth(16);
        skyCard.setArcHeight(16);
        skyCard.setRotate(-18);
        skyCard.setFill(Color.web("#617891"));
        skyCard.setOpacity(0);

        // Wallet Shell (Space Cadet): scales in and sprouts Tan trim at exact (10, 28, 128x90)
        Rectangle walletBody = new Rectangle(10, 28, 128, 90);
        walletBody.setArcWidth(28);
        walletBody.setArcHeight(28);
        walletBody.setFill(Color.web("#25344f"));
        walletBody.setStroke(Color.web("#d5b893"));
        walletBody.setStrokeWidth(0);
        walletBody.setTranslateY(28);
        walletBody.setScaleX(0.90);
        walletBody.setScaleY(0.90);
        walletBody.setRotate(4);
        walletBody.setOpacity(0);
        walletBody.setEffect(new DropShadow(18, 0, 8, Color.rgb(0, 0, 0, 0.35)));

        // Card 3 (Caput Mortuum card): morphs cleanly into wallet clasp (102, 55, 50x36)
        Rectangle coralMorph = new Rectangle(16, 44, 118, 68);
        coralMorph.setArcWidth(18);
        coralMorph.setArcHeight(18);
        coralMorph.setRotate(6);
        coralMorph.setFill(Color.web("#632024"));
        coralMorph.setOpacity(0);
        coralMorph.setEffect(new DropShadow(12, 0, 4, Color.rgb(0, 0, 0, 0.25)));

        // Cream snap dot on clasp
        Circle snapDot = new Circle(119, 73, 7.5, Color.web("#faf7f2"));
        snapDot.setScaleX(0);
        snapDot.setScaleY(0);

        logoStage.getChildren().addAll(extraCard, skyCard, walletBody, coralMorph, snapDot);

        Label brandLbl = new Label("PocketWallet");
        brandLbl.setStyle("-fx-font-family: 'Fraunces', 'Georgia', serif; "
                + "-fx-font-size: 36px; -fx-font-weight: bold; -fx-text-fill: #faf7f2;");
        brandLbl.setOpacity(0);
        brandLbl.setTranslateY(14);

        Label tagLbl = new Label("SMART FAMILY WALLET");
        tagLbl.setStyle("-fx-font-family: 'JetBrains Mono', 'Consolas', monospace; "
                + "-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #d5b893;");
        tagLbl.setOpacity(0);
        tagLbl.setTranslateY(10);

        VBox centerStack = new VBox(14, logoStage, brandLbl, tagLbl);
        centerStack.setAlignment(Pos.CENTER);
        centerStack.setPadding(new Insets(0, 0, 20, 0));

        StackPane backdrop = new StackPane(bgMask, centerStack);
        backdrop.setStyle("-fx-cursor: hand;");
        backdrop.setPickOnBounds(true);
        host.getChildren().add(backdrop);

        Interpolator spring = Interpolator.SPLINE(0.22, 1.0, 0.36, 1.0);

        Timeline morphTimeline = new Timeline(
                new KeyFrame(Duration.millis(80),
                        new KeyValue(extraCard.opacityProperty(), 0),
                        new KeyValue(skyCard.opacityProperty(), 0),
                        new KeyValue(walletBody.opacityProperty(), 0),
                        new KeyValue(coralMorph.opacityProperty(), 0)
                ),
                new KeyFrame(Duration.millis(460),
                        new KeyValue(extraCard.opacityProperty(), 1, spring),
                        new KeyValue(extraCard.yProperty(), -22, spring),
                        new KeyValue(skyCard.opacityProperty(), 1, spring),
                        new KeyValue(skyCard.yProperty(), -6, spring),
                        new KeyValue(walletBody.opacityProperty(), 1, spring),
                        new KeyValue(walletBody.translateYProperty(), 12, spring),
                        new KeyValue(walletBody.scaleXProperty(), 0.96, spring),
                        new KeyValue(walletBody.scaleYProperty(), 0.96, spring),
                        new KeyValue(walletBody.rotateProperty(), 3, spring),
                        new KeyValue(coralMorph.opacityProperty(), 1, spring),
                        new KeyValue(coralMorph.yProperty(), 46, spring)
                ),
                new KeyFrame(Duration.millis(680),
                        new KeyValue(extraCard.opacityProperty(), 1),
                        new KeyValue(extraCard.yProperty(), -22),
                        new KeyValue(skyCard.xProperty(), 18),
                        new KeyValue(skyCard.yProperty(), -6),
                        new KeyValue(skyCard.widthProperty(), 112),
                        new KeyValue(skyCard.heightProperty(), 58),
                        new KeyValue(skyCard.rotateProperty(), -18),
                        new KeyValue(walletBody.translateYProperty(), 12),
                        new KeyValue(walletBody.scaleXProperty(), 0.96),
                        new KeyValue(walletBody.scaleYProperty(), 0.96),
                        new KeyValue(walletBody.rotateProperty(), 3),
                        new KeyValue(walletBody.strokeWidthProperty(), 0),
                        new KeyValue(coralMorph.xProperty(), 16),
                        new KeyValue(coralMorph.yProperty(), 46),
                        new KeyValue(coralMorph.widthProperty(), 118),
                        new KeyValue(coralMorph.heightProperty(), 68),
                        new KeyValue(coralMorph.rotateProperty(), 6),
                        new KeyValue(snapDot.scaleXProperty(), 0),
                        new KeyValue(snapDot.scaleYProperty(), 0)
                ),
                new KeyFrame(Duration.millis(1220),
                        new KeyValue(extraCard.yProperty(), 24, spring),
                        new KeyValue(extraCard.opacityProperty(), 0, Interpolator.EASE_IN),
                        new KeyValue(skyCard.xProperty(), 32, spring),
                        new KeyValue(skyCard.yProperty(), 8, spring),
                        new KeyValue(skyCard.widthProperty(), 92, spring),
                        new KeyValue(skyCard.heightProperty(), 50, spring),
                        new KeyValue(skyCard.rotateProperty(), -8, spring),
                        new KeyValue(walletBody.translateYProperty(), 0, spring),
                        new KeyValue(walletBody.scaleXProperty(), 1.0, spring),
                        new KeyValue(walletBody.scaleYProperty(), 1.0, spring),
                        new KeyValue(walletBody.rotateProperty(), 0, spring),
                        new KeyValue(walletBody.strokeWidthProperty(), 7.0, spring),
                        new KeyValue(coralMorph.xProperty(), 102, spring),
                        new KeyValue(coralMorph.yProperty(), 55, spring),
                        new KeyValue(coralMorph.widthProperty(), 50, spring),
                        new KeyValue(coralMorph.heightProperty(), 36, spring),
                        new KeyValue(coralMorph.rotateProperty(), 0, spring)
                ),
                new KeyFrame(Duration.millis(1340),
                        new KeyValue(snapDot.scaleXProperty(), 1.0, spring),
                        new KeyValue(snapDot.scaleYProperty(), 1.0, spring)
                ),
                new KeyFrame(Duration.millis(1240),
                        new KeyValue(brandLbl.opacityProperty(), 0),
                        new KeyValue(brandLbl.translateYProperty(), 14),
                        new KeyValue(tagLbl.opacityProperty(), 0),
                        new KeyValue(tagLbl.translateYProperty(), 10)
                ),
                new KeyFrame(Duration.millis(1640),
                        new KeyValue(brandLbl.opacityProperty(), 1, spring),
                        new KeyValue(brandLbl.translateYProperty(), 0, spring),
                        new KeyValue(tagLbl.opacityProperty(), 1, spring),
                        new KeyValue(tagLbl.translateYProperty(), 0, spring)
                ),
                new KeyFrame(Duration.millis(1920))
        );

        ParallelTransition[] activeExit = new ParallelTransition[1];

        Runnable cleanupNow = () -> {
            morphTimeline.stop();
            if (activeExit[0] != null) {
                activeExit[0].stop();
            }
            if (loginLogoTarget != null) {
                loginLogoTarget.setOpacity(1);
            }
            if (loginBrandTarget != null) {
                loginBrandTarget.setOpacity(1);
            }
            host.getChildren().remove(backdrop);
        };

        morphTimeline.setOnFinished(e -> {
            if (backdrop.getParent() == null) {
                return;
            }
            host.applyCss();
            host.layout();

            boolean canFlyToTargets = loginLogoTarget != null && loginBrandTarget != null
                    && loginLogoTarget.getScene() != null
                    && loginLogoTarget.getBoundsInLocal().getWidth() > 0;

            if (!canFlyToTargets) {
                FadeTransition simpleFade = new FadeTransition(Duration.millis(320), backdrop);
                simpleFade.setToValue(0);
                simpleFade.setOnFinished(ev -> cleanupNow.run());
                activeExit[0] = new ParallelTransition(simpleFade);
                activeExit[0].play();
                return;
            }

            Bounds srcLogo = logoStage.localToScene(logoStage.getBoundsInLocal());
            Bounds dstLogo = loginLogoTarget.localToScene(loginLogoTarget.getBoundsInLocal());
            double logoDx = dstLogo.getMinX() - srcLogo.getMinX();
            double logoDy = dstLogo.getMinY() - srcLogo.getMinY();

            Bounds srcBrand = brandLbl.localToScene(brandLbl.getBoundsInLocal());
            Bounds dstBrand = loginBrandTarget.localToScene(loginBrandTarget.getBoundsInLocal());
            double brandDx = dstBrand.getMinX() - srcBrand.getMinX();
            double brandDy = dstBrand.getMinY() - srcBrand.getMinY();

            TranslateTransition flyLogo = new TranslateTransition(Duration.millis(600), logoStage);
            flyLogo.setByX(logoDx);
            flyLogo.setByY(logoDy);
            flyLogo.setInterpolator(spring);

            TranslateTransition flyBrand = new TranslateTransition(Duration.millis(600), brandLbl);
            flyBrand.setByX(brandDx);
            flyBrand.setByY(brandDy);
            flyBrand.setInterpolator(spring);

            FadeTransition fadeTag = new FadeTransition(Duration.millis(200), tagLbl);
            fadeTag.setToValue(0);

            FadeTransition revealLogin = new FadeTransition(Duration.millis(480), bgMask);
            revealLogin.setToValue(0);
            revealLogin.setInterpolator(Interpolator.EASE_OUT);

            ParallelTransition handoff = new ParallelTransition(flyLogo, flyBrand, fadeTag, revealLogin);
            handoff.setOnFinished(ev -> cleanupNow.run());
            activeExit[0] = handoff;
            handoff.play();
        });

        backdrop.setOnMouseClicked(e -> cleanupNow.run());
        morphTimeline.playFromStart();
    }
}
