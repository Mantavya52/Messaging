package com.example.messaging.model;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * UI model representing a single SMS message inside ChatActivity.
 */
public final class MessageItem {

    public enum Status {
        RECEIVED,
        SENT,
        SENDING,
        FAILED,
        SCHEDULED
    }

    private final long id;
    @NonNull
    private final String body;
    private final long dateMillis;
    private final boolean outgoing;
    @NonNull
    private Status status;
    @NonNull
    private final String formattedTime;
    @Nullable
    private String dateHeader;
    private long scheduledId = -1L;
    private long scheduledAtMillis = 0L;
    private boolean starred = false;
    @Nullable
    private String threadId;
    @Nullable
    private String address;
    @Nullable
    private String senderName;
    private int simSlot = -1;

    public MessageItem(
            long id,
            @NonNull String body,
            long dateMillis,
            boolean outgoing,
            @NonNull Status status,
            @NonNull String formattedTime,
            @Nullable String dateHeader
    ) {
        this.id = id;
        this.body = body;
        this.dateMillis = dateMillis;
        this.outgoing = outgoing;
        this.status = status;
        this.formattedTime = formattedTime;
        this.dateHeader = dateHeader;
    }

    public long getId() {
        return id;
    }

    @NonNull
    public String getBody() {
        return body;
    }

    public long getDateMillis() {
        return dateMillis;
    }

    public boolean isOutgoing() {
        return outgoing;
    }

    @NonNull
    public Status getStatus() {
        return status;
    }

    public void setStatus(@NonNull Status status) {
        this.status = status;
    }

    @NonNull
    public String getFormattedTime() {
        return formattedTime;
    }

    @Nullable
    public String getDateHeader() {
        return dateHeader;
    }

    public void setDateHeader(@Nullable String dateHeader) {
        this.dateHeader = dateHeader;
    }

    public long getScheduledId() {
        return scheduledId;
    }

    public void setScheduledId(long scheduledId) {
        this.scheduledId = scheduledId;
    }

    public long getScheduledAtMillis() {
        return scheduledAtMillis;
    }

    public void setScheduledAtMillis(long scheduledAtMillis) {
        this.scheduledAtMillis = scheduledAtMillis;
    }

    public boolean isStarred() {
        return starred;
    }

    public void setStarred(boolean starred) {
        this.starred = starred;
    }

    @Nullable
    public String getThreadId() {
        return threadId;
    }

    public void setThreadId(@Nullable String threadId) {
        this.threadId = threadId;
    }

    @Nullable
    public String getAddress() {
        return address;
    }

    public void setAddress(@Nullable String address) {
        this.address = address;
    }

    @Nullable
    public String getSenderName() {
        return senderName;
    }

    public void setSenderName(@Nullable String senderName) {
        this.senderName = senderName;
    }

    public int getSimSlot() {
        return simSlot;
    }

    public void setSimSlot(int simSlot) {
        this.simSlot = simSlot;
    }
}
