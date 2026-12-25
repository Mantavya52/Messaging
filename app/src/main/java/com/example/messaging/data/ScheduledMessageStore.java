package com.example.messaging.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.messaging.model.ScheduledMessage;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Lightweight SharedPreferences-backed store for scheduled SMS messages.
 */
public final class ScheduledMessageStore {

    private static final String PREF_NAME = "scheduled_messages_prefs";
    private static final String KEY_ITEMS = "items_json";
    private static final String KEY_NEXT_ID = "next_id";

    private static final Object LOCK = new Object();

    private ScheduledMessageStore() {
    }

    private static SharedPreferences prefs(@NonNull Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public static long nextId(@NonNull Context context) {
        synchronized (LOCK) {
            SharedPreferences sp = prefs(context);
            long id = sp.getLong(KEY_NEXT_ID, 1L);
            sp.edit().putLong(KEY_NEXT_ID, id + 1L).apply();
            return id;
        }
    }

    @NonNull
    public static List<ScheduledMessage> getAll(@NonNull Context context) {
        synchronized (LOCK) {
            List<ScheduledMessage> result = readAllLocked(context);
            result.sort(Comparator.comparingLong(ScheduledMessage::getScheduledAtMillis));
            return result;
        }
    }

    @NonNull
    public static List<ScheduledMessage> getForConversation(
            @NonNull Context context,
            @Nullable String threadId,
            @Nullable String address
    ) {
        synchronized (LOCK) {
            List<ScheduledMessage> all = readAllLocked(context);
            List<ScheduledMessage> filtered = new ArrayList<>();
            String normalizedTarget = normalizePhone(address);

            for (ScheduledMessage item : all) {
                boolean matchThread = !TextUtils.isEmpty(threadId)
                        && threadId.equals(item.getThreadId());
                boolean matchAddress = !TextUtils.isEmpty(normalizedTarget)
                        && normalizedTarget.equals(normalizePhone(item.getAddress()));
                if (matchThread || matchAddress) {
                    filtered.add(item);
                }
            }
            filtered.sort(Comparator.comparingLong(ScheduledMessage::getScheduledAtMillis));
            return filtered;
        }
    }

    @Nullable
    public static ScheduledMessage getById(@NonNull Context context, long id) {
        synchronized (LOCK) {
            for (ScheduledMessage item : readAllLocked(context)) {
                if (item.getId() == id) {
                    return item;
                }
            }
            return null;
        }
    }

    public static void upsert(@NonNull Context context, @NonNull ScheduledMessage message) {
        synchronized (LOCK) {
            List<ScheduledMessage> all = readAllLocked(context);
            boolean replaced = false;
            for (int i = 0; i < all.size(); i++) {
                if (all.get(i).getId() == message.getId()) {
                    all.set(i, message);
                    replaced = true;
                    break;
                }
            }
            if (!replaced) {
                all.add(message);
            }
            writeAllLocked(context, all);
        }
    }

    public static void delete(@NonNull Context context, long id) {
        synchronized (LOCK) {
            List<ScheduledMessage> all = readAllLocked(context);
            all.removeIf(item -> item.getId() == id);
            writeAllLocked(context, all);
        }
    }

    @NonNull
    private static List<ScheduledMessage> readAllLocked(@NonNull Context context) {
        String raw = prefs(context).getString(KEY_ITEMS, "[]");
        List<ScheduledMessage> list = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj == null) {
                    continue;
                }
                long id = obj.optLong("id", -1L);
                String address = obj.optString("address", "");
                if (id <= 0 || TextUtils.isEmpty(address)) {
                    continue;
                }
                list.add(new ScheduledMessage(
                        id,
                        obj.optString("threadId", ""),
                        address,
                        obj.optString("senderName", ""),
                        obj.optString("body", ""),
                        obj.optLong("scheduledAtMillis", 0L)
                ));
            }
        } catch (JSONException ignored) {
            // Return whatever was parsed.
        }
        return list;
    }

    private static void writeAllLocked(@NonNull Context context, @NonNull List<ScheduledMessage> list) {
        JSONArray array = new JSONArray();
        for (ScheduledMessage item : list) {
            JSONObject obj = new JSONObject();
            try {
                obj.put("id", item.getId());
                obj.put("threadId", item.getThreadId());
                obj.put("address", item.getAddress());
                obj.put("senderName", item.getSenderName());
                obj.put("body", item.getBody());
                obj.put("scheduledAtMillis", item.getScheduledAtMillis());
                array.put(obj);
            } catch (JSONException ignored) {
                // Skip invalid entry.
            }
        }
        prefs(context).edit().putString(KEY_ITEMS, array.toString()).apply();
    }

    @NonNull
    private static String normalizePhone(@Nullable String input) {
        if (input == null) {
            return "";
        }
        return input.replaceAll("[^0-9+]", "").trim();
    }
}
