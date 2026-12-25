package com.obliviongram.client.ui;

import com.obliviongram.shared.model.UserStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Formats message timestamps and user presence labels for the JavaFX UI.
 */
public final class TimeFormatter {
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("MMM d");

    private TimeFormatter() {
    }

    public static String shortTime(Instant instant) {
        if (instant == null) return "";
        ZonedDateTime zdt = instant.atZone(ZoneId.systemDefault());
        LocalDate today = LocalDate.now();
        if (zdt.toLocalDate().equals(today)) {
            return TIME_FMT.format(zdt);
        }
        if (zdt.toLocalDate().equals(today.minusDays(1))) {
            return "Yesterday";
        }
        return DATE_FMT.format(zdt);
    }

    public static String bubbleTime(Instant instant) {
        if (instant == null) return "";
        return TIME_FMT.format(instant.atZone(ZoneId.systemDefault()));
    }

    public static String presenceText(UserStatus status, Instant lastSeen, boolean hidePresence) {
        if (hidePresence || status == UserStatus.RECENTLY) {
            return "last seen recently";
        }
        if (status == UserStatus.ONLINE) {
            return "online";
        }
        if (lastSeen != null) {
            return "last seen " + shortTime(lastSeen);
        }
        return "offline";
    }

    public static String humanFileSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format("%.1f KB", kb);
        return String.format("%.1f MB", kb / 1024.0);
    }
}
