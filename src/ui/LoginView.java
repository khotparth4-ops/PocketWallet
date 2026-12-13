package ui;

import exception.WalletException;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import model.User;
import service.DemoDataLoader;

/**
 * Split-canvas login & parent registration screen with Light/Dark theme toggle and 1-click demo chips.
 */
public class LoginView {

    private final AppContext context;
    private final PocketWalletApp app;
    private final HBox root;

    private TextField loginMobileField;
    private PasswordField loginPinField;
    private Pane logoTarget;
    private Label brandTarget;

    public LoginView(AppContext context, PocketWalletApp app) {
        this.context = context;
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

    private HBox buildView() {
        HBox container = new HBox();
        container.getStyleClass().add("login-page");

        // Left Obsidian Vault 3D Stage
        VBox leftPanel = new VBox(18);
        leftPanel.getStyleClass().add("login-brand-panel");
        leftPanel.setPadding(new Insets(36, 44, 36, 44));
        leftPanel.setPrefWidth(480);
        leftPanel.setAlignment(Pos.CENTER_LEFT);

        // Live hardware 3D Vault Lock SubScene paired with SplashOverlay emblem target
        logoTarget = UiWidgets.walletEmblem(true);
        StackPane dial3D = Vault3DShowcase.build3DVaultDial(88);
        HBox emblemRow = new HBox(14, logoTarget, dial3D);
        emblemRow.setAlignment(Pos.CENTER_LEFT);

        brandTarget = new Label("PocketWallet");
        brandTarget.getStyleClass().add("login-brand");

        Label subtitle = new Label("Parent-funded reserve vault with live family balances.");
        subtitle.getStyleClass().add("login-subtitle");
        subtitle.setWrapText(true);
        subtitle.setMinHeight(38);

        // Jitter "The Vault" 6-tile machined squircle matrix with 3D hover & spring wave
        StackPane vaultMatrix = Vault3DShowcase.buildVaultIconMatrix(subtitle);

        leftPanel.getChildren().addAll(emblemRow, brandTarget, subtitle, vaultMatrix);

        if (context.getDataStore().findByMobile(DemoDataLoader.PARENT_MOBILE) != null) {
            Label demoLbl = new Label("QUICK SIGN IN");
            demoLbl.getStyleClass().add("login-subtitle");
            demoLbl.setStyle("-fx-font-size: 11px; -fx-font-weight: bold;");
            HBox quickBar = new HBox(8,
                    makeQuickFillBtn("Parent", DemoDataLoader.PARENT_MOBILE, DemoDataLoader.PARENT_PIN),
                    makeQuickFillBtn("Aarav", DemoDataLoader.AARAV_MOBILE, DemoDataLoader.AARAV_PIN),
                    makeQuickFillBtn("Diya", DemoDataLoader.DIYA_MOBILE, DemoDataLoader.DIYA_PIN));
            VBox demoBox = new VBox(8, demoLbl, quickBar);
            VBox.setMargin(demoBox, new Insets(10, 0, 0, 0));
            leftPanel.getChildren().add(demoBox);
        }

        // Right auth card with top-right theme toggle
        VBox rightCol = new VBox();
        rightCol.setPadding(new Insets(24, 36, 36, 36));
        HBox.setHgrow(rightCol, Priority.ALWAYS);

        Button backLandingBtn = new Button("\u2039 Vault Home");
        backLandingBtn.getStyleClass().add("vault-flip-btn");
        backLandingBtn.setOnAction(e -> app.showLandingAnimated());

        Node themeSwitch = UiMotion.themeToggleSwitch();
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        HBox topActions = new HBox(10, backLandingBtn, sp, themeSwitch);
        topActions.setAlignment(Pos.CENTER_LEFT);

        VBox centerWrap = new VBox();
        centerWrap.setAlignment(Pos.CENTER);
        VBox.setVgrow(centerWrap, Priority.ALWAYS);

        VBox authCard = new VBox(18);
        authCard.getStyleClass().add("card");
        authCard.setMaxWidth(400);
        authCard.setPadding(new Insets(28));

        VBox loginPane = buildLoginForm();
        VBox registerPane = buildRegisterForm();
        StackPane formHolder = new StackPane(loginPane);

        HBox segBar = new HBox(6);
        segBar.getStyleClass().add("segmented-bar");
        Button signInTabBtn = new Button("Sign In");
        Button regTabBtn = new Button("Register Parent");
        signInTabBtn.setMaxWidth(Double.MAX_VALUE);
        regTabBtn.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(signInTabBtn, Priority.ALWAYS);
        HBox.setHgrow(regTabBtn, Priority.ALWAYS);

        signInTabBtn.getStyleClass().add("seg-btn-active");
        regTabBtn.getStyleClass().add("seg-btn");

        signInTabBtn.setOnAction(e -> {
            signInTabBtn.getStyleClass().setAll("seg-btn-active");
            regTabBtn.getStyleClass().setAll("seg-btn");
            formHolder.getChildren().setAll(loginPane);
        });

        regTabBtn.setOnAction(e -> {
            regTabBtn.getStyleClass().setAll("seg-btn-active");
            signInTabBtn.getStyleClass().setAll("seg-btn");
            formHolder.getChildren().setAll(registerPane);
        });

        segBar.getChildren().addAll(signInTabBtn, regTabBtn);
        authCard.getChildren().addAll(segBar, formHolder);
        centerWrap.getChildren().add(authCard);
        rightCol.getChildren().addAll(topActions, centerWrap);

        container.getChildren().addAll(leftPanel, rightCol);
        return container;
    }

    private Button makeQuickFillBtn(String label, String mobile, String pin) {
        Button btn = new Button(label);
        btn.getStyleClass().add("demo-chip-btn");
        btn.setOnAction(e -> {
            if (loginMobileField != null && loginPinField != null) {
                loginMobileField.setText(mobile);
                loginPinField.setText(pin);
            }
        });
        return btn;
    }

    private VBox buildLoginForm() {
        VBox form = new VBox(10);
        form.setPadding(new Insets(4, 0, 0, 0));

        Label heading = new Label("Sign In");
        heading.getStyleClass().add("page-title");

        loginMobileField = new TextField();
        loginMobileField.setPromptText("10-digit mobile number");

        loginPinField = new PasswordField();
        loginPinField.setPromptText("4-digit PIN");

        Label statusLabel = new Label();
        statusLabel.setWrapText(true);
        statusLabel.getStyleClass().add("error-text");

        Button loginBtn = new Button("Sign In  \u2192");
        loginBtn.getStyleClass().add("primary-btn");
        loginBtn.setMaxWidth(Double.MAX_VALUE);

        Runnable submitLogin = () -> {
            statusLabel.setText("");
            try {
                User user = context.getAuthService().login(loginMobileField.getText(), loginPinField.getText());
                context.save();
                app.showDashboard(user);
            } catch (WalletException ex) {
                context.save();
                statusLabel.setText(ex.getMessage());
            }
        };

        loginBtn.setOnAction(e -> submitLogin.run());
        loginPinField.setOnAction(e -> submitLogin.run());

        Label mobLbl = new Label("MOBILE NUMBER");
        mobLbl.getStyleClass().add("field-label");
        Label pinLbl = new Label("PIN");
        pinLbl.getStyleClass().add("field-label");

        form.getChildren().addAll(
                heading,
                mobLbl, loginMobileField,
                pinLbl, loginPinField,
                statusLabel,
                loginBtn);
        return form;
    }

    private VBox buildRegisterForm() {
        VBox form = new VBox(10);
        form.setPadding(new Insets(4, 0, 0, 0));

        Label heading = new Label("Create Parent Account");
        heading.getStyleClass().add("page-title");

        TextField nameField = new TextField();
        nameField.setPromptText("Full name");

        TextField mobileField = new TextField();
        mobileField.setPromptText("10-digit mobile");

        PasswordField pinField = new PasswordField();
        pinField.setPromptText("4-digit PIN");

        Label statusLabel = new Label();
        statusLabel.setWrapText(true);
        statusLabel.getStyleClass().add("error-text");

        Button registerBtn = new Button("Create Parent Wallet  \u2192");
        registerBtn.getStyleClass().add("primary-btn");
        registerBtn.setMaxWidth(Double.MAX_VALUE);

        registerBtn.setOnAction(e -> {
            statusLabel.setText("");
            try {
                model.Parent parent = context.getAuthService().registerParent(
                        nameField.getText(), mobileField.getText(), pinField.getText());
                context.save();
                context.getToast().showSuccess("Welcome, " + parent.getName() + "! Wallet ready.");
                app.showDashboard(parent);
            } catch (WalletException ex) {
                statusLabel.setText(ex.getMessage());
            }
        });

        Label nLbl = new Label("FULL NAME");
        nLbl.getStyleClass().add("field-label");
        Label mLbl = new Label("MOBILE NUMBER");
        mLbl.getStyleClass().add("field-label");
        Label pLbl = new Label("4-DIGIT PIN");
        pLbl.getStyleClass().add("field-label");

        form.getChildren().addAll(
                heading,
                nLbl, nameField,
                mLbl, mobileField,
                pLbl, pinField,
                statusLabel,
                registerBtn);
        return form;
    }
}
