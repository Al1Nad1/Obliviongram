package com.obliviongram.server.handler;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.obliviongram.server.dao.MediaDao;
import com.obliviongram.server.net.ClientSession;
import com.obliviongram.server.net.SessionRegistry;
import com.obliviongram.server.service.*;
import com.obliviongram.shared.model.*;
import com.obliviongram.shared.protocol.EventType;
import com.obliviongram.shared.protocol.Packet;
import com.obliviongram.shared.protocol.ProtocolCodec;
import com.obliviongram.shared.protocol.RequestType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.*;

import static com.obliviongram.shared.protocol.ProtocolCodec.*;

/**
 * Command Pattern dispatcher routing every RequestType to a registered CommandHandler,
 * enforcing authentication on protected actions and broadcasting scoped real-time events.
 */
public class CommandDispatcher {
    private static final Logger log = LoggerFactory.getLogger(CommandDispatcher.class);

    private final AuthService authService;
    private final ChatService chatService;
    private final MessageService messageService;
    private final MediaService mediaService;
    private final ContactService contactService;
    private final StoryService storyService;
    private final SessionRegistry registry;

    private final Map<RequestType, CommandHandler> handlers = new EnumMap<>(RequestType.class);
    private final Set<RequestType> publicActions = EnumSet.of(RequestType.REGISTER, RequestType.LOGIN);

    public CommandDispatcher(AuthService authService, ChatService chatService, MessageService messageService,
                             MediaService mediaService, ContactService contactService, StoryService storyService,
                             SessionRegistry registry) {
        this.authService = authService;
        this.chatService = chatService;
        this.messageService = messageService;
        this.mediaService = mediaService;
        this.contactService = contactService;
        this.storyService = storyService;
        this.registry = registry;
        registerAll();
    }

    private void registerAll() {
        // Auth & Profile
        handlers.put(RequestType.REGISTER, this::handleRegister);
        handlers.put(RequestType.LOGIN, this::handleLogin);
        handlers.put(RequestType.LOGOUT, this::handleLogout);
        handlers.put(RequestType.GET_ME, this::handleGetMe);
        handlers.put(RequestType.UPDATE_PROFILE, this::handleUpdateProfile);
        handlers.put(RequestType.GET_USER_PROFILE, this::handleGetUserProfile);

        // Search
        handlers.put(RequestType.SEARCH_ALL, this::handleSearchAll);
        handlers.put(RequestType.SEARCH_MESSAGES, this::handleSearchMessages);

        // Chats, Groups, Channels
        handlers.put(RequestType.LIST_CHATS, this::handleListChats);
        handlers.put(RequestType.START_PRIVATE_CHAT, this::handleStartPrivateChat);
        handlers.put(RequestType.CREATE_GROUP, this::handleCreateGroup);
        handlers.put(RequestType.CREATE_CHANNEL, this::handleCreateChannel);
        handlers.put(RequestType.GET_CHAT_DETAILS, this::handleGetChatDetails);
        handlers.put(RequestType.JOIN_CHAT, this::handleJoinChat);
        handlers.put(RequestType.LEAVE_CHAT, this::handleLeaveChat);
        handlers.put(RequestType.ADD_MEMBER, this::handleAddMember);
        handlers.put(RequestType.REMOVE_MEMBER, this::handleRemoveMember);
        handlers.put(RequestType.UPDATE_MEMBER_ROLE, this::handleUpdateMemberRole);
        handlers.put(RequestType.UPDATE_CHAT_SETTINGS, this::handleUpdateChatSettings);

        // Messages
        handlers.put(RequestType.GET_MESSAGES, this::handleGetMessages);
        handlers.put(RequestType.SEND_MESSAGE, this::handleSendMessage);
        handlers.put(RequestType.EDIT_MESSAGE, this::handleEditMessage);
        handlers.put(RequestType.DELETE_MESSAGE, this::handleDeleteMessage);
        handlers.put(RequestType.FORWARD_MESSAGE, this::handleForwardMessage);
        handlers.put(RequestType.MARK_READ, this::handleMarkRead);
        handlers.put(RequestType.TYPING, this::handleTyping);
        handlers.put(RequestType.TOGGLE_REACTION, this::handleToggleReaction);

        // Media
        handlers.put(RequestType.UPLOAD_MEDIA, this::handleUploadMedia);
        handlers.put(RequestType.DOWNLOAD_MEDIA, this::handleDownloadMedia);

        // Contacts
        handlers.put(RequestType.LIST_CONTACTS, this::handleListContacts);
        handlers.put(RequestType.ADD_CONTACT, this::handleAddContact);
        handlers.put(RequestType.REMOVE_CONTACT, this::handleRemoveContact);

        // Stories
        handlers.put(RequestType.LIST_STORIES, this::handleListStories);
        handlers.put(RequestType.CREATE_STORY, this::handleCreateStory);
    }

