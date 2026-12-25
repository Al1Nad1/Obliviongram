package com.obliviongram.client.ui;

import com.obliviongram.client.state.AppSession;
import com.obliviongram.shared.model.ChatSummary;
import com.obliviongram.shared.model.Story;
import com.obliviongram.shared.model.User;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Reusable modal dialogs for Profile editing/viewing, Creating Groups/Channels,
 * Contacts, Stories, Forwarding messages, and Image Lightbox viewing.
 */
public final class Dialogs {
    private Dialogs() {
    }

    public static void showError(String title, String message) {
        Platform.runLater(() -> {
            Alert a = new Alert(Alert.AlertType.ERROR);
            a.setTitle(title);
            a.setHeaderText(null);
            a.setContentText(message);
            a.showAndWait();
        });
    }

    public static void showInfo(String title, String message) {
        Platform.runLater(() -> {
            Alert a = new Alert(Alert.AlertType.INFORMATION);
            a.setTitle(title);
            a.setHeaderText(null);
            a.setContentText(message);
            a.showAndWait();
        });
    }

    public static void showMyProfileDialog(Window owner, AppSession session, Consumer<User> onUpdated) {
        User me = session.currentUser();
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle("My Profile & Privacy");
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        AtomicReference<String> uploadedAvatarId = new AtomicReference<>(me.getAvatarMediaId());
        StackPane avatarBox = new StackPane(AvatarHelper.createAvatar(me.getDisplayName(), me.getAvatarMediaId(), 36, false, session.mediaCache()));
        Button changeAvatarBtn = new Button("Upload Picture");
        changeAvatarBtn.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("Choose Profile Picture");
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Images", "*.png", "*.jpg", "*.jpeg", "*.gif"));
            File f = fc.showOpenDialog(owner);
            if (f != null) {
                changeAvatarBtn.setDisable(true);
                session.api().uploadFile(f.toPath()).whenComplete((up, err) -> Platform.runLater(() -> {
                    changeAvatarBtn.setDisable(false);
                    if (err == null) {
                        uploadedAvatarId.set(up.mediaId());
                        avatarBox.getChildren().setAll(AvatarHelper.createAvatar(me.getDisplayName(), up.mediaId(), 36, false, session.mediaCache()));
                    } else {
                        showError("Upload Failed", err.getMessage());
                    }
                }));
            }
        });

        TextField idField = new TextField(me.getId().toString());
        idField.setEditable(false);
        TextField usernameField = new TextField("@" + me.getUsername());
        usernameField.setEditable(false);
        TextField displayField = new TextField(me.getDisplayName());
        TextArea bioArea = new TextArea(me.getBio());
        bioArea.setPrefRowCount(3);
        CheckBox hidePresenceBox = new CheckBox("Hide online / last-seen & typing indicators");
        hidePresenceBox.setSelected(me.isHidePresence());

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(16));
        HBox topRow = new HBox(12, avatarBox, changeAvatarBtn);
        topRow.setAlignment(Pos.CENTER_LEFT);
        grid.add(topRow, 0, 0, 2, 1);
        grid.add(new Label("User ID:"), 0, 1);
        grid.add(idField, 1, 1);
        grid.add(new Label("Username:"), 0, 2);
        grid.add(usernameField, 1, 2);
        grid.add(new Label("Display Name:"), 0, 3);
        grid.add(displayField, 1, 3);
        grid.add(new Label("Bio:"), 0, 4);
        grid.add(bioArea, 1, 4);
        grid.add(hidePresenceBox, 0, 5, 2, 1);
        GridPane.setHgrow(displayField, Priority.ALWAYS);

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().setPrefWidth(440);

        Optional<ButtonType> result = dialog.showAndWait();
        if (result.isPresent() && result.get() == ButtonType.OK) {
            session.api().updateProfile(displayField.getText().trim(), bioArea.getText().trim(),
                            uploadedAvatarId.get(), hidePresenceBox.isSelected())
                    .whenComplete((u, err) -> Platform.runLater(() -> {
                        if (err != null) showError("Profile Error", err.getMessage());
                        else {
                            session.setCurrentUser(u);
                            onUpdated.accept(u);
                        }
                    }));
        }
    }

    public static void showUserProfileDialog(Window owner, AppSession session, User user,
                                             Runnable onStartChat, Runnable onContactsChanged) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle(user.getDisplayName());
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        VBox box = new VBox(10);
        box.setPadding(new Insets(16));
        box.setAlignment(Pos.CENTER);

        StackPane avatar = AvatarHelper.createAvatar(user.getDisplayName(), user.getAvatarMediaId(), 40,
                user.getStatus().name().equals("ONLINE"), session.mediaCache());
        Label name = new Label(user.getDisplayName());
        name.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");
        Label handle = new Label("@" + user.getUsername() + " • " +
                TimeFormatter.presenceText(user.getStatus(), user.getLastSeen(), user.isHidePresence()));
        Label idLabel = new Label("ID: " + user.getId());
        idLabel.setStyle("-fx-font-size: 11px; -fx-opacity: 0.7;");
        Label bio = new Label(user.getBio().isBlank() ? "No bio set." : user.getBio());
        bio.setWrapText(true);

        box.getChildren().addAll(avatar, name, handle, idLabel, new Separator(), bio);

        if (!user.getId().equals(session.currentUser().getId())) {
            Button chatBtn = new Button("Send Message");
            chatBtn.getStyleClass().add("btn-primary");
            chatBtn.setOnAction(e -> {
                dialog.close();
                if (onStartChat != null) onStartChat.run();
            });
            Button addContactBtn = new Button("Save to Contacts");
            addContactBtn.setOnAction(e -> session.api().addContact(user.getUsername(), user.getDisplayName())
                    .whenComplete((u, err) -> Platform.runLater(() -> {
                        if (err != null) showError("Contact Error", err.getMessage());
                        else {
                            showInfo("Saved", user.getDisplayName() + " added to your contacts.");
                            if (onContactsChanged != null) onContactsChanged.run();
                        }
                    })));
            HBox actions = new HBox(10, chatBtn, addContactBtn);
            actions.setAlignment(Pos.CENTER);
            box.getChildren().add(actions);
        }

        dialog.getDialogPane().setContent(box);
        dialog.getDialogPane().setPrefWidth(360);
        dialog.showAndWait();
    }

    public static void showCreateGroupOrChannelDialog(Window owner, AppSession session, boolean isChannel,
                                                      Consumer<ChatSummary> onCreated) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle(isChannel ? "Create New Channel" : "Create New Group");
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        TextField titleField = new TextField();
        titleField.setPromptText(isChannel ? "Channel name" : "Group name");
        TextField handleField = new TextField();
        handleField.setPromptText("Public handle (optional, e.g. sbu_news)");
        TextArea descField = new TextArea();
        descField.setPromptText("Description");
        descField.setPrefRowCount(2);
        TextField membersField = new TextField();
        membersField.setPromptText("Initial member usernames, comma-separated (optional)");
        CheckBox publicBox = new CheckBox("Public (searchable by everyone)");
        publicBox.setSelected(true);

        AtomicReference<String> avatarId = new AtomicReference<>(null);
        Button avatarBtn = new Button("Upload Picture (Optional)");
        avatarBtn.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Images", "*.png", "*.jpg", "*.jpeg"));
            File f = fc.showOpenDialog(owner);
            if (f != null) {
                avatarBtn.setDisable(true);
                session.api().uploadFile(f.toPath()).whenComplete((up, err) -> Platform.runLater(() -> {
                    avatarBtn.setDisable(false);
                    if (err == null) {
                        avatarId.set(up.mediaId());
                        avatarBtn.setText("Picture Uploaded ✓");
                    } else {
                        showError("Upload Error", err.getMessage());
                    }
                }));
            }
        });

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(16));
        grid.add(new Label("Name:"), 0, 0);
        grid.add(titleField, 1, 0);
        grid.add(new Label("Handle:"), 0, 1);
        grid.add(handleField, 1, 1);
        grid.add(new Label("Description:"), 0, 2);
        grid.add(descField, 1, 2);
        int row = 3;
        if (!isChannel) {
            grid.add(new Label("Members:"), 0, row);
            grid.add(membersField, 1, row++);
        }
        grid.add(publicBox, 0, row++, 2, 1);
        grid.add(avatarBtn, 0, row, 2, 1);
        GridPane.setHgrow(titleField, Priority.ALWAYS);

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().setPrefWidth(440);

        Optional<ButtonType> res = dialog.showAndWait();
        if (res.isPresent() && res.get() == ButtonType.OK) {
            String title = titleField.getText().trim();
            if (title.isEmpty()) {
                showError("Validation", "Name is required.");
                return;
            }
            var fut = isChannel
                    ? session.api().createChannel(title, handleField.getText().trim(), descField.getText().trim(),
                            avatarId.get(), publicBox.isSelected())
                    : session.api().createGroup(title, handleField.getText().trim(), descField.getText().trim(),
                            avatarId.get(), publicBox.isSelected(),
                            Arrays.stream(membersField.getText().split(","))
                                    .map(String::trim).filter(s -> !s.isEmpty()).toList());

            fut.whenComplete((chat, err) -> Platform.runLater(() -> {
                if (err != null) showError("Creation Failed", err.getMessage());
                else onCreated.accept(chat);
            }));
        }
    }

    public static void showCreateStoryDialog(Window owner, AppSession session, Consumer<Story> onCreated) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle("Post 24-Hour Story");
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        TextArea captionArea = new TextArea();
        captionArea.setPromptText("What's on your mind? (visible to your contacts for 24h)");
        captionArea.setPrefRowCount(3);

        AtomicReference<String> mediaId = new AtomicReference<>(null);
        Button attachBtn = new Button("Attach Image (Optional)");
        attachBtn.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Images", "*.png", "*.jpg", "*.jpeg", "*.gif"));
            File f = fc.showOpenDialog(owner);
            if (f != null) {
                attachBtn.setDisable(true);
                session.api().uploadFile(f.toPath()).whenComplete((up, err) -> Platform.runLater(() -> {
                    attachBtn.setDisable(false);
                    if (err == null) {
                        mediaId.set(up.mediaId());
                        attachBtn.setText("Image Ready: " + f.getName());
                    } else {
                        showError("Upload Failed", err.getMessage());
                    }
                }));
            }
        });

        VBox box = new VBox(10, captionArea, attachBtn);
        box.setPadding(new Insets(16));
        dialog.getDialogPane().setContent(box);
        dialog.getDialogPane().setPrefWidth(400);

        Optional<ButtonType> res = dialog.showAndWait();
        if (res.isPresent() && res.get() == ButtonType.OK) {
            String type = mediaId.get() != null ? "IMAGE" : "TEXT";
            session.api().createStory(mediaId.get(), type, captionArea.getText().trim())
                    .whenComplete((st, err) -> Platform.runLater(() -> {
                        if (err != null) showError("Story Error", err.getMessage());
                        else onCreated.accept(st);
                    }));
        }
    }

    public static void showStoryViewer(Window owner, AppSession session, Story story) {
        Stage stage = new Stage();
        stage.initOwner(owner);
        stage.initModality(Modality.APPLICATION_MODAL);
        stage.setTitle(story.getDisplayName() + "'s Story");

        VBox root = new VBox(12);
        root.setPadding(new Insets(20));
        root.setAlignment(Pos.CENTER);
        root.setStyle("-fx-background-color: #0E1621;");

        Label author = new Label(story.getDisplayName() + " (@" + story.getUsername() + ") • " + TimeFormatter.shortTime(story.getCreatedAt()));
        author.setStyle("-fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 14px;");
        root.getChildren().add(author);

        if (story.getMediaId() != null && !story.getMediaId().isBlank()) {
            ImageView iv = new ImageView();
            iv.setPreserveRatio(true);
            iv.setFitWidth(420);
            iv.setFitHeight(420);
            session.mediaCache().getImage(story.getMediaId()).thenAccept(img -> {
                if (img != null) Platform.runLater(() -> iv.setImage(img));
            });
            root.getChildren().add(iv);
        }

        if (story.getCaption() != null && !story.getCaption().isBlank()) {
            Label cap = new Label(story.getCaption());
            cap.setWrapText(true);
            cap.setStyle("-fx-text-fill: #F5F5F5; -fx-font-size: 16px; -fx-padding: 12;");
            root.getChildren().add(cap);
        }

        Button close = new Button("Close");
        close.setOnAction(e -> stage.close());
        root.getChildren().add(close);

        stage.setScene(new Scene(root, 480, 540));
        stage.showAndWait();
    }

    public static void showImageLightbox(Window owner, AppSession session, String mediaId, String fileName) {
        Stage stage = new Stage();
        stage.initOwner(owner);
        stage.setTitle(fileName != null ? fileName : "Image");

        ImageView iv = new ImageView();
        iv.setPreserveRatio(true);
        iv.setFitWidth(720);
        iv.setFitHeight(560);
        session.mediaCache().getImage(mediaId).thenAccept(img -> {
            if (img != null) Platform.runLater(() -> iv.setImage(img));
        });

        Button saveBtn = new Button("Save As...");
        saveBtn.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setInitialFileName(fileName != null ? fileName : "image.png");
            File dest = fc.showSaveDialog(stage);
            if (dest != null) {
                session.mediaCache().getBytes(mediaId).thenAccept(bytes -> {
                    if (bytes != null) {
                        try {
                            Files.write(dest.toPath(), bytes);
                            showInfo("Saved", "File saved to " + dest.getAbsolutePath());
                        } catch (Exception ex) {
                            showError("Save Failed", ex.getMessage());
                        }
                    }
                });
            }
        });

        BorderPane pane = new BorderPane(iv);
        pane.setStyle("-fx-background-color: #0B111A;");
        HBox bottom = new HBox(saveBtn);
        bottom.setAlignment(Pos.CENTER);
        bottom.setPadding(new Insets(10));
        pane.setBottom(bottom);

        stage.setScene(new Scene(pane, 760, 630));
        stage.show();
    }

    public static Optional<ChatSummary> showForwardPicker(Window owner, List<ChatSummary> chats) {
        List<ChatSummary> postable = chats.stream().filter(ChatSummary::canCurrentUserPost).toList();
        if (postable.isEmpty()) {
            showInfo("Forward", "No destination chats available.");
            return Optional.empty();
        }
        ChoiceDialog<ChatSummary> dialog = new ChoiceDialog<>(postable.get(0), postable);
        dialog.initOwner(owner);
        dialog.setTitle("Forward Message");
        dialog.setHeaderText("Choose destination chat:");
        return dialog.showAndWait();
    }
}
