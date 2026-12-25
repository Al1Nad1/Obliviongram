package com.obliviongram.server.net;

import com.obliviongram.server.handler.CommandDispatcher;
import com.obliviongram.shared.model.User;
import com.obliviongram.shared.protocol.Packet;
import com.obliviongram.shared.protocol.ProtocolCodec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Manages a single authenticated or unauthenticated TCP NDJSON client connection.
 * All writes to the underlying socket are synchronized to prevent frame interleaving.
 */
public class ClientSession implements Runnable {
    private static final Logger log = LoggerFactory.getLogger(ClientSession.class);

    private final Socket socket;
    private final CommandDispatcher dispatcher;
    private final Runnable onDisconnect;
    private final Object writeLock = new Object();

    private BufferedWriter writer;
    private volatile User authenticatedUser;
    private volatile boolean closed = false;

    public ClientSession(Socket socket, CommandDispatcher dispatcher, Runnable onDisconnect) {
        this.socket = socket;
        this.dispatcher = dispatcher;
        this.onDisconnect = onDisconnect;
    }

    @Override
    public void run() {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             BufferedWriter out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))) {
            this.writer = out;

            String line;
            while (!closed && (line = reader.readLine()) != null) {
                if (line.isBlank()) continue;
                Packet req;
                try {
                    req = ProtocolCodec.decodeLine(line);
                } catch (Exception parseErr) {
                    send(Packet.error(null, "INVALID_JSON", "Malformed JSON packet."));
                    continue;
                }
                if (req == null || !req.isRequest() || req.getAction() == null) {
                    send(Packet.error(req != null ? req.getRequestId() : null, "INVALID_PACKET", "Expected REQ packet with action."));
                    continue;
                }

                Packet resp = dispatcher.dispatch(this, req);
                if (resp != null) {
                    send(resp);
                }
            }
        } catch (IOException e) {
            if (!closed) {
                log.debug("Client disconnected: {}", e.getMessage());
            }
        } finally {
            close();
            if (onDisconnect != null) {
                onDisconnect.run();
            }
        }
    }

    public void send(Packet packet) {
        if (closed || writer == null || packet == null) return;
        String line = ProtocolCodec.encodeLine(packet);
        synchronized (writeLock) {
            try {
                writer.write(line);
                writer.write('\n');
                writer.flush();
            } catch (IOException e) {
                close();
            }
        }
    }

    public User getAuthenticatedUser() {
        return authenticatedUser;
    }

    public UUID getUserId() {
        User u = authenticatedUser;
        return u != null ? u.getId() : null;
    }

    public void setAuthenticatedUser(User user) {
        this.authenticatedUser = user;
    }

    public boolean isAuthenticated() {
        return authenticatedUser != null;
    }

    public void close() {
        closed = true;
        try {
            if (!socket.isClosed()) socket.close();
        } catch (IOException ignored) {
        }
    }
}
