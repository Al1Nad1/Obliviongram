package com.obliviongram.client.ui;

import com.google.gson.JsonObject;
import com.obliviongram.client.net.ObliviongramApi;
import com.obliviongram.client.state.AppSession;
import com.obliviongram.shared.model.*;
import com.obliviongram.shared.protocol.EventType;
import com.obliviongram.shared.protocol.Packet;
import com.obliviongram.shared.protocol.ProtocolCodec;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.File;
import java.nio.file.Files;
import java.time.Instant;
import java.util.*;
import java.util.function.Consumer;

/**
 * Main Telegram-inspired 3-pane desktop workspace:
 *   Left: Profile bar, Stories strip, Global Search, Category Tabs, Chat / Contacts List.
 *   Center: Conversation Header, In-Chat Search, Rich Message Stream, Reply/Edit Banner, Composer.
 *   Right: Collapsible Inspector Drawer (Peer Profile or Group/Channel Info & Role Management).
 */
public final class MainView {
    private enum FilterTab { ALL, PRIVATE, GROUPS, CHANNELS, CONTACTS, ARCHIVED }

    private final Stage stage;
    private final AppSession session;
    private final Runnable onLogout;
    private final VoiceRecorder voiceRecorder = new VoiceRecorder();

    private final ObservableList<ChatSummary> allChats = FXCollections.observableArrayList();
    private final ObservableList<ChatSummary> visibleChats = FXCollections.observableArrayList();
    private final ObservableList<Contact> contacts = FXCollections.observableArrayList();
    private final ObservableList<Message> messages = FXCollections.observableArrayList();
    private final ObservableList<Story> stories = FXCollections.observableArrayList();

    private FilterTab currentTab = FilterTab.ALL;
    private ChatSummary activeChat;
    private Message replyTarget;
    private Message editTarget;
    private long lastTypingSentMs = 0;

    // UI nodes
    private BorderPane root;
    private StackPane myAvatarHost;
    private Label myNameLabel;
    private HBox storiesStrip;
    private TextField globalSearchField;
    private VBox searchResultsBox;
    private ListView<ChatSummary> chatListView;
    private ListView<Contact> contactsListView;
    private StackPane sidebarListHost;
    private final Map<FilterTab, Button> tabButtons = new EnumMap<>(FilterTab.class);

    // Center pane nodes
    private BorderPane chatArea;
    private VBox emptyState;
    private StackPane chatHeaderAvatar;
    private Label chatHeaderTitle;
    private Label chatHeaderSubtitle;
    private HBox inChatSearchBar;
    private TextField inChatSearchField;
    private ListView<Message> messageListView;
    private HBox replyEditBanner;
    private Label replyEditTitle;
    private Label replyEditSnippet;
    private HBox composerBar;
    private HBox readOnlyBanner;
    private TextArea composerInput;
    private Button voiceBtn;

    // Right inspector
    private VBox inspectorPane;
    private boolean inspectorOpen = false;
    private PauseTransition typingResetTimer;

    private final Consumer<Packet> eventListener = this::onServerEvent;

    public MainView(Stage stage, AppSession session, Runnable onLogout) {
        this.stage = stage;
        this.session = session;
        this.onLogout = onLogout;
    }

    public Parent build() {
        root = new BorderPane();
        root.setLeft(buildSidebar());
        root.setCenter(buildCenterPane());
        inspectorPane = new VBox(12);
        inspectorPane.getStyleClass().add("inspector-pane");
        inspectorPane.setPrefWidth(290);
        inspectorPane.setPadding(new Insets(14));

        session.eventBus().subscribe(eventListener);
        refreshChats();
        refreshContacts();
        refreshStories();
        return root;
    }

    public void dispose() {
        session.eventBus().unsubscribe(eventListener);
    }

    // ==================== PROGRAMMATIC NAVIGATION HELPERS ====================

    public void openChatById(UUID chatId) {
        allChats.stream().filter(c -> c.getChatId().equals(chatId)).findFirst().ifPresent(chat -> {
            chatListView.getSelectionModel().select(chat);
            openChat(chat);
        });
    }

    public void setInspectorVisible(boolean open) {
        if (this.inspectorOpen != open) {
            toggleInspector();
        } else if (open) {
            refreshInspector();
        }
    }

    public void setSearchQuery(String query) {
        globalSearchField.setText(query);
        runGlobalSearch(query);
    }

    public void openContactsTab() {
        selectTab(FilterTab.CONTACTS);
    }

    public void openAllTab() {
        selectTab(FilterTab.ALL);
    }

    public void showReplyPreviewForLastMessage() {
        if (!messages.isEmpty()) {
            startReply(messages.get(messages.size() - 1));
        }
    }

    public void clearComposerReply() {
        clearReplyOrEdit();
    }

    // ==================== LEFT SIDEBAR ====================

