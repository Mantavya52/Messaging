package com.example.messaging.helper;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import java.util.HashSet;
import java.util.Set;

/**
 * Centralized SharedPreferences helper for app settings and lightweight local state
 * (language selection, onboarding progress, archived/pinned/muted thread IDs).
 */
public final class AppPreferences {

    private static final String PREF_NAME = "messaging_prefs";

    private static final String KEY_LANGUAGE_CODE = "selected_language_code";
    private static final String KEY_LANGUAGE_SELECTED = "language_selected";
    private static final String KEY_AFTER_CALL_PROMPTED = "after_call_prompted";
    private static final String KEY_ARCHIVED_THREADS = "archived_thread_ids";
    private static final String KEY_PINNED_THREADS = "pinned_thread_ids";
    private static final String KEY_MUTED_THREADS = "muted_thread_ids";
    private static final String KEY_BLOCKED_THREADS = "blocked_thread_ids";
    private static final String KEY_BLOCKED_NUMBERS = "blocked_numbers";
    private static final String KEY_BLOCKED_THREAD_TIME_PREFIX = "blocked_thread_time_";
    private static final String KEY_BLOCKED_NUMBER_TIME_PREFIX = "blocked_number_time_";
    private static final String KEY_BIN_THREADS = "recycle_bin_thread_ids";
    private static final String KEY_STARRED_MESSAGES = "starred_message_ids";

    private static final String KEY_THEME_MODE = "theme_mode";
    private static final String KEY_FONT_SIZE = "font_size";
    private static final String KEY_AFTER_CALL_MISSED = "after_call_missed";
    private static final String KEY_AFTER_CALL_NO_ANSWER = "after_call_no_answer";
    private static final String KEY_AFTER_CALL_COMPLETE = "after_call_complete";
    private static final String KEY_SWIPE_RIGHT = "swipe_right_action";
    private static final String KEY_SWIPE_LEFT = "swipe_left_action";

    public static final int THEME_LIGHT = 0;
    public static final int THEME_DARK = 1;
    public static final int THEME_SYSTEM = 2;

    public static final int FONT_SMALL = 0;
    public static final int FONT_NORMAL = 1;
    public static final int FONT_LARGE = 2;
    public static final int FONT_EXTRA_LARGE = 3;

    public static final String SWIPE_NONE = "none";
    public static final String SWIPE_ARCHIVE = "archive";
    public static final String SWIPE_DELETE = "delete";
    public static final String SWIPE_BLOCK = "block";
    public static final String SWIPE_MARK_READ = "mark_read";
    public static final String SWIPE_MARK_UNREAD = "mark_unread";

    private final SharedPreferences prefs;

