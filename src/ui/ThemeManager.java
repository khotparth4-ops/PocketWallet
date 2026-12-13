package ui;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.net.URL;
import javafx.animation.FadeTransition;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.DialogPane;
import javafx.scene.layout.Region;
import javafx.scene.text.Font;
import javafx.util.Duration;

/**
 * Loads bundled Fraunces, Inter & JetBrains Mono fonts and manages
 * Obsidian Vault (default Dark) and Brushed Platinum (Light) stylesheet modes.
 */
public final class ThemeManager {

    private static boolean darkMode = true;
    private static boolean fontsLoaded = false;

    private ThemeManager() {
    }

    public static boolean isDark() {
        return darkMode;
    }

    public static void toggle(Scene scene) {
        darkMode = !darkMode;
        if (scene != null) {
            Parent root = scene.getRoot();
            syncDarkClass(root);
            if (root != null) {
                root.setOpacity(0.88);
                FadeTransition fade = new FadeTransition(Duration.millis(180), root);
                fade.setFromValue(0.88);
                fade.setToValue(1.0);
                fade.play();
            }
        }
    }

    public static void apply(Scene scene) {
        ensureFontsLoaded();
        String url = resolveStylesheetUrl();
        if (url != null && !scene.getStylesheets().contains(url)) {
            scene.getStylesheets().add(url);
        }
        syncDarkClass(scene.getRoot());
    }

    public static void apply(DialogPane pane) {
        ensureFontsLoaded();
        String url = resolveStylesheetUrl();
        if (url != null && !pane.getStylesheets().contains(url)) {
            pane.getStylesheets().add(url);
        }
        syncDarkClass(pane);
        pane.setMinHeight(Region.USE_PREF_SIZE);
    }

    private static void ensureFontsLoaded() {
        if (fontsLoaded) {
            return;
        }
        fontsLoaded = true;
        String[] files = {
            "Fraunces-Bold.ttf",
            "Inter-Regular.ttf",
            "Inter-SemiBold.ttf",
            "Inter-Bold.ttf",
            "JetBrainsMono-Regular.ttf",
            "JetBrainsMono-Bold.ttf"
        };
        for (String name : files) {
            loadFontFile(name);
        }
    }

    private static void loadFontFile(String fileName) {
        try (InputStream cp = PocketWalletApp.class.getResourceAsStream("/ui/fonts/" + fileName)) {
            if (cp != null) {
                Font.loadFont(cp, 14);
                return;
            }
        } catch (Exception ignored) {
        }
        File fallback = new File("src/ui/fonts/" + fileName);
        if (fallback.exists()) {
            try (InputStream fs = new FileInputStream(fallback)) {
                Font.loadFont(fs, 14);
            } catch (Exception ignored) {
            }
        }
    }

    public static void syncDarkClass(Parent root) {
        if (root == null) {
            return;
        }
        if (darkMode) {
            if (!root.getStyleClass().contains("dark")) {
                root.getStyleClass().add("dark");
            }
        } else {
            root.getStyleClass().remove("dark");
        }
    }

    private static String resolveStylesheetUrl() {
        URL cssUrl = PocketWalletApp.class.getResource("/ui/style.css");
        if (cssUrl != null) {
            return cssUrl.toExternalForm();
        }
        File fallback = new File("src/ui/style.css");
        return fallback.exists() ? fallback.toURI().toString() : null;
    }
}