    public Packet dispatch(ClientSession session, Packet req) {
        RequestType action = req.getAction();
        if (!publicActions.contains(action) && !session.isAuthenticated()) {
            return Packet.error(req.getRequestId(), "UNAUTHORIZED", "Please log in first.");
        }
        CommandHandler handler = handlers.get(action);
        if (handler == null) {
            return Packet.error(req.getRequestId(), "UNSUPPORTED_ACTION", "Unknown action: " + action);
        }
        try {
            return handler.handle(session, req);
        } catch (ServiceException se) {
            return Packet.error(req.getRequestId(), se.getCode(), se.getMessage());
        } catch (IllegalArgumentException iae) {
            return Packet.error(req.getRequestId(), "BAD_REQUEST", iae.getMessage());
        } catch (Exception ex) {
            log.error("Unhandled error processing {}", action, ex);
            return Packet.error(req.getRequestId(), "INTERNAL_ERROR", "Internal server error.");
        }
    }

    public void handleDisconnect(ClientSession session) {
        User u = session.getAuthenticatedUser();
        if (u != null) {
            boolean fullyOffline = registry.unregister(u.getId(), session);
            if (fullyOffline) {
                authService.setOffline(u.getId());
                broadcastPresence(u.getId(), UserStatus.OFFLINE, Instant.now(), u.isHidePresence());
            }
        }
    }

    // ==================== AUTH & PROFILE ====================

    private Packet handleRegister(ClientSession session, Packet req) throws ServiceException {
        JsonObject p = req.getPayload();
        User created = authService.register(
                getString(p, "username"),
                getString(p, "displayName"),
                getString(p, "password"),
                getString(p, "bio")
        );
        // Auto-login on registration for seamless UX
        User loggedIn = authService.login(created.getUsername(), getString(p, "password"));
        session.setAuthenticatedUser(loggedIn);
        registry.register(loggedIn.getId(), session);
        broadcastPresence(loggedIn.getId(), UserStatus.ONLINE, Instant.now(), loggedIn.isHidePresence());

        JsonObject out = obj();
        out.add("user", toJsonTree(loggedIn));
        return Packet.ok(req.getRequestId(), out);
    }

    private Packet handleLogin(ClientSession session, Packet req) throws ServiceException {
        JsonObject p = req.getPayload();
        User user = authService.login(getString(p, "username"), getString(p, "password"));
        session.setAuthenticatedUser(user);
        registry.register(user.getId(), session);
        broadcastPresence(user.getId(), UserStatus.ONLINE, Instant.now(), user.isHidePresence());

        JsonObject out = obj();
        out.add("user", toJsonTree(user));
        return Packet.ok(req.getRequestId(), out);
    }

    private Packet handleLogout(ClientSession session, Packet req) {
        handleDisconnect(session);
        session.setAuthenticatedUser(null);
        return Packet.ok(req.getRequestId(), obj());
    }

    private Packet handleGetMe(ClientSession session, Packet req) throws ServiceException {
        User me = authService.getProfile(session.getUserId());
        session.setAuthenticatedUser(me);
        JsonObject out = obj();
        out.add("user", toJsonTree(me));
        return Packet.ok(req.getRequestId(), out);
    }

