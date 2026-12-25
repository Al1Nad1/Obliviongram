package com.obliviongram.client.ui;

import com.obliviongram.client.state.MediaCache;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

/**
 * Renders circular user/group/channel avatars with deterministic fallback colors,
 * asynchronous image loading from MediaCache, and optional online presence indicator dot.
 */
public final class AvatarHelper {
    private static final String[] PALETTE = {
            "#E17076", "#FAA774", "#A695E7", "#7BC862",
            "#6EC9CB", "#65AADD", "#EE7AAE", "#F5A623"
    };

    private AvatarHelper() {
    }

    public static StackPane createAvatar(String name, String mediaId, double radius, boolean showOnlineDot, MediaCache cache) {
        String safeName = (name == null || name.isBlank()) ? "?" : name.trim();
        String initial = safeName.substring(0, 1).toUpperCase();
        String colorHex = PALETTE[Math.abs(safeName.hashCode()) % PALETTE.length];

        Circle bg = new Circle(radius, Color.web(colorHex));
        Label letter = new Label(initial);
        letter.setStyle("-fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: " + Math.round(radius * 0.85) + "px;");

        StackPane pane = new StackPane(bg, letter);
        pane.setMinSize(radius * 2, radius * 2);
        pane.setMaxSize(radius * 2, radius * 2);
        pane.setAlignment(Pos.CENTER);

        if (mediaId != null && !mediaId.isBlank() && cache != null) {
            cache.getImage(mediaId).thenAccept(img -> {
                if (img != null) {
                    Platform.runLater(() -> {
                        ImageView iv = new ImageView(img);
                        iv.setFitWidth(radius * 2);
                        iv.setFitHeight(radius * 2);
                        iv.setPreserveRatio(false);
                        Circle clip = new Circle(radius, radius, radius);
                        iv.setClip(clip);
                        pane.getChildren().removeIf(n -> n instanceof ImageView);
                        pane.getChildren().add(Math.min(2, pane.getChildren().size()), iv);
                        if (showOnlineDot) {
                            Node dot = pane.getChildren().stream().filter(n -> "online-dot".equals(n.getId())).findFirst().orElse(null);
                            if (dot != null) dot.toFront();
                        }
                    });
                }
            });
        }

        if (showOnlineDot) {
            Circle dot = new Circle(Math.max(4, radius * 0.25), Color.web("#4CAF50"));
            dot.setStroke(Color.web("#17212B"));
            dot.setStrokeWidth(2);
            dot.setId("online-dot");
            StackPane.setAlignment(dot, Pos.BOTTOM_RIGHT);
            pane.getChildren().add(dot);
        }

        return pane;
    }
}