    private Node buildSidebar() {
        VBox sidebar = new VBox();
        sidebar.getStyleClass().add("sidebar");
        sidebar.setPrefWidth(352);
        sidebar.setMinWidth(340);

        // Top user header
        User me = session.currentUser();
        myAvatarHost = new StackPane(AvatarHelper.createAvatar(me.getDisplayName(), me.getAvatarMediaId(), 18, true, session.mediaCache()));
        myNameLabel = new Label(me.getDisplayName());
        myNameLabel.getStyleClass().add("title-label");
        Label myHandle = new Label("@" + me.getUsername());
        myHandle.getStyleClass().add("subtitle-label");
        VBox meInfo = new VBox(1, myNameLabel, myHandle);
        HBox meBox = new HBox(10, myAvatarHost, meInfo);
        meBox.setAlignment(Pos.CENTER_LEFT);
        meBox.setStyle("-fx-cursor: hand;");
        meBox.setOnMouseClicked(e -> Dialogs.showMyProfileDialog(stage, session, updated -> {
            myNameLabel.setText(updated.getDisplayName());
            myAvatarHost.getChildren().setAll(AvatarHelper.createAvatar(updated.getDisplayName(), updated.getAvatarMediaId(), 18, !updated.isHidePresence(), session.mediaCache()));
        }));

        Button themeBtn = new Button(session.isDarkTheme() ? "☀" : "🌙");
        themeBtn.getStyleClass().add("btn-ghost");
        themeBtn.setTooltip(new Tooltip("Toggle Light / Dark Theme"));
        themeBtn.setOnAction(e -> {
            boolean dark = session.toggleTheme(stage.getScene());
            themeBtn.setText(dark ? "☀" : "🌙");
        });

        MenuButton newMenu = new MenuButton("+");
        newMenu.getStyleClass().add("btn-primary");
        MenuItem miPv = new MenuItem("New Private Chat");
        miPv.setOnAction(e -> promptStartPrivateChat());
        MenuItem miGroup = new MenuItem("New Group");
        miGroup.setOnAction(e -> Dialogs.showCreateGroupOrChannelDialog(stage, session, false, this::onChatCreatedOrJoined));
        MenuItem miChannel = new MenuItem("New Channel");
        miChannel.setOnAction(e -> Dialogs.showCreateGroupOrChannelDialog(stage, session, true, this::onChatCreatedOrJoined));
        MenuItem miContact = new MenuItem("Add Contact");
        miContact.setOnAction(e -> promptAddContact());
        MenuItem miStory = new MenuItem("Post 24h Story");
        miStory.setOnAction(e -> Dialogs.showCreateStoryDialog(stage, session, s -> refreshStories()));
        MenuItem miLogout = new MenuItem("Sign Out");
        miLogout.setOnAction(e -> {
            dispose();
            session.api().logout();
            session.setCurrentUser(null);
            onLogout.run();
        });
        newMenu.getItems().addAll(miPv, miGroup, miChannel, new SeparatorMenuItem(), miContact, miStory, new SeparatorMenuItem(), miLogout);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(8, meBox, spacer, themeBtn, newMenu);
        header.getStyleClass().add("sidebar-header");
        header.setAlignment(Pos.CENTER_LEFT);

        // Stories bar
        storiesStrip = new HBox(8);
        storiesStrip.setAlignment(Pos.CENTER_LEFT);
        ScrollPane storiesScroll = new ScrollPane(storiesStrip);
        storiesScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        storiesScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        storiesScroll.setFitToHeight(true);
        storiesScroll.setPrefHeight(46);
        storiesScroll.getStyleClass().add("stories-bar");
        storiesScroll.setStyle("-fx-background: transparent; -fx-background-color: transparent;");

        // Global search
        globalSearchField = new TextField();
        globalSearchField.setPromptText("Search users (@id), groups, channels...");
        VBox searchWrap = new VBox(6, globalSearchField);
        searchWrap.setPadding(new Insets(8, 10, 4, 10));

        searchResultsBox = new VBox(5);
        searchResultsBox.getStyleClass().add("search-results-box");
        searchResultsBox.setVisible(false);
        searchResultsBox.setManaged(false);
        VBox.setMargin(searchResultsBox, new Insets(2, 10, 6, 10));

        PauseTransition searchDebounce = new PauseTransition(Duration.millis(260));
        globalSearchField.textProperty().addListener((obs, oldV, newV) -> {
            searchDebounce.setOnFinished(ev -> runGlobalSearch(newV));
            searchDebounce.playFromStart();
        });

        // Filter tabs
        HBox tabs = new HBox(3);
        tabs.setPadding(new Insets(4, 8, 6, 8));
        tabs.setAlignment(Pos.CENTER_LEFT);
        for (FilterTab t : FilterTab.values()) {
            String label = switch (t) {
                case ALL -> "All";
                case PRIVATE -> "PV";
                case GROUPS -> "Groups";
                case CHANNELS -> "Channels";
                case CONTACTS -> "Contacts";
                case ARCHIVED -> "Archive";
            };
            Button btn = new Button(label);
            btn.setMnemonicParsing(false);
            btn.setMinWidth(Region.USE_PREF_SIZE);
            btn.getStyleClass().add("filter-tab");
            btn.setOnAction(e -> selectTab(t));
            tabButtons.put(t, btn);
            tabs.getChildren().add(btn);
        }

        // Chat list
        chatListView = new ListView<>(visibleChats);
        chatListView.getStyleClass().add("chat-list-view");
        chatListView.setCellFactory(lv -> new ChatSummaryCell());
        chatListView.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) openChat(newVal);
        });

        // Contacts list
        contactsListView = new ListView<>(contacts);
        contactsListView.getStyleClass().add("chat-list-view");
        contactsListView.setCellFactory(lv -> new ContactCell());
        contactsListView.setVisible(false);

        sidebarListHost = new StackPane(chatListView, contactsListView);
        VBox.setVgrow(sidebarListHost, Priority.ALWAYS);

        sidebar.getChildren().addAll(header, storiesScroll, searchWrap, searchResultsBox, tabs, sidebarListHost);
        selectTab(FilterTab.ALL);
        return sidebar;
    }

    private void selectTab(FilterTab tab) {
        currentTab = tab;
        tabButtons.forEach((k, btn) -> {
            btn.getStyleClass().remove("filter-tab-active");
            if (k == tab) btn.getStyleClass().add("filter-tab-active");
        });
        boolean isContacts = (tab == FilterTab.CONTACTS);
        contactsListView.setVisible(isContacts);
        chatListView.setVisible(!isContacts);
        if (isContacts) refreshContacts();
        else applyChatFilter();
    }

    private void applyChatFilter() {
        List<ChatSummary> filtered = allChats.stream().filter(c -> switch (currentTab) {
            case ALL -> !c.isArchived();
            case PRIVATE -> !c.isArchived() && c.getType() == ChatType.PRIVATE;
            case GROUPS -> !c.isArchived() && c.getType() == ChatType.GROUP;
            case CHANNELS -> !c.isArchived() && c.getType() == ChatType.CHANNEL;
            case ARCHIVED -> c.isArchived();
            case CONTACTS -> false;
        }).toList();
        UUID selectedId = activeChat != null ? activeChat.getChatId() : null;
        visibleChats.setAll(filtered);
        if (selectedId != null) {
            for (int i = 0; i < visibleChats.size(); i++) {
                if (visibleChats.get(i).getChatId().equals(selectedId)) {
                    chatListView.getSelectionModel().select(i);
                    break;
                }
            }
        }
    }

    private void runGlobalSearch(String raw) {
        String q = raw == null ? "" : raw.trim();
        if (q.isEmpty()) {
            searchResultsBox.getChildren().clear();
            searchResultsBox.setVisible(false);
            searchResultsBox.setManaged(false);
            return;
        }
        session.api().searchAll(q).whenComplete((res, err) -> Platform.runLater(() -> {
            searchResultsBox.getChildren().clear();
            if (err != null) return;
            boolean any = false;
            if (!res.users().isEmpty()) {
                Label hdr = new Label("Users");
                hdr.getStyleClass().add("subtitle-label");
                searchResultsBox.getChildren().add(hdr);
                for (User u : res.users()) {
                    if (u.getId().equals(session.currentUser().getId())) continue;
                    any = true;
                    Button rowBtn = new Button(u.getDisplayName() + " (@" + u.getUsername() + ")");
                    rowBtn.setMnemonicParsing(false);
                    rowBtn.getStyleClass().add("btn-ghost");
                    rowBtn.setMaxWidth(Double.MAX_VALUE);
                    rowBtn.setAlignment(Pos.CENTER_LEFT);
                    rowBtn.setOnAction(e -> {
                        globalSearchField.clear();
                        Dialogs.showUserProfileDialog(stage, session, u,
                                () -> startPrivateChatWith(u.getUsername()), this::refreshContacts);
                    });
                    searchResultsBox.getChildren().add(rowBtn);
                }
            }
            if (!res.chats().isEmpty()) {
                Label hdr = new Label("Public Groups & Channels");
                hdr.getStyleClass().add("subtitle-label");
                searchResultsBox.getChildren().add(hdr);
                for (ChatSummary c : res.chats()) {
                    any = true;
                    String prefix = c.getType() == ChatType.CHANNEL ? "📢 " : "👥 ";
                    Button rowBtn = new Button(prefix + c.getTitle() + (c.getHandle() != null ? " (@" + c.getHandle() + ")" : "") + " — Join");
                    rowBtn.setMnemonicParsing(false);
                    rowBtn.getStyleClass().add("btn-ghost");
                    rowBtn.setMaxWidth(Double.MAX_VALUE);
                    rowBtn.setAlignment(Pos.CENTER_LEFT);
                    rowBtn.setOnAction(e -> {
                        globalSearchField.clear();
                        session.api().joinChat(c.getChatId()).whenComplete((joined, joinErr) -> Platform.runLater(() -> {
                            if (joinErr != null) Dialogs.showError("Join Failed", joinErr.getMessage());
                            else onChatCreatedOrJoined(joined);
                        }));
                    });
                    searchResultsBox.getChildren().add(rowBtn);
                }
            }
            if (!any) {
                Label none = new Label("No matches found.");
                none.getStyleClass().add("subtitle-label");
                searchResultsBox.getChildren().add(none);
            }
            searchResultsBox.setVisible(true);
            searchResultsBox.setManaged(true);
        }));
    }

    // ==================== CENTER CONVERSATION PANE ====================

    private Node buildCenterPane() {
        StackPane centerStack = new StackPane();
        centerStack.getStyleClass().add("chat-pane");

        emptyState = new VBox(10);
        emptyState.setAlignment(Pos.CENTER);
        try (var is = getClass().getResourceAsStream("/images/logo.png")) {
            if (is != null) {
                ImageView emblem = new ImageView(new javafx.scene.image.Image(is));
                emblem.setFitWidth(116);
                emblem.setFitHeight(116);
                emblem.setPreserveRatio(true);
                emptyState.getChildren().add(emblem);
            }
        } catch (Exception ignored) {
        }
        Label welcome = new Label("Welcome to Obliviongram");
        welcome.getStyleClass().add("brand-title");
        Label hint = new Label("Select a chat or click + to start a conversation, group, or channel.");
        hint.getStyleClass().add("subtitle-label");
        emptyState.getChildren().addAll(welcome, hint);

        chatArea = new BorderPane();
        chatArea.setVisible(false);

        // Chat header
        chatHeaderAvatar = new StackPane();
        chatHeaderTitle = new Label();
        chatHeaderTitle.getStyleClass().add("title-label");
        chatHeaderSubtitle = new Label();
        chatHeaderSubtitle.getStyleClass().add("subtitle-label");
        VBox titleBox = new VBox(1, chatHeaderTitle, chatHeaderSubtitle);
        HBox leftHdr = new HBox(10, chatHeaderAvatar, titleBox);
        leftHdr.setAlignment(Pos.CENTER_LEFT);
        leftHdr.setStyle("-fx-cursor: hand;");
        leftHdr.setOnMouseClicked(e -> toggleInspector());

        Button searchMsgsBtn = new Button("🔍");
        searchMsgsBtn.getStyleClass().add("btn-ghost");
        searchMsgsBtn.setTooltip(new Tooltip("Search messages in this chat"));
        searchMsgsBtn.setOnAction(e -> toggleInChatSearch());

        Button infoBtn = new Button("ⓘ Info");
        infoBtn.getStyleClass().add("btn-ghost");
        infoBtn.setOnAction(e -> toggleInspector());

        Region hdrSpacer = new Region();
        HBox.setHgrow(hdrSpacer, Priority.ALWAYS);
        HBox headerBar = new HBox(8, leftHdr, hdrSpacer, searchMsgsBtn, infoBtn);
        headerBar.getStyleClass().add("chat-header");
        headerBar.setAlignment(Pos.CENTER_LEFT);

        // Collapsible in-chat search bar
        inChatSearchField = new TextField();
        inChatSearchField.setPromptText("Search messages in this conversation...");
        HBox.setHgrow(inChatSearchField, Priority.ALWAYS);
        Button runSearchBtn = new Button("Find");
        runSearchBtn.getStyleClass().add("btn-primary");
        Button clearSearchBtn = new Button("✕");
        clearSearchBtn.getStyleClass().add("btn-ghost");
        runSearchBtn.setOnAction(e -> searchInCurrentChat());
        inChatSearchField.setOnAction(e -> searchInCurrentChat());
        clearSearchBtn.setOnAction(e -> {
            inChatSearchField.clear();
            inChatSearchBar.setVisible(false);
            inChatSearchBar.setManaged(false);
            if (activeChat != null) loadMessages(activeChat.getChatId());
        });
        inChatSearchBar = new HBox(8, inChatSearchField, runSearchBtn, clearSearchBtn);
        inChatSearchBar.setPadding(new Insets(6, 14, 6, 14));
        inChatSearchBar.setVisible(false);
        inChatSearchBar.setManaged(false);

        VBox topCluster = new VBox(headerBar, inChatSearchBar);
        chatArea.setTop(topCluster);

        // Messages list
        messageListView = new ListView<>(messages);
        messageListView.setCellFactory(lv -> new MessageBubbleCell());
        chatArea.setCenter(messageListView);

        // Reply / Edit banner
        replyEditTitle = new Label();
        replyEditTitle.getStyleClass().add("online-label");
        replyEditSnippet = new Label();
        replyEditSnippet.getStyleClass().add("subtitle-label");
        VBox reText = new VBox(1, replyEditTitle, replyEditSnippet);
        HBox.setHgrow(reText, Priority.ALWAYS);
        Button cancelReBtn = new Button("✕");
        cancelReBtn.getStyleClass().add("btn-ghost");
        cancelReBtn.setOnAction(e -> clearReplyOrEdit());
        replyEditBanner = new HBox(10, reText, cancelReBtn);
        replyEditBanner.getStyleClass().add("reply-banner");
        replyEditBanner.setAlignment(Pos.CENTER_LEFT);
        replyEditBanner.setVisible(false);
        replyEditBanner.setManaged(false);

        // Composer bar
        MenuButton attachMenu = new MenuButton("📎");
        attachMenu.setMnemonicParsing(false);
        attachMenu.setMinWidth(Region.USE_PREF_SIZE);
        attachMenu.getStyleClass().add("btn-ghost");
        MenuItem attachImg = new MenuItem("Send Photo / GIF");
        attachImg.setOnAction(e -> pickAndSendMedia(true));
        MenuItem attachFile = new MenuItem("Send File / Video / Audio");
        attachFile.setOnAction(e -> pickAndSendMedia(false));
        attachMenu.getItems().addAll(attachImg, attachFile);

        voiceBtn = new Button("🎤");
        voiceBtn.setMnemonicParsing(false);
        voiceBtn.setMinWidth(Region.USE_PREF_SIZE);
        voiceBtn.getStyleClass().add("btn-ghost");
        voiceBtn.setTooltip(new Tooltip("Record & send voice message"));
        voiceBtn.setOnAction(e -> toggleVoiceRecording());

        composerInput = new TextArea();
        composerInput.setPromptText("Write a message... (Enter to send, Shift+Enter for newline)");
        composerInput.setWrapText(true);
        composerInput.setPrefRowCount(2);
        composerInput.setMinWidth(120);
        composerInput.setMaxHeight(90);
        HBox.setHgrow(composerInput, Priority.ALWAYS);

        composerInput.setOnKeyPressed(ev -> {
            if (ev.getCode() == KeyCode.ENTER && !ev.isShiftDown()) {
                ev.consume();
                sendCurrentMessage();
            } else if (activeChat != null && ev.getCode().isLetterKey()) {
                long now = System.currentTimeMillis();
                if (now - lastTypingSentMs > 2200) {
                    lastTypingSentMs = now;
                    session.api().sendTyping(activeChat.getChatId(), true);
                }
            }
        });

        Button sendBtn = new Button("Send");
        sendBtn.setMnemonicParsing(false);
        sendBtn.setMinWidth(Region.USE_PREF_SIZE);
        sendBtn.getStyleClass().add("btn-primary");
        sendBtn.setOnAction(e -> sendCurrentMessage());

        composerBar = new HBox(8, attachMenu, voiceBtn, composerInput, sendBtn);
        composerBar.getStyleClass().add("composer-bar");
        composerBar.setAlignment(Pos.CENTER);

        // Read-only channel banner
        Label roLabel = new Label("📢 Read-only Channel — Only the owner and admins can broadcast posts here.");
        roLabel.getStyleClass().add("subtitle-label");
        readOnlyBanner = new HBox(roLabel);
        readOnlyBanner.getStyleClass().add("readonly-banner");
        readOnlyBanner.setVisible(false);
        readOnlyBanner.setManaged(false);

        VBox bottomCluster = new VBox(replyEditBanner, composerBar, readOnlyBanner);
        chatArea.setBottom(bottomCluster);

        centerStack.getChildren().addAll(emptyState, chatArea);
        return centerStack;
    }

    // ==================== CHAT ACTIONS ====================

    private void openChat(ChatSummary chat) {
        this.activeChat = chat;
        clearReplyOrEdit();
        emptyState.setVisible(false);
        chatArea.setVisible(true);

        boolean canPost = chat.canCurrentUserPost();
        composerBar.setVisible(canPost);
        composerBar.setManaged(canPost);
        readOnlyBanner.setVisible(!canPost);
        readOnlyBanner.setManaged(!canPost);

        updateChatHeader(chat);
        loadMessages(chat.getChatId());
        session.api().markRead(chat.getChatId()).thenRun(() -> Platform.runLater(() -> {
            chat.setUnreadCount(0);
            chatListView.refresh();
        }));

        if (inspectorOpen) refreshInspector();
    }

    private void updateChatHeader(ChatSummary chat) {
        boolean online = chat.getType() == ChatType.PRIVATE
                && !chat.isPeerHidePresence()
                && chat.getPeerStatus() == UserStatus.ONLINE;
        chatHeaderAvatar.getChildren().setAll(AvatarHelper.createAvatar(
                chat.getTitle(), chat.getAvatarMediaId(), 19, online, session.mediaCache()));
        chatHeaderTitle.setText(chat.getTitle());
        chatHeaderSubtitle.setText(defaultSubtitle(chat));
    }

    private String defaultSubtitle(ChatSummary chat) {
        return switch (chat.getType()) {
            case PRIVATE -> TimeFormatter.presenceText(chat.getPeerStatus(), chat.getPeerLastSeen(), chat.isPeerHidePresence());
            case GROUP -> chat.getMemberCount() + " members";
            case CHANNEL -> chat.getMemberCount() + " subscribers";
        };
    }

    private void loadMessages(UUID chatId) {
        session.api().getMessages(chatId, 150, 0).whenComplete((list, err) -> Platform.runLater(() -> {
            if (err != null) {
                Dialogs.showError("History Error", err.getMessage());
                return;
            }
            if (activeChat != null && activeChat.getChatId().equals(chatId)) {
                messages.setAll(list);
                if (!messages.isEmpty()) {
                    messageListView.scrollTo(messages.size() - 1);
                }
            }
        }));
    }

    private void sendCurrentMessage() {
        if (activeChat == null) return;
        String text = composerInput.getText().trim();
        if (text.isEmpty()) return;

        if (editTarget != null) {
            UUID msgId = editTarget.getId();
            composerInput.clear();
            clearReplyOrEdit();
            session.api().editMessage(msgId, text).whenComplete((edited, err) -> Platform.runLater(() -> {
                if (err != null) Dialogs.showError("Edit Failed", err.getMessage());
            }));
            return;
        }

        UUID replyId = replyTarget != null ? replyTarget.getId() : null;
        composerInput.clear();
        clearReplyOrEdit();

        session.api().sendMessage(activeChat.getChatId(), MessageType.TEXT, text, null, null, 0, replyId)
                .whenComplete((saved, err) -> Platform.runLater(() -> {
                    if (err != null) {
                        Dialogs.showError("Send Failed", err.getMessage());
                    } else {
                        appendOrUpdateMessage(saved);
                        refreshChats();
                    }
                }));
    }

    private void pickAndSendMedia(boolean imagesOnly) {
        if (activeChat == null) return;
        FileChooser fc = new FileChooser();
        fc.setTitle(imagesOnly ? "Send Image / GIF" : "Send File / Video / Audio");
        if (imagesOnly) {
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Images & GIFs", "*.png", "*.jpg", "*.jpeg", "*.gif", "*.webp"));
        }
        File file = fc.showOpenDialog(stage);
        if (file == null) return;

        String lower = file.getName().toLowerCase();
        MessageType msgType;
        if (lower.endsWith(".gif")) msgType = MessageType.GIF;
        else if (lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".webp")) msgType = MessageType.IMAGE;
        else if (lower.endsWith(".mp4") || lower.endsWith(".mov") || lower.endsWith(".mkv")) msgType = MessageType.VIDEO;
        else if (lower.endsWith(".wav") || lower.endsWith(".mp3") || lower.endsWith(".ogg")) msgType = MessageType.VOICE;
        else msgType = MessageType.FILE;

        String caption = composerInput.getText().trim();
        UUID replyId = replyTarget != null ? replyTarget.getId() : null;
        composerInput.clear();
        clearReplyOrEdit();

        session.api().uploadFile(file.toPath()).thenCompose(up ->
                session.api().sendMessage(activeChat.getChatId(), msgType, caption, up.mediaId(), up.fileName(), up.sizeBytes(), replyId)
        ).whenComplete((saved, err) -> Platform.runLater(() -> {
            if (err != null) Dialogs.showError("Media Upload Failed", err.getMessage());
            else {
                appendOrUpdateMessage(saved);
                refreshChats();
            }
        }));
    }

    private void toggleVoiceRecording() {
        if (activeChat == null) return;
        if (!voiceRecorder.isRecording()) {
            try {
                voiceRecorder.start();
                voiceBtn.setText("⏹");
                voiceBtn.setStyle("-fx-background-color: #E53935; -fx-text-fill: white;");
            } catch (Exception ex) {
                Dialogs.showError("Microphone Unavailable", ex.getMessage());
            }
        } else {
            try {
                byte[] wav = voiceRecorder.stopAndGetWav();
                voiceBtn.setText("🎤");
                voiceBtn.setStyle("");
                if (wav.length > 0) {
                    String name = "voice_" + Instant.now().getEpochSecond() + ".wav";
                    session.api().uploadBytes(name, "audio/wav", wav).thenCompose(up ->
                            session.api().sendMessage(activeChat.getChatId(), MessageType.VOICE, "", up.mediaId(), up.fileName(), up.sizeBytes(), null)
                    ).whenComplete((saved, err) -> Platform.runLater(() -> {
                        if (err != null) Dialogs.showError("Voice Send Failed", err.getMessage());
                        else {
                            appendOrUpdateMessage(saved);
                            refreshChats();
                        }
                    }));
                }
            } catch (Exception ex) {
                Dialogs.showError("Voice Error", ex.getMessage());
            }
        }
    }

    private void startReply(Message target) {
        this.editTarget = null;
        this.replyTarget = target;
        replyEditTitle.setText("Replying to " + target.getSenderDisplayName());
        replyEditSnippet.setText(target.getPreviewText());
        replyEditBanner.setVisible(true);
        replyEditBanner.setManaged(true);
        composerInput.requestFocus();
    }

    private void startEdit(Message target) {
        this.replyTarget = null;
        this.editTarget = target;
        replyEditTitle.setText("Editing message");
        replyEditSnippet.setText(target.getContent());
        replyEditBanner.setVisible(true);
        replyEditBanner.setManaged(true);
        composerInput.setText(target.getContent());
        composerInput.requestFocus();
    }

    private void clearReplyOrEdit() {
        replyTarget = null;
        editTarget = null;
        replyEditBanner.setVisible(false);
        replyEditBanner.setManaged(false);
    }

    private void toggleInChatSearch() {
        boolean show = !inChatSearchBar.isVisible();
        inChatSearchBar.setVisible(show);
        inChatSearchBar.setManaged(show);
        if (show) inChatSearchField.requestFocus();
        else if (activeChat != null) loadMessages(activeChat.getChatId());
    }

    private void searchInCurrentChat() {
        if (activeChat == null) return;
        String q = inChatSearchField.getText().trim();
        if (q.isEmpty()) {
            loadMessages(activeChat.getChatId());
            return;
        }
        session.api().searchMessages(activeChat.getChatId(), q).whenComplete((matches, err) -> Platform.runLater(() -> {
            if (err == null) messages.setAll(matches);
        }));
    }

    // ==================== RIGHT INSPECTOR ====================

    private void toggleInspector() {
        inspectorOpen = !inspectorOpen;
        if (inspectorOpen && activeChat != null) {
            root.setRight(inspectorPane);
            refreshInspector();
        } else {
            root.setRight(null);
        }
    }

    private void refreshInspector() {
        if (!inspectorOpen || activeChat == null) return;
        inspectorPane.getChildren().clear();

        if (activeChat.getType() == ChatType.PRIVATE && activeChat.getPeerUserId() != null) {
            session.api().getUserProfile(activeChat.getPeerUserId()).whenComplete((u, err) -> Platform.runLater(() -> {
                if (err != null) return;
                inspectorPane.getChildren().clear();
                Label title = new Label("User Profile");
                title.getStyleClass().add("title-label");
                StackPane avatar = AvatarHelper.createAvatar(u.getDisplayName(), u.getAvatarMediaId(), 38,
                        u.getStatus() == UserStatus.ONLINE, session.mediaCache());
                Label name = new Label(u.getDisplayName());
                name.getStyleClass().add("title-label");
                Label handle = new Label("@" + u.getUsername());
                handle.getStyleClass().add("online-label");
                Label status = new Label(TimeFormatter.presenceText(u.getStatus(), u.getLastSeen(), u.isHidePresence()));
                status.getStyleClass().add("subtitle-label");
                Label bio = new Label(u.getBio().isBlank() ? "No bio." : u.getBio());
                bio.setWrapText(true);
                bio.getStyleClass().add("bubble-text");
                Label uuidLbl = new Label("ID: " + u.getId());
                uuidLbl.getStyleClass().add("subtitle-label");
                uuidLbl.setWrapText(true);

                Button saveContact = new Button("Add to Contacts");
                saveContact.getStyleClass().add("btn-primary");
                saveContact.setMaxWidth(Double.MAX_VALUE);
                saveContact.setOnAction(e -> session.api().addContact(u.getUsername(), u.getDisplayName())
                        .whenComplete((x, ex) -> Platform.runLater(() -> {
                            if (ex == null) {
                                Dialogs.showInfo("Contact Saved", u.getDisplayName() + " added to contacts.");
                                refreshContacts();
                            }
                        })));
                inspectorPane.getChildren().addAll(title, new Separator(), avatar, name, handle, status, new Separator(), bio, uuidLbl, saveContact);
            }));
            return;
        }

        // Group / Channel details & member management
        session.api().getChatDetails(activeChat.getChatId()).whenComplete((details, err) -> Platform.runLater(() -> {
            if (err != null) return;
            inspectorPane.getChildren().clear();

            Label hdr = new Label(details.type() == ChatType.CHANNEL ? "Channel Info" : "Group Info");
            hdr.getStyleClass().add("title-label");

            StackPane avatar = AvatarHelper.createAvatar(details.title(), details.avatarMediaId(), 34, false, session.mediaCache());
            Label name = new Label(details.title());
            name.getStyleClass().add("title-label");
            Label handle = new Label(details.handle() != null ? "@" + details.handle() : "Private " + details.type().name().toLowerCase());
            handle.getStyleClass().add("online-label");
            Label desc = new Label(details.description().isBlank() ? "No description." : details.description());
            desc.setWrapText(true);
            desc.getStyleClass().add("subtitle-label");

            inspectorPane.getChildren().addAll(hdr, new Separator(), avatar, name, handle, desc);

            boolean canManage = details.myRole() != null && details.myRole().canManageMembers();
            if (canManage) {
                Button changePicBtn = new Button("Change Picture");
                changePicBtn.getStyleClass().add("btn-ghost");
                changePicBtn.setOnAction(e -> {
                    FileChooser fc = new FileChooser();
                    fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Images", "*.png", "*.jpg", "*.jpeg"));
                    File f = fc.showOpenDialog(stage);
                    if (f != null) {
                        session.api().uploadFile(f.toPath())
                                .thenCompose(up -> session.api().updateChatSettings(details.chatId(), null, null, null, null, null, up.mediaId()))
                                .whenComplete((v, ex) -> Platform.runLater(() -> {
                                    if (ex == null) {
                                        refreshChats();
                                        refreshInspector();
                                    }
                                }));
                    }
                });

                TextField addField = new TextField();
                addField.setPromptText("Add user by @username or ID");
                HBox.setHgrow(addField, Priority.ALWAYS);
                Button addBtn = new Button("Add");
                addBtn.getStyleClass().add("btn-primary");
                addBtn.setOnAction(e -> {
                    String target = addField.getText().trim();
                    if (target.isEmpty()) return;
                    addField.clear();
                    session.api().addMember(details.chatId(), target).whenComplete((u, ex) -> Platform.runLater(() -> {
                        if (ex != null) Dialogs.showError("Add Member Failed", ex.getMessage());
                        else refreshInspector();
                    }));
                });
                inspectorPane.getChildren().addAll(changePicBtn, new HBox(6, addField, addBtn));
            }

            Label mHdr = new Label((details.type() == ChatType.CHANNEL ? "Subscribers (" : "Members (") + details.members().size() + ")");
            mHdr.getStyleClass().add("title-label");

            ListView<ChatMember> membersList = new ListView<>(FXCollections.observableArrayList(details.members()));
            VBox.setVgrow(membersList, Priority.ALWAYS);
            membersList.setCellFactory(lv -> new ListCell<>() {
                @Override
                protected void updateItem(ChatMember m, boolean empty) {
                    super.updateItem(m, empty);
                    if (empty || m == null) { setGraphic(null); setContextMenu(null); return; }
                    StackPane av = AvatarHelper.createAvatar(m.getDisplayName(), m.getAvatarMediaId(), 14,
                            m.getStatus() == UserStatus.ONLINE, session.mediaCache());
                    Label nm = new Label(m.getDisplayName());
                    nm.getStyleClass().add("bubble-text");
                    Label un = new Label("@" + m.getUsername());
                    un.getStyleClass().add("subtitle-label");
                    VBox info = new VBox(1, nm, un);
                    HBox.setHgrow(info, Priority.ALWAYS);
                    Label roleBadge = new Label(m.getRole().name());
                    roleBadge.getStyleClass().add(switch (m.getRole()) {
                        case OWNER -> "role-badge-owner";
                        case ADMIN -> "role-badge-admin";
                        default -> "role-badge";
                    });
                    HBox row = new HBox(8, av, info, roleBadge);
                    row.setAlignment(Pos.CENTER_LEFT);
                    row.setOnMouseClicked(ev -> {
                        if (ev.getClickCount() == 2) {
                            session.api().getUserProfile(m.getUserId()).thenAccept(u -> Platform.runLater(() ->
                                    Dialogs.showUserProfileDialog(stage, session, u, () -> startPrivateChatWith(u.getUsername()), MainView.this::refreshContacts)));
                        }
                    });
                    setGraphic(row);

                    // Role management menu for Owner/Admin
                    if (m.getRole() != MemberRole.OWNER && !m.getUserId().equals(session.currentUser().getId())) {
                        ContextMenu cm = new ContextMenu();
                        if (details.myRole() == MemberRole.OWNER) {
                            MenuItem promoteAdmin = new MenuItem("Set as Admin");
                            promoteAdmin.setOnAction(e -> changeRole(details.chatId(), m.getUserId(), MemberRole.ADMIN));
                            MenuItem promoteMod = new MenuItem("Set as Moderator");
                            promoteMod.setOnAction(e -> changeRole(details.chatId(), m.getUserId(), MemberRole.MODERATOR));
                            MemberRole baseRole = details.type() == ChatType.CHANNEL ? MemberRole.SUBSCRIBER : MemberRole.MEMBER;
                            MenuItem demote = new MenuItem("Demote to " + baseRole.name());
                            demote.setOnAction(e -> changeRole(details.chatId(), m.getUserId(), baseRole));
                            cm.getItems().addAll(promoteAdmin, promoteMod, demote);
                        }
                        if (canManage) {
                            MenuItem kick = new MenuItem("Remove from " + details.type().name().toLowerCase());
                            kick.setOnAction(e -> session.api().removeMember(details.chatId(), m.getUserId())
                                    .whenComplete((v, ex) -> Platform.runLater(() -> {
                                        if (ex != null) Dialogs.showError("Remove Failed", ex.getMessage());
                                        else refreshInspector();
                                    })));
                            cm.getItems().add(kick);
                        }
                        if (!cm.getItems().isEmpty()) setContextMenu(cm);
                    }
                }
            });

            Button leaveBtn = new Button("Leave " + (details.type() == ChatType.CHANNEL ? "Channel" : "Group"));
            leaveBtn.getStyleClass().add("btn-danger");
            leaveBtn.setMaxWidth(Double.MAX_VALUE);
            leaveBtn.setOnAction(e -> session.api().leaveChat(details.chatId()).whenComplete((v, ex) -> Platform.runLater(() -> {
                if (ex == null) {
                    activeChat = null;
                    chatArea.setVisible(false);
                    emptyState.setVisible(true);
                    root.setRight(null);
                    inspectorOpen = false;
                    refreshChats();
                }
            })));

            inspectorPane.getChildren().addAll(new Separator(), mHdr, membersList, leaveBtn);
        }));
    }

    private void changeRole(UUID chatId, UUID userId, MemberRole role) {
        session.api().updateMemberRole(chatId, userId, role).whenComplete((v, ex) -> Platform.runLater(() -> {
            if (ex != null) Dialogs.showError("Role Update Failed", ex.getMessage());
            else refreshInspector();
        }));
    }

    // ==================== REFRESH & PROMPTS ====================

    private void refreshChats() {
        session.api().listChats().whenComplete((list, err) -> Platform.runLater(() -> {
            if (err != null) return;
            allChats.setAll(list);
            if (activeChat != null) {
                allChats.stream().filter(c -> c.getChatId().equals(activeChat.getChatId())).findFirst()
                        .ifPresent(updated -> {
                            activeChat = updated;
                            updateChatHeader(updated);
                        });
            }
            applyChatFilter();
        }));
    }

    private void refreshContacts() {
        session.api().listContacts().whenComplete((list, err) -> Platform.runLater(() -> {
            if (err == null) contacts.setAll(list);
        }));
    }

    private void refreshStories() {
        session.api().listStories().whenComplete((list, err) -> Platform.runLater(() -> {
            if (err != null) return;
            stories.setAll(list);
            storiesStrip.getChildren().clear();
            Button addStory = new Button("+ Story");
            addStory.getStyleClass().add("story-chip");
            addStory.setOnAction(e -> Dialogs.showCreateStoryDialog(stage, session, s -> refreshStories()));
            storiesStrip.getChildren().add(addStory);
            for (Story s : stories) {
                Button chip = new Button("◉ " + s.getDisplayName());
                chip.getStyleClass().add("story-chip");
                chip.setOnAction(e -> Dialogs.showStoryViewer(stage, session, s));
                storiesStrip.getChildren().add(chip);
            }
        }));
    }

    private void promptStartPrivateChat() {
        TextInputDialog d = new TextInputDialog();
        d.initOwner(stage);
        d.setTitle("New Private Chat");
        d.setHeaderText("Enter username (@handle) or User UUID:");
        d.showAndWait().ifPresent(target -> {
            if (!target.isBlank()) startPrivateChatWith(target.trim());
        });
    }

    private void startPrivateChatWith(String target) {
        session.api().startPrivateChat(target).whenComplete((chat, err) -> Platform.runLater(() -> {
            if (err != null) Dialogs.showError("Could Not Start Chat", err.getMessage());
            else onChatCreatedOrJoined(chat);
        }));
    }

    private void promptAddContact() {
        TextInputDialog d = new TextInputDialog();
        d.initOwner(stage);
        d.setTitle("Add Contact");
        d.setHeaderText("Enter user's @username or User ID:");
        d.showAndWait().ifPresent(target -> {
            if (!target.isBlank()) {
                session.api().addContact(target.trim(), "").whenComplete((u, err) -> Platform.runLater(() -> {
                    if (err != null) Dialogs.showError("Add Contact Failed", err.getMessage());
                    else {
                        Dialogs.showInfo("Contact Added", u.getDisplayName() + " (@" + u.getUsername() + ") saved.");
                        refreshContacts();
                    }
                }));
            }
        });
    }

    private void onChatCreatedOrJoined(ChatSummary chat) {
        selectTab(FilterTab.ALL);
        refreshChats();
        openChat(chat);
    }

    // ==================== REAL-TIME SERVER EVENTS (OBSERVER) ====================

    private void onServerEvent(Packet evt) {
        EventType type = evt.getEvent();
        JsonObject pl = evt.getPayload();
        if (type == null) return;

        switch (type) {
            case MESSAGE_NEW -> {
                Message m = ProtocolCodec.fromJson(pl.get("message"), Message.class);
                if (activeChat != null && activeChat.getChatId().equals(m.getChatId())) {
                    appendOrUpdateMessage(m);
                    session.api().markRead(activeChat.getChatId());
                }
                refreshChats();
            }
            case MESSAGE_EDITED, MESSAGE_DELETED -> {
                Message m = ProtocolCodec.fromJson(pl.get("message"), Message.class);
                if (activeChat != null && activeChat.getChatId().equals(m.getChatId())) {
                    appendOrUpdateMessage(m);
                }
                refreshChats();
            }
            case MESSAGE_STATUS_UPDATED -> {
                UUID chatId = ProtocolCodec.getUuid(pl, "chatId");
                if (activeChat != null && activeChat.getChatId().equals(chatId)) {
                    ReadStatus st = ReadStatus.valueOf(ProtocolCodec.getString(pl, "status"));
                    for (Message m : messages) {
                        if (m.getSenderId().equals(session.currentUser().getId())) {
                            m.setStatus(st);
                        }
                    }
                    messageListView.refresh();
                }
            }
            case REACTION_UPDATED -> {
                UUID chatId = ProtocolCodec.getUuid(pl, "chatId");
                UUID msgId = ProtocolCodec.getUuid(pl, "messageId");
                if (activeChat != null && activeChat.getChatId().equals(chatId)) {
                    Map<String, Integer> reactions = ProtocolCodec.fromJson(
                            pl.get("reactions"), new com.google.gson.reflect.TypeToken<Map<String, Integer>>() {}.getType());
                    for (Message m : messages) {
                        if (m.getId().equals(msgId)) {
                            m.setReactions(reactions);
                            break;
                        }
                    }
                    messageListView.refresh();
                }
            }
            case CHAT_CREATED, CHAT_UPDATED, USER_PRESENCE -> refreshChats();
            case MEMBER_UPDATED -> {
                refreshChats();
                if (inspectorOpen) refreshInspector();
            }
            case TYPING_INDICATOR -> {
                UUID chatId = ProtocolCodec.getUuid(pl, "chatId");
                if (activeChat != null && activeChat.getChatId().equals(chatId)) {
                    String who = ProtocolCodec.getString(pl, "displayName");
                    chatHeaderSubtitle.setText(who + " is typing...");
                    if (typingResetTimer != null) typingResetTimer.stop();
                    typingResetTimer = new PauseTransition(Duration.seconds(3));
                    typingResetTimer.setOnFinished(e -> {
                        if (activeChat != null) chatHeaderSubtitle.setText(defaultSubtitle(activeChat));
                    });
                    typingResetTimer.play();
                }
            }
            case STORY_NEW -> refreshStories();
        }
    }

    private void appendOrUpdateMessage(Message m) {
        for (int i = 0; i < messages.size(); i++) {
            if (messages.get(i).getId().equals(m.getId())) {
                messages.set(i, m);
                return;
            }
        }
        messages.add(m);
        messageListView.scrollTo(messages.size() - 1);
    }

    // ==================== CUSTOM CELLS ====================

    private final class ChatSummaryCell extends ListCell<ChatSummary> {
        @Override
        protected void updateItem(ChatSummary item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                setGraphic(null);
                setContextMenu(null);
                return;
            }

            boolean online = item.getType() == ChatType.PRIVATE
                    && !item.isPeerHidePresence()
                    && item.getPeerStatus() == UserStatus.ONLINE;
            StackPane avatar = AvatarHelper.createAvatar(item.getTitle(), item.getAvatarMediaId(), 20, online, session.mediaCache());

            String prefix = switch (item.getType()) {
                case CHANNEL -> "📢 ";
                case GROUP -> "👥 ";
                case PRIVATE -> "";
            };
            Label title = new Label((item.isPinned() ? "📌 " : "") + prefix + item.getTitle());
            title.getStyleClass().add("title-label");
            title.setMaxWidth(165);

            Label time = new Label(TimeFormatter.shortTime(item.getLastMessageAt()));
            time.getStyleClass().add("subtitle-label");
            Region topSpacer = new Region();
            HBox.setHgrow(topSpacer, Priority.ALWAYS);
            HBox topRow = new HBox(4, title, topSpacer, time);
            topRow.setAlignment(Pos.CENTER_LEFT);

            Label preview = new Label((item.isMuted() ? "🔇 " : "") + item.getLastMessagePreview());
            preview.getStyleClass().add("subtitle-label");
            preview.setMaxWidth(185);
            Region botSpacer = new Region();
            HBox.setHgrow(botSpacer, Priority.ALWAYS);
            HBox botRow = new HBox(4, preview, botSpacer);
            botRow.setAlignment(Pos.CENTER_LEFT);
            if (item.getUnreadCount() > 0) {
                Label badge = new Label(String.valueOf(item.getUnreadCount()));
                badge.getStyleClass().add("unread-badge");
                botRow.getChildren().add(badge);
            }

            VBox col = new VBox(3, topRow, botRow);
            HBox.setHgrow(col, Priority.ALWAYS);
            HBox row = new HBox(10, avatar, col);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(4, 6, 4, 6));
            setGraphic(row);

            ContextMenu menu = new ContextMenu();
            MenuItem pin = new MenuItem(item.isPinned() ? "Unpin" : "Pin");
            pin.setOnAction(e -> session.api().updateChatSettings(item.getChatId(), !item.isPinned(), null, null, null, null, null)
                    .thenRun(() -> Platform.runLater(MainView.this::refreshChats)));
            MenuItem mute = new MenuItem(item.isMuted() ? "Unmute" : "Mute");
            mute.setOnAction(e -> session.api().updateChatSettings(item.getChatId(), null, !item.isMuted(), null, null, null, null)
                    .thenRun(() -> Platform.runLater(MainView.this::refreshChats)));
            MenuItem archive = new MenuItem(item.isArchived() ? "Unarchive" : "Archive");
            archive.setOnAction(e -> session.api().updateChatSettings(item.getChatId(), null, null, !item.isArchived(), null, null, null)
                    .thenRun(() -> Platform.runLater(MainView.this::refreshChats)));
            menu.getItems().addAll(pin, mute, archive);
            setContextMenu(menu);
        }
    }

    private final class ContactCell extends ListCell<Contact> {
        @Override
        protected void updateItem(Contact item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null || item.getUser() == null) {
                setGraphic(null);
                setContextMenu(null);
                return;
            }
            User u = item.getUser();
            StackPane avatar = AvatarHelper.createAvatar(item.getEffectiveName(), u.getAvatarMediaId(), 18,
                    u.getStatus() == UserStatus.ONLINE, session.mediaCache());
            Label name = new Label(item.getEffectiveName());
            name.getStyleClass().add("title-label");
            Label sub = new Label("@" + u.getUsername() + " • " + TimeFormatter.presenceText(u.getStatus(), u.getLastSeen(), u.isHidePresence()));
            sub.getStyleClass().add("subtitle-label");
            VBox box = new VBox(2, name, sub);
            HBox row = new HBox(10, avatar, box);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(4, 6, 4, 6));
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 1) {
                    Dialogs.showUserProfileDialog(stage, session, u, () -> startPrivateChatWith(u.getUsername()), MainView.this::refreshContacts);
                }
            });
            setGraphic(row);

            ContextMenu cm = new ContextMenu();
            MenuItem chatMi = new MenuItem("Send Message");
            chatMi.setOnAction(e -> startPrivateChatWith(u.getUsername()));
            MenuItem delMi = new MenuItem("Remove Contact");
            delMi.setOnAction(e -> session.api().removeContact(u.getId()).thenRun(() -> Platform.runLater(MainView.this::refreshContacts)));
            cm.getItems().addAll(chatMi, delMi);
            setContextMenu(cm);
        }
    }

    private final class MessageBubbleCell extends ListCell<Message> {
        @Override
        protected void updateItem(Message msg, boolean empty) {
            super.updateItem(msg, empty);
            if (empty || msg == null) {
                setGraphic(null);
                setContextMenu(null);
                return;
            }

            boolean outgoing = msg.getSenderId().equals(session.currentUser().getId());
            VBox bubble = new VBox(4);
            bubble.getStyleClass().add(outgoing ? "bubble-out" : "bubble-in");
            bubble.setMaxWidth(480);

            // Sender name in groups/channels
            if (!outgoing && activeChat != null && activeChat.getType() != ChatType.PRIVATE) {
                Label sender = new Label(msg.getSenderDisplayName() != null ? msg.getSenderDisplayName() : msg.getSenderUsername());
                sender.getStyleClass().add("bubble-sender");
                sender.setOnMouseClicked(e -> session.api().getUserProfile(msg.getSenderId())
                        .thenAccept(u -> Platform.runLater(() ->
                                Dialogs.showUserProfileDialog(stage, session, u, () -> startPrivateChatWith(u.getUsername()), MainView.this::refreshContacts))));
                bubble.getChildren().add(sender);
            }

            // Forwarded banner
            if (msg.getForwardedFromName() != null && !msg.getForwardedFromName().isBlank()) {
                Label fwd = new Label("↪ Forwarded from " + msg.getForwardedFromName());
                fwd.getStyleClass().add("online-label");
                bubble.getChildren().add(fwd);
            }

            // Reply quote
            if (msg.getReplyToMessageId() != null && msg.getReplyPreview() != null) {
                Label quote = new Label(msg.getReplyPreview());
                quote.getStyleClass().add("subtitle-label");
                quote.setWrapText(true);
                VBox qBox = new VBox(quote);
                qBox.getStyleClass().add("reply-quote");
                bubble.getChildren().add(qBox);
            }

            if (msg.isDeleted()) {
                Label del = new Label("🚫 This message was deleted");
                del.getStyleClass().add("subtitle-label");
                bubble.getChildren().add(del);
            } else {
                // Media rendering
                if ((msg.getType() == MessageType.IMAGE || msg.getType() == MessageType.GIF) && msg.getMediaId() != null) {
                    ImageView iv = new ImageView();
                    iv.setPreserveRatio(true);
                    iv.setFitWidth(300);
                    iv.setFitHeight(220);
                    iv.setStyle("-fx-cursor: hand;");
                    javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle(300, 200);
                    clip.setArcWidth(18);
                    clip.setArcHeight(18);
                    iv.setClip(clip);
                    iv.setOnMouseClicked(e -> Dialogs.showImageLightbox(stage, session, msg.getMediaId(), msg.getMediaFileName()));
                    session.mediaCache().getImage(msg.getMediaId()).thenAccept(img -> {
                        if (img != null) Platform.runLater(() -> {
                            iv.setImage(img);
                            double ratio = img.getWidth() / Math.max(1, img.getHeight());
                            double w = Math.min(300, 220 * ratio);
                            double h = w / Math.max(0.1, ratio);
                            clip.setWidth(w);
                            clip.setHeight(h);
                        });
                    });
                    bubble.getChildren().add(iv);
                } else if (msg.getMediaId() != null) {
                    String icon = switch (msg.getType()) {
                        case VOICE -> "🎤 Voice Note";
                        case VIDEO -> "🎬 Video";
                        default -> "📄 File";
                    };
                    String label = icon + ": " + (msg.getMediaFileName() != null ? msg.getMediaFileName() : "attachment")
                            + " (" + TimeFormatter.humanFileSize(msg.getMediaSize()) + ")";
                    Button mediaBtn = new Button(msg.getType() == MessageType.VOICE ? "▶  " + label : "⬇  " + label);
                    mediaBtn.setMnemonicParsing(false);
                    mediaBtn.getStyleClass().add("media-card");
                    mediaBtn.setOnAction(e -> handleMediaClick(msg));
                    bubble.getChildren().add(mediaBtn);
                }

                // Text / Caption
                if (msg.getContent() != null && !msg.getContent().isBlank()) {
                    Label body = new Label(msg.getContent());
                    body.getStyleClass().add("bubble-text");
                    body.setWrapText(true);
                    bubble.getChildren().add(body);
                }
            }

            // Reactions strip
            if (msg.getReactions() != null && !msg.getReactions().isEmpty()) {
                HBox rBar = new HBox(5);
                msg.getReactions().forEach((emoji, count) -> {
                    Label pill = new Label(emoji + " " + count);
                    pill.getStyleClass().add("reaction-pill");
                    pill.setOnMouseClicked(e -> session.api().toggleReaction(msg.getId(), emoji));
                    rBar.getChildren().add(pill);
                });
                bubble.getChildren().add(rBar);
            }

            // Footer: timestamp + edited + read status ticks
            StringBuilder metaText = new StringBuilder();
            if (msg.isEdited() && !msg.isDeleted()) metaText.append("edited • ");
            metaText.append(TimeFormatter.bubbleTime(msg.getSentAt()));
            if (outgoing) {
                String tick = switch (msg.getStatus() == null ? ReadStatus.SENT : msg.getStatus()) {
                    case SENT -> "  ✓";
                    case DELIVERED -> "  ✓✓";
                    case READ -> "  ✓✓";
                };
                metaText.append(tick);
            }
            Label meta = new Label(metaText.toString());
            meta.getStyleClass().add("bubble-meta");
            if (outgoing && msg.getStatus() == ReadStatus.READ) {
                meta.setStyle("-fx-text-fill: #64B5F6; -fx-font-weight: bold;");
            }
            HBox metaRow = new HBox(meta);
            metaRow.setAlignment(Pos.CENTER_RIGHT);
            bubble.getChildren().add(metaRow);

            HBox wrapper = new HBox(bubble);
            wrapper.setAlignment(outgoing ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
            wrapper.setPadding(new Insets(2, 12, 2, 12));
            setGraphic(wrapper);

            // Context menu
            if (!msg.isDeleted()) {
                ContextMenu cm = new ContextMenu();
                MenuItem replyMi = new MenuItem("Reply");
                replyMi.setOnAction(e -> startReply(msg));
                cm.getItems().add(replyMi);

                Menu reactMenu = new Menu("React");
                for (String em : List.of("👍", "❤️", "🔥", "😂", "🎉")) {
                    MenuItem rItem = new MenuItem(em);
                    rItem.setOnAction(e -> session.api().toggleReaction(msg.getId(), em));
                    reactMenu.getItems().add(rItem);
                }
                cm.getItems().add(reactMenu);

                MenuItem fwdMi = new MenuItem("Forward...");
                fwdMi.setOnAction(e -> Dialogs.showForwardPicker(stage, allChats).ifPresent(dest ->
                        session.api().forwardMessage(msg.getId(), dest.getChatId())
                                .whenComplete((fm, ex) -> Platform.runLater(() -> {
                                    if (ex != null) Dialogs.showError("Forward Failed", ex.getMessage());
                                    else refreshChats();
                                }))));
                cm.getItems().add(fwdMi);

                if (msg.getContent() != null && !msg.getContent().isBlank()) {
                    MenuItem copyMi = new MenuItem("Copy Text");
                    copyMi.setOnAction(e -> {
                        ClipboardContent cc = new ClipboardContent();
                        cc.putString(msg.getContent());
                        Clipboard.getSystemClipboard().setContent(cc);
                    });
                    cm.getItems().add(copyMi);
                }

                if (outgoing && msg.getType() == MessageType.TEXT) {
                    MenuItem editMi = new MenuItem("Edit");
                    editMi.setOnAction(e -> MainView.this.startEdit(msg));
                    cm.getItems().add(editMi);
                }

                boolean canDelete = outgoing || (activeChat != null && activeChat.getMyRole() != null && activeChat.getMyRole().canModerateMessages());
                if (canDelete) {
                    MenuItem delMi = new MenuItem("Delete");
                    delMi.setOnAction(e -> session.api().deleteMessage(msg.getId()));
                    cm.getItems().add(delMi);
                }
                setContextMenu(cm);
            } else {
                setContextMenu(null);
            }
        }
    }

    private void handleMediaClick(Message msg) {
        session.mediaCache().getBytes(msg.getMediaId()).thenAccept(bytes -> Platform.runLater(() -> {
            if (bytes == null) {
                Dialogs.showError("Download Failed", "Could not download attachment.");
                return;
            }
            if (msg.getType() == MessageType.VOICE && msg.getMediaFileName() != null && msg.getMediaFileName().toLowerCase().endsWith(".wav")) {
                VoiceRecorder.playWavAsync(bytes);
                return;
            }
            FileChooser fc = new FileChooser();
            fc.setInitialFileName(msg.getMediaFileName() != null ? msg.getMediaFileName() : "attachment.bin");
            File dest = fc.showSaveDialog(stage);
            if (dest != null) {
                try {
                    Files.write(dest.toPath(), bytes);
                    Dialogs.showInfo("Saved", "Attachment saved to " + dest.getAbsolutePath());
                } catch (Exception ex) {
                    Dialogs.showError("Save Failed", ex.getMessage());
                }
            }
        }));
    }
}