    private Packet handleUpdateProfile(ClientSession session, Packet req) throws ServiceException {
        JsonObject p = req.getPayload();
        Boolean hidePresence = p.has("hidePresence") && !p.get("hidePresence").isJsonNull()
                ? p.get("hidePresence").getAsBoolean() : null;
        User updated = authService.updateProfile(
                session.getUserId(),
                getString(p, "displayName"),
                getString(p, "bio"),
                getString(p, "avatarMediaId"),
                hidePresence
        );
        session.setAuthenticatedUser(updated);
        broadcastPresence(updated.getId(), updated.getRawStatus(), Instant.now(), updated.isHidePresence());

        JsonObject out = obj();
        out.add("user", toJsonTree(updated));
        return Packet.ok(req.getRequestId(), out);
    }

    private Packet handleGetUserProfile(ClientSession session, Packet req) throws ServiceException {
        JsonObject p = req.getPayload();
        UUID userId = getUuid(p, "userId");
        String username = getString(p, "username");
        User user = (userId != null)
                ? authService.getProfile(userId)
                : authService.getProfileByUsername(username);
        JsonObject out = obj();
        out.add("user", toJsonTree(user));
        return Packet.ok(req.getRequestId(), out);
    }

    // ==================== SEARCH ====================

    private Packet handleSearchAll(ClientSession session, Packet req) throws ServiceException {
        String query = getString(req.getPayload(), "query");
        int limit = getInt(req.getPayload(), "limit", 25);
        List<User> users = authService.searchUsers(query, limit);
        List<ChatSummary> chats = chatService.searchPublicChats(query, limit);
        JsonObject out = obj();
        out.add("users", toJsonTree(users));
        out.add("chats", toJsonTree(chats));
        return Packet.ok(req.getRequestId(), out);
    }

    private Packet handleSearchMessages(ClientSession session, Packet req) throws ServiceException {
        UUID chatId = getUuid(req.getPayload(), "chatId");
        String query = getString(req.getPayload(), "query");
        List<Message> matches = messageService.searchMessages(chatId, session.getUserId(), query);
        JsonObject out = obj();
        out.add("messages", toJsonTree(matches));
        return Packet.ok(req.getRequestId(), out);
    }

    // ==================== CHATS, GROUPS, CHANNELS ====================

    private Packet handleListChats(ClientSession session, Packet req) throws ServiceException {
        List<ChatSummary> chats = chatService.listUserChats(session.getUserId());
        JsonObject out = obj();
        out.add("chats", toJsonTree(chats));
        return Packet.ok(req.getRequestId(), out);
    }

    private Packet handleStartPrivateChat(ClientSession session, Packet req) throws ServiceException {
        String target = getString(req.getPayload(), "target");
        ChatSummary summary = chatService.startPrivateChat(session.getUserId(), target);

        // Notify peer so their chat list refreshes immediately
        if (summary.getPeerUserId() != null) {
            chatService.getSummaryForUser(summary.getChatId(), summary.getPeerUserId()).ifPresent(peerSummary -> {
                JsonObject evt = obj();
                evt.add("chat", toJsonTree(peerSummary));
                registry.sendToUser(summary.getPeerUserId(), Packet.event(EventType.CHAT_CREATED, evt));
            });
        }

        JsonObject out = obj();
        out.add("chat", toJsonTree(summary));
        return Packet.ok(req.getRequestId(), out);
    }

    private Packet handleCreateGroup(ClientSession session, Packet req) throws ServiceException {
        JsonObject p = req.getPayload();
        List<String> members = new ArrayList<>();
        if (p.has("members") && p.get("members").isJsonArray()) {
            JsonArray arr = p.getAsJsonArray("members");
            for (JsonElement el : arr) {
                if (!el.isJsonNull()) members.add(el.getAsString());
            }
        }
        ChatSummary summary = chatService.createGroup(
                session.getUserId(),
                getString(p, "title"),
                getString(p, "handle"),
                getString(p, "description"),
                getString(p, "avatarMediaId"),
                getBoolean(p, "isPublic", true),
                members
        );
        notifyChatMembers(summary.getChatId(), EventType.CHAT_CREATED, session.getUserId());

        JsonObject out = obj();
        out.add("chat", toJsonTree(summary));
        return Packet.ok(req.getRequestId(), out);
    }

