package com.obliviongram.client.state;

import com.obliviongram.client.net.ClientEventBus;
import com.obliviongram.client.net.ObliviongramApi;
import com.obliviongram.client.net.SocketClient;
import com.obliviongram.shared.model.User;
import javafx.scene.Scene;

import java.io.IOException;
import java.util.Objects;

/**
 * Holds client-side runtime session state (current user, socket client, API facade, media cache, theme).
 */
public final class AppSession {
    private final ClientEventBus eventBus = new ClientEventBus();
    private final SocketClient socketClient = new SocketClient(eventBus);
    private final ObliviongramApi api = new ObliviongramApi(socketClient);
    private final MediaCache mediaCache = new MediaCache(api);

    private User currentUser;
    private boolean darkTheme = true;
    private String host = "localhost";
    private int port = 9090;

    public void connectIfNeeded(String host, int port) throws IOException {
        this.host = host;
        this.port = port;
        if (!socketClient.isConnected()) {
            socketClient.connect(host, port);
        }
    }

    public void applyTheme(Scene scene) {
        if (scene == null) return;
        scene.getStylesheets().clear();
        scene.getStylesheets().add(Objects.requireNonNull(
                getClass().getResource("/css/base.css")).toExternalForm());
        String themePath = darkTheme ? "/css/theme-dark.css" : "/css/theme-light.css";
        scene.getStylesheets().add(Objects.requireNonNull(
                getClass().getResource(themePath)).toExternalForm());
    }

    public boolean toggleTheme(Scene scene) {
        darkTheme = !darkTheme;
        applyTheme(scene);
        return darkTheme;
    }

    public boolean isDarkTheme() { return darkTheme; }
    public ClientEventBus eventBus() { return eventBus; }
    public SocketClient socketClient() { return socketClient; }
    public ObliviongramApi api() { return api; }
    public MediaCache mediaCache() { return mediaCache; }
    public User currentUser() { return currentUser; }
    public void setCurrentUser(User user) { this.currentUser = user; }
    public String host() { return host; }
    public int port() { return port; }

    public void shutdown() {
        try {
            if (socketClient.isConnected() && currentUser != null) {
                api.logout();
            }
        } catch (Exception ignored) {
        }
        socketClient.close();
    }
}
