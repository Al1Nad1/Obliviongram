package com.obliviongram.client.ui;

import com.obliviongram.client.state.AppSession;
import com.obliviongram.shared.model.User;
import com.obliviongram.shared.util.PasswordValidator;
import com.obliviongram.shared.util.UsernameValidator;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;

import java.io.InputStream;
import java.util.function.Consumer;

/**
 * Login & Registration view with Faceless Void Arcana branding, live RegEx strong-password feedback,
 * and configurable server address.
 */
public final class AuthView {
    private final AppSession session;
    private final Consumer<User> onAuthenticated;
    private boolean registerMode = false;

    public AuthView(AppSession session, Consumer<User> onAuthenticated) {
        this.session = session;
        this.onAuthenticated = onAuthenticated;
    }

    public AuthView(AppSession session, Consumer<User> onAuthenticated, boolean startInRegisterMode) {
        this.session = session;
        this.onAuthenticated = onAuthenticated;
        this.registerMode = startInRegisterMode;
    }

    public Parent build() {
        StackPane root = new StackPane();
        root.getStyleClass().add("auth-bg");

        VBox card = new VBox(12);
        card.getStyleClass().add("auth-card");
        card.setMaxWidth(440);
        card.setAlignment(Pos.CENTER_LEFT);

        // Faceless Void Arcana Style 2 Emblem + Brand Header
        VBox brandHeader = new VBox(6);
        brandHeader.setAlignment(Pos.CENTER);
        brandHeader.setMaxWidth(Double.MAX_VALUE);
        try (InputStream is = getClass().getResourceAsStream("/images/logo.png")) {
            if (is != null) {
                ImageView emblem = new ImageView(new Image(is));
                emblem.setFitWidth(92);
                emblem.setFitHeight(92);
                emblem.setPreserveRatio(true);
                brandHeader.getChildren().add(emblem);
            }
        } catch (Exception ignored) {
        }

        Label brand = new Label("Obliviongram");
        brand.getStyleClass().add("brand-title");
        Label subtitle = new Label(registerMode ? "Create your Obliviongram account" : "Sign in to your account");
        subtitle.getStyleClass().add("brand-subtitle");
        brandHeader.getChildren().addAll(brand, subtitle);

        TextField usernameField = new TextField();
        usernameField.setPromptText("Username (e.g. ali_nadi)");

        TextField displayNameField = new TextField();
        displayNameField.setPromptText("Display Name (e.g. Ali Nadi)");
        displayNameField.setVisible(registerMode);
        displayNameField.setManaged(registerMode);

        TextField bioField = new TextField();
        bioField.setPromptText("Bio (optional)");
        bioField.setVisible(registerMode);
        bioField.setManaged(registerMode);

        PasswordField passwordField = new PasswordField();
        passwordField.setPromptText("Password");

        Label passwordHint = new Label(PasswordValidator.requirementsMessage());
        passwordHint.getStyleClass().add("subtitle-label");
        passwordHint.setWrapText(true);
        passwordHint.setVisible(registerMode);
        passwordHint.setManaged(registerMode);

        // Server connection settings (collapsible)
        TextField hostField = new TextField(session.host());
        hostField.setPromptText("Host");
        TextField portField = new TextField(String.valueOf(session.port()));
        portField.setPromptText("Port");
        portField.setPrefWidth(90);
        HBox serverBox = new HBox(8, hostField, portField);
        HBox.setHgrow(hostField, Priority.ALWAYS);
        TitledPane serverPane = new TitledPane("Server Connection (localhost:9090)", serverBox);
        serverPane.setExpanded(false);

        Label errorLabel = new Label();
        errorLabel.getStyleClass().add("error-label");
        errorLabel.setWrapText(true);

        Button submitBtn = new Button(registerMode ? "Create Account" : "Sign In");
        submitBtn.getStyleClass().add("btn-primary");
        submitBtn.setMaxWidth(Double.MAX_VALUE);

        Hyperlink toggleLink = new Hyperlink(registerMode ? "Already have an account? Sign in" : "Don't have an account? Create one");
        toggleLink.setOnAction(e -> {
            registerMode = !registerMode;
            displayNameField.setVisible(registerMode);
            displayNameField.setManaged(registerMode);
            bioField.setVisible(registerMode);
            bioField.setManaged(registerMode);
            passwordHint.setVisible(registerMode);
            passwordHint.setManaged(registerMode);
            subtitle.setText(registerMode ? "Create your Obliviongram account" : "Sign in to your account");
            submitBtn.setText(registerMode ? "Create Account" : "Sign In");
            toggleLink.setText(registerMode ? "Already have an account? Sign in" : "Don't have an account? Create one");
            errorLabel.setText("");
        });

        Runnable doSubmit = () -> {
            errorLabel.setText("");
            String user = usernameField.getText().trim();
            String pass = passwordField.getText();
            if (registerMode) {
                if (!UsernameValidator.isValid(user)) {
                    errorLabel.setText(UsernameValidator.requirementsMessage());
                    return;
                }
                if (!PasswordValidator.isStrong(pass)) {
                    errorLabel.setText(PasswordValidator.requirementsMessage());
                    return;
                }
            } else if (user.isEmpty() || pass.isEmpty()) {
                errorLabel.setText("Please enter username and password.");
                return;
            }

            String host = hostField.getText().trim();
            int port;
            try {
                port = Integer.parseInt(portField.getText().trim());
            } catch (NumberFormatException ex) {
                errorLabel.setText("Invalid port number.");
                return;
            }

            submitBtn.setDisable(true);
            new Thread(() -> {
                try {
                    session.connectIfNeeded(host, port);
                    var future = registerMode
                            ? session.api().register(user, displayNameField.getText().trim(), pass, bioField.getText().trim())
                            : session.api().login(user, pass);
                    future.whenComplete((u, err) -> Platform.runLater(() -> {
                        submitBtn.setDisable(false);
                        if (err != null) {
                            Throwable rootCause = err.getCause() != null ? err.getCause() : err;
                            errorLabel.setText(rootCause.getMessage());
                        } else {
                            session.setCurrentUser(u);
                            onAuthenticated.accept(u);
                        }
                    }));
                } catch (Exception connErr) {
                    Platform.runLater(() -> {
                        submitBtn.setDisable(false);
                        errorLabel.setText("Cannot connect to server at " + host + ":" + port + " — is Obliviongram Server running?");
                    });
                }
            }, "obliviongram-auth").start();
        };

        submitBtn.setOnAction(e -> doSubmit.run());
        passwordField.setOnAction(e -> doSubmit.run());

        card.getChildren().addAll(
                brandHeader,
                new Separator(),
                usernameField, displayNameField, bioField, passwordField, passwordHint,
                serverPane, errorLabel, submitBtn, toggleLink
        );

        StackPane.setMargin(card, new Insets(24));
        root.getChildren().add(card);
        return root;
    }
}
