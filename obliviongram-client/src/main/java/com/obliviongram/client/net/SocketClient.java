package com.obliviongram.client.net;

import com.google.gson.JsonObject;
import com.obliviongram.shared.protocol.Packet;
import com.obliviongram.shared.protocol.ProtocolCodec;
import com.obliviongram.shared.protocol.RequestType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Thread-safe async TCP NDJSON client with request-response correlation and real-time event dispatch.
 */
public final class SocketClient implements Closeable {
    private static final Logger log = LoggerFactory.getLogger(SocketClient.class);

    private final ClientEventBus eventBus;
    private final ConcurrentHashMap<String, CompletableFuture<Packet>> pending = new ConcurrentHashMap<>();
    private final AtomicBoolean connected = new AtomicBoolean(false);
    private final Object writeLock = new Object();

    private Socket socket;
    private BufferedReader in;
    private BufferedWriter out;
    private Thread readerThread;
    private Runnable onDisconnect;

    public SocketClient(ClientEventBus eventBus) {
        this.eventBus = eventBus;
    }

    public void setOnDisconnect(Runnable onDisconnect) {
        this.onDisconnect = onDisconnect;
    }

    public void connect(String host, int port) throws IOException {
        if (connected.get()) return;
        this.socket = new Socket(host, port);
        this.socket.setTcpNoDelay(true);
        this.in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        this.out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
        connected.set(true);

        readerThread = new Thread(this::readLoop, "obliviongram-client-reader");
        readerThread.setDaemon(true);
        readerThread.start();
    }

    public boolean isConnected() {
        return connected.get() && socket != null && !socket.isClosed();
    }

    public CompletableFuture<Packet> request(RequestType action, JsonObject payload) {
        if (!isConnected()) {
            return CompletableFuture.failedFuture(new IOException("Not connected to server."));
        }
        Packet req = Packet.request(action, payload);
        CompletableFuture<Packet> future = new CompletableFuture<>();
        pending.put(req.getRequestId(), future);

        try {
            String line = ProtocolCodec.encodeLine(req);
            synchronized (writeLock) {
                out.write(line);
                out.write('\n');
                out.flush();
            }
        } catch (IOException e) {
            pending.remove(req.getRequestId());
            future.completeExceptionally(e);
            return future;
        }
        return future.orTimeout(20, TimeUnit.SECONDS);
    }

    private void readLoop() {
        try {
            String line;
            while (connected.get() && (line = in.readLine()) != null) {
                if (line.isBlank()) continue;
                try {
                    Packet packet = ProtocolCodec.decodeLine(line);
                    if (packet == null) continue;
                    if (packet.isEvent()) {
                        eventBus.publish(packet);
                    } else if (packet.getRequestId() != null) {
                        CompletableFuture<Packet> f = pending.remove(packet.getRequestId());
                        if (f != null) f.complete(packet);
                    }
                } catch (Exception e) {
                    log.warn("Failed to parse server line: {}", e.getMessage());
                }
            }
        } catch (IOException e) {
            if (connected.get()) {
                log.warn("Connection lost: {}", e.getMessage());
            }
        } finally {
            boolean wasConnected = connected.getAndSet(false);
            failAllPending(new IOException("Connection closed."));
            if (wasConnected && onDisconnect != null) {
                onDisconnect.run();
            }
        }
    }

    private void failAllPending(Throwable err) {
        for (String key : pending.keySet()) {
            CompletableFuture<Packet> f = pending.remove(key);
            if (f != null) f.completeExceptionally(err);
        }
    }

    @Override
    public void close() {
        connected.set(false);
        failAllPending(new IOException("Client closed."));
        try {
            if (socket != null && !socket.isClosed()) socket.close();
        } catch (IOException ignored) {
        }
    }
}
