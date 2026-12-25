package com.obliviongram.server;

import com.obliviongram.server.config.DatabaseManager;
import com.obliviongram.server.config.ServerConfig;
import com.obliviongram.server.dao.*;
import com.obliviongram.server.handler.CommandDispatcher;
import com.obliviongram.server.net.SessionRegistry;
import com.obliviongram.server.net.SocketServer;
import com.obliviongram.server.service.*;

import java.io.IOException;

/**
 * Composes and manages the full Obliviongram server lifecycle (DB, DAOs, Services, SocketServer).
 */
public final class ServerContext implements AutoCloseable {
    private final ServerConfig config;
    private final DatabaseManager db;
    private final SessionRegistry registry;
    private final SocketServer socketServer;

    public ServerContext(ServerConfig config) {
        this.config = config;
        this.db = DatabaseManager.initialize(config);

        UserDao userDao = new UserDao(db);
        ChatDao chatDao = new ChatDao(db);
        MessageDao messageDao = new MessageDao(db);
        ContactDao contactDao = new ContactDao(db);
        StoryDao storyDao = new StoryDao(db);
        MediaDao mediaDao = new MediaDao(db);

        AuthService authService = new AuthService(userDao);
        ChatService chatService = new ChatService(chatDao, userDao);
        MessageService messageService = new MessageService(chatDao, messageDao);
        MediaService mediaService = new MediaService(mediaDao, config.storageDir());
        ContactService contactService = new ContactService(contactDao, chatService);
        StoryService storyService = new StoryService(storyDao);

        this.registry = new SessionRegistry();
        CommandDispatcher dispatcher = new CommandDispatcher(
                authService, chatService, messageService, mediaService, contactService, storyService, registry
        );
        this.socketServer = new SocketServer(config.port(), dispatcher);
    }

    public void start() throws IOException {
        socketServer.start();
    }

    public int getPort() {
        return socketServer.getPort();
    }

    public DatabaseManager getDb() {
        return db;
    }

    public ServerConfig getConfig() {
        return config;
    }

    @Override
    public void close() {
        registry.closeAll();
        socketServer.close();
        db.close();
    }
}