    public AppPreferences(@NonNull Context context) {
        this.prefs = context.getApplicationContext()
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public boolean isLanguageSelected() {
        return prefs.getBoolean(KEY_LANGUAGE_SELECTED, false);
    }

    @Nullable
    public String getLanguageCode() {
        return prefs.getString(KEY_LANGUAGE_CODE, null);
    }

    public void setLanguageCode(@NonNull String languageCode) {
        prefs.edit()
                .putString(KEY_LANGUAGE_CODE, languageCode)
                .putBoolean(KEY_LANGUAGE_SELECTED, true)
                .apply();
    }

    /**
     * Applies the saved locale using AppCompatDelegate so it works cleanly across API 26+.
     */
    public void applySavedLocale() {
        String code = getLanguageCode();
        if (code != null && !code.isEmpty()) {
            String currentTags = AppCompatDelegate.getApplicationLocales().toLanguageTags();
            if (!code.equals(currentTags)) {
                LocaleListCompat localeList = LocaleListCompat.forLanguageTags(code);
                AppCompatDelegate.setApplicationLocales(localeList);
            }
        }
    }

    public boolean isAfterCallPrompted() {
        return prefs.getBoolean(KEY_AFTER_CALL_PROMPTED, false);
    }

    public void setAfterCallPrompted(boolean prompted) {
        prefs.edit().putBoolean(KEY_AFTER_CALL_PROMPTED, prompted).apply();
    }

    @NonNull
    public Set<String> getArchivedThreadIds() {
        return new HashSet<>(prefs.getStringSet(KEY_ARCHIVED_THREADS, new HashSet<>()));
    }

    public void setThreadArchived(@NonNull String threadId, boolean archived) {
        Set<String> set = getArchivedThreadIds();
        if (archived) {
            set.add(threadId);
        } else {
            set.remove(threadId);
        }
        prefs.edit().putStringSet(KEY_ARCHIVED_THREADS, set).apply();
    }

    @NonNull
    public Set<String> getPinnedThreadIds() {
        return new HashSet<>(prefs.getStringSet(KEY_PINNED_THREADS, new HashSet<>()));
    }

    public void setThreadPinned(@NonNull String threadId, boolean pinned) {
        Set<String> set = getPinnedThreadIds();
        if (pinned) {
            set.add(threadId);
        } else {
            set.remove(threadId);
        }
        prefs.edit().putStringSet(KEY_PINNED_THREADS, set).apply();
    }

    @NonNull
    public Set<String> getMutedThreadIds() {
        return new HashSet<>(prefs.getStringSet(KEY_MUTED_THREADS, new HashSet<>()));
    }

    public void setThreadMuted(@NonNull String threadId, boolean muted) {
        Set<String> set = getMutedThreadIds();
        if (muted) {
            set.add(threadId);
        } else {
            set.remove(threadId);
        }
        prefs.edit().putStringSet(KEY_MUTED_THREADS, set).apply();
    }

    @NonNull
    public Set<String> getBlockedThreadIds() {
        return new HashSet<>(prefs.getStringSet(KEY_BLOCKED_THREADS, new HashSet<>()));
    }

    public void setThreadBlocked(@NonNull String threadId, boolean blocked) {
        Set<String> set = getBlockedThreadIds();
        SharedPreferences.Editor editor = prefs.edit();
        String timeKey = KEY_BLOCKED_THREAD_TIME_PREFIX + threadId;
        if (blocked) {
            // Keep the original block time if the thread is already blocked.
            if (set.add(threadId)) {
                editor.putLong(timeKey, currentTimeToSecond());
            }
        } else {
            set.remove(threadId);
            editor.remove(timeKey);
        }
        editor.putStringSet(KEY_BLOCKED_THREADS, set).apply();
    }

    /** Time the thread was blocked, or 0 if unknown (blocked before times were recorded). */
    public long getThreadBlockedAt(@NonNull String threadId) {
        return prefs.getLong(KEY_BLOCKED_THREAD_TIME_PREFIX + threadId, 0L);
    }

    /** Time the number was blocked, or 0 if unknown (blocked before times were recorded). */
    public long getNumberBlockedAt(@NonNull String number) {
        return prefs.getLong(KEY_BLOCKED_NUMBER_TIME_PREFIX + normalizeNumber(number), 0L);
    }

    /** SMS timestamps only have second precision, so block times are rounded down to match. */
    private static long currentTimeToSecond() {
        return System.currentTimeMillis() / 1000L * 1000L;
    }

    @NonNull
    public Set<String> getRecycleBinThreadIds() {
        return new HashSet<>(prefs.getStringSet(KEY_BIN_THREADS, new HashSet<>()));
    }

    public void setThreadInRecycleBin(@NonNull String threadId, boolean inBin) {
        Set<String> set = getRecycleBinThreadIds();
        if (inBin) {
            set.add(threadId);
        } else {
            set.remove(threadId);
        }
        prefs.edit().putStringSet(KEY_BIN_THREADS, set).apply();
    }

    public void clearRecycleBinThreadIds() {
        prefs.edit().putStringSet(KEY_BIN_THREADS, new HashSet<>()).apply();
    }

    @NonNull
    public Set<String> getStarredMessageIds() {
        return new HashSet<>(prefs.getStringSet(KEY_STARRED_MESSAGES, new HashSet<>()));
    }

    public boolean isMessageStarred(long messageId) {
        if (messageId <= 0) {
            return false;
        }
        return getStarredMessageIds().contains(String.valueOf(messageId));
    }

    public void setMessageStarred(long messageId, boolean starred) {
        if (messageId <= 0) {
            return;
        }
        Set<String> set = getStarredMessageIds();
        String key = String.valueOf(messageId);
        if (starred) {
            set.add(key);
        } else {
            set.remove(key);
        }
        prefs.edit().putStringSet(KEY_STARRED_MESSAGES, set).apply();
    }

    public void removeStarredMessages(@NonNull Set<String> messageIds) {
        if (messageIds.isEmpty()) {
            return;
        }
        Set<String> set = getStarredMessageIds();
        set.removeAll(messageIds);
        prefs.edit().putStringSet(KEY_STARRED_MESSAGES, set).apply();
    }

    @NonNull
    public Set<String> getBlockedNumbers() {
        return new HashSet<>(prefs.getStringSet(KEY_BLOCKED_NUMBERS, new HashSet<>()));
    }

    public boolean isNumberBlocked(@Nullable String address) {
        if (address == null || address.trim().isEmpty()) {
            return false;
        }
        String target = normalizeNumber(address);
        if (target.isEmpty()) {
            return false;
        }
        for (String blocked : getBlockedNumbers()) {
            if (normalizeNumber(blocked).equals(target)) {
                return true;
            }
        }
        return false;
    }

    public boolean addBlockedNumber(@NonNull String number) {
        String trimmed = number.trim();
        if (trimmed.isEmpty()) {
            return false;
        }
        String target = normalizeNumber(trimmed);
        Set<String> set = getBlockedNumbers();
        for (String existing : set) {
            if (normalizeNumber(existing).equals(target)) {
                return false;
            }
        }
        set.add(trimmed);
        prefs.edit()
                .putStringSet(KEY_BLOCKED_NUMBERS, set)
                .putLong(KEY_BLOCKED_NUMBER_TIME_PREFIX + target, currentTimeToSecond())
                .apply();
        return true;
    }

    public void removeBlockedNumber(@NonNull String number) {
        String target = normalizeNumber(number);
        Set<String> set = getBlockedNumbers();
        Set<String> updated = new HashSet<>();
        for (String existing : set) {
            if (!normalizeNumber(existing).equals(target)) {
                updated.add(existing);
            }
        }
        prefs.edit()
                .putStringSet(KEY_BLOCKED_NUMBERS, updated)
                .remove(KEY_BLOCKED_NUMBER_TIME_PREFIX + target)
                .apply();
    }

    @NonNull
    public static String normalizeNumber(@NonNull String number) {
        int len = number.length();
        StringBuilder sb = null;
        for (int i = 0; i < len; i++) {
            char c = number.charAt(i);
            boolean skip = c == ' ' || c == '\t' || c == '\n' || c == '\r'
                    || c == '-' || c == '(' || c == ')';
            if (skip) {
                if (sb == null) {
                    sb = new StringBuilder(len - 1);
                    sb.append(number, 0, i);
                }
            } else if (sb != null) {
                sb.append(c);
            }
        }
        return sb != null ? sb.toString() : number;
    }

    // --- Theme Mode ---

    public int getThemeMode() {
        return prefs.getInt(KEY_THEME_MODE, THEME_SYSTEM);
    }

    public void setThemeMode(int mode) {
        prefs.edit().putInt(KEY_THEME_MODE, mode).apply();
        applySavedTheme(mode);
    }

    public void applySavedTheme() {
        applySavedTheme(getThemeMode());
    }

    private static void applySavedTheme(int mode) {
        int nightMode;
        if (mode == THEME_LIGHT) {
            nightMode = AppCompatDelegate.MODE_NIGHT_NO;
        } else if (mode == THEME_DARK) {
            nightMode = AppCompatDelegate.MODE_NIGHT_YES;
        } else {
            nightMode = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        }
        if (AppCompatDelegate.getDefaultNightMode() != nightMode) {
            AppCompatDelegate.setDefaultNightMode(nightMode);
        }
    }

    // --- Font Size ---

    public int getFontSize() {
        return prefs.getInt(KEY_FONT_SIZE, FONT_NORMAL);
    }

    public void setFontSize(int size) {
        prefs.edit().putInt(KEY_FONT_SIZE, size).apply();
    }

    public static float getFontScaleForSize(int size) {
        switch (size) {
            case FONT_SMALL:
                return 0.85f;
            case FONT_LARGE:
                return 1.15f;
            case FONT_EXTRA_LARGE:
                return 1.3f;
            case FONT_NORMAL:
            default:
                return 1.0f;
        }
    }

    public float getFontScale() {
        return getFontScaleForSize(getFontSize());
    }

    public static float getSavedFontScale(@NonNull Context context) {
        SharedPreferences sp = context.getApplicationContext()
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return getFontScaleForSize(sp.getInt(KEY_FONT_SIZE, FONT_NORMAL));
    }

    // --- After Call Features ---

    public boolean isAfterCallMissedEnabled() {
        return prefs.getBoolean(KEY_AFTER_CALL_MISSED, true);
    }

    public void setAfterCallMissedEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_AFTER_CALL_MISSED, enabled).apply();
    }

    public boolean isAfterCallNoAnswerEnabled() {
        return prefs.getBoolean(KEY_AFTER_CALL_NO_ANSWER, false);
    }

    public void setAfterCallNoAnswerEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_AFTER_CALL_NO_ANSWER, enabled).apply();
    }

    public boolean isAfterCallCompleteEnabled() {
        return prefs.getBoolean(KEY_AFTER_CALL_COMPLETE, true);
    }

    public void setAfterCallCompleteEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_AFTER_CALL_COMPLETE, enabled).apply();
    }

    // --- Swipe Actions ---

    @NonNull
    public String getSwipeRightAction() {
        return prefs.getString(KEY_SWIPE_RIGHT, SWIPE_DELETE);
    }

    public void setSwipeRightAction(@NonNull String action) {
        prefs.edit().putString(KEY_SWIPE_RIGHT, action).apply();
    }

    @NonNull
    public String getSwipeLeftAction() {
        return prefs.getString(KEY_SWIPE_LEFT, SWIPE_ARCHIVE);
    }

    public void setSwipeLeftAction(@NonNull String action) {
        prefs.edit().putString(KEY_SWIPE_LEFT, action).apply();
    }
}
