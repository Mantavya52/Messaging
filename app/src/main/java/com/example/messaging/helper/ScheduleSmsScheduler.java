package com.example.messaging.helper;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.annotation.NonNull;

import com.example.messaging.data.ScheduledMessageStore;
import com.example.messaging.model.ScheduledMessage;
import com.example.messaging.receiver.ScheduledSmsReceiver;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Schedules, cancels, and formats alarms for scheduled SMS messages.
 */
public final class ScheduleSmsScheduler {

    public static final String ACTION_SEND_SCHEDULED_SMS = "com.example.messaging.ACTION_SEND_SCHEDULED_SMS";
    public static final String ACTION_SCHEDULED_UPDATED = "com.example.messaging.ACTION_SCHEDULED_UPDATED";
    public static final String EXTRA_SCHEDULED_ID = "extra_scheduled_id";

    private static final int REQUEST_CODE_BASE = 20_000;

    private ScheduleSmsScheduler() {
    }

    public static void schedule(@NonNull Context context, @NonNull ScheduledMessage message) {
        AlarmManager alarmManager = context.getSystemService(AlarmManager.class);
        if (alarmManager == null) {
            return;
        }
        PendingIntent pendingIntent = createPendingIntent(context, message.getId());
        long triggerAt = Math.max(message.getScheduledAtMillis(), System.currentTimeMillis() + 1000L);

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent);
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent);
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent);
            }
        } catch (SecurityException e) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent);
        }
    }

    public static void cancel(@NonNull Context context, long scheduledId) {
        AlarmManager alarmManager = context.getSystemService(AlarmManager.class);
        if (alarmManager == null) {
            return;
        }
        PendingIntent pendingIntent = createPendingIntent(context, scheduledId);
        alarmManager.cancel(pendingIntent);
        pendingIntent.cancel();
    }

    public static void rescheduleAll(@NonNull Context context) {
        List<ScheduledMessage> messages = ScheduledMessageStore.getAll(context);
        for (ScheduledMessage message : messages) {
            schedule(context, message);
        }
    }

    public static void notifyUpdated(@NonNull Context context) {
        Intent intent = new Intent(ACTION_SCHEDULED_UPDATED);
        intent.setPackage(context.getPackageName());
        context.sendBroadcast(intent);
    }

    @NonNull
    public static String formatScheduledTime(long millis) {
        return new SimpleDateFormat("MMM d, yyyy hh:mm a", Locale.getDefault())
                .format(new Date(millis));
    }

    private static PendingIntent createPendingIntent(@NonNull Context context, long scheduledId) {
        Intent intent = new Intent(context, ScheduledSmsReceiver.class);
        intent.setAction(ACTION_SEND_SCHEDULED_SMS);
        intent.putExtra(EXTRA_SCHEDULED_ID, scheduledId);
        int requestCode = REQUEST_CODE_BASE + (int) (scheduledId & 0x7fff);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(context, requestCode, intent, flags);
    }
}