    private Packet handleCreateChannel(ClientSession session, Packet req) throws ServiceException {
        JsonObject p = req.getPayload();
        ChatSummary summary = chatService.createChannel(
                session.getUserId(),
                getString(p, "title"),
                getString(p, "handle"),
                getString(p, "description"),
                getString(p, "avatarMediaId"),
                getBoolean(p, "isPublic", true)
        );
        JsonObject out = obj();
        out.add("chat", toJsonTree(summary));
        return Packet.ok(req.getRequestId(), out);
    }

    private Packet handleGetChatDetails(ClientSession session, Packet req) throws ServiceException {
        UUID chatId = getUuid(req.getPayload(), "chatId");
        ChatService.ChatDetails details = chatService.getChatDetails(chatId, session.getUserId());
        JsonObject out = obj();
        out.addProperty("chatId", details.chat().getId().toString());
        out.addProperty("type", details.chat().getChatType().name());
        out.addProperty("title", details.summary() != null ? details.summary().getTitle() : details.chat().getTitle());
        out.addProperty("handle", details.chat().getHandle());
        out.addProperty("description", details.chat().getDescription());
        out.addProperty("avatarMediaId", details.chat().getAvatarMediaId());
        if (details.requesterRole() != null) {
            out.addProperty("myRole", details.requesterRole().name());
        }
        out.add("members", toJsonTree(details.members()));
        if (details.summary() != null) {
            out.add("summary", toJsonTree(details.summary()));
        }
        return Packet.ok(req.getRequestId(), out);
    }

    private Packet handleJoinChat(ClientSession session, Packet req) throws ServiceException {
        UUID chatId = getUuid(req.getPayload(), "chatId");
        ChatSummary summary = chatService.joinPublicChat(chatId, session.getUserId());
        notifyMemberUpdated(chatId);
        JsonObject out = obj();
        out.add("chat", toJsonTree(summary));
        return Packet.ok(req.getRequestId(), out);
    }

    private Packet handleLeaveChat(ClientSession session, Packet req) throws ServiceException {
        UUID chatId = getUuid(req.getPayload(), "chatId");
        chatService.leaveChat(chatId, session.getUserId());
        notifyMemberUpdated(chatId);
        return Packet.ok(req.getRequestId(), obj());
    }

    private Packet handleAddMember(ClientSession session, Packet req) throws ServiceException {
        JsonObject p = req.getPayload();
        UUID chatId = getUuid(p, "chatId");
        User added = chatService.addMember(chatId, session.getUserId(), getString(p, "target"));
        chatService.getSummaryForUser(chatId, added.getId()).ifPresent(s -> {
            JsonObject evt = obj();
            evt.add("chat", toJsonTree(s));
            registry.sendToUser(added.getId(), Packet.event(EventType.CHAT_CREATED, evt));
        });
        notifyMemberUpdated(chatId);
        JsonObject out = obj();
        out.add("user", toJsonTree(added));
        return Packet.ok(req.getRequestId(), out);
    }

    private Packet handleRemoveMember(ClientSession session, Packet req) throws ServiceException {
        JsonObject p = req.getPayload();
        UUID chatId = getUuid(p, "chatId");
        UUID targetId = getUuid(p, "userId");
        chatService.removeMember(chatId, session.getUserId(), targetId);
        JsonObject evt = obj();
        evt.addProperty("chatId", chatId.toString());
        evt.addProperty("removedUserId", targetId.toString());
        registry.sendToUser(targetId, Packet.event(EventType.MEMBER_UPDATED, evt));
        notifyMemberUpdated(chatId);
        return Packet.ok(req.getRequestId(), obj());
    }

    private Packet handleUpdateMemberRole(ClientSession session, Packet req) throws ServiceException {
        JsonObject p = req.getPayload();
        UUID chatId = getUuid(p, "chatId");
        UUID targetId = getUuid(p, "userId");
        MemberRole role = MemberRole.valueOf(getString(p, "role"));
        chatService.updateMemberRole(chatId, session.getUserId(), targetId, role);
        notifyMemberUpdated(chatId);
        return Packet.ok(req.getRequestId(), obj());
    }

