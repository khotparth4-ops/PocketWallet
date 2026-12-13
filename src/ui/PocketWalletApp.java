package ui;

import exception.WalletException;
import java.io.IOException;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.TranslateTransition;
import javafx.application.Application;
import javafx.scene.Parent;
import javafx.scene.PerspectiveCamera;
import javafx.scene.Scene;
import javafx.scene.SceneAntialiasing;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.util.Duration;
import model.Student;
import model.User;
import service.DataStore;
import service.DemoDataLoader;
import service.PersistenceService;

/**
 * Main JavaFX Application window manager.
 * Uses a single StackPane host so the non-blocking ToastBanner and Light/Dark ThemeManager
 * work seamlessly across login, parent, and student screens.
 */
public class PocketWalletApp extends Application {

    private Stage primaryStage;
    private final StackPane shellHost = new StackPane();
    private final ToastBanner toast = new ToastBanner();
    private AppContext context;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        this.primaryStage = stage;
        PersistenceService persistence = new PersistenceService(PersistenceService.DEFAULT_SAVE_FILE);

        try {
            if (!persistence.lockForThisProgram()) {
                AlertHelper.showError(
                        "PocketWallet Already Running",
                        "Another copy of PocketWallet (desktop or console) is already open.\n"
                                + "Close it first so both copies do not overwrite each other's data.");
                return;
            }
        } catch (IOException e) {
            AlertHelper.showError("Startup Lock Error", "Could not lock the data folder: " + e.getMessage());
            return;
        }

        DataStore store = loadStoreSafely(persistence);
        if (store == null) {
            persistence.unlock();
            return;
        }

        this.context = new AppContext(store, persistence, toast);

        primaryStage.setTitle("PocketWallet - Parent-Funded Student Wallet");
        primaryStage.setMinWidth(1000);
        primaryStage.setMinHeight(660);
        primaryStage.setOnCloseRequest(event -> context.shutdown());

        Scene scene = new Scene(shellHost, 1140, 740, true, SceneAntialiasing.BALANCED);
        scene.setCamera(new PerspectiveCamera());
        ThemeManager.apply(scene);
        primaryStage.setScene(scene);

        VaultLandingView landing = showLanding();
        SplashOverlay.playOn(shellHost, landing.getLogoTarget(), landing.getBrandTarget());
        primaryStage.show();
    }

    private DataStore loadStoreSafely(PersistenceService persistence) {
        DataStore store;
        try {
            store = persistence.load();
        } catch (IOException e) {
            AlertHelper.showError("Save File Problem", e.getMessage());
            return null;
        }
        if (persistence.getLoadWarning() != null) {
            AlertHelper.showError("Save File Recovered", persistence.getLoadWarning());
        }
        if (store != null) {
            return store;
        }

        boolean loadDemo = AlertHelper.confirm(
                "Welcome to PocketWallet",
                "No saved wallet data found.\n\nWould you like to load demo family data "
                        + "(Mr Sharma, Aarav, Diya) to try out PocketWallet right away?");
        if (loadDemo) {
            try {
                DataStore demo = DemoDataLoader.createDemoData();
                persistence.save(demo);
                return demo;
            } catch (WalletException | IOException e) {
                AlertHelper.showError("Demo Data Error", "Could not initialize demo data: " + e.getMessage());
            }
        }
        return new DataStore();
    }

    public VaultLandingView showLanding() {
        VaultLandingView view = new VaultLandingView(this);
        setScreen(view.getRoot());
        return view;
    }

    public void showLandingAnimated() {
        VaultLandingView view = new VaultLandingView(this);
        setScreenWithEntrance(view.getRoot());
    }

    public LoginView showLogin() {
        LoginView view = new LoginView(context, this);
        setScreen(view.getRoot());
        return view;
    }

    public void showLoginAnimated() {
        LoginView view = new LoginView(context, this);
        setScreenWithEntrance(view.getRoot());
    }

    public void showDashboard(User user) {
        if (user instanceof model.Parent) {
            ParentDashboard dashboard = new ParentDashboard(context, this, (model.Parent) user);
            setScreenWithEntrance(dashboard.getRoot());
        } else if (user instanceof Student) {
            StudentDashboard dashboard = new StudentDashboard(context, this, (Student) user);
            setScreenWithEntrance(dashboard.getRoot());
        }
    }

    private void setScreen(Parent screen) {
        shellHost.getChildren().setAll(screen, toast);
        ThemeManager.syncDarkClass(shellHost);
    }

    private void setScreenWithEntrance(Parent screen) {
        screen.setOpacity(0);
        screen.setTranslateY(10);
        setScreen(screen);

        FadeTransition fade = new FadeTransition(Duration.millis(320), screen);
        fade.setFromValue(0);
        fade.setToValue(1);
        TranslateTransition slide = new TranslateTransition(Duration.millis(320), screen);
        slide.setFromY(10);
        slide.setToY(0);
        ParallelTransition enter = new ParallelTransition(fade, slide);
        enter.setInterpolator(Interpolator.SPLINE(0.22, 1.0, 0.36, 1.0));
        enter.play();
    }
}
