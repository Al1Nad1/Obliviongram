package com.obliviongram.server.service;

import com.obliviongram.server.dao.ChatDao;
import com.obliviongram.server.dao.UserDao;
import com.obliviongram.shared.model.*;
import com.obliviongram.shared.util.UsernameValidator;

import java.sql.SQLException;
import java.util.*;

/**
 * Business logic for PrivateChat, GroupChat, and Channel lifecycle, roles, and discovery.
 */
public class ChatService {
    private final ChatDao chatDao;
    private final UserDao userDao;

    public ChatService(ChatDao chatDao, UserDao userDao) {
        this.chatDao = chatDao;
        this.userDao = userDao;
    }

    public ChatSummary startPrivateChat(UUID currentUserId, String targetUsernameOrId) throws ServiceException {
        User target = resolveUser(targetUsernameOrId);
        if (target.getId().equals(currentUserId)) {
            throw new ServiceException("INVALID_TARGET", "Cannot start a private chat with yourself.");
        }
        try {
            UUID chatId = chatDao.getOrCreatePrivateChat(currentUserId, target.getId());
            return chatDao.getChatSummaryForUser(chatId, currentUserId)
                    .orElseThrow(() -> new ServiceException("CHAT_NOT_FOUND", "Failed to load private chat."));
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public ChatSummary createGroup(UUID creatorId, String title, String handle, String description,
                                   String avatarMediaId, boolean isPublic, List<String> memberIdentifiers) throws ServiceException {
        return createGroupOrChannel(ChatType.GROUP, creatorId, title, handle, description, avatarMediaId, isPublic, memberIdentifiers);
    }

    public ChatSummary createChannel(UUID ownerId, String title, String handle, String description,
                                     String avatarMediaId, boolean isPublic) throws ServiceException {
        return createGroupOrChannel(ChatType.CHANNEL, ownerId, title, handle, description, avatarMediaId, isPublic, List.of());
    }

    private ChatSummary createGroupOrChannel(ChatType type, UUID creatorId, String title, String handle,
                                             String description, String avatarMediaId, boolean isPublic,
                                             List<String> memberIdentifiers) throws ServiceException {
        if (title == null || title.isBlank()) {
            throw new ServiceException("INVALID_TITLE", "Title is required.");
        }
        String cleanHandle = null;
        if (handle != null && !handle.isBlank()) {
            if (!UsernameValidator.isValid(handle)) {
                throw new ServiceException("INVALID_HANDLE", UsernameValidator.requirementsMessage());
            }
            cleanHandle = UsernameValidator.normalize(handle);
        }
        List<UUID> memberIds = new ArrayList<>();
        if (memberIdentifiers != null) {
            for (String ident : memberIdentifiers) {
                if (ident == null || ident.isBlank()) continue;
                memberIds.add(resolveUser(ident).getId());
            }
        }
        try {
            UUID chatId = chatDao.createGroupOrChannel(type, title, cleanHandle, description, avatarMediaId, creatorId, isPublic, memberIds);
            return chatDao.getChatSummaryForUser(chatId, creatorId)
                    .orElseThrow(() -> new ServiceException("CHAT_NOT_FOUND", "Created chat could not be loaded."));
        } catch (SQLException e) {
            if (e.getMessage() != null && e.getMessage().toLowerCase().contains("unique")) {
                throw new ServiceException("HANDLE_TAKEN", "Handle @" + cleanHandle + " is already in use.");
            }
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public List<ChatSummary> listUserChats(UUID userId) throws ServiceException {
        try {
            return chatDao.listChatsForUser(userId);
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public Optional<ChatSummary> getSummaryForUser(UUID chatId, UUID userId) throws ServiceException {
        try {
            return chatDao.getChatSummaryForUser(chatId, userId);
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public ChatDetails getChatDetails(UUID chatId, UUID requesterId) throws ServiceException {
        try {
            Chat chat = chatDao.findChatById(chatId)
                    .orElseThrow(() -> new ServiceException("CHAT_NOT_FOUND", "Chat not found."));
            Optional<MemberRole> role = chatDao.findMemberRole(chatId, requesterId);
            boolean isPublic = (chat instanceof GroupChat g && g.isPublic())
                    || (chat instanceof Channel ch && ch.isPublic());
            if (role.isEmpty() && !isPublic) {
                throw new ServiceException("FORBIDDEN", "You are not a member of this chat.");
            }
            List<ChatMember> members = chatDao.listMembers(chatId);
            ChatSummary summary = role.isPresent()
                    ? chatDao.getChatSummaryForUser(chatId, requesterId).orElse(null)
                    : null;
            return new ChatDetails(chat, summary, members, role.orElse(null));
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public record ChatDetails(Chat chat, ChatSummary summary, List<ChatMember> members, MemberRole requesterRole) {}

    public ChatSummary joinPublicChat(UUID chatId, UUID userId) throws ServiceException {
        try {
            Chat chat = chatDao.findChatById(chatId)
                    .orElseThrow(() -> new ServiceException("CHAT_NOT_FOUND", "Chat not found."));
            if (chat.getChatType() == ChatType.PRIVATE) {
                throw new ServiceException("FORBIDDEN", "Cannot join a private chat.");
            }
            MemberRole role = (chat.getChatType() == ChatType.CHANNEL) ? MemberRole.SUBSCRIBER : MemberRole.MEMBER;
            chatDao.addMember(chatId, userId, role);
            return chatDao.getChatSummaryForUser(chatId, userId)
                    .orElseThrow(() -> new ServiceException("CHAT_NOT_FOUND", "Failed to load joined chat."));
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public void leaveChat(UUID chatId, UUID userId) throws ServiceException {
        try {
            Chat chat = chatDao.findChatById(chatId)
                    .orElseThrow(() -> new ServiceException("CHAT_NOT_FOUND", "Chat not found."));
            if (chat.getChatType() == ChatType.PRIVATE) {
                throw new ServiceException("FORBIDDEN", "Cannot leave a private chat.");
            }
            chatDao.removeMember(chatId, userId);
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public User addMember(UUID chatId, UUID actorId, String targetUsernameOrId) throws ServiceException {
        try {
            Chat chat = chatDao.findChatById(chatId)
                    .orElseThrow(() -> new ServiceException("CHAT_NOT_FOUND", "Chat not found."));
            MemberRole actorRole = chatDao.findMemberRole(chatId, actorId)
                    .orElseThrow(() -> new ServiceException("FORBIDDEN", "Not a member of this chat."));
            if (!chat.canManageMembers(actorRole)) {
                throw new ServiceException("FORBIDDEN", "Only admins/owners can add members.");
            }
            User target = resolveUser(targetUsernameOrId);
            MemberRole newRole = chat.getChatType() == ChatType.CHANNEL ? MemberRole.SUBSCRIBER : MemberRole.MEMBER;
            chatDao.addMember(chatId, target.getId(), newRole);
            return target;
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public void removeMember(UUID chatId, UUID actorId, UUID targetUserId) throws ServiceException {
        try {
            Chat chat = chatDao.findChatById(chatId)
                    .orElseThrow(() -> new ServiceException("CHAT_NOT_FOUND", "Chat not found."));
            MemberRole actorRole = chatDao.findMemberRole(chatId, actorId)
                    .orElseThrow(() -> new ServiceException("FORBIDDEN", "Not a member."));
            if (!chat.canManageMembers(actorRole)) {
                throw new ServiceException("FORBIDDEN", "Insufficient permissions to remove members.");
            }
            MemberRole targetRole = chatDao.findMemberRole(chatId, targetUserId)
                    .orElseThrow(() -> new ServiceException("USER_NOT_FOUND", "Target is not a member."));
            if (targetRole == MemberRole.OWNER) {
                throw new ServiceException("FORBIDDEN", "Cannot remove the owner.");
            }
            chatDao.removeMember(chatId, targetUserId);
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public void updateMemberRole(UUID chatId, UUID actorId, UUID targetUserId, MemberRole newRole) throws ServiceException {
        try {
            Chat chat = chatDao.findChatById(chatId)
                    .orElseThrow(() -> new ServiceException("CHAT_NOT_FOUND", "Chat not found."));
            MemberRole actorRole = chatDao.findMemberRole(chatId, actorId)
                    .orElseThrow(() -> new ServiceException("FORBIDDEN", "Not a member."));
            if (!actorRole.canAssignRoles()) {
                throw new ServiceException("FORBIDDEN", "Only the owner can assign roles.");
            }
            if (newRole == MemberRole.OWNER) {
                throw new ServiceException("INVALID_ROLE", "Cannot assign OWNER role directly.");
            }
            if (chat.getChatType() == ChatType.PRIVATE) {
                throw new ServiceException("FORBIDDEN", "Private chats do not have roles.");
            }
            chatDao.updateMemberRole(chatId, targetUserId, newRole);
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public void updateSettings(UUID chatId, UUID actorId, Boolean pinned, Boolean muted, Boolean archived,
                               String title, String description, String avatarMediaId) throws ServiceException {
        try {
            MemberRole role = chatDao.findMemberRole(chatId, actorId)
                    .orElseThrow(() -> new ServiceException("FORBIDDEN", "Not a member."));
            if (pinned != null || muted != null || archived != null) {
                chatDao.updateMemberPreferences(chatId, actorId, pinned, muted, archived);
            }
            if (title != null || description != null || avatarMediaId != null) {
                if (role != MemberRole.OWNER && role != MemberRole.ADMIN) {
                    throw new ServiceException("FORBIDDEN", "Only owners/admins can update chat metadata.");
                }
                chatDao.updateChatMetadata(chatId, title, description, avatarMediaId);
            }
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public Set<UUID> getMemberIds(UUID chatId) throws ServiceException {
        try {
            return chatDao.getMemberIds(chatId);
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public List<ChatSummary> searchPublicChats(String query, int limit) throws ServiceException {
        if (query == null || query.isBlank()) return List.of();
        try {
            return chatDao.searchPublicGroupsAndChannels(query, Math.min(Math.max(limit, 1), 50));
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public User resolveUser(String usernameOrUuid) throws ServiceException {
        if (usernameOrUuid == null || usernameOrUuid.isBlank()) {
            throw new ServiceException("INVALID_USER", "Username or User ID is required.");
        }
        String trimmed = usernameOrUuid.trim();
        if (trimmed.startsWith("@")) trimmed = trimmed.substring(1);
        try {
            try {
                UUID uuid = UUID.fromString(trimmed);
                Optional<User> byId = userDao.findById(uuid);
                if (byId.isPresent()) return byId.get();
            } catch (IllegalArgumentException ignored) {
            }
            return userDao.findByUsername(trimmed)
                    .orElseThrow(() -> new ServiceException("USER_NOT_FOUND", "No user found matching '" + usernameOrUuid + "'."));
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }
}
