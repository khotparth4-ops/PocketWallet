package ui;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ParallelTransition;
import javafx.animation.PauseTransition;
import javafx.animation.RotateTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.scene.transform.Rotate;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;

/**
 * Full-screen JavaFX Obsidian Vault Landing Page inspired by Jitter "The Vault: App Icons".
 * Features a 3x3 choreographed 9-tile machined squircle icon grid with diagonal spring-wave
 * entrance, auto-cycling spotlight reel, 3D hover tilt, isometric 3D chassis tilt, and the
 * live hardware 3D Vault Lock SubScene.
 */
public class VaultLandingView {

    private static final Interpolator SPRING_EASE = Interpolator.SPLINE(0.22, 1.0, 0.36, 1.0);
    private static final Interpolator SPRING_OVERSHOOT = new Interpolator() {
        @Override
        protected double curve(double t) {
            double s = 1.45;
            double u = t - 1.0;
            return 1.0 + u * u * ((s + 1.0) * u + s);
        }
    };

    private record TileSpec(String label, String title, String desc, String svg, String colorHex) {}

    private final PocketWalletApp app;
    private final BorderPane root;
    private Pane logoTarget;
    private Label brandTarget;
    private Timeline reelTimeline;

    public VaultLandingView(PocketWalletApp app) {
        this.app = app;
        this.root = buildView();
    }

    public Parent getRoot() {
        return root;
    }

    public Pane getLogoTarget() {
        return logoTarget;
    }

    public Label getBrandTarget() {
        return brandTarget;
    }

