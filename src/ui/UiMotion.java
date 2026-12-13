package ui;

import java.util.function.Function;
import javafx.animation.FadeTransition;
import javafx.animation.FillTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ParallelTransition;
import javafx.animation.PauseTransition;
import javafx.animation.RotateTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.util.Duration;
import util.MoneyUtil;

/**
 * Shared micro-interactions and chart/card motion helpers for PocketWallet.
 * Keeps animations smooth, restrained, and reusable across Parent, Student, and Login views.
 */
public final class UiMotion {

    private static final Interpolator SPRING_EASE = Interpolator.SPLINE(0.22, 1.0, 0.36, 1.0);
    private static final Interpolator OVERSHOOT = new Interpolator() {
        @Override
        protected double curve(double t) {
            double s = 1.35;
            double u = t - 1.0;
            return 1.0 + u * u * ((s + 1.0) * u + s);
        }
    };

    private UiMotion() {
    }

    /** Animated celestial sliding pill toggle switch with spin + overshoot spring for Light / Dark theme. */
    public static StackPane themeToggleSwitch() {
        boolean initialDark = ThemeManager.isDark();

        Rectangle track = new Rectangle(60, 30);
        track.setArcWidth(30);
        track.setArcHeight(30);
        track.setFill(Color.web(initialDark ? "#25344f" : "#efe7d9"));
        track.setStroke(Color.web(initialDark ? "#d5b893" : "#d8ccb8"));
        track.setStrokeWidth(1.2);

        // Subtle star dot visible when in night mode; warm sand dot in light mode
        Circle skyDot = new Circle(2.0, Color.web(initialDark ? "#d5b893" : "#c89b62"));
        skyDot.setOpacity(initialDark ? 0.9 : 0.45);
        skyDot.setTranslateX(initialDark ? -14 : 15);

        Circle knob = new Circle(11, Color.web(initialDark ? "#d5b893" : "#ffffff"));
        knob.setEffect(new DropShadow(6, 0, 2, Color.rgb(0, 0, 0, 0.22)));
        knob.setTranslateX(initialDark ? 14 : -14);

        Label knobGlyph = new Label(initialDark ? "\u263E" : "\u2600");
        knobGlyph.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: "
                + (initialDark ? "#25344f" : "#c87d20") + ";");
        knobGlyph.setTranslateX(initialDark ? 14 : -14);

        StackPane pill = new StackPane(track, skyDot, knob, knobGlyph);
        pill.setPrefSize(60, 30);
        pill.setMaxSize(60, 30);
        pill.setAlignment(Pos.CENTER);
        pill.setStyle("-fx-cursor: hand;");
        Tooltip.install(pill, new Tooltip("Switch Light / Dark theme"));

        pill.setOnMouseEntered(e -> {
            ScaleTransition hover = new ScaleTransition(Duration.millis(140), pill);
            hover.setToX(1.06);
            hover.setToY(1.06);
            hover.setInterpolator(SPRING_EASE);
            hover.play();
        });
        pill.setOnMouseExited(e -> {
            ScaleTransition out = new ScaleTransition(Duration.millis(140), pill);
            out.setToX(1.0);
            out.setToY(1.0);
            out.setInterpolator(SPRING_EASE);
            out.play();
        });

