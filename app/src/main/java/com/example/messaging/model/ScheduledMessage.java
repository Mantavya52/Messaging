package com.example.messaging.model;

import androidx.annotation.NonNull;

/**
 * Model representing a scheduled SMS message persisted locally.
 */
public final class ScheduledMessage {

    private final long id;
    @NonNull
    private final String threadId;
    @NonNull
    private final String address;
    @NonNull
    private final String senderName;
    @NonNull
    private final String body;
    private final long scheduledAtMillis;

    public ScheduledMessage(
            long id,
            @NonNull String threadId,
            @NonNull String address,
            @NonNull String senderName,
            @NonNull String body,
            long scheduledAtMillis
    ) {
        this.id = id;
        this.threadId = threadId;
        this.address = address;
        this.senderName = senderName;
        this.body = body;
        this.scheduledAtMillis = scheduledAtMillis;
    }

    public long getId() {
        return id;
    }

    @NonNull
    public String getThreadId() {
        return threadId;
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
    public String getBody() {
        return body;
    }

    public long getScheduledAtMillis() {
        return scheduledAtMillis;
    }

    @NonNull
    public String getDisplayName() {
        return !senderName.isEmpty() ? senderName : address;
    }
}
