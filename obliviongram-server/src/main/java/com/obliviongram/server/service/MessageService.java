package com.obliviongram.server.service;

import com.obliviongram.server.dao.ChatDao;
import com.obliviongram.server.dao.MessageDao;
import com.obliviongram.server.factory.MessageFactory;
import com.obliviongram.shared.model.*;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Enforces polymorphic Chat posting rules, handles message CRUD, forwarding, reactions, and read receipts.
 */
public class MessageService {
    private final ChatDao chatDao;
    private final MessageDao messageDao;

    public MessageService(ChatDao chatDao, MessageDao messageDao) {
        this.chatDao = chatDao;
        this.messageDao = messageDao;
    }

    public Message sendMessage(UUID chatId, UUID senderId, MessageType type, String content,
                               String mediaId, String mediaFileName, long mediaSize, UUID replyToId) throws ServiceException {
        try {
            Chat chat = chatDao.findChatById(chatId)
                    .orElseThrow(() -> new ServiceException("CHAT_NOT_FOUND", "Chat not found."));
            MemberRole role = chatDao.findMemberRole(chatId, senderId)
                    .orElseThrow(() -> new ServiceException("FORBIDDEN", "You are not a member of this chat."));

            // Polymorphic permission check: Channel denies SUBSCRIBER, Group allows MEMBER, Private allows participants.
            if (!chat.canUserPost(senderId, role)) {
                throw new ServiceException("FORBIDDEN", "You do not have permission to post in this " + chat.getChatType().name().toLowerCase() + ".");
            }

            MessageType safeType = type == null ? MessageType.TEXT : type;
            if (safeType == MessageType.TEXT && (content == null || content.isBlank())) {
                throw new ServiceException("EMPTY_MESSAGE", "Message text cannot be empty.");
            }
            if (safeType != MessageType.TEXT && (mediaId == null || mediaId.isBlank())) {
                throw new ServiceException("MISSING_MEDIA", "Media attachment ID is required.");
            }

            Message msg = safeType == MessageType.TEXT
                    ? MessageFactory.createText(chatId, senderId, content.trim(), replyToId)
                    : MessageFactory.createMedia(chatId, senderId, safeType, content, mediaId, mediaFileName, mediaSize, replyToId);

            return messageDao.insert(msg);
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", "Failed to send message: " + e.getMessage());
        }
    }

    public List<Message> getMessages(UUID chatId, UUID requesterId, int limit, int offset) throws ServiceException {
        try {
            chatDao.findMemberRole(chatId, requesterId)
                    .orElseThrow(() -> new ServiceException("FORBIDDEN", "You are not a member of this chat."));
            return messageDao.listByChat(chatId, Math.min(Math.max(limit, 1), 200), Math.max(offset, 0));
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public List<Message> searchMessages(UUID chatId, UUID requesterId, String query) throws ServiceException {
        if (query == null || query.isBlank()) return List.of();
        try {
            chatDao.findMemberRole(chatId, requesterId)
                    .orElseThrow(() -> new ServiceException("FORBIDDEN", "You are not a member of this chat."));
            return messageDao.searchInChat(chatId, query, 50);
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public Message editMessage(UUID messageId, UUID actorId, String newContent) throws ServiceException {
        if (newContent == null || newContent.isBlank()) {
            throw new ServiceException("EMPTY_MESSAGE", "Edited text cannot be empty.");
        }
        try {
            Message msg = messageDao.findById(messageId)
                    .orElseThrow(() -> new ServiceException("MESSAGE_NOT_FOUND", "Message not found."));
            if (!msg.getSenderId().equals(actorId)) {
                throw new ServiceException("FORBIDDEN", "You can only edit your own messages.");
            }
            if (msg.isDeleted()) {
                throw new ServiceException("FORBIDDEN", "Cannot edit a deleted message.");
            }
            return messageDao.editContent(messageId, newContent.trim());
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public Message deleteMessage(UUID messageId, UUID actorId) throws ServiceException {
        try {
            Message msg = messageDao.findById(messageId)
                    .orElseThrow(() -> new ServiceException("MESSAGE_NOT_FOUND", "Message not found."));
            MemberRole role = chatDao.findMemberRole(msg.getChatId(), actorId)
                    .orElseThrow(() -> new ServiceException("FORBIDDEN", "Not a member of this chat."));
            boolean canDelete = msg.getSenderId().equals(actorId) || role.canModerateMessages();
            if (!canDelete) {
                throw new ServiceException("FORBIDDEN", "You can only delete your own messages.");
            }
            return messageDao.softDelete(messageId);
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public Message forwardMessage(UUID sourceMessageId, UUID targetChatId, UUID actorId) throws ServiceException {
        try {
            Message original = messageDao.findById(sourceMessageId)
                    .orElseThrow(() -> new ServiceException("MESSAGE_NOT_FOUND", "Source message not found."));
            if (original.isDeleted()) {
                throw new ServiceException("FORBIDDEN", "Cannot forward a deleted message.");
            }
            chatDao.findMemberRole(original.getChatId(), actorId)
                    .orElseThrow(() -> new ServiceException("FORBIDDEN", "No access to source chat."));

            Chat targetChat = chatDao.findChatById(targetChatId)
                    .orElseThrow(() -> new ServiceException("CHAT_NOT_FOUND", "Target chat not found."));
            MemberRole targetRole = chatDao.findMemberRole(targetChatId, actorId)
                    .orElseThrow(() -> new ServiceException("FORBIDDEN", "Not a member of target chat."));
            if (!targetChat.canUserPost(actorId, targetRole)) {
                throw new ServiceException("FORBIDDEN", "Cannot post in target chat.");
            }

            Message forwarded = MessageFactory.createForwarded(targetChatId, actorId, original);
            return messageDao.insert(forwarded);
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public List<UUID> markChatRead(UUID chatId, UUID readerId) throws ServiceException {
        try {
            chatDao.findMemberRole(chatId, readerId)
                    .orElseThrow(() -> new ServiceException("FORBIDDEN", "Not a member of this chat."));
            return messageDao.markChatRead(chatId, readerId);
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public void markDelivered(UUID messageId) {
        try {
            messageDao.updateMessageStatus(messageId, ReadStatus.DELIVERED);
        } catch (SQLException ignored) {
        }
    }

    public ReactionResult toggleReaction(UUID messageId, UUID actorId, String emoji) throws ServiceException {
        if (emoji == null || emoji.isBlank() || emoji.length() > 16) {
            throw new ServiceException("INVALID_EMOJI", "Invalid emoji.");
        }
        try {
            Message msg = messageDao.findById(messageId)
                    .orElseThrow(() -> new ServiceException("MESSAGE_NOT_FOUND", "Message not found."));
            chatDao.findMemberRole(msg.getChatId(), actorId)
                    .orElseThrow(() -> new ServiceException("FORBIDDEN", "Not a member of this chat."));
            Map<String, Integer> reactions = messageDao.toggleReaction(messageId, actorId, emoji.trim());
            return new ReactionResult(msg.getChatId(), messageId, reactions);
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public record ReactionResult(UUID chatId, UUID messageId, Map<String, Integer> reactions) {}
}