        pill.setOnMouseClicked(e -> {
            ThemeManager.toggle(pill.getScene());
            boolean isDark = ThemeManager.isDark();

            TranslateTransition slideKnob = new TranslateTransition(Duration.millis(280), knob);
            slideKnob.setToX(isDark ? 14 : -14);
            slideKnob.setInterpolator(OVERSHOOT);

            TranslateTransition slideGlyph = new TranslateTransition(Duration.millis(280), knobGlyph);
            slideGlyph.setToX(isDark ? 14 : -14);
            slideGlyph.setInterpolator(OVERSHOOT);

            RotateTransition spinGlyph = new RotateTransition(Duration.millis(320), knobGlyph);
            spinGlyph.setByAngle(isDark ? 360 : -360);
            spinGlyph.setInterpolator(SPRING_EASE);

            ScaleTransition popKnob = new ScaleTransition(Duration.millis(140), knob);
            popKnob.setToX(1.16);
            popKnob.setToY(1.16);
            popKnob.setAutoReverse(true);
            popKnob.setCycleCount(2);

            TranslateTransition dotSlide = new TranslateTransition(Duration.millis(240), skyDot);
            dotSlide.setToX(isDark ? -14 : 15);
            dotSlide.setInterpolator(SPRING_EASE);

            FillTransition trackFill = new FillTransition(Duration.millis(240), track,
                    (Color) track.getFill(), Color.web(isDark ? "#25344f" : "#efe7d9"));

            FillTransition knobFill = new FillTransition(Duration.millis(240), knob,
                    (Color) knob.getFill(), Color.web(isDark ? "#d5b893" : "#ffffff"));

            track.setStroke(Color.web(isDark ? "#d5b893" : "#d8ccb8"));
            skyDot.setFill(Color.web(isDark ? "#d5b893" : "#c89b62"));
            skyDot.setOpacity(isDark ? 0.9 : 0.45);
            knobGlyph.setText(isDark ? "\u263E" : "\u2600");
            knobGlyph.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: "
                    + (isDark ? "#25344f" : "#c87d20") + ";");

            new ParallelTransition(slideKnob, slideGlyph, spinGlyph, popKnob, dotSlide, trackFill, knobFill).play();
        });

        pill.setOnMousePressed(e -> {
            pill.setScaleX(0.94);
            pill.setScaleY(0.94);
        });
        pill.setOnMouseReleased(e -> {
            pill.setScaleX(1.0);
            pill.setScaleY(1.0);
        });

        return pill;
    }

    /** Animated notification bell button with ding-dong ring wiggle & pulsing unread counter badge. */
    public static Button notificationBellButton(int unread, Runnable onClick) {
        SVGPath bell = UiWidgets.svgIcon(
                "M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9 M13.73 21a2 2 0 0 1-3.46 0",
                unread > 0 ? "#632024" : "#617891");
        bell.setScaleX(0.76);
        bell.setScaleY(0.76);

        HBox content = new HBox(6, bell);
        content.setAlignment(Pos.CENTER);

        Label badge = null;
        if (unread > 0) {
            badge = new Label(String.valueOf(unread));
            badge.setStyle(
                    "-fx-background-color: #632024; -fx-text-fill: #faf7f2; "
                            + "-fx-font-size: 10.5px; -fx-font-weight: bold; "
                            + "-fx-padding: 1 6 1 6; -fx-background-radius: 999px;");
            content.getChildren().add(badge);
        }

        Button btn = new Button();
        btn.setGraphic(content);
        btn.getStyleClass().add("icon-btn");
        btn.setPrefHeight(34);
        btn.setStyle("-fx-background-radius: 999px; -fx-border-radius: 999px; -fx-padding: 4 11 4 11;");
        Tooltip.install(btn, new Tooltip(unread > 0 ? unread + " unread notifications" : "Notifications"));

        Runnable ringBell = () -> {
            Timeline swing = new Timeline(
                    new KeyFrame(Duration.ZERO, new KeyValue(bell.rotateProperty(), 0)),
                    new KeyFrame(Duration.millis(70), new KeyValue(bell.rotateProperty(), -16, SPRING_EASE)),
                    new KeyFrame(Duration.millis(150), new KeyValue(bell.rotateProperty(), 15, SPRING_EASE)),
                    new KeyFrame(Duration.millis(230), new KeyValue(bell.rotateProperty(), -10, SPRING_EASE)),
                    new KeyFrame(Duration.millis(300), new KeyValue(bell.rotateProperty(), 6, SPRING_EASE)),
                    new KeyFrame(Duration.millis(360), new KeyValue(bell.rotateProperty(), 0, SPRING_EASE))
            );
            swing.playFromStart();
        };

        if (badge != null) {
            final Label finalBadge = badge;
            ScaleTransition pulse = new ScaleTransition(Duration.millis(900), finalBadge);
            pulse.setFromX(1.0);
            pulse.setFromY(1.0);
            pulse.setToX(1.13);
            pulse.setToY(1.13);
            pulse.setAutoReverse(true);
            pulse.setCycleCount(4);
            pulse.play();

            PauseTransition initialRing = new PauseTransition(Duration.millis(280));
            initialRing.setOnFinished(ev -> ringBell.run());
            initialRing.play();
        }

        btn.setOnMouseEntered(e -> {
            ScaleTransition st = new ScaleTransition(Duration.millis(130), btn);
            st.setToX(1.05);
            st.setToY(1.05);
            st.play();
            ringBell.run();
        });
        btn.setOnMouseExited(e -> {
            ScaleTransition st = new ScaleTransition(Duration.millis(130), btn);
            st.setToX(1.0);
            st.setToY(1.0);
            st.play();
        });
        addPressBounce(btn);
        btn.setOnAction(e -> onClick.run());
        return btn;
    }

    /** Jitter-inspired expandable search pill with spring overshoot, icon spin, action chips & shake on miss. */
    public static HBox animatedSearchBar(String idlePrompt, String focusedPrompt, Function<String, Boolean> onSearch) {
        double restW = 188.0;
        double activeW = 308.0;

        SVGPath searchIcon = UiWidgets.svgIcon(
                "M21 21l-4.35-4.35M11 19a8 8 0 1 0 0-16 8 8 0 0 0 0 16z",
                "#617891");
        searchIcon.setScaleX(0.75);
        searchIcon.setScaleY(0.75);

        TextField input = new TextField();
        input.setPromptText(idlePrompt);
        input.setStyle(
                "-fx-background-color: transparent; -fx-border-color: transparent; "
                        + "-fx-padding: 0 2 0 2; -fx-min-height: 24px; -fx-pref-height: 24px;");
        HBox.setHgrow(input, Priority.ALWAYS);

        Button clearBtn = new Button("\u00D7");
        clearBtn.setStyle(
                "-fx-background-color: transparent; -fx-text-fill: #617891; "
                        + "-fx-font-size: 13px; -fx-font-weight: bold; -fx-padding: 1 5 1 5; -fx-cursor: hand;");
        clearBtn.setVisible(false);
        clearBtn.setManaged(false);

        Button goBtn = new Button("\u2192");
        goBtn.setStyle(
                "-fx-background-color: #25344f; -fx-text-fill: #d5b893; "
                        + "-fx-background-radius: 999px; -fx-font-size: 11px; -fx-font-weight: bold; "
                        + "-fx-padding: 2 8 2 8; -fx-cursor: hand;");
        goBtn.setVisible(false);
        goBtn.setManaged(false);
        addPressBounce(goBtn);

        HBox pill = new HBox(7, searchIcon, input, clearBtn, goBtn);
        pill.setAlignment(Pos.CENTER_LEFT);
        pill.setPrefWidth(restW);
        pill.setMinWidth(restW);
        pill.setMaxWidth(activeW);
        pill.setPrefHeight(36);
        pill.setMinHeight(36);
        pill.setMaxHeight(36);
        pill.setPadding(new Insets(0, 10, 0, 12));
        pill.getStyleClass().add("card");
        pill.setStyle("-fx-background-radius: 999px; -fx-border-radius: 999px; -fx-cursor: text;");

        Timeline[] widthAnim = new Timeline[1];
        boolean[] lastExpanded = {false};
        Runnable syncVisualState = () -> {
            boolean focused = input.isFocused();
            boolean hasText = input.getText() != null && !input.getText().isBlank();
            boolean expanded = focused || hasText;

            double targetW = expanded ? activeW : restW;
            if (widthAnim[0] != null) {
                widthAnim[0].stop();
            }
            widthAnim[0] = new Timeline(
                    new KeyFrame(Duration.millis(290),
                            new KeyValue(pill.prefWidthProperty(), targetW, OVERSHOOT),
                            new KeyValue(pill.minWidthProperty(), targetW, OVERSHOOT))
            );
            widthAnim[0].play();

            if (expanded != lastExpanded[0]) {
                lastExpanded[0] = expanded;
                RotateTransition rot = new RotateTransition(Duration.millis(320), searchIcon);
                rot.setToAngle(expanded ? -14 : 0);
                rot.setInterpolator(OVERSHOOT);
                ScaleTransition sc = new ScaleTransition(Duration.millis(260), searchIcon);
                sc.setToX(expanded ? 0.88 : 0.75);
                sc.setToY(expanded ? 0.88 : 0.75);
                sc.setInterpolator(OVERSHOOT);
                new ParallelTransition(rot, sc).play();
            }

            searchIcon.setStroke(Color.web(expanded ? (ThemeManager.isDark() ? "#d5b893" : "#632024") : "#617891"));
            input.setPromptText(expanded ? focusedPrompt : idlePrompt);

            if (focused) {
                String borderHex = ThemeManager.isDark() ? "#d5b893" : "#632024";
                pill.setStyle("-fx-background-radius: 999px; -fx-border-radius: 999px; "
                        + "-fx-border-color: " + borderHex + "; -fx-border-width: 1.5px; -fx-cursor: text;");
                pill.setEffect(new DropShadow(12, 0, 2,
                        ThemeManager.isDark() ? Color.rgb(213, 184, 147, 0.28) : Color.rgb(99, 32, 36, 0.22)));
            } else {
                pill.setStyle("-fx-background-radius: 999px; -fx-border-radius: 999px; -fx-cursor: text;");
                pill.setEffect(null);
            }

            if (hasText && !goBtn.isVisible()) {
                goBtn.setScaleX(0.5);
                goBtn.setScaleY(0.5);
                ScaleTransition popGo = new ScaleTransition(Duration.millis(180), goBtn);
                popGo.setToX(1.0);
                popGo.setToY(1.0);
                popGo.setInterpolator(OVERSHOOT);
                popGo.play();
            }
            clearBtn.setVisible(hasText);
            clearBtn.setManaged(hasText);
            goBtn.setVisible(hasText);
            goBtn.setManaged(hasText);
        };

        Runnable submit = () -> {
            String query = input.getText();
            if (onSearch.apply(query)) {
                input.clear();
            } else {
                shakeNode(pill);
            }
        };

        input.focusedProperty().addListener((obs, o, n) -> syncVisualState.run());
        input.textProperty().addListener((obs, o, n) -> syncVisualState.run());
        input.setOnAction(e -> submit.run());
        goBtn.setOnAction(e -> submit.run());
        clearBtn.setOnAction(e -> {
            input.clear();
            input.requestFocus();
        });
        pill.setOnMouseClicked(e -> input.requestFocus());
        pill.setOnMouseEntered(e -> {
            if (!input.isFocused() && (input.getText() == null || input.getText().isBlank())) {
                ScaleTransition lift = new ScaleTransition(Duration.millis(150), pill);
                lift.setToX(1.02);
                lift.setToY(1.02);
                lift.setInterpolator(SPRING_EASE);
                lift.play();
                pill.setEffect(new DropShadow(8, 0, 2, Color.rgb(0, 0, 0, 0.10)));
            }
        });
        pill.setOnMouseExited(e -> {
            ScaleTransition settle = new ScaleTransition(Duration.millis(150), pill);
            settle.setToX(1.0);
            settle.setToY(1.0);
            settle.setInterpolator(SPRING_EASE);
            settle.play();
            if (!input.isFocused()) {
                pill.setEffect(null);
            }
        });

        return pill;
    }

    /** Tactile horizontal micro-shake feedback on invalid search or validation error. */
    public static void shakeNode(Node node) {
        Timeline shake = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(node.translateXProperty(), 0)),
                new KeyFrame(Duration.millis(55), new KeyValue(node.translateXProperty(), -7)),
                new KeyFrame(Duration.millis(115), new KeyValue(node.translateXProperty(), 7)),
                new KeyFrame(Duration.millis(170), new KeyValue(node.translateXProperty(), -5)),
                new KeyFrame(Duration.millis(220), new KeyValue(node.translateXProperty(), 4)),
                new KeyFrame(Duration.millis(270), new KeyValue(node.translateXProperty(), 0))
        );
        shake.play();
    }

    /** Overload without legend row cross-highlighting. */
    public static void enhancePieChart(PieChart chart, Label hoverReadout, String defaultHint) {
        enhancePieChart(chart, hoverReadout, defaultHint, null);
    }

    /** Makes PieChart slices expand radially outward on hover with live percentage, click focus, and legend hover sync. */
    public static void enhancePieChart(PieChart chart, Label hoverReadout, String defaultHint, HBox legendRow) {
        if (hoverReadout != null) {
            hoverReadout.setText(defaultHint);
        }
        double total = 0;
        for (PieChart.Data d : chart.getData()) {
            total += Math.max(0, d.getPieValue());
        }
        final double sumTotal = total;

        double running = 0;
        for (PieChart.Data slice : chart.getData()) {
            double val = Math.max(0, slice.getPieValue());
            double midRatio = sumTotal <= 0 ? 0.0 : (running + val / 2.0) / sumTotal;
            running += val;

            Runnable attach = () -> bindSliceHover(chart, slice, midRatio, sumTotal, hoverReadout, defaultHint);
            if (slice.getNode() != null) {
                attach.run();
            }
            slice.nodeProperty().addListener((obs, oldNode, newNode) -> {
                if (newNode != null) {
                    attach.run();
                }
            });
        }

        if (legendRow != null) {
            for (Node legendItem : legendRow.getChildren()) {
                legendItem.setStyle("-fx-cursor: hand;");
                legendItem.setOnMouseEntered(e -> {
                    PieChart.Data match = findMatchingSlice(chart, legendItem);
                    if (match != null && match.getNode() != null && match.getNode().getOnMouseEntered() != null) {
                        match.getNode().getOnMouseEntered().handle(e);
                    }
                    ScaleTransition st = new ScaleTransition(Duration.millis(120), legendItem);
                    st.setToX(1.06);
                    st.setToY(1.06);
                    st.play();
                });
                legendItem.setOnMouseExited(e -> {
                    PieChart.Data match = findMatchingSlice(chart, legendItem);
                    if (match != null && match.getNode() != null && match.getNode().getOnMouseExited() != null) {
                        match.getNode().getOnMouseExited().handle(e);
                    }
                    ScaleTransition st = new ScaleTransition(Duration.millis(120), legendItem);
                    st.setToX(1.0);
                    st.setToY(1.0);
                    st.play();
                });
            }
        }
    }

    private static PieChart.Data findMatchingSlice(PieChart chart, Node legendItem) {
        if (!(legendItem instanceof HBox box)) {
            return null;
        }
        for (Node child : box.getChildren()) {
            if (child instanceof Label lbl) {
                String txt = lbl.getText().toLowerCase();
                for (PieChart.Data d : chart.getData()) {
                    if (txt.startsWith(d.getName().toLowerCase())) {
                        return d;
                    }
                }
            }
        }
        return null;
    }

    private static void bindSliceHover(PieChart chart, PieChart.Data slice, double midRatio,
                                       double sumTotal, Label hoverReadout, String defaultHint) {
        Node node = slice.getNode();
        if (node == null) {
            return;
        }
        double angleDeg = chart.isClockwise()
                ? chart.getStartAngle() - midRatio * 360.0
                : chart.getStartAngle() + midRatio * 360.0;
        double rad = Math.toRadians(angleDeg);
        double dx = Math.cos(rad) * 9.0;
        double dy = -Math.sin(rad) * 9.0;

        node.setStyle("-fx-cursor: hand;");
        long paise = Math.round(slice.getPieValue() * 100.0);
        int pct = sumTotal <= 0 ? 0 : (int) Math.round((slice.getPieValue() / sumTotal) * 100.0);
        boolean isEmpty = "No Spending Yet".equals(slice.getName());

        node.setOnMouseEntered(e -> {
            node.setViewOrder(-1);
            node.setEffect(new DropShadow(12, 0, 4, Color.rgb(0, 0, 0, 0.24)));
            for (PieChart.Data other : chart.getData()) {
                Node oNode = other.getNode();
                if (oNode != null && oNode != node) {
                    FadeTransition dim = new FadeTransition(Duration.millis(150), oNode);
                    dim.setToValue(0.55);
                    dim.play();
                }
            }
            FadeTransition full = new FadeTransition(Duration.millis(150), node);
            full.setToValue(1.0);

            TranslateTransition pull = new TranslateTransition(Duration.millis(180), node);
            pull.setToX(isEmpty ? 0 : dx);
            pull.setToY(isEmpty ? 0 : dy);
            pull.setInterpolator(SPRING_EASE);

            ScaleTransition grow = new ScaleTransition(Duration.millis(180), node);
            grow.setToX(1.09);
            grow.setToY(1.09);
            grow.setInterpolator(SPRING_EASE);

            new ParallelTransition(full, pull, grow).play();

            if (hoverReadout != null) {
                hoverReadout.setText(isEmpty
                        ? "No spending recorded yet"
                        : slice.getName() + "  \u2022  " + MoneyUtil.format(paise) + "  (" + pct + "%)");
            }
        });

        node.setOnMouseExited(e -> {
            node.setViewOrder(0);
            node.setEffect(null);
            for (PieChart.Data other : chart.getData()) {
                Node oNode = other.getNode();
                if (oNode != null && oNode != node) {
                    FadeTransition restore = new FadeTransition(Duration.millis(160), oNode);
                    restore.setToValue(1.0);
                    restore.play();
                }
            }

            TranslateTransition back = new TranslateTransition(Duration.millis(180), node);
            back.setToX(0);
            back.setToY(0);
            back.setInterpolator(SPRING_EASE);

            ScaleTransition shrink = new ScaleTransition(Duration.millis(180), node);
            shrink.setToX(1.0);
            shrink.setToY(1.0);
            shrink.setInterpolator(SPRING_EASE);

            new ParallelTransition(back, shrink).play();

            if (hoverReadout != null) {
                hoverReadout.setText(defaultHint);
            }
        });
    }

    /** Adds smooth hover lift and rupee tooltip to BarChart columns. */
    public static void enhanceBarChart(BarChart<String, Number> chart, String... seriesNames) {
        for (int sIdx = 0; sIdx < chart.getData().size(); sIdx++) {
            XYChart.Series<String, Number> series = chart.getData().get(sIdx);
            String seriesLabel = sIdx < seriesNames.length ? seriesNames[sIdx] : "Amount";
            for (XYChart.Data<String, Number> d : series.getData()) {
                Runnable attach = () -> {
                    Node bar = d.getNode();
                    if (bar == null) {
                        return;
                    }
                    long paise = Math.round(d.getYValue().doubleValue() * 100.0);
                    Tooltip.install(bar, new Tooltip(d.getXValue() + " (" + seriesLabel + "): " + MoneyUtil.format(paise)));
                    bar.setStyle("-fx-cursor: hand;");
                    bar.setOnMouseEntered(ev -> {
                        ScaleTransition st = new ScaleTransition(Duration.millis(140), bar);
                        st.setToX(1.06);
                        st.setToY(1.03);
                        st.setInterpolator(SPRING_EASE);
                        st.play();
                        bar.setEffect(new DropShadow(8, 0, 2, Color.rgb(0, 0, 0, 0.22)));
                    });
                    bar.setOnMouseExited(ev -> {
                        ScaleTransition st = new ScaleTransition(Duration.millis(140), bar);
                        st.setToX(1.0);
                        st.setToY(1.0);
                        st.setInterpolator(SPRING_EASE);
                        st.play();
                        bar.setEffect(null);
                    });
                };
                if (d.getNode() != null) {
                    attach.run();
                }
                d.nodeProperty().addListener((obs, o, n) -> {
                    if (n != null) {
                        attach.run();
                    }
                });
            }
        }
    }

    /** Smoothly fills a ProgressBar from 0 to target ratio. */
    public static void animateProgressBar(ProgressBar bar, double targetProgress) {
        double clamped = Math.max(0.0, Math.min(1.0, targetProgress));
        bar.setProgress(0.0);
        Timeline t = new Timeline(
                new KeyFrame(Duration.millis(80), new KeyValue(bar.progressProperty(), 0.0)),
                new KeyFrame(Duration.millis(680), new KeyValue(bar.progressProperty(), clamped, SPRING_EASE))
        );
        t.play();
    }

    /** Counts a monetary label smoothly from ₹0.00 up to targetPaise. */
    public static void animateMoneyCountUp(Label label, long targetPaise, String suffix) {
        String tail = suffix == null ? "" : suffix;
        if (targetPaise <= 0) {
            label.setText(MoneyUtil.format(targetPaise) + tail);
            return;
        }
        DoubleProperty val = new SimpleDoubleProperty(0);
        val.addListener((obs, o, n) -> label.setText(MoneyUtil.format(Math.round(n.doubleValue())) + tail));
        Timeline tl = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(val, 0.0)),
                new KeyFrame(Duration.millis(540), new KeyValue(val, (double) targetPaise, SPRING_EASE))
        );
        tl.play();
    }

    /** Subtle lift on card hover (pair with CSS border/shadow transitions). */
    public static void addCardHover(Node card) {
        card.setOnMouseEntered(e -> {
            TranslateTransition up = new TranslateTransition(Duration.millis(160), card);
            up.setToY(-2.5);
            up.setInterpolator(SPRING_EASE);
            ScaleTransition grow = new ScaleTransition(Duration.millis(160), card);
            grow.setToX(1.012);
            grow.setToY(1.012);
            grow.setInterpolator(SPRING_EASE);
            new ParallelTransition(up, grow).play();
        });
        card.setOnMouseExited(e -> {
            TranslateTransition down = new TranslateTransition(Duration.millis(160), card);
            down.setToY(0.0);
            down.setInterpolator(SPRING_EASE);
            ScaleTransition shrink = new ScaleTransition(Duration.millis(160), card);
            shrink.setToX(1.0);
            shrink.setToY(1.0);
            shrink.setInterpolator(SPRING_EASE);
            new ParallelTransition(down, shrink).play();
        });
    }

    /** Tactile hover pop for nested Bento tiles (e.g., child limit or category cards). */
    public static void addTileHover(Node tile, Node meter) {
        tile.setOnMouseEntered(e -> {
            TranslateTransition up = new TranslateTransition(Duration.millis(150), tile);
            up.setToY(-1.5);
            up.setInterpolator(SPRING_EASE);
            up.play();
            if (meter != null) {
                ScaleTransition barPop = new ScaleTransition(Duration.millis(150), meter);
                barPop.setToY(1.25);
                barPop.setInterpolator(SPRING_EASE);
                barPop.play();
            }
        });
        tile.setOnMouseExited(e -> {
            TranslateTransition down = new TranslateTransition(Duration.millis(150), tile);
            down.setToY(0.0);
            down.setInterpolator(SPRING_EASE);
            down.play();
            if (meter != null) {
                ScaleTransition barReset = new ScaleTransition(Duration.millis(150), meter);
                barReset.setToY(1.0);
                barReset.setInterpolator(SPRING_EASE);
                barReset.play();
            }
        });
    }

    /** Smooth horizontal glide and cue reveal on clickable activity rows. */
    public static void addRowHover(Node row, Node cue) {
        if (cue != null) {
            cue.setOpacity(0.0);
        }
        row.setOnMouseEntered(e -> {
            TranslateTransition slide = new TranslateTransition(Duration.millis(140), row);
            slide.setToX(4.0);
            slide.setInterpolator(SPRING_EASE);
            slide.play();
            if (cue != null) {
                FadeTransition ft = new FadeTransition(Duration.millis(140), cue);
                ft.setToValue(1.0);
                ft.play();
            }
        });
        row.setOnMouseExited(e -> {
            TranslateTransition back = new TranslateTransition(Duration.millis(140), row);
            back.setToX(0.0);
            back.setInterpolator(SPRING_EASE);
            back.play();
            if (cue != null) {
                FadeTransition ft = new FadeTransition(Duration.millis(140), cue);
                ft.setToValue(0.0);
                ft.play();
            }
        });
    }

    /** Tactile micro-bounce on primary action button clicks. */
    public static void addPressBounce(Button btn) {
        btn.setOnMousePressed(e -> {
            btn.setScaleX(0.96);
            btn.setScaleY(0.96);
        });
        btn.setOnMouseReleased(e -> {
            ScaleTransition st = new ScaleTransition(Duration.millis(120), btn);
            st.setToX(1.0);
            st.setToY(1.0);
            st.setInterpolator(SPRING_EASE);
            st.play();
        });
    }

    /** Gentle horizontal nudge when hovering sidebar navigation buttons. */
    public static void addNavHover(Button btn) {
        btn.setOnMouseEntered(e -> {
            TranslateTransition tt = new TranslateTransition(Duration.millis(140), btn);
            tt.setToX(4.0);
            tt.setInterpolator(SPRING_EASE);
            tt.play();
        });
        btn.setOnMouseExited(e -> {
            TranslateTransition tt = new TranslateTransition(Duration.millis(140), btn);
            tt.setToX(0.0);
            tt.setInterpolator(SPRING_EASE);
            tt.play();
        });
    }

    /** Quick scale pop feedback on target fields when filled by shortcut chips. */
    public static void pulseNode(Node node) {
        ScaleTransition up = new ScaleTransition(Duration.millis(95), node);
        up.setToX(1.03);
        up.setToY(1.03);
        up.setOnFinished(e -> {
            ScaleTransition down = new ScaleTransition(Duration.millis(110), node);
            down.setToX(1.0);
            down.setToY(1.0);
            down.play();
        });
        up.play();
    }

    /** Staggers children vertically with crisp ease-out slide + fade when switching views. */
    public static void staggerChildrenIn(Pane container) {
        for (int i = 0; i < container.getChildren().size(); i++) {
            Node child = container.getChildren().get(i);
            child.setOpacity(0);
            child.setTranslateY(10);

            FadeTransition fade = new FadeTransition(Duration.millis(240), child);
            fade.setFromValue(0);
            fade.setToValue(1);

            TranslateTransition slide = new TranslateTransition(Duration.millis(260), child);
            slide.setFromY(10);
            slide.setToY(0);
            slide.setInterpolator(SPRING_EASE);

            ParallelTransition anim = new ParallelTransition(fade, slide);
            anim.setDelay(Duration.millis(i * 40.0));
            anim.play();
        }
    }
}
