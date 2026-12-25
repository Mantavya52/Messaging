package com.example.messaging.helper;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.ContactsContract;
import android.provider.Settings;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.example.messaging.AfterCallActivity;
import com.example.messaging.R;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Helper for after-call permissions, call-type checks, contact lookup,
 * and launching the full-screen after-call activity.
 */
public final class AfterCallHelper {

    public static final int CALL_TYPE_MISSED = 1;
    public static final int CALL_TYPE_NO_ANSWER = 2;
    public static final int CALL_TYPE_COMPLETE = 3;

    public static final String CHANNEL_ID = "after_call_channel";
    private static final int NOTIFICATION_ID = 4100;

    private AfterCallHelper() {
    }

    @NonNull
    public static String[] getMissingPermissions(@NonNull Context context) {
        List<String> missing = new ArrayList<>();
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE)
                != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.READ_PHONE_STATE);
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG)
                != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.READ_CALL_LOG);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        return missing.toArray(new String[0]);
    }

    public static boolean hasRequiredPermissions(@NonNull Context context) {
        return getMissingPermissions(context).length == 0;
    }

    public static boolean canLaunchDirectly(@NonNull Context context) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || Settings.canDrawOverlays(context);
    }

    public static boolean isCallTypeEnabled(@NonNull AppPreferences prefs, int callType) {
        if (callType == CALL_TYPE_MISSED) {
            return prefs.isAfterCallMissedEnabled();
        } else if (callType == CALL_TYPE_NO_ANSWER) {
            return prefs.isAfterCallNoAnswerEnabled();
        } else if (callType == CALL_TYPE_COMPLETE) {
            return prefs.isAfterCallCompleteEnabled();
        }
        return false;
    }

    /**
     * Launches AfterCallActivity directly when overlay permission is granted (or pre-Android 10),
     * and otherwise surfaces it via a high-priority full-screen intent notification.
     */
    public static void showAfterCall(
            @NonNull Context context,
            int callType,
            @Nullable String phoneNumber,
            long durationSeconds,
            long timestampMillis
    ) {
        Context appContext = context.getApplicationContext();
        String safeNumber = phoneNumber != null ? phoneNumber.trim() : "";

        Intent activityIntent = new Intent(appContext, AfterCallActivity.class);
        activityIntent.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP
        );
        activityIntent.putExtra(AfterCallActivity.EXTRA_CALL_TYPE, callType);
        activityIntent.putExtra(AfterCallActivity.EXTRA_PHONE_NUMBER, safeNumber);
        activityIntent.putExtra(AfterCallActivity.EXTRA_DURATION_SECONDS, durationSeconds);
        activityIntent.putExtra(AfterCallActivity.EXTRA_TIMESTAMP, timestampMillis);

        if (canLaunchDirectly(appContext)) {
            try {
                appContext.startActivity(activityIntent);
                return;
            } catch (Exception ignored) {
                // Fall through to full-screen intent notification.
            }
        }

        postFullScreenNotification(appContext, activityIntent, callType, safeNumber);
    }

    private static void postFullScreenNotification(
            @NonNull Context context,
            @NonNull Intent activityIntent,
            int callType,
            @NonNull String phoneNumber
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) {
            return;
        }

        ensureChannel(context, manager);

        int titleRes = getCallTypeTitleRes(callType);
        String displayName = resolveContactName(context, phoneNumber);
        String contentText;
        if (displayName != null && !displayName.isEmpty()) {
            contentText = displayName;
        } else if (!phoneNumber.isEmpty()) {
            contentText = phoneNumber;
        } else {
            contentText = context.getString(R.string.after_call_unknown_number);
        }

        PendingIntent pendingIntent = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                activityIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_call)
                .setContentTitle(context.getString(titleRes))
                .setContentText(contentText)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setFullScreenIntent(pendingIntent, true);

        manager.notify(NOTIFICATION_ID, builder.build());
    }

    private static void ensureChannel(@NonNull Context context, @NonNull NotificationManager manager) {
        if (manager.getNotificationChannel(CHANNEL_ID) != null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.after_call_channel_name),
                NotificationManager.IMPORTANCE_HIGH
        );
        channel.setDescription(context.getString(R.string.after_call_channel_desc));
        channel.setLockscreenVisibility(NotificationCompat.VISIBILITY_PUBLIC);
        manager.createNotificationChannel(channel);
    }

    public static void cancelNotification(@NonNull Context context) {
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.cancel(NOTIFICATION_ID);
        }
    }

    public static int getCallTypeTitleRes(int callType) {
        if (callType == CALL_TYPE_MISSED) {
            return R.string.after_call_missed_title;
        } else if (callType == CALL_TYPE_NO_ANSWER) {
            return R.string.after_call_no_answer_title;
        }
        return R.string.after_call_complete_title;
    }

    @Nullable
    public static String resolveContactName(@NonNull Context context, @Nullable String phoneNumber) {
        if (phoneNumber == null || phoneNumber.trim().isEmpty()) {
            return null;
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
                != PackageManager.PERMISSION_GRANTED) {
            return null;
        }
        Uri lookupUri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(phoneNumber.trim())
        );
        try (Cursor cursor = context.getContentResolver().query(
                lookupUri,
                new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME},
                null,
                null,
                null
        )) {
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getString(0);
            }
        } catch (SecurityException ignored) {
        }
        return null;
    }

    @NonNull
    public static String formatDuration(long totalSeconds) {
        if (totalSeconds < 0) {
            totalSeconds = 0;
        }
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;
        if (hours > 0) {
            return String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds);
    }
}
