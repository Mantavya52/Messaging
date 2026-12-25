package com.example.messaging.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.telephony.TelephonyManager;

import androidx.annotation.NonNull;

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
    private static final String KEY_OFFHOOK_START = "offhook_start";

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

            statePrefs.edit()
                    .putString(KEY_LAST_STATE, stateStr)
                    .putBoolean(KEY_WAS_RINGING, false)
                    .putLong(KEY_OFFHOOK_START, 0L)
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
                            prevWasRinging,
                            wasRinging,
                            offhookStart,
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
            boolean prevWasRinging,
            boolean wasRinging,
            long offhookStart,
            long endedAt
    ) {
        // Call type and duration come from phone state only.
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

        if (!AfterCallHelper.isCallTypeEnabled(appPrefs, callType)) {
            return;
        }

        // Number is not available without READ_CALL_LOG; an empty number shows as "Unknown".
        AfterCallHelper.showAfterCall(
                context,
                callType,
                "",
                durationSeconds,
                endedAt
        );
    }
}
