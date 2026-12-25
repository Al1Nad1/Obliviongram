package com.obliviongram.server.factory;

import com.obliviongram.shared.model.Message;
import com.obliviongram.shared.model.MessageType;
import com.obliviongram.shared.model.ReadStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Factory Method pattern for creating text, image, file, voice, video, and GIF messages.
 */
public final class MessageFactory {
    private MessageFactory() {
    }

    public static Message createText(UUID chatId, UUID senderId, String text, UUID replyToId) {
        Message m = new Message(UUID.randomUUID(), chatId, senderId, MessageType.TEXT, text, Instant.now());
        m.setReplyToMessageId(replyToId);
        m.setStatus(ReadStatus.SENT);
        return m;
    }

    public static Message createMedia(UUID chatId, UUID senderId, MessageType type, String caption,
                                      String mediaId, String fileName, long size, UUID replyToId) {
        Message m = new Message(UUID.randomUUID(), chatId, senderId, type, caption == null ? "" : caption, Instant.now());
        m.setMediaId(mediaId);
        m.setMediaFileName(fileName);
        m.setMediaSize(size);
        m.setReplyToMessageId(replyToId);
        m.setStatus(ReadStatus.SENT);
        return m;
    }

    public static Message createForwarded(UUID targetChatId, UUID senderId, Message original) {
        Message m = new Message(UUID.randomUUID(), targetChatId, senderId, original.getType(), original.getContent(), Instant.now());
        m.setMediaId(original.getMediaId());
        m.setMediaFileName(original.getMediaFileName());
        m.setMediaSize(original.getMediaSize());
        m.setForwardedFromUserId(original.getForwardedFromUserId() != null
                ? original.getForwardedFromUserId() : original.getSenderId());
        m.setStatus(ReadStatus.SENT);
        return m;
    }
}