    private Packet handleUpdateChatSettings(ClientSession session, Packet req) throws ServiceException {
        JsonObject p = req.getPayload();
        UUID chatId = getUuid(p, "chatId");
        Boolean pinned = p.has("pinned") && !p.get("pinned").isJsonNull() ? p.get("pinned").getAsBoolean() : null;
        Boolean muted = p.has("muted") && !p.get("muted").isJsonNull() ? p.get("muted").getAsBoolean() : null;
        Boolean archived = p.has("archived") && !p.get("archived").isJsonNull() ? p.get("archived").getAsBoolean() : null;
        chatService.updateSettings(
                chatId, session.getUserId(), pinned, muted, archived,
                getString(p, "title"), getString(p, "description"), getString(p, "avatarMediaId")
        );
        notifyChatMembers(chatId, EventType.CHAT_UPDATED, null);
        JsonObject out = obj();
        chatService.getSummaryForUser(chatId, session.getUserId()).ifPresent(s -> out.add("chat", toJsonTree(s)));
        return Packet.ok(req.getRequestId(), out);
    }

    // ==================== MESSAGES ====================

    private Packet handleGetMessages(ClientSession session, Packet req) throws ServiceException {
        JsonObject p = req.getPayload();
        UUID chatId = getUuid(p, "chatId");
        int limit = getInt(p, "limit", 100);
        int offset = getInt(p, "offset", 0);
        List<Message> messages = messageService.getMessages(chatId, session.getUserId(), limit, offset);
        JsonObject out = obj();
        out.add("messages", toJsonTree(messages));
        return Packet.ok(req.getRequestId(), out);
    }

    private Packet handleSendMessage(ClientSession session, Packet req) throws ServiceException {
        JsonObject p = req.getPayload();
        UUID chatId = getUuid(p, "chatId");
        String typeStr = getString(p, "type");
        MessageType type = (typeStr == null || typeStr.isBlank()) ? MessageType.TEXT : MessageType.valueOf(typeStr);
        Message saved = messageService.sendMessage(
                chatId,
                session.getUserId(),
                type,
                getString(p, "content"),
                getString(p, "mediaId"),
                getString(p, "mediaFileName"),
                p.has("mediaSize") && !p.get("mediaSize").isJsonNull() ? p.get("mediaSize").getAsLong() : 0L,
                getUuid(p, "replyToMessageId")
        );

        Set<UUID> members = chatService.getMemberIds(chatId);
        boolean anyPeerOnline = members.stream()
                .anyMatch(uid -> !uid.equals(session.getUserId()) && registry.isOnline(uid));
        if (anyPeerOnline) {
            messageService.markDelivered(saved.getId());
            saved.setStatus(ReadStatus.DELIVERED);
        }

        JsonObject evt = obj();
        evt.add("message", toJsonTree(saved));
        registry.broadcastToUsers(members, Packet.event(EventType.MESSAGE_NEW, evt), session.getUserId());

        JsonObject out = obj();
        out.add("message", toJsonTree(saved));
        return Packet.ok(req.getRequestId(), out);
    }

    private Packet handleEditMessage(ClientSession session, Packet req) throws ServiceException {
        JsonObject p = req.getPayload();
        Message edited = messageService.editMessage(getUuid(p, "messageId"), session.getUserId(), getString(p, "content"));
        Set<UUID> members = chatService.getMemberIds(edited.getChatId());
        JsonObject evt = obj();
        evt.add("message", toJsonTree(edited));
        registry.broadcastToUsers(members, Packet.event(EventType.MESSAGE_EDITED, evt), null);

        JsonObject out = obj();
        out.add("message", toJsonTree(edited));
        return Packet.ok(req.getRequestId(), out);
    }

    private Packet handleDeleteMessage(ClientSession session, Packet req) throws ServiceException {
        JsonObject p = req.getPayload();
        Message deleted = messageService.deleteMessage(getUuid(p, "messageId"), session.getUserId());
        Set<UUID> members = chatService.getMemberIds(deleted.getChatId());
        JsonObject evt = obj();
        evt.add("message", toJsonTree(deleted));
        registry.broadcastToUsers(members, Packet.event(EventType.MESSAGE_DELETED, evt), null);

        JsonObject out = obj();
        out.add("message", toJsonTree(deleted));
        return Packet.ok(req.getRequestId(), out);
    }

