package com.example.messaging.data;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import android.provider.Telephony;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.messaging.helper.AppPreferences;
import com.example.messaging.model.ContactItem;
import com.example.messaging.model.ConversationItem;
import com.example.messaging.model.MessageItem;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Queries real SMS conversations from the Android Telephony ContentProvider,
 * resolves contact names when permitted, extracts OTP codes, and supports thread deletion.
 */
public final class SmsRepository {

    private static final Pattern OTP_KEYWORD_PATTERN = Pattern.compile(
            "(?i)\\b(?:otp|code|pin|password|passcode|verification|verify)\\b[^0-9]{0,20}(\\d{4,8})\\b"
    );
    private static final Pattern OTP_TRAILING_KEYWORD_PATTERN = Pattern.compile(
            "(?i)\\b(\\d{4,8})\\b[^0-9]{0,20}\\b(?:otp|code|pin|verification|passcode)\\b"
    );

    private static final long CONTACT_CACHE_TTL_MS = 30_000L;
    private static final ExecutorService PRELOAD_EXECUTOR = Executors.newSingleThreadExecutor();

    private static volatile List<ConversationItem> cachedConversations;
    private static volatile Map<String, String> cachedContactMap;
    private static volatile long cachedContactMapTimeMs;

    private SmsRepository() {
    }

    @Nullable
    public static List<ConversationItem> getCachedConversations() {
        List<ConversationItem> snapshot = cachedConversations;
        return snapshot != null ? new ArrayList<>(snapshot) : null;
    }

