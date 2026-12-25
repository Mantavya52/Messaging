package com.example.messaging.model;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * UI model representing a conversation row on the Home screen.
 */
public final class ConversationItem {

    public enum Status {
        NORMAL,
        DRAFT,
        FAILED
    }

    @NonNull
    private final String id;
    @NonNull
    private final String address;
    @NonNull
    private final String senderName;
    @NonNull
    private final String previewText;
    @NonNull
    private final String timestamp;
    @Nullable
    private final String avatarInitial;
    @NonNull
    private final Status status;
    private final int unreadCount;
    private final boolean isMuted;
    private final boolean isPinned;
    @Nullable
    private final String otpCode;

    public ConversationItem(
            @NonNull String id,
            @NonNull String senderName,
            @NonNull String previewText,
            @NonNull String timestamp,
            @Nullable String avatarInitial,
            @NonNull Status status,
            int unreadCount,
            boolean isMuted,
            boolean isPinned,
            @Nullable String otpCode
    ) {
        this(id, senderName, senderName, previewText, timestamp,
                avatarInitial, status, unreadCount, isMuted, isPinned, otpCode);
    }

    public ConversationItem(
            @NonNull String id,
            @NonNull String address,
            @NonNull String senderName,
            @NonNull String previewText,
            @NonNull String timestamp,
            @Nullable String avatarInitial,
            @NonNull Status status,
            int unreadCount,
            boolean isMuted,
            boolean isPinned,
            @Nullable String otpCode
    ) {
        this.id = id;
        this.address = address;
        this.senderName = senderName;
        this.previewText = previewText;
        this.timestamp = timestamp;
        this.avatarInitial = avatarInitial;
        this.status = status;
        this.unreadCount = unreadCount;
        this.isMuted = isMuted;
        this.isPinned = isPinned;
        this.otpCode = otpCode;
    }

    @NonNull
    public String getId() {
        return id;
    }

    @NonNull
    public String getAddress() {
        return address;
    }

    @NonNull
    public String getSenderName() {
        return senderName;
    }

    @NonNull
    public String getPreviewText() {
        return previewText;
    }

    @NonNull
    public String getTimestamp() {
        return timestamp;
    }

    @Nullable
    public String getAvatarInitial() {
        return avatarInitial;
    }

    @NonNull
    public Status getStatus() {
        return status;
    }

    public int getUnreadCount() {
        return unreadCount;
    }

    public boolean isMuted() {
        return isMuted;
    }

    public boolean isPinned() {
        return isPinned;
    }

    @Nullable
    public String getOtpCode() {
        return otpCode;
    }
}
