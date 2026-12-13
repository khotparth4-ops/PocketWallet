package ui;

import javafx.animation.AnimationTimer;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.PauseTransition;
import javafx.animation.RotateTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.TranslateTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.AmbientLight;
import javafx.scene.Group;
import javafx.scene.PerspectiveCamera;
import javafx.scene.PointLight;
import javafx.scene.SceneAntialiasing;
import javafx.scene.SubScene;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.PhongMaterial;
import javafx.scene.shape.Box;
import javafx.scene.shape.Cylinder;
import javafx.scene.shape.SVGPath;
import javafx.scene.transform.Rotate;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;

/**
 * Hardware-accelerated JavaFX 3D Vault Lock SubScene and Jitter "The Vault"
 * 6-tile machined squircle icon matrix with staggered spring-overshoot choreography
 * and real 3D hover tilt physics.
 */
public final class Vault3DShowcase {

    private static final Interpolator SPRING_EASE = Interpolator.SPLINE(0.22, 1.0, 0.36, 1.0);
    private static final Interpolator SPRING_OVERSHOOT = new Interpolator() {
        @Override
        protected double curve(double t) {
            double s = 1.45;
            double u = t - 1.0;
            return 1.0 + u * u * ((s + 1.0) * u + s);
        }
    };

    private Vault3DShowcase() {
    }