    public static void preloadConversations(@NonNull Context context) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        Context appContext = context.getApplicationContext();
        PRELOAD_EXECUTOR.execute(() -> loadConversations(appContext));
    }

    @NonNull
    public static List<ConversationItem> loadConversations(@NonNull Context context) {
        return loadConversationsInternal(context, false, false, false);
    }

    @NonNull
    public static List<ConversationItem> loadArchivedConversations(@NonNull Context context) {
        return loadConversationsInternal(context, true, false, false);
    }

    @NonNull
    public static List<ConversationItem> loadBlockedConversations(@NonNull Context context) {
        return loadConversationsInternal(context, false, true, false);
    }

    @NonNull
    public static List<ConversationItem> loadRecycleBinConversations(@NonNull Context context) {
        return loadConversationsInternal(context, false, false, true);
    }

    @NonNull
    private static List<ConversationItem> loadConversationsInternal(
            @NonNull Context context,
            boolean archivedOnly,
            boolean blockedOnly,
            boolean binOnly
    ) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            return new ArrayList<>();
        }

        AppPreferences prefs = new AppPreferences(context);
        Set<String> archivedIds = prefs.getArchivedThreadIds();
        Set<String> blockedIds = prefs.getBlockedThreadIds();
        Set<String> binIds = prefs.getRecycleBinThreadIds();
        Set<String> blockedNumbersRaw = prefs.getBlockedNumbers();
        Set<String> blockedNumbersNormalized = new java.util.HashSet<>();
        for (String num : blockedNumbersRaw) {
            blockedNumbersNormalized.add(AppPreferences.normalizeNumber(num));
        }
        Set<String> pinnedIds = prefs.getPinnedThreadIds();
        Set<String> mutedIds = prefs.getMutedThreadIds();

        boolean canReadContacts = ContextCompat.checkSelfPermission(
                context, Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED;

        Map<String, String> contactCache = new HashMap<>();
        Map<String, ThreadAccumulator> threads = new LinkedHashMap<>();
        java.util.HashSet<String> skippedThreadIds = new java.util.HashSet<>();

        ContentResolver resolver = context.getContentResolver();
        String[] projection = {
                Telephony.Sms.THREAD_ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE,
                Telephony.Sms.READ,
                Telephony.Sms.TYPE
        };

        try (Cursor cursor = resolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                null,
                null,
                Telephony.Sms.DATE + " DESC"
        )) {
            if (cursor == null) {
                return new ArrayList<>();
            }

            int idxThreadId = cursor.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID);
            int idxAddress = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS);
            int idxBody = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY);
            int idxDate = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE);
            int idxRead = cursor.getColumnIndexOrThrow(Telephony.Sms.READ);
            int idxType = cursor.getColumnIndexOrThrow(Telephony.Sms.TYPE);

            while (cursor.moveToNext()) {
                String threadId = String.valueOf(cursor.getLong(idxThreadId));
                if (skippedThreadIds.contains(threadId)) {
                    continue;
                }

                ThreadAccumulator acc = threads.get(threadId);
                // Older messages of a blocked thread that predate the block are ignored.
                if (acc != null && cursor.getLong(idxDate) < acc.blockedAt) {
                    continue;
                }
                if (acc == null) {
                    String address = cursor.getString(idxAddress);
                    long blockedAt = 0L;
                    String normalizedAddr = address != null ? AppPreferences.normalizeNumber(address) : "";
                    boolean isInBin = binIds.contains(threadId);
                    boolean skip;
                    if (binOnly) {
                        skip = !isInBin;
                    } else if (isInBin) {
                        skip = true;
                    } else {
                        boolean threadBlocked = blockedIds.contains(threadId);
                        boolean numberBlocked = !normalizedAddr.isEmpty()
                                && blockedNumbersNormalized.contains(normalizedAddr);
                        boolean isBlocked = threadBlocked || numberBlocked;
                        boolean isArchived = archivedIds.contains(threadId);
                        if (blockedOnly) {
                            if (isBlocked) {
                                long threadTime = threadBlocked
                                        ? prefs.getThreadBlockedAt(threadId) : Long.MAX_VALUE;
                                long numberTime = numberBlocked
                                        ? prefs.getNumberBlockedAt(normalizedAddr) : Long.MAX_VALUE;
                                blockedAt = Math.min(threadTime, numberTime);
                            }
                            // Rows are newest first: if this one predates the block, they all do.
                            skip = !isBlocked || cursor.getLong(idxDate) < blockedAt;
                        } else {
                            skip = isBlocked || (archivedOnly ? !isArchived : isArchived);
                        }
                    }

                    if (skip) {
                        skippedThreadIds.add(threadId);
                        continue;
                    }

                    String body = cursor.getString(idxBody);
                    long dateMillis = cursor.getLong(idxDate);
                    int type = cursor.getInt(idxType);
                    acc = new ThreadAccumulator(
                            threadId,
                            address != null ? address : "",
                            body != null ? body : "",
                            dateMillis,
                            type
                    );
                    acc.blockedAt = blockedAt;
                    threads.put(threadId, acc);

                    if (type == Telephony.Sms.MESSAGE_TYPE_INBOX && cursor.getInt(idxRead) == 0) {
                        acc.unreadCount++;
                    }
                } else {
                    if (cursor.getInt(idxRead) == 0 && cursor.getInt(idxType) == Telephony.Sms.MESSAGE_TYPE_INBOX) {
                        acc.unreadCount++;
                    }
                }
            }
        } catch (SecurityException | IllegalArgumentException ignored) {
            return new ArrayList<>();
        }

        // Single batch contact query instead of N+1 PhoneLookup IPC calls.
        Map<String, String> contactLookupMap = canReadContacts
                ? getOrBuildContactLookupMap(resolver)
                : null;

        List<ConversationItem> pinned = new ArrayList<>();
        List<ConversationItem> regular = new ArrayList<>();
        DateFormatterHelper dateHelper = new DateFormatterHelper();

        for (ThreadAccumulator acc : threads.values()) {
            String displayName = resolveContactNameFromMap(acc.address, contactLookupMap, contactCache);
            if (TextUtils.isEmpty(displayName)) {
                displayName = TextUtils.isEmpty(acc.address) ? "Unknown" : acc.address;
            }

            String avatarInitial = extractInitialIfNamedContact(displayName, acc.address);

            ConversationItem.Status status = ConversationItem.Status.NORMAL;
            if (acc.latestType == Telephony.Sms.MESSAGE_TYPE_DRAFT) {
                status = ConversationItem.Status.DRAFT;
            } else if (acc.latestType == Telephony.Sms.MESSAGE_TYPE_FAILED) {
                status = ConversationItem.Status.FAILED;
            }

            boolean isPinned = pinnedIds.contains(acc.threadId);
            boolean isMuted = mutedIds.contains(acc.threadId);
            String otpCode = extractOtpCode(acc.latestBody);

            ConversationItem item = new ConversationItem(
                    acc.threadId,
                    acc.address,
                    displayName,
                    acc.latestBody,
                    dateHelper.formatTimestamp(acc.latestDateMillis),
                    avatarInitial,
                    status,
                    acc.unreadCount,
                    isMuted,
                    isPinned,
                    otpCode
            );

            if (isPinned) {
                pinned.add(item);
            } else {
                regular.add(item);
            }
        }

        List<ConversationItem> result = new ArrayList<>(pinned.size() + regular.size());
        result.addAll(pinned);
        result.addAll(regular);

        if (!archivedOnly && !blockedOnly && !binOnly) {
            cachedConversations = new ArrayList<>(result);
        }
        return result;
    }

    public static boolean deleteThread(@NonNull Context context, @NonNull String threadId) {
        try {
            int deleted = context.getContentResolver().delete(
                    Telephony.Sms.CONTENT_URI,
                    Telephony.Sms.THREAD_ID + " = ?",
                    new String[]{threadId}
            );
            return deleted > 0;
        } catch (SecurityException | IllegalArgumentException ignored) {
            return false;
        }
    }

    @NonNull
    public static List<MessageItem> loadMessages(@NonNull Context context, @NonNull String threadId) {
        if (TextUtils.isEmpty(threadId)
                || ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            return new ArrayList<>();
        }

        List<MessageItem> messages = new ArrayList<>();
        Map<Integer, Integer> subIdToSlot = buildSubscriptionSlotMap(context);
        String[] projection = {
                Telephony.Sms._ID,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE,
                Telephony.Sms.TYPE,
                Telephony.Sms.SUBSCRIPTION_ID
        };

        DateFormatterHelper dateHelper = new DateFormatterHelper();
        int lastDayBucket = -1;
        Set<String> starredIds = new AppPreferences(context).getStarredMessageIds();

        try (Cursor cursor = context.getContentResolver().query(
                Telephony.Sms.CONTENT_URI,
                projection,
                Telephony.Sms.THREAD_ID + " = ?",
                new String[]{threadId},
                Telephony.Sms.DATE + " ASC"
        )) {
            if (cursor == null) {
                return messages;
            }

            int idxId = cursor.getColumnIndexOrThrow(Telephony.Sms._ID);
            int idxBody = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY);
            int idxDate = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE);
            int idxType = cursor.getColumnIndexOrThrow(Telephony.Sms.TYPE);
            int idxSubId = cursor.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID);

            while (cursor.moveToNext()) {
                long id = cursor.getLong(idxId);
                String body = cursor.getString(idxBody);
                long dateMillis = cursor.getLong(idxDate);
                int type = cursor.getInt(idxType);

                boolean outgoing = type != Telephony.Sms.MESSAGE_TYPE_INBOX;
                MessageItem.Status status;
                if (!outgoing) {
                    status = MessageItem.Status.RECEIVED;
                } else if (type == Telephony.Sms.MESSAGE_TYPE_FAILED) {
                    status = MessageItem.Status.FAILED;
                } else if (type == Telephony.Sms.MESSAGE_TYPE_OUTBOX
                        || type == Telephony.Sms.MESSAGE_TYPE_QUEUED) {
                    status = MessageItem.Status.SENDING;
                } else {
                    status = MessageItem.Status.SENT;
                }

                int dayBucket = dateHelper.getDayBucket(dateMillis);
                String dateHeader = null;
                if (dayBucket != lastDayBucket) {
                    lastDayBucket = dayBucket;
                    dateHeader = dateHelper.formatDateHeader(dateMillis);
                }

                MessageItem item = new MessageItem(
                        id,
                        body != null ? body : "",
                        dateMillis,
                        outgoing,
                        status,
                        dateHelper.formatTime(dateMillis),
                        dateHeader
                );
                int simSlot = 1;
                if (idxSubId >= 0) {
                    int subId = cursor.getInt(idxSubId);
                    Integer mapped = subIdToSlot.get(subId);
                    if (mapped != null) {
                        simSlot = mapped;
                    }
                }
                item.setStarred(starredIds.contains(String.valueOf(id)));
                item.setSimSlot(simSlot);
                messages.add(item);
            }
        } catch (SecurityException | IllegalArgumentException ignored) {
            return messages;
        }

        return messages;
    }

    @NonNull
    public static List<MessageItem> loadStarredMessages(@NonNull Context context) {
        return loadStarredMessagesInternal(context, null, true);
    }

    @NonNull
    public static List<MessageItem> loadStarredMessagesForThread(
            @NonNull Context context,
            @NonNull String threadId
    ) {
        return loadStarredMessagesInternal(context, threadId, false);
    }

    @NonNull
    private static List<MessageItem> loadStarredMessagesInternal(
            @NonNull Context context,
            @Nullable String filterThreadId,
            boolean newestFirst
    ) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            return new ArrayList<>();
        }

        AppPreferences prefs = new AppPreferences(context);
        Set<String> starredIds = prefs.getStarredMessageIds();
        if (starredIds.isEmpty()) {
            return new ArrayList<>();
        }

        boolean canReadContacts = ContextCompat.checkSelfPermission(
                context, Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED;

        Map<String, String> contactCache = new HashMap<>();
        Map<Integer, Integer> subIdToSlot = buildSubscriptionSlotMap(context);

        StringBuilder placeholders = new StringBuilder();
        boolean hasThreadFilter = !TextUtils.isEmpty(filterThreadId);
        String[] selectionArgs = new String[starredIds.size() + (hasThreadFilter ? 1 : 0)];
        int i = 0;
        for (String id : starredIds) {
            if (i > 0) {
                placeholders.append(',');
            }
            placeholders.append('?');
            selectionArgs[i++] = id;
        }
        String selection = Telephony.Sms._ID + " IN (" + placeholders + ")";
        if (hasThreadFilter) {
            selection += " AND " + Telephony.Sms.THREAD_ID + " = ?";
            selectionArgs[i] = filterThreadId;
        }

        List<MessageItem> messages = new ArrayList<>();
        String[] projection = {
                Telephony.Sms._ID,
                Telephony.Sms.THREAD_ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE,
                Telephony.Sms.TYPE,
                Telephony.Sms.SUBSCRIPTION_ID
        };

        SimpleDateFormat timeFmt = new SimpleDateFormat("hh:mm a", Locale.getDefault());
        SimpleDateFormat dateChipFmt = new SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault());
        String lastDateKey = null;
        ContentResolver resolver = context.getContentResolver();

        try (Cursor cursor = resolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                Telephony.Sms.DATE + (newestFirst ? " DESC" : " ASC")
        )) {
            if (cursor == null) {
                return messages;
            }

            int idxId = cursor.getColumnIndexOrThrow(Telephony.Sms._ID);
            int idxThreadId = cursor.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID);
            int idxAddress = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS);
            int idxBody = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY);
            int idxDate = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE);
            int idxType = cursor.getColumnIndexOrThrow(Telephony.Sms.TYPE);
            int idxSubId = cursor.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID);

            while (cursor.moveToNext()) {
                long id = cursor.getLong(idxId);
                String threadId = String.valueOf(cursor.getLong(idxThreadId));
                String address = cursor.getString(idxAddress);
                if (address == null) {
                    address = "";
                }
                String body = cursor.getString(idxBody);
                long dateMillis = cursor.getLong(idxDate);
                int type = cursor.getInt(idxType);

                boolean outgoing = type != Telephony.Sms.MESSAGE_TYPE_INBOX;
                MessageItem.Status status;
                if (!outgoing) {
                    status = MessageItem.Status.RECEIVED;
                } else if (type == Telephony.Sms.MESSAGE_TYPE_FAILED) {
                    status = MessageItem.Status.FAILED;
                } else if (type == Telephony.Sms.MESSAGE_TYPE_OUTBOX
                        || type == Telephony.Sms.MESSAGE_TYPE_QUEUED) {
                    status = MessageItem.Status.SENDING;
                } else {
                    status = MessageItem.Status.SENT;
                }

                String dateKey = formatDateKey(dateMillis);
                String dateHeader = null;
                if (!dateKey.equals(lastDateKey)) {
                    lastDateKey = dateKey;
                    dateHeader = dateChipFmt.format(new Date(dateMillis));
                }

                String displayName = resolveContactName(resolver, address, canReadContacts, contactCache);
                if (TextUtils.isEmpty(displayName)) {
                    displayName = TextUtils.isEmpty(address) ? "Unknown" : address;
                }

                int simSlot = 1;
                if (idxSubId >= 0) {
                    int subId = cursor.getInt(idxSubId);
                    Integer mapped = subIdToSlot.get(subId);
                    if (mapped != null) {
                        simSlot = mapped;
                    }
                }

                MessageItem item = new MessageItem(
                        id,
                        body != null ? body : "",
                        dateMillis,
                        outgoing,
                        status,
                        timeFmt.format(new Date(dateMillis)),
                        dateHeader
                );
                item.setStarred(true);
                item.setThreadId(threadId);
                item.setAddress(address);
                item.setSenderName(displayName);
                item.setSimSlot(simSlot);
                messages.add(item);
            }
        } catch (SecurityException | IllegalArgumentException ignored) {
            return messages;
        }

        return messages;
    }

    @NonNull
    private static Map<Integer, Integer> buildSubscriptionSlotMap(@NonNull Context context) {
        Map<Integer, Integer> map = new HashMap<>();
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE)
                != PackageManager.PERMISSION_GRANTED) {
            return map;
        }
        try {
            SubscriptionManager sm = context.getSystemService(SubscriptionManager.class);
            if (sm != null) {
                List<SubscriptionInfo> list = sm.getActiveSubscriptionInfoList();
                if (list != null) {
                    for (SubscriptionInfo info : list) {
                        map.put(info.getSubscriptionId(), info.getSimSlotIndex() + 1);
                    }
                }
            }
        } catch (SecurityException ignored) {
            // Fall back to default SIM 1 badge.
        }
        return map;
    }

    public static void markAllAsRead(@NonNull Context context) {
        ContentValues values = new ContentValues();
        values.put(Telephony.Sms.READ, 1);
        values.put(Telephony.Sms.SEEN, 1);
        try {
            context.getContentResolver().update(
                    Telephony.Sms.CONTENT_URI,
                    values,
                    Telephony.Sms.READ + " = 0",
                    null
            );
        } catch (SecurityException | IllegalArgumentException ignored) {
            // Requires Default SMS role to update SMS provider.
        }
    }

    public static void markThreadAsRead(@NonNull Context context, @NonNull String threadId) {
        if (TextUtils.isEmpty(threadId)) {
            return;
        }
        ContentValues values = new ContentValues();
        values.put(Telephony.Sms.READ, 1);
        values.put(Telephony.Sms.SEEN, 1);
        try {
            context.getContentResolver().update(
                    Telephony.Sms.CONTENT_URI,
                    values,
                    Telephony.Sms.THREAD_ID + " = ? AND " + Telephony.Sms.READ + " = 0",
                    new String[]{threadId}
            );
        } catch (SecurityException | IllegalArgumentException ignored) {
            // Requires Default SMS role to update SMS provider.
        }
    }

    public static void markThreadAsUnread(@NonNull Context context, @NonNull String threadId) {
        if (TextUtils.isEmpty(threadId)) {
            return;
        }
        try (Cursor c = context.getContentResolver().query(
                Telephony.Sms.CONTENT_URI,
                new String[]{Telephony.Sms._ID},
                Telephony.Sms.THREAD_ID + " = ? AND " + Telephony.Sms.TYPE + " = ?",
                new String[]{threadId, String.valueOf(Telephony.Sms.MESSAGE_TYPE_INBOX)},
                Telephony.Sms.DATE + " DESC"
        )) {
            if (c != null && c.moveToFirst()) {
                long latestId = c.getLong(0);
                ContentValues values = new ContentValues();
                values.put(Telephony.Sms.READ, 0);
                values.put(Telephony.Sms.SEEN, 0);
                context.getContentResolver().update(
                        Telephony.Sms.CONTENT_URI,
                        values,
                        Telephony.Sms._ID + " = ?",
                        new String[]{String.valueOf(latestId)}
                );
            }
        } catch (SecurityException | IllegalArgumentException ignored) {
            // Requires Default SMS role to update SMS provider.
        }
    }

    public static long insertOutgoingSms(
            @NonNull Context context,
            @NonNull String address,
            @NonNull String body,
            int smsType
    ) {
        ContentValues values = new ContentValues();
        values.put(Telephony.Sms.ADDRESS, address);
        values.put(Telephony.Sms.BODY, body);
        values.put(Telephony.Sms.DATE, System.currentTimeMillis());
        values.put(Telephony.Sms.READ, 1);
        values.put(Telephony.Sms.SEEN, 1);
        values.put(Telephony.Sms.TYPE, smsType);

        try {
            Uri uri = context.getContentResolver().insert(Telephony.Sms.CONTENT_URI, values);
            if (uri != null) {
                return ContentUris.parseId(uri);
            }
        } catch (SecurityException | IllegalArgumentException ignored) {
            return -1L;
        }
        return -1L;
    }

    public static void updateSmsType(@NonNull Context context, long messageId, int smsType) {
        if (messageId <= 0) {
            return;
        }
        ContentValues values = new ContentValues();
        values.put(Telephony.Sms.TYPE, smsType);
        try {
            context.getContentResolver().update(
                    Telephony.Sms.CONTENT_URI,
                    values,
                    Telephony.Sms._ID + " = ?",
                    new String[]{String.valueOf(messageId)}
            );
        } catch (SecurityException | IllegalArgumentException ignored) {
            // Ignored if app is not default SMS app.
        }
    }

    public static boolean deleteMessage(@NonNull Context context, long messageId) {
        if (messageId <= 0) {
            return false;
        }
        try {
            int deleted = context.getContentResolver().delete(
                    Telephony.Sms.CONTENT_URI,
                    Telephony.Sms._ID + " = ?",
                    new String[]{String.valueOf(messageId)}
            );
            return deleted > 0;
        } catch (SecurityException | IllegalArgumentException ignored) {
            return false;
        }
    }

    @Nullable
    public static String findThreadIdForAddress(@NonNull Context context, @NonNull String address) {
        if (TextUtils.isEmpty(address)
                || ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            return null;
        }
        try (Cursor c = context.getContentResolver().query(
                Telephony.Sms.CONTENT_URI,
                new String[]{Telephony.Sms.THREAD_ID},
                Telephony.Sms.ADDRESS + " = ?",
                new String[]{address},
                Telephony.Sms.DATE + " DESC"
        )) {
            if (c != null && c.moveToFirst()) {
                return String.valueOf(c.getLong(0));
            }
        } catch (SecurityException | IllegalArgumentException ignored) {
            return null;
        }
        return null;
    }

    @NonNull
    public static List<ContactItem> loadContacts(@NonNull Context context) {
        List<ContactItem> contacts = new ArrayList<>();
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
                != PackageManager.PERMISSION_GRANTED) {
            return contacts;
        }

        String[] projection = {
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
        };
        Set<String> seenKeys = new java.util.HashSet<>();

        try (Cursor cursor = context.getContentResolver().query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE NOCASE ASC"
        )) {
            if (cursor == null) {
                return contacts;
            }
            int idxName = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME);
            int idxNumber = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER);

            while (cursor.moveToNext()) {
                String name = cursor.getString(idxName);
                String number = cursor.getString(idxNumber);
                if (TextUtils.isEmpty(number)) {
                    continue;
                }
                String trimmedNumber = number.trim();
                String displayName = !TextUtils.isEmpty(name) ? name.trim() : trimmedNumber;
                String dedupKey = displayName.toLowerCase(Locale.getDefault()) + "|" + AppPreferences.normalizeNumber(trimmedNumber);
                if (!seenKeys.add(dedupKey)) {
                    continue;
                }
                contacts.add(new ContactItem(displayName, trimmedNumber));
            }
        } catch (SecurityException | IllegalArgumentException ignored) {
            return contacts;
        }

        return contacts;
    }

    @Nullable
    public static String resolveContactName(@NonNull Context context, @NonNull String address) {
        boolean canReadContacts = ContextCompat.checkSelfPermission(
                context, Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED;
        return resolveContactName(context.getContentResolver(), address, canReadContacts, new HashMap<>());
    }

    @NonNull
    private static String formatDateKey(long millis) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(millis));
    }

    @NonNull
    public static String formatDateHeader(long millis) {
        Calendar now = Calendar.getInstance();
        Calendar target = Calendar.getInstance();
        target.setTimeInMillis(millis);

        boolean sameYear = now.get(Calendar.YEAR) == target.get(Calendar.YEAR);
        int dayDiff = now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR);

        if (sameYear && dayDiff == 0) {
            return "Today";
        }
        if (sameYear && dayDiff == 1) {
            return "Yesterday";
        }
        if (sameYear) {
            return new SimpleDateFormat("d MMMM", Locale.getDefault()).format(new Date(millis));
        }
        return new SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(new Date(millis));
    }

    @NonNull
    private static Map<String, String> getOrBuildContactLookupMap(@NonNull ContentResolver resolver) {
        long now = System.currentTimeMillis();
        Map<String, String> existing = cachedContactMap;
        if (existing != null && (now - cachedContactMapTimeMs) < CONTACT_CACHE_TTL_MS) {
            return existing;
        }

        Map<String, String> map = new HashMap<>();
        String[] projection = {
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
        };
        try (Cursor cursor = resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                null
        )) {
            if (cursor != null) {
                int idxName = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME);
                int idxNumber = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER);
                while (cursor.moveToNext()) {
                    String name = cursor.getString(idxName);
                    String number = cursor.getString(idxNumber);
                    if (TextUtils.isEmpty(name) || TextUtils.isEmpty(number)) {
                        continue;
                    }
                    String normalized = AppPreferences.normalizeNumber(number);
                    if (!normalized.isEmpty()) {
                        map.putIfAbsent(normalized, name);
                        String digitsKey = extractTrailingDigitsKey(normalized);
                        if (digitsKey != null) {
                            map.putIfAbsent(digitsKey, name);
                        }
                    }
                }
            }
        } catch (SecurityException | IllegalArgumentException ignored) {
            // Return empty map if contacts provider is unavailable.
        }

        cachedContactMap = map;
        cachedContactMapTimeMs = now;
        return map;
    }

    @Nullable
    private static String extractTrailingDigitsKey(@NonNull String normalized) {
        int len = normalized.length();
        int digitCount = 0;
        for (int i = 0; i < len; i++) {
            char c = normalized.charAt(i);
            if (c >= '0' && c <= '9') {
                digitCount++;
            } else if (c != '+') {
                return null;
            }
        }
        if (digitCount < 10) {
            return null;
        }
        if (len == 10 && digitCount == 10) {
            return normalized;
        }
        StringBuilder last10 = new StringBuilder(10);
        for (int i = len - 1; i >= 0 && last10.length() < 10; i--) {
            char c = normalized.charAt(i);
            if (c >= '0' && c <= '9') {
                last10.append(c);
            }
        }
        return last10.reverse().toString();
    }

    @Nullable
    private static String resolveContactNameFromMap(
            @NonNull String address,
            @Nullable Map<String, String> contactLookupMap,
            @NonNull Map<String, String> cache
    ) {
        if (contactLookupMap == null || TextUtils.isEmpty(address)) {
            return null;
        }
        if (cache.containsKey(address)) {
            return cache.get(address);
        }
        String normalized = AppPreferences.normalizeNumber(address);
        String name = contactLookupMap.get(normalized);
        if (name == null) {
            String digitsKey = extractTrailingDigitsKey(normalized);
            if (digitsKey != null) {
                name = contactLookupMap.get(digitsKey);
            }
        }
        cache.put(address, name);
        return name;
    }

    @Nullable
    private static String resolveContactName(
            @NonNull ContentResolver resolver,
            @NonNull String address,
            boolean canReadContacts,
            @NonNull Map<String, String> cache
    ) {
        if (!canReadContacts || TextUtils.isEmpty(address)) {
            return null;
        }
        if (cache.containsKey(address)) {
            return cache.get(address);
        }

        String name = null;
        Uri uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(address)
        );
        try (Cursor c = resolver.query(
                uri,
                new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME},
                null,
                null,
                null
        )) {
            if (c != null && c.moveToFirst()) {
                name = c.getString(0);
            }
        } catch (SecurityException | IllegalArgumentException ignored) {
            name = null;
        }
        cache.put(address, name);
        return name;
    }

    @Nullable
    private static String extractInitialIfNamedContact(
            @NonNull String displayName,
            @NonNull String rawAddress
    ) {
        if (displayName.equals(rawAddress) || displayName.isEmpty()) {
            return null;
        }
        char first = displayName.charAt(0);
        if (Character.isLetter(first)) {
            return String.valueOf(Character.toUpperCase(first));
        }
        return null;
    }

    @Nullable
    private static String extractOtpCode(@Nullable String body) {
        if (TextUtils.isEmpty(body)) {
            return null;
        }
        Matcher m1 = OTP_KEYWORD_PATTERN.matcher(body);
        if (m1.find()) {
            return m1.group(1);
        }
        Matcher m2 = OTP_TRAILING_KEYWORD_PATTERN.matcher(body);
        if (m2.find()) {
            return m2.group(1);
        }
        return null;
    }

    @NonNull
    private static String formatTimestamp(long millis) {
        if (millis <= 0) {
            return "";
        }
        Calendar now = Calendar.getInstance();
        Calendar target = Calendar.getInstance();
        target.setTimeInMillis(millis);

        boolean sameYear = now.get(Calendar.YEAR) == target.get(Calendar.YEAR);
        int dayDiff = now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR);

        if (sameYear && dayDiff == 0) {
            return new SimpleDateFormat("h:mm a", Locale.getDefault()).format(new Date(millis));
        }
        if (sameYear && dayDiff == 1) {
            return "Yesterday";
        }
        return new SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(new Date(millis));
    }

    private static final class DateFormatterHelper {
        private final Calendar calendar = Calendar.getInstance();
        private final int todayYear;
        private final int todayDayOfYear;
        private final SimpleDateFormat timeFmt = new SimpleDateFormat("h:mm a", Locale.getDefault());
        private final SimpleDateFormat convDateFmt = new SimpleDateFormat("dd-MM-yyyy", Locale.getDefault());
        private final SimpleDateFormat sameYearHeaderFmt = new SimpleDateFormat("d MMMM", Locale.getDefault());
        private final SimpleDateFormat otherYearHeaderFmt = new SimpleDateFormat("d MMMM yyyy", Locale.getDefault());
        private final Date reusableDate = new Date();

        DateFormatterHelper() {
            this.todayYear = calendar.get(Calendar.YEAR);
            this.todayDayOfYear = calendar.get(Calendar.DAY_OF_YEAR);
        }

        int getDayBucket(long millis) {
            calendar.setTimeInMillis(millis);
            return calendar.get(Calendar.YEAR) * 1000 + calendar.get(Calendar.DAY_OF_YEAR);
        }

        @NonNull
        String formatTime(long millis) {
            reusableDate.setTime(millis);
            return timeFmt.format(reusableDate);
        }

        @NonNull
        String formatDateHeader(long millis) {
            calendar.setTimeInMillis(millis);
            boolean sameYear = calendar.get(Calendar.YEAR) == todayYear;
            int dayDiff = todayDayOfYear - calendar.get(Calendar.DAY_OF_YEAR);
            if (sameYear && dayDiff == 0) {
                return "Today";
            }
            if (sameYear && dayDiff == 1) {
                return "Yesterday";
            }
            reusableDate.setTime(millis);
            return sameYear ? sameYearHeaderFmt.format(reusableDate) : otherYearHeaderFmt.format(reusableDate);
        }

        @NonNull
        String formatTimestamp(long millis) {
            if (millis <= 0) {
                return "";
            }
            calendar.setTimeInMillis(millis);
            boolean sameYear = calendar.get(Calendar.YEAR) == todayYear;
            int dayDiff = todayDayOfYear - calendar.get(Calendar.DAY_OF_YEAR);
            reusableDate.setTime(millis);
            if (sameYear && dayDiff == 0) {
                return timeFmt.format(reusableDate);
            }
            if (sameYear && dayDiff == 1) {
                return "Yesterday";
            }
            return convDateFmt.format(reusableDate);
        }
    }

    private static final class ThreadAccumulator {
        final String threadId;
        final String address;
        final String latestBody;
        final long latestDateMillis;
        final int latestType;
        int unreadCount;
        long blockedAt;

        ThreadAccumulator(
                String threadId,
                String address,
                String latestBody,
                long latestDateMillis,
                int latestType
        ) {
            this.threadId = threadId;
            this.address = address;
            this.latestBody = latestBody;
            this.latestDateMillis = latestDateMillis;
            this.latestType = latestType;
        }
    }
}
