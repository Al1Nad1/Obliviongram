package com.obliviongram.client;

import com.obliviongram.client.state.AppSession;
import com.obliviongram.client.ui.AuthView;
import com.obliviongram.client.ui.MainView;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.io.InputStream;

/**
 * Primary JavaFX Application entry point for the Obliviongram desktop messenger.
 */
public final class ObliviongramApp extends Application {
    private final AppSession session = new AppSession();
    private Stage primaryStage;

    @Override
    public void start(Stage stage) {
        this.primaryStage = stage;
        stage.setTitle("Obliviongram");
        stage.setMinWidth(960);
        stage.setMinHeight(640);
        try (InputStream iconStream = getClass().getResourceAsStream("/images/logo.png")) {
            if (iconStream != null) {
                stage.getIcons().add(new Image(iconStream));
            }
        } catch (Exception ignored) {
        }

        showAuthScreen();
        stage.setOnCloseRequest(e -> session.shutdown());
        stage.show();
    }

    private void showAuthScreen() {
        AuthView authView = new AuthView(session, user -> showMainScreen());
        Scene scene = new Scene(authView.build(), 1160, 760);
        session.applyTheme(scene);
        primaryStage.setScene(scene);
    }

    private void showMainScreen() {
        MainView mainView = new MainView(primaryStage, session, this::showAuthScreen);
        Scene scene = new Scene(mainView.build(), 1160, 760);
        session.applyTheme(scene);
        primaryStage.setScene(scene);
    }

    @Override
    public void stop() {
        session.shutdown();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