    private Packet handleForwardMessage(ClientSession session, Packet req) throws ServiceException {
        JsonObject p = req.getPayload();
        Message forwarded = messageService.forwardMessage(
                getUuid(p, "sourceMessageId"),
                getUuid(p, "targetChatId"),
                session.getUserId()
        );
        Set<UUID> members = chatService.getMemberIds(forwarded.getChatId());
        JsonObject evt = obj();
        evt.add("message", toJsonTree(forwarded));
        registry.broadcastToUsers(members, Packet.event(EventType.MESSAGE_NEW, evt), session.getUserId());

        JsonObject out = obj();
        out.add("message", toJsonTree(forwarded));
        return Packet.ok(req.getRequestId(), out);
    }

    private Packet handleMarkRead(ClientSession session, Packet req) throws ServiceException {
        UUID chatId = getUuid(req.getPayload(), "chatId");
        List<UUID> readIds = messageService.markChatRead(chatId, session.getUserId());
        if (!readIds.isEmpty()) {
            Set<UUID> members = chatService.getMemberIds(chatId);
            JsonObject evt = obj();
            evt.addProperty("chatId", chatId.toString());
            evt.addProperty("readerId", session.getUserId().toString());
            evt.addProperty("status", ReadStatus.READ.name());
            evt.add("messageIds", toJsonTree(readIds));
            registry.broadcastToUsers(members, Packet.event(EventType.MESSAGE_STATUS_UPDATED, evt), session.getUserId());
        }
        JsonObject out = obj();
        out.addProperty("markedCount", readIds.size());
        return Packet.ok(req.getRequestId(), out);
    }

    private Packet handleTyping(ClientSession session, Packet req) throws ServiceException {
        User me = session.getAuthenticatedUser();
        if (me.isHidePresence()) {
            return Packet.ok(req.getRequestId(), obj());
        }
        JsonObject p = req.getPayload();
        UUID chatId = getUuid(p, "chatId");
        boolean typing = getBoolean(p, "typing", true);
        Set<UUID> members = chatService.getMemberIds(chatId);
        if (members.contains(me.getId())) {
            JsonObject evt = obj();
            evt.addProperty("chatId", chatId.toString());
            evt.addProperty("userId", me.getId().toString());
            evt.addProperty("displayName", me.getDisplayName());
            evt.addProperty("typing", typing);
            registry.broadcastToUsers(members, Packet.event(EventType.TYPING_INDICATOR, evt), me.getId());
        }
        return Packet.ok(req.getRequestId(), obj());
    }

    private Packet handleToggleReaction(ClientSession session, Packet req) throws ServiceException {
        JsonObject p = req.getPayload();
        MessageService.ReactionResult res = messageService.toggleReaction(
                getUuid(p, "messageId"), session.getUserId(), getString(p, "emoji"));
        Set<UUID> members = chatService.getMemberIds(res.chatId());
        JsonObject evt = obj();
        evt.addProperty("chatId", res.chatId().toString());
        evt.addProperty("messageId", res.messageId().toString());
        evt.add("reactions", toJsonTree(res.reactions()));
        registry.broadcastToUsers(members, Packet.event(EventType.REACTION_UPDATED, evt), null);

        JsonObject out = obj();
        out.add("reactions", toJsonTree(res.reactions()));
        return Packet.ok(req.getRequestId(), out);
    }

    // ==================== MEDIA ====================

    private Packet handleUploadMedia(ClientSession session, Packet req) throws ServiceException {
        JsonObject p = req.getPayload();
        MediaDao.MediaRecord rec = mediaService.upload(
                session.getUserId(),
                getString(p, "fileName"),
                getString(p, "mimeType"),
                getString(p, "dataBase64")
        );
        JsonObject out = obj();
        out.addProperty("mediaId", rec.mediaId());
        out.addProperty("fileName", rec.originalName());
        out.addProperty("mimeType", rec.mimeType());
        out.addProperty("sizeBytes", rec.sizeBytes());
        return Packet.ok(req.getRequestId(), out);
    }

