package com.obliviongram.server;

import com.obliviongram.server.config.ServerConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CountDownLatch;

/**
 * Entry point for the standalone Obliviongram TCP + PostgreSQL server.
 */
public final class ServerMain {
    private static final Logger log = LoggerFactory.getLogger(ServerMain.class);

    public static void main(String[] args) throws Exception {
        ServerConfig config = ServerConfig.load();
        log.info("Starting Obliviongram Server on port {} (DB: {})", config.port(), config.dbUrl());

        ServerContext ctx = new ServerContext(config);
        CountDownLatch shutdown = new CountDownLatch(1);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            log.info("Shutting down Obliviongram Server...");
            ctx.close();
            shutdown.countDown();
        }));

        ctx.start();
        log.info("Obliviongram Server is ready on localhost:{}", ctx.getPort());
        shutdown.await();
    }
}
