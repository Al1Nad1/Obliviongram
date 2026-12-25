package com.obliviongram.client;

import com.obliviongram.client.net.ClientEventBus;
import com.obliviongram.client.ui.TimeFormatter;
import com.obliviongram.shared.model.UserStatus;
import com.obliviongram.shared.protocol.EventType;
import com.obliviongram.shared.protocol.Packet;
import com.obliviongram.shared.protocol.ProtocolCodec;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ClientEventBusAndFormattingTest {

    @Test
    void eventBusNotifiesSubscribedObserversAndSupportsUnsubscribe() {
        ClientEventBus bus = new ClientEventBus();
        AtomicInteger received = new AtomicInteger();

        var listener = (java.util.function.Consumer<Packet>) evt -> {
            if (evt.getEvent() == EventType.MESSAGE_NEW) {
                received.incrementAndGet();
            }
        };

        bus.subscribe(listener);
        bus.publish(Packet.event(EventType.MESSAGE_NEW, ProtocolCodec.obj()));
        assertEquals(1, received.get());

        bus.unsubscribe(listener);
        bus.publish(Packet.event(EventType.MESSAGE_NEW, ProtocolCodec.obj()));
        assertEquals(1, received.get());
    }

    @Test
    void timeAndPresenceFormattersRespectPrivacyToggle() {
        assertEquals("online", TimeFormatter.presenceText(UserStatus.ONLINE, Instant.now(), false));
        assertEquals("last seen recently", TimeFormatter.presenceText(UserStatus.ONLINE, Instant.now(), true));
        assertEquals("512 B", TimeFormatter.humanFileSize(512));
        assertEquals("2.0 KB", TimeFormatter.humanFileSize(2048));
    }
}
