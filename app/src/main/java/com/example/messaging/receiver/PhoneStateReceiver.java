package com.example.messaging.receiver;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.provider.CallLog;
import android.telephony.TelephonyManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.messaging.helper.AfterCallHelper;
import com.example.messaging.helper.AppPreferences;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Listens for PHONE_STATE changes and launches AfterCallActivity when a call ends
 * if the matching toggle (Missed call / No answer / Complete call) is enabled.
 */
public class PhoneStateReceiver extends BroadcastReceiver {

    private static final String STATE_PREFS = "after_call_state_prefs";
    private static final String KEY_LAST_STATE = "last_state";
    private static final String KEY_WAS_RINGING = "was_ringing";
    private static final String KEY_LAST_NUMBER = "last_number";
    private static final String KEY_OFFHOOK_START = "offhook_start";
    private static final String KEY_LAST_HANDLED_DATE = "last_handled_call_date";

    private static final long CALL_LOG_WAIT_MS = 700L;
    private static final long MAX_CALL_LOG_AGE_MS = 2 * 60 * 1000L;

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) {
            return;
        }
        if (!TelephonyManager.ACTION_PHONE_STATE_CHANGED.equals(intent.getAction())) {
            return;
        }

        String stateStr = intent.getStringExtra(TelephonyManager.EXTRA_STATE);
        if (stateStr == null) {
            return;
        }

        Context appContext = context.getApplicationContext();
        SharedPreferences statePrefs = appContext.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE);
        String previousState = statePrefs.getString(KEY_LAST_STATE, TelephonyManager.EXTRA_STATE_IDLE);

        @SuppressWarnings("deprecation")
        String incomingNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER);
        if (incomingNumber != null && !incomingNumber.trim().isEmpty()) {
            statePrefs.edit().putString(KEY_LAST_NUMBER, incomingNumber.trim()).apply();
        }

        if (TelephonyManager.EXTRA_STATE_RINGING.equals(stateStr)) {
            statePrefs.edit()
                    .putString(KEY_LAST_STATE, stateStr)
                    .putBoolean(KEY_WAS_RINGING, true)
                    .putLong(KEY_OFFHOOK_START, 0L)
                    .apply();
            return;
        }

        if (TelephonyManager.EXTRA_STATE_OFFHOOK.equals(stateStr)) {
            SharedPreferences.Editor editor = statePrefs.edit()
                    .putString(KEY_LAST_STATE, stateStr);
            if (!TelephonyManager.EXTRA_STATE_OFFHOOK.equals(previousState)) {
                editor.putLong(KEY_OFFHOOK_START, System.currentTimeMillis());
            }
            editor.apply();
            return;
        }

        if (TelephonyManager.EXTRA_STATE_IDLE.equals(stateStr)) {
            boolean wasRinging = statePrefs.getBoolean(KEY_WAS_RINGING, false);
            long offhookStart = statePrefs.getLong(KEY_OFFHOOK_START, 0L);
            String trackedNumber = statePrefs.getString(KEY_LAST_NUMBER, "");

            statePrefs.edit()
                    .putString(KEY_LAST_STATE, stateStr)
                    .putBoolean(KEY_WAS_RINGING, false)
                    .putLong(KEY_OFFHOOK_START, 0L)
                    .putString(KEY_LAST_NUMBER, "")
                    .apply();

            if (TelephonyManager.EXTRA_STATE_IDLE.equals(previousState)) {
                return;
            }

            AppPreferences appPrefs = new AppPreferences(appContext);
            if (!appPrefs.isAfterCallMissedEnabled()
                    && !appPrefs.isAfterCallNoAnswerEnabled()
                    && !appPrefs.isAfterCallCompleteEnabled()) {
                return;
            }

            long endedAt = System.currentTimeMillis();
            boolean prevWasRinging = TelephonyManager.EXTRA_STATE_RINGING.equals(previousState);
            PendingResult pendingResult = goAsync();

            EXECUTOR.execute(() -> {
                try {
                    handleCallEnded(
                            appContext,
                            appPrefs,
                            statePrefs,
                            prevWasRinging,
                            wasRinging,
                            offhookStart,
                            trackedNumber,
                            endedAt
                    );
                } finally {
                    pendingResult.finish();
                }
            });
        }
    }

    private void handleCallEnded(
            @NonNull Context context,
            @NonNull AppPreferences appPrefs,
            @NonNull SharedPreferences statePrefs,
            boolean prevWasRinging,
            boolean wasRinging,
            long offhookStart,
            @Nullable String trackedNumber,
            long endedAt
    ) {
        try {
            Thread.sleep(CALL_LOG_WAIT_MS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }

        CallInfo info = queryLatestCall(context, endedAt);
        if (info != null) {
            long lastHandledDate = statePrefs.getLong(KEY_LAST_HANDLED_DATE, -1L);
            if (info.timestampMillis > 0 && info.timestampMillis == lastHandledDate) {
                return;
            }
            if (info.timestampMillis > 0) {
                statePrefs.edit().putLong(KEY_LAST_HANDLED_DATE, info.timestampMillis).apply();
            }
        } else {
            // Fallback when READ_CALL_LOG is unavailable or provider hasn't updated yet.
            int callType;
            long durationSeconds = 0L;
            if (prevWasRinging) {
                callType = AfterCallHelper.CALL_TYPE_MISSED;
            } else if (!wasRinging && offhookStart > 0L) {
                long elapsed = Math.max(0L, (endedAt - offhookStart) / 1000L);
                callType = elapsed > 0L
                        ? AfterCallHelper.CALL_TYPE_COMPLETE
                        : AfterCallHelper.CALL_TYPE_NO_ANSWER;
                durationSeconds = elapsed;
            } else {
                callType = AfterCallHelper.CALL_TYPE_COMPLETE;
                if (offhookStart > 0L) {
                    durationSeconds = Math.max(0L, (endedAt - offhookStart) / 1000L);
                }
            }
            info = new CallInfo(callType, trackedNumber != null ? trackedNumber : "", durationSeconds, endedAt);
        }

        if (!AfterCallHelper.isCallTypeEnabled(appPrefs, info.callType)) {
            return;
        }

        AfterCallHelper.showAfterCall(
                context,
                info.callType,
                info.phoneNumber,
                info.durationSeconds,
                info.timestampMillis
        );
    }

    @Nullable
    private CallInfo queryLatestCall(@NonNull Context context, long endedAt) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG)
                != PackageManager.PERMISSION_GRANTED) {
            return null;
        }

        String[] projection = new String[]{
                CallLog.Calls.NUMBER,
                CallLog.Calls.TYPE,
                CallLog.Calls.DURATION,
                CallLog.Calls.DATE
        };

        try (Cursor cursor = context.getContentResolver().query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                CallLog.Calls.DATE + " DESC"
        )) {
            if (cursor == null || !cursor.moveToFirst()) {
                return null;
            }

            String number = cursor.getString(0);
            int rawType = cursor.getInt(1);
            long duration = cursor.getLong(2);
            long date = cursor.getLong(3);

            // Ignore stale entries that aren't from the call that just ended.
            if (Math.abs(endedAt - date) > MAX_CALL_LOG_AGE_MS) {
                return null;
            }

            int callType;
            if (rawType == CallLog.Calls.MISSED_TYPE || rawType == CallLog.Calls.REJECTED_TYPE) {
                callType = AfterCallHelper.CALL_TYPE_MISSED;
            } else if (rawType == CallLog.Calls.OUTGOING_TYPE && duration == 0L) {
                callType = AfterCallHelper.CALL_TYPE_NO_ANSWER;
            } else if (rawType == CallLog.Calls.INCOMING_TYPE && duration == 0L) {
                callType = AfterCallHelper.CALL_TYPE_MISSED;
            } else {
                callType = AfterCallHelper.CALL_TYPE_COMPLETE;
            }

            return new CallInfo(callType, number != null ? number.trim() : "", duration, date);
        } catch (SecurityException ignored) {
            return null;
        }
    }

    private static final class CallInfo {
        final int callType;
        @NonNull
        final String phoneNumber;
        final long durationSeconds;
        final long timestampMillis;

        CallInfo(int callType, @NonNull String phoneNumber, long durationSeconds, long timestampMillis) {
            this.callType = callType;
            this.phoneNumber = phoneNumber;
            this.durationSeconds = durationSeconds;
            this.timestampMillis = timestampMillis;
        }
    }
}
