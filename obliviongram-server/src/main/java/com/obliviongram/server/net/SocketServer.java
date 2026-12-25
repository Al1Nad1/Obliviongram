package com.obliviongram.server.net;

import com.obliviongram.server.handler.CommandDispatcher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Multithreaded TCP socket server backed by a cached virtual/thread pool.
 * Supports ephemeral port 0 for isolated integration tests.
 */
public class SocketServer implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(SocketServer.class);

    private final int requestedPort;
    private final CommandDispatcher dispatcher;
    private final ExecutorService clientPool = Executors.newCachedThreadPool();
    private final AtomicBoolean running = new AtomicBoolean(false);

    private ServerSocket serverSocket;
    private Thread acceptThread;

    public SocketServer(int port, CommandDispatcher dispatcher) {
        this.requestedPort = port;
        this.dispatcher = dispatcher;
    }

    public void start() throws IOException {
        if (!running.compareAndSet(false, true)) return;
        this.serverSocket = new ServerSocket(requestedPort);
        this.acceptThread = new Thread(this::acceptLoop, "obliviongram-accept");
        this.acceptThread.start();
        log.info("Obliviongram TCP server listening on port {}", getPort());
    }

    private void acceptLoop() {
        while (running.get()) {
            try {
                Socket client = serverSocket.accept();
                client.setTcpNoDelay(true);
                ClientSession[] holder = new ClientSession[1];
                holder[0] = new ClientSession(client, dispatcher, () -> dispatcher.handleDisconnect(holder[0]));
                clientPool.submit(holder[0]);
            } catch (IOException e) {
                if (running.get()) {
                    log.warn("Accept error: {}", e.getMessage());
                }
            }
        }
    }

    public int getPort() {
        return serverSocket != null ? serverSocket.getLocalPort() : requestedPort;
    }

    public boolean isRunning() {
        return running.get();
    }

    @Override
    public void close() {
        if (!running.compareAndSet(true, false)) return;
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException ignored) {
        }
        clientPool.shutdownNow();
        log.info("Obliviongram TCP server stopped.");
    }
}