    /**
     * Real JavaFX 3D SubScene rendering a machined obsidian-titanium & champagne-gold
     * vault lock wheel with an emerald core jewel, Phong specular lighting, continuous
     * gyroscopic rotation, and interactive pointer-tracked 3D spin.
     */
    public static StackPane build3DVaultDial(double size) {
        Group world = new Group();
        Group dialRig = new Group();

        // Brushed obsidian-titanium outer wheel
        PhongMaterial titaniumMat = new PhongMaterial();
        titaniumMat.setDiffuseColor(Color.web("#1f2430"));
        titaniumMat.setSpecularColor(Color.web("#dfc088"));
        titaniumMat.setSpecularPower(36.0);

        Cylinder outerRing = new Cylinder(30, 8, 40);
        outerRing.setMaterial(titaniumMat);
        outerRing.setRotationAxis(Rotate.X_AXIS);
        outerRing.setRotate(90);

        // Champagne gold inner lock bezel
        PhongMaterial goldMat = new PhongMaterial();
        goldMat.setDiffuseColor(Color.web("#c8a464"));
        goldMat.setSpecularColor(Color.web("#fff5dc"));
        goldMat.setSpecularPower(52.0);

        Cylinder innerBezel = new Cylinder(20, 10, 36);
        innerBezel.setMaterial(goldMat);
        innerBezel.setRotationAxis(Rotate.X_AXIS);
        innerBezel.setRotate(90);

        // 4 machined titanium radial vault spokes
        Group spokes = new Group();
        for (int i = 0; i < 4; i++) {
            Box spoke = new Box(48, 4.5, 11.5);
            spoke.setMaterial(goldMat);
            spoke.setRotate(i * 45.0);
            spokes.getChildren().add(spoke);
        }

        // Emerald vault jewel core (rotated 45 deg diamond)
        PhongMaterial emeraldMat = new PhongMaterial();
        emeraldMat.setDiffuseColor(Color.web("#2ed194"));
        emeraldMat.setSpecularColor(Color.web("#d8fff0"));
        emeraldMat.setSpecularPower(64.0);

        Box coreJewel = new Box(15, 15, 15);
        coreJewel.setMaterial(emeraldMat);
        coreJewel.getTransforms().addAll(
                new Rotate(45, Rotate.X_AXIS),
                new Rotate(45, Rotate.Y_AXIS));

        dialRig.getChildren().addAll(outerRing, innerBezel, spokes, coreJewel);

        Rotate rotX = new Rotate(-16, Rotate.X_AXIS);
        Rotate rotY = new Rotate(18, Rotate.Y_AXIS);
        Rotate rotZ = new Rotate(0, Rotate.Z_AXIS);
        dialRig.getTransforms().addAll(rotX, rotY, rotZ);

        // Dual hardware studio lighting (warm champagne key + emerald rim + soft ambient)
        PointLight keyLight = new PointLight(Color.web("#fff0d4"));
        keyLight.setTranslateX(-90);
        keyLight.setTranslateY(-85);
        keyLight.setTranslateZ(-140);

        PointLight rimLight = new PointLight(Color.web("#4ce6ad"));
        rimLight.setTranslateX(110);
        rimLight.setTranslateY(75);
        rimLight.setTranslateZ(-95);

        AmbientLight ambient = new AmbientLight(Color.web("#3a4254"));
        world.getChildren().addAll(dialRig, keyLight, rimLight, ambient);

        SubScene sub = new SubScene(world, size, size, true, SceneAntialiasing.BALANCED);
        sub.setFill(Color.TRANSPARENT);
        PerspectiveCamera cam = new PerspectiveCamera(true);
        cam.setFieldOfView(34);
        cam.setNearClip(0.1);
        cam.setFarClip(1000.0);
        cam.setTranslateZ(-145);
        sub.setCamera(cam);

        StackPane host = new StackPane(sub);
        host.setPrefSize(size, size);
        host.setMaxSize(size, size);
        host.setStyle("-fx-cursor: hand;");
        Tooltip.install(host, new Tooltip("Interactive 3D Pocket Vault Emblem - hover or click to spin"));

        final double[] targetX = {-16.0};
        final double[] targetY = {18.0};
        final double[] spinBoost = {0.0};
        final boolean[] hovered = {false};

        host.setOnMouseEntered(e -> hovered[0] = true);
        host.setOnMouseMoved(e -> {
            double nx = (e.getX() / Math.max(1.0, size) - 0.5) * 2.0;
            double ny = (e.getY() / Math.max(1.0, size) - 0.5) * 2.0;
            targetY[0] = nx * 34.0;
            targetX[0] = -ny * 28.0;
        });
        host.setOnMouseExited(e -> {
            hovered[0] = false;
            targetX[0] = -16.0;
            targetY[0] = 18.0;
        });
        host.setOnMouseClicked(e -> spinBoost[0] = Math.min(18.0, spinBoost[0] + 9.0));

        AnimationTimer timer = new AnimationTimer() {
            private double curX = -16.0;
            private double curY = 18.0;
            private double angleZ = 0.0;
            private double jewelAngle = 0.0;

            @Override
            public void handle(long now) {
                if (host.getScene() == null) {
                    return;
                }
                double baseSpeed = hovered[0] ? 0.55 : 0.28;
                angleZ = (angleZ + baseSpeed + spinBoost[0]) % 360.0;
                jewelAngle = (jewelAngle - 0.65 - spinBoost[0] * 0.6) % 360.0;
                spinBoost[0] *= 0.94;
                if (spinBoost[0] < 0.02) {
                    spinBoost[0] = 0.0;
                }

                double idleY = hovered[0] ? targetY[0] : Math.sin(now * 1.1e-9) * 18.0;
                curX += (targetX[0] - curX) * 0.12;
                curY += (idleY - curY) * 0.12;

                rotX.setAngle(curX);
                rotY.setAngle(curY);
                rotZ.setAngle(angleZ);
                coreJewel.setRotate(jewelAngle);
            }
        };
        host.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null) {
                timer.start();
            } else {
                timer.stop();
            }
        });
        return host;
    }

    /**
     * Jitter "The Vault" inspired 6-tile machined squircle icon matrix (3x2) inside a recessed tray.
     * Features staggered overshoot wave entrance, 3D hover tilt, glyph animation, and live tagline updates.
     */
    public static StackPane buildVaultIconMatrix(Label taglineLabel) {
        record TileSpec(String title, String caption, String svgPath, String colorHex) {}

        List<TileSpec> specs = List.of(
                new TileSpec("Reserve Vault", "Parent-funded reserve vault with live family balances.",
                        "M4 6h16v12H4z M12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6z", "#dfc088"),
                new TileSpec("Instant Pay", "PIN-authorized payments for shops, UPI, mobile, and bank.",
                        "M7 17L17 7 M9 7h8v8", "#2ed194"),
                new TileSpec("Monthly Caps", "10-note monthly limits for Travel, Food, and Misc.",
                        "M12 3l7 3v5c0 4.5-3 7.8-7 9.5-4-1.7-7-5-7-9.5V6l7-3z", "#5ecbf2"),
                new TileSpec("Savings Jars", "Goal-based savings jars with protected free balance.",
                        "M7 8h10v11a2 2 0 0 1-2 2H9a2 2 0 0 1-2-2V8z M9 5h6v3H9z", "#f5ac58"),
                new TileSpec("Analytics", "Monthly spending donut and spent-vs-cap bar charts.",
                        "M5 19V11 M12 19V5 M19 19V8", "#c5a0f0"),
                new TileSpec("Receipts", "Archival thermal receipts, private notes, and CSV ledger.",
                        "M6 4h12v16l-3-2-3 2-3-2-3 2V4z M9 9h6 M9 13h4", "#c4cbd9")
        );

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        grid.setAlignment(Pos.CENTER);

        List<StackPane> tiles = new ArrayList<>();
        for (int i = 0; i < specs.size(); i++) {
            TileSpec sp = specs.get(i);
            SVGPath glyph = UiWidgets.svgIcon(sp.svgPath(), sp.colorHex());
            glyph.setScaleX(0.95);
            glyph.setScaleY(0.95);

            StackPane tile = new StackPane(glyph);
            tile.setPrefSize(66, 66);
            tile.setMinSize(66, 66);
            tile.setMaxSize(66, 66);
            tile.getStyleClass().add(i == 0 ? "vault-tile-active" : "vault-tile");
            Tooltip.install(tile, new Tooltip(sp.title() + " - " + sp.caption()));

            // 3D tilt transforms on each squircle tile
            Rotate tiltX = new Rotate(0, Rotate.X_AXIS);
            Rotate tiltY = new Rotate(0, Rotate.Y_AXIS);
            tile.getTransforms().addAll(tiltX, tiltY);

            DropShadow restShadow = new DropShadow(12, 0, 4, Color.rgb(0, 0, 0, 0.55));
            DropShadow liftShadow = new DropShadow(20, 0, 9, Color.web(sp.colorHex(), 0.28));
            tile.setEffect(restShadow);

            Runnable activate = () -> {
                for (StackPane other : tiles) {
                    other.getStyleClass().setAll("vault-tile");
                }
                tile.getStyleClass().setAll("vault-tile-active");
                if (taglineLabel != null) {
                    taglineLabel.setText(sp.caption());
                }
            };

            tile.setOnMouseEntered(e -> {
                activate.run();
                tile.setEffect(liftShadow);
                TranslateTransition lift = new TranslateTransition(Duration.millis(180), tile);
                lift.setToY(-5);
                lift.setInterpolator(SPRING_EASE);
                ScaleTransition pop = new ScaleTransition(Duration.millis(180), tile);
                pop.setToX(1.07);
                pop.setToY(1.07);
                pop.setInterpolator(SPRING_EASE);
                RotateTransition glyphKick = new RotateTransition(Duration.millis(260), glyph);
                glyphKick.setToAngle(sp.title().equals("Reserve Vault") ? 45 : 8);
                glyphKick.setInterpolator(SPRING_EASE);
                new ParallelTransition(lift, pop, glyphKick).play();
            });

            tile.setOnMouseMoved(e -> {
                double nx = (e.getX() / 66.0 - 0.5) * 2.0;
                double ny = (e.getY() / 66.0 - 0.5) * 2.0;
                tiltY.setAngle(nx * 14.0);
                tiltX.setAngle(-ny * 14.0);
            });

            tile.setOnMouseExited(e -> {
                tile.setEffect(restShadow);
                tiltX.setAngle(0);
                tiltY.setAngle(0);
                TranslateTransition back = new TranslateTransition(Duration.millis(180), tile);
                back.setToY(0);
                back.setInterpolator(SPRING_EASE);
                ScaleTransition shrink = new ScaleTransition(Duration.millis(180), tile);
                shrink.setToX(1.0);
                shrink.setToY(1.0);
                shrink.setInterpolator(SPRING_EASE);
                RotateTransition glyphReset = new RotateTransition(Duration.millis(220), glyph);
                glyphReset.setToAngle(0);
                glyphReset.setInterpolator(SPRING_EASE);
                new ParallelTransition(back, shrink, glyphReset).play();
            });

            tile.setOnMousePressed(e -> {
                tile.setScaleX(0.94);
                tile.setScaleY(0.94);
            });
            tile.setOnMouseReleased(e -> {
                tile.setScaleX(1.05);
                tile.setScaleY(1.05);
            });
            tile.setOnMouseClicked(e -> activate.run());

            // Diagonal staggered Vault wave pop-in
            tile.setOpacity(0);
            tile.setScaleX(0.80);
            tile.setScaleY(0.80);
            tile.setTranslateY(16);
            int delayMs = 90 + (i % 3 + i / 3) * 75 + i * 25;
            PauseTransition wait = new PauseTransition(Duration.millis(delayMs));
            wait.setOnFinished(ev -> {
                FadeTransition f = new FadeTransition(Duration.millis(320), tile);
                f.setToValue(1.0);
                ScaleTransition s = new ScaleTransition(Duration.millis(380), tile);
                s.setToX(1.0);
                s.setToY(1.0);
                s.setInterpolator(SPRING_OVERSHOOT);
                TranslateTransition tr = new TranslateTransition(Duration.millis(360), tile);
                tr.setToY(0);
                tr.setInterpolator(SPRING_OVERSHOOT);
                new ParallelTransition(f, s, tr).play();
            });
            wait.play();

            tiles.add(tile);
            grid.add(tile, i % 3, i / 3);
        }

        StackPane tray = new StackPane(grid);
        tray.getStyleClass().add("vault-tray");
        tray.setPadding(new Insets(16));
        tray.setMaxWidth(264);
        return tray;
    }
}
