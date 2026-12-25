package com.obliviongram.server.factory;

import com.obliviongram.shared.model.Channel;
import com.obliviongram.shared.model.Chat;
import com.obliviongram.shared.model.ChatType;
import com.obliviongram.shared.model.GroupChat;
import com.obliviongram.shared.model.PrivateChat;

import java.time.Instant;
import java.util.UUID;

/**
 * Factory Method pattern for constructing concrete Chat subclasses (PrivateChat, GroupChat, Channel).
 */
public final class ChatFactory {
    private ChatFactory() {
    }

    public static Chat create(ChatType type, UUID id, String title, String handle, String description,
                              String avatarMediaId, UUID creatorOrUserOneId, UUID userTwoId,
                              boolean isPublic, Instant createdAt) {
        return switch (type) {
            case PRIVATE -> new PrivateChat(id, creatorOrUserOneId, userTwoId, createdAt);
            case GROUP -> new GroupChat(id, title, handle, description, avatarMediaId, creatorOrUserOneId, isPublic, createdAt);
            case CHANNEL -> new Channel(id, title, handle, description, avatarMediaId, creatorOrUserOneId, isPublic, createdAt);
        };
    }
}
