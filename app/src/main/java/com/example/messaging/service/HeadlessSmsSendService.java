package com.example.messaging.service;

import android.app.Service;
import android.content.Intent;
import android.net.Uri;
import android.os.IBinder;
import android.telephony.SmsManager;
import android.text.TextUtils;

import androidx.annotation.Nullable;

/**
 * Required Service for Default SMS App role (RESPOND_VIA_MESSAGE).
 */
public class HeadlessSmsSendService extends Service {

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && Intent.ACTION_SENDTO.equals(intent.getAction())) {
            // Handled via RESPOND_VIA_MESSAGE below when launched from dialer.
        } else if (intent != null && "android.intent.action.RESPOND_VIA_MESSAGE".equals(intent.getAction())) {
            Uri uri = intent.getData();
            String message = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (uri != null && !TextUtils.isEmpty(message)) {
                String recipient = uri.getSchemeSpecificPart();
                if (!TextUtils.isEmpty(recipient)) {
                    try {
                        SmsManager smsManager = getSystemService(SmsManager.class);
                        if (smsManager != null) {
                            smsManager.sendTextMessage(recipient, null, message, null, null);
                        }
                    } catch (SecurityException | IllegalArgumentException ignored) {
                        // Missing SEND_SMS permission or invalid recipient.
                    }
                }
            }
        }
        stopSelf(startId);
        return START_NOT_STICKY;
    }
}
