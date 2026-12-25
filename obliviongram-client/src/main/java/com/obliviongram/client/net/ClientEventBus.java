package com.obliviongram.client.net;

import com.obliviongram.shared.protocol.Packet;
import javafx.application.Platform;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Observer pattern event bus forwarding real-time server push events onto the JavaFX UI thread.
 */
public final class ClientEventBus {
    private final List<Consumer<Packet>> listeners = new CopyOnWriteArrayList<>();

    public void subscribe(Consumer<Packet> listener) {
        if (listener != null) listeners.add(listener);
    }

    public void unsubscribe(Consumer<Packet> listener) {
        listeners.remove(listener);
    }

    public void publish(Packet event) {
        if (event == null) return;
        for (Consumer<Packet> listener : listeners) {
            try {
                if (Platform.isFxApplicationThread()) {
                    listener.accept(event);
                } else {
                    Platform.runLater(() -> listener.accept(event));
                }
            } catch (IllegalStateException headless) {
                // Allows headless unit tests without JavaFX toolkit started
                listener.accept(event);
            }
        }
    }
}