    private BorderPane buildView() {
        BorderPane page = new BorderPane();
        page.getStyleClass().add("login-page");

        // Top Studio Navbar
        logoTarget = UiWidgets.walletEmblem(true);
        brandTarget = new Label("PocketWallet");
        brandTarget.setStyle("-fx-font-family: 'Inter', sans-serif; -fx-font-size: 16px; -fx-font-weight: bold;");

        HBox brandBox = new HBox(10, logoTarget, brandTarget);
        brandBox.setAlignment(Pos.CENTER_LEFT);

        Region navSpacer = new Region();
        HBox.setHgrow(navSpacer, Priority.ALWAYS);

        Node themeSwitch = UiMotion.themeToggleSwitch();
        Button openBtn = new Button("Open Wallet  \u2192");
        openBtn.getStyleClass().add("primary-btn");
        openBtn.setStyle("-fx-padding: 7 16 7 16; -fx-font-size: 12.5px;");
        UiMotion.addPressBounce(openBtn);
        openBtn.setOnAction(e -> enterAuth());

        HBox navBar = new HBox(12, brandBox, navSpacer, themeSwitch, openBtn);
        navBar.setAlignment(Pos.CENTER_LEFT);
        navBar.setPadding(new Insets(16, 36, 16, 36));
        navBar.setStyle("-fx-border-color: transparent transparent rgba(223,192,136,0.16) transparent; -fx-border-width: 1;");
        page.setTop(navBar);

        // ---- LEFT HERO COPY + LIVE 3D VAULT DIAL ----
        StackPane dial3D = Vault3DShowcase.build3DVaultDial(96);
        Label pill = new Label("POCKETWALLET  ·  PARENT-FUNDED STUDENT WALLET");
        pill.setStyle("-fx-font-family: 'JetBrains Mono', monospace; -fx-font-size: 11px; -fx-font-weight: bold; "
                + "-fx-text-fill: #dfc088; -fx-background-color: rgba(223,192,136,0.10); "
                + "-fx-border-color: rgba(223,192,136,0.34); -fx-background-radius: 999; -fx-border-radius: 999; "
                + "-fx-padding: 5 12 5 12;");

        HBox topBadgeRow = new HBox(14, dial3D, pill);
        topBadgeRow.setAlignment(Pos.CENTER_LEFT);

        Label h1 = new Label("Your family pocket money,\nbuilt like a modern wallet.");
        h1.setStyle("-fx-font-family: 'Fraunces', Georgia, serif; -fx-font-size: 38px; -fx-font-weight: bold; -fx-line-spacing: 2;");
        h1.setWrapText(true);

        Label sub = new Label("Parent-funded student pocket money with live 10-note category caps, PIN-locked transfers, "
                + "savings jars, and exportable archival receipts. Hover or click any tile in the PocketWallet grid.");
        sub.getStyleClass().add("login-subtitle");
        sub.setWrapText(true);
        sub.setMaxWidth(470);

        Button enterHeroBtn = new Button("Open PocketWallet  \u2192");
        enterHeroBtn.getStyleClass().add("primary-btn");
        enterHeroBtn.setStyle("-fx-padding: 12 24 12 24; -fx-font-size: 14px;");
        UiMotion.addPressBounce(enterHeroBtn);
        enterHeroBtn.setOnAction(e -> enterAuth());

        Button replayHeroBtn = new Button("Replay Intro");
        replayHeroBtn.getStyleClass().add("secondary-btn");
        replayHeroBtn.setStyle("-fx-padding: 12 20 12 20; -fx-font-size: 13.5px;");
        UiMotion.addPressBounce(replayHeroBtn);

        HBox ctaRow = new HBox(12, enterHeroBtn, replayHeroBtn);
        ctaRow.setAlignment(Pos.CENTER_LEFT);

        HBox statsRow = new HBox(28,
                metricBox("156 / 156", "Automated Java tests"),
                metricBox("3D SubScene", "Hardware Phong lighting"),
                metricBox("60 fps", "Spring choreography"));
        VBox.setMargin(statsRow, new Insets(12, 0, 0, 0));

        VBox leftCol = new VBox(18, topBadgeRow, h1, sub, ctaRow, statsRow);
        leftCol.setAlignment(Pos.CENTER_LEFT);
        leftCol.setMaxWidth(510);
        HBox.setHgrow(leftCol, Priority.ALWAYS);

        // ---- RIGHT: 3x3 CHOREOGRAPHED VAULT APP-ICON MATRIX ----
        List<TileSpec> specs = List.of(
                new TileSpec("Wallet", "PocketWallet", "Real-time parent and student wallet balances with live roll animation.",
                        "M4 6h16v12H4z M12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6z", "#dfc088"),
                new TileSpec("Pay", "Instant Pay", "Pay shops, UPI IDs, mobile wallets, or bank accounts with 4-digit PIN.",
                        "M7 17L17 7 M9 7h8v8", "#2ed194"),
                new TileSpec("Caps", "10-Note Caps", "Monthly Travel, Food, and Misc limits enforced before funds leave.",
                        "M12 3l7 3v5c0 4.5-3 7.8-7 9.5-4-1.7-7-5-7-9.5V6l7-3z", "#5ecbf2"),
                new TileSpec("Jars", "Savings Jars", "Set aside money for goals while keeping free spendable balance clear.",
                        "M7 8h10v11a2 2 0 0 1-2 2H9a2 2 0 0 1-2-2V8z M9 5h6v3H9z", "#f5ac58"),
                new TileSpec("Reports", "Analytics", "Donut share and spent-vs-cap bar charts for current and prior month.",
                        "M5 19V11 M12 19V5 M19 19V8", "#c5a0f0"),
                new TileSpec("Receipts", "Paper Receipts", "Archival serrated thermal receipts with private notes and CSV export.",
                        "M6 4h12v16l-3-2-3 2-3-2-3 2V4z M9 9h6 M9 13h4", "#c4cbd9"),
                new TileSpec("Security", "PIN & Lockout", "3 wrong PIN attempts lock the wallet until the parent unlocks it.",
                        "M6 11h12v9H6z M9 11V8a3 3 0 0 1 6 0v3", "#f67c85"),
                new TileSpec("Requests", "Money Requests", "Students request top-ups with a reason; parents approve or raise caps.",
                        "M20 14a2 2 0 0 1-2 2H9l-4 3V6a2 2 0 0 1 2-2h11a2 2 0 0 1 2 2z", "#2ed194"),
                new TileSpec("Rollback", "Atomic Rollback", "Built-in rollback viva toggle proves failed transfers return every paise.",
                        "M6 12a6 6 0 0 1 10.5-4L18 9.5 M18 12a6 6 0 0 1-10.5 4L6 14.5", "#dfc088")
        );

        Label inspIdx = new Label("01 / 09");
        inspIdx.setStyle("-fx-font-family: 'JetBrains Mono', monospace; -fx-font-size: 11px; -fx-font-weight: bold; "
                + "-fx-text-fill: #dfc088; -fx-background-color: #0d0f14; -fx-border-color: #242936; "
                + "-fx-background-radius: 8; -fx-border-radius: 8; -fx-padding: 5 9 5 9;");
        Label inspTitle = new Label(specs.get(0).title());
        inspTitle.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");
        Label inspDesc = new Label(specs.get(0).desc());
        inspDesc.getStyleClass().add("login-subtitle");
        inspDesc.setStyle("-fx-font-size: 12px;");
        inspDesc.setWrapText(true);

        VBox inspText = new VBox(2, inspTitle, inspDesc);
        HBox.setHgrow(inspText, Priority.ALWAYS);
        HBox inspector = new HBox(12, inspIdx, inspText);
        inspector.setAlignment(Pos.CENTER_LEFT);
        inspector.getStyleClass().add("card");
        inspector.setPadding(new Insets(12, 16, 12, 16));
        inspector.setMaxWidth(340);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        grid.setAlignment(Pos.CENTER);

        List<StackPane> tiles = new ArrayList<>();
        final int[] activeIdx = {0};
        final boolean[] reelPlaying = {true};

        java.util.function.IntConsumer selectTile = idx -> {
            activeIdx[0] = ((idx % specs.size()) + specs.size()) % specs.size();
            for (int k = 0; k < tiles.size(); k++) {
                tiles.get(k).getStyleClass().setAll(k == activeIdx[0] ? "vault-tile-active" : "vault-tile");
            }
            TileSpec sp = specs.get(activeIdx[0]);
            inspIdx.setText(String.format("%02d / 09", activeIdx[0] + 1));
            inspTitle.setText(sp.title());
            inspDesc.setText(sp.desc());
        };

        for (int i = 0; i < specs.size(); i++) {
            final int idx = i;
            TileSpec sp = specs.get(i);
            SVGPath glyph = UiWidgets.svgIcon(sp.svg(), sp.colorHex());
            glyph.setScaleX(1.0);
            glyph.setScaleY(1.0);

            Label tLbl = new Label(sp.label());
            tLbl.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #8f99ac;");

            VBox inner = new VBox(7, glyph, tLbl);
            inner.setAlignment(Pos.CENTER);

            StackPane tile = new StackPane(inner);
            tile.setPrefSize(94, 94);
            tile.setMinSize(94, 94);
            tile.setMaxSize(94, 94);
            tile.getStyleClass().add(i == 0 ? "vault-tile-active" : "vault-tile");
            Tooltip.install(tile, new Tooltip(sp.title() + " - " + sp.desc()));

            Rotate rx = new Rotate(0, Rotate.X_AXIS);
            Rotate ry = new Rotate(0, Rotate.Y_AXIS);
            tile.getTransforms().addAll(rx, ry);

            DropShadow restShadow = new DropShadow(14, 0, 5, Color.rgb(0, 0, 0, 0.58));
            DropShadow liftShadow = new DropShadow(22, 0, 10, Color.web(sp.colorHex(), 0.30));
            tile.setEffect(restShadow);

            tile.setOnMouseEntered(e -> {
                if (reelTimeline != null) reelTimeline.pause();
                selectTile.accept(idx);
                tile.setEffect(liftShadow);
                TranslateTransition lift = new TranslateTransition(Duration.millis(180), tile);
                lift.setToY(-5);
                lift.setInterpolator(SPRING_EASE);
                ScaleTransition pop = new ScaleTransition(Duration.millis(180), tile);
                pop.setToX(1.06);
                pop.setToY(1.06);
                pop.setInterpolator(SPRING_EASE);
                RotateTransition kick = new RotateTransition(Duration.millis(280), glyph);
                kick.setToAngle(sp.label().equals("Wallet") || sp.label().equals("Rollback") ? 60 : 8);
                kick.setInterpolator(SPRING_EASE);
                new ParallelTransition(lift, pop, kick).play();
            });
            tile.setOnMouseMoved(e -> {
                double nx = (e.getX() / 94.0 - 0.5) * 2.0;
                double ny = (e.getY() / 94.0 - 0.5) * 2.0;
                ry.setAngle(nx * 14.0);
                rx.setAngle(-ny * 14.0);
            });
            tile.setOnMouseExited(e -> {
                tile.setEffect(restShadow);
                rx.setAngle(0);
                ry.setAngle(0);
                TranslateTransition back = new TranslateTransition(Duration.millis(180), tile);
                back.setToY(0);
                back.setInterpolator(SPRING_EASE);
                ScaleTransition shrink = new ScaleTransition(Duration.millis(180), tile);
                shrink.setToX(1.0);
                shrink.setToY(1.0);
                shrink.setInterpolator(SPRING_EASE);
                RotateTransition reset = new RotateTransition(Duration.millis(220), glyph);
                reset.setToAngle(0);
                reset.setInterpolator(SPRING_EASE);
                new ParallelTransition(back, shrink, reset).play();
                if (reelPlaying[0] && reelTimeline != null) reelTimeline.play();
            });
            tile.setOnMouseClicked(e -> selectTile.accept(idx));

            tiles.add(tile);
            grid.add(tile, i % 3, i / 3);
        }

        StackPane chassis = new StackPane(grid);
        chassis.getStyleClass().add("vault-tray");
        chassis.setPadding(new Insets(18));
        chassis.setMaxWidth(340);

        Rotate isoX = new Rotate(0, Rotate.X_AXIS);
        Rotate isoY = new Rotate(0, Rotate.Y_AXIS);
        chassis.getTransforms().addAll(isoX, isoY);

        Runnable replayWave = () -> {
            for (int i = 0; i < tiles.size(); i++) {
                StackPane tile = tiles.get(i);
                tile.setOpacity(0);
                tile.setScaleX(0.76);
                tile.setScaleY(0.76);
                tile.setTranslateY(22);
                int diag = (i % 3) + (i / 3);
                PauseTransition wait = new PauseTransition(Duration.millis(80 + diag * 80));
                wait.setOnFinished(ev -> {
                    FadeTransition f = new FadeTransition(Duration.millis(320), tile);
                    f.setToValue(1.0);
                    ScaleTransition s = new ScaleTransition(Duration.millis(420), tile);
                    s.setToX(1.0);
                    s.setToY(1.0);
                    s.setInterpolator(SPRING_OVERSHOOT);
                    TranslateTransition tr = new TranslateTransition(Duration.millis(380), tile);
                    tr.setToY(0);
                    tr.setInterpolator(SPRING_OVERSHOOT);
                    new ParallelTransition(f, s, tr).play();
                });
                wait.play();
            }
            selectTile.accept(0);
        };

        Button replayBtn = new Button("Replay Wave");
        replayBtn.getStyleClass().add("vault-flip-btn");
        replayBtn.setOnAction(e -> replayWave.run());
        replayHeroBtn.setOnAction(e -> replayWave.run());

        Button reelBtn = new Button("Pause Reel");
        reelBtn.getStyleClass().add("vault-flip-btn");
        reelBtn.setOnAction(e -> {
            reelPlaying[0] = !reelPlaying[0];
            reelBtn.setText(reelPlaying[0] ? "Pause Reel" : "Play Reel");
            if (reelTimeline != null) {
                if (reelPlaying[0]) reelTimeline.play(); else reelTimeline.pause();
            }
        });

        final boolean[] isIso = {false};
        Button isoBtn = new Button("3D Isometric Tilt");
        isoBtn.getStyleClass().add("vault-flip-btn");
        isoBtn.setOnAction(e -> {
            isIso[0] = !isIso[0];
            double cx = chassis.getWidth() * 0.5;
            double cy = chassis.getHeight() * 0.5;
            isoX.setPivotX(cx); isoX.setPivotY(cy);
            isoY.setPivotX(cx); isoY.setPivotY(cy);
            Timeline t = new Timeline(
                    new KeyFrame(Duration.millis(480),
                            new KeyValue(isoX.angleProperty(), isIso[0] ? 20.0 : 0.0, SPRING_EASE),
                            new KeyValue(isoY.angleProperty(), isIso[0] ? -18.0 : 0.0, SPRING_EASE))
            );
            t.play();
        });

        HBox controls = new HBox(8, replayBtn, reelBtn, isoBtn);
        controls.setAlignment(Pos.CENTER);

        VBox rightCol = new VBox(14, chassis, inspector, controls);
        rightCol.setAlignment(Pos.CENTER);

        HBox heroBody = new HBox(44, leftCol, rightCol);
        heroBody.setAlignment(Pos.CENTER);
        heroBody.setPadding(new Insets(24, 48, 32, 48));
        page.setCenter(heroBody);

        reelTimeline = new Timeline(new KeyFrame(Duration.millis(2400), e -> selectTile.accept(activeIdx[0] + 1)));
        reelTimeline.setCycleCount(Timeline.INDEFINITE);
        page.sceneProperty().addListener((obs, o, n) -> {
            if (n != null) {
                replayWave.run();
                if (reelPlaying[0]) reelTimeline.play();
            } else {
                reelTimeline.stop();
            }
        });

        return page;
    }

    private void enterAuth() {
        if (reelTimeline != null) {
            reelTimeline.stop();
        }
        app.showLoginAnimated();
    }

    private VBox metricBox(String val, String lbl) {
        Label v = new Label(val);
        v.setStyle("-fx-font-family: 'Fraunces', Georgia, serif; -fx-font-size: 20px; -fx-font-weight: bold;");
        Label l = new Label(lbl);
        l.getStyleClass().add("login-subtitle");
        l.setStyle("-fx-font-size: 11.5px;");
        return new VBox(2, v, l);
    }
}