    private Packet handleDownloadMedia(ClientSession session, Packet req) throws ServiceException {
        MediaService.MediaPayload media = mediaService.download(getString(req.getPayload(), "mediaId"));
        JsonObject out = obj();
        out.addProperty("mediaId", media.mediaId());
        out.addProperty("fileName", media.fileName());
        out.addProperty("mimeType", media.mimeType());
        out.addProperty("sizeBytes", media.sizeBytes());
        out.addProperty("dataBase64", media.dataBase64());
        return Packet.ok(req.getRequestId(), out);
    }

    // ==================== CONTACTS ====================

    private Packet handleListContacts(ClientSession session, Packet req) throws ServiceException {
        List<Contact> contacts = contactService.listContacts(session.getUserId());
        JsonObject out = obj();
        out.add("contacts", toJsonTree(contacts));
        return Packet.ok(req.getRequestId(), out);
    }

    private Packet handleAddContact(ClientSession session, Packet req) throws ServiceException {
        JsonObject p = req.getPayload();
        User added = contactService.addContact(session.getUserId(), getString(p, "target"), getString(p, "alias"));
        JsonObject out = obj();
        out.add("user", toJsonTree(added));
        return Packet.ok(req.getRequestId(), out);
    }

    private Packet handleRemoveContact(ClientSession session, Packet req) throws ServiceException {
        contactService.removeContact(session.getUserId(), getUuid(req.getPayload(), "userId"));
        return Packet.ok(req.getRequestId(), obj());
    }

    // ==================== STORIES ====================

    private Packet handleListStories(ClientSession session, Packet req) throws ServiceException {
        List<Story> stories = storyService.listVisibleStories(session.getUserId());
        JsonObject out = obj();
        out.add("stories", toJsonTree(stories));
        return Packet.ok(req.getRequestId(), out);
    }

    private Packet handleCreateStory(ClientSession session, Packet req) throws ServiceException {
        JsonObject p = req.getPayload();
        Story story = storyService.createStory(
                session.getUserId(),
                getString(p, "mediaId"),
                getString(p, "mediaType"),
                getString(p, "caption")
        );
        JsonObject evt = obj();
        evt.add("story", toJsonTree(story));
        registry.broadcastToAllOnline(Packet.event(EventType.STORY_NEW, evt), session.getUserId());

        JsonObject out = obj();
        out.add("story", toJsonTree(story));
        return Packet.ok(req.getRequestId(), out);
    }

    // ==================== EVENT HELPERS ====================

    private void broadcastPresence(UUID userId, UserStatus status, Instant lastSeen, boolean hidePresence) {
        JsonObject evt = obj();
        evt.addProperty("userId", userId.toString());
        evt.addProperty("status", hidePresence ? UserStatus.RECENTLY.name() : status.name());
        evt.addProperty("hidePresence", hidePresence);
        if (!hidePresence && lastSeen != null) {
            evt.addProperty("lastSeen", lastSeen.toString());
        }
        registry.broadcastToAllOnline(Packet.event(EventType.USER_PRESENCE, evt), userId);
    }

    private void notifyChatMembers(UUID chatId, EventType eventType, UUID excludeUserId) {
        try {
            Set<UUID> members = chatService.getMemberIds(chatId);
            for (UUID uid : members) {
                if (uid.equals(excludeUserId)) continue;
                chatService.getSummaryForUser(chatId, uid).ifPresent(summary -> {
                    JsonObject evt = obj();
                    evt.add("chat", toJsonTree(summary));
                    registry.sendToUser(uid, Packet.event(eventType, evt));
                });
            }
        } catch (ServiceException ignored) {
        }
    }

    private void notifyMemberUpdated(UUID chatId) {
        try {
            Set<UUID> members = chatService.getMemberIds(chatId);
            JsonObject evt = obj();
            evt.addProperty("chatId", chatId.toString());
            registry.broadcastToUsers(members, Packet.event(EventType.MEMBER_UPDATED, evt), null);
        } catch (ServiceException ignored) {
        }
    }
}
