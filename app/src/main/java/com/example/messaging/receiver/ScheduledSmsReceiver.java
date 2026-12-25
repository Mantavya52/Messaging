package com.example.messaging.receiver;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.provider.Telephony;
import android.telephony.SmsManager;
import android.text.TextUtils;

import androidx.core.content.ContextCompat;

import com.example.messaging.data.ScheduledMessageStore;
import com.example.messaging.data.SmsRepository;
import com.example.messaging.helper.ScheduleSmsScheduler;
import com.example.messaging.model.ScheduledMessage;

import java.util.ArrayList;

/**
 * Triggered by AlarmManager when a scheduled SMS is due to be sent.
 */
public class ScheduledSmsReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ScheduleSmsScheduler.ACTION_SEND_SCHEDULED_SMS.equals(intent.getAction())) {
            return;
        }
        long scheduledId = intent.getLongExtra(ScheduleSmsScheduler.EXTRA_SCHEDULED_ID, -1L);
        if (scheduledId <= 0) {
            return;
        }

        ScheduledMessage message = ScheduledMessageStore.getById(context, scheduledId);
        if (message == null) {
            return;
        }

        // Remove before sending to avoid duplicate sends.
        ScheduledMessageStore.delete(context, scheduledId);

        String address = message.getAddress();
        String body = message.getBody();
        if (TextUtils.isEmpty(address) || TextUtils.isEmpty(body)) {
            ScheduleSmsScheduler.notifyUpdated(context);
            return;
        }

        boolean hasPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS)
                == PackageManager.PERMISSION_GRANTED;

        long insertedId = SmsRepository.insertOutgoingSms(
                context,
                address,
                body,
                hasPermission ? Telephony.Sms.MESSAGE_TYPE_OUTBOX : Telephony.Sms.MESSAGE_TYPE_FAILED
        );

        if (hasPermission) {
            try {
                SmsManager smsManager = context.getSystemService(SmsManager.class);
                if (smsManager != null) {
                    ArrayList<String> parts = smsManager.divideMessage(body);
                    if (parts.size() > 1) {
                        smsManager.sendMultipartTextMessage(address, null, parts, null, null);
                    } else {
                        smsManager.sendTextMessage(address, null, body, null, null);
                    }
                    if (insertedId > 0) {
                        SmsRepository.updateSmsType(context, insertedId, Telephony.Sms.MESSAGE_TYPE_SENT);
                    }
                } else if (insertedId > 0) {
                    SmsRepository.updateSmsType(context, insertedId, Telephony.Sms.MESSAGE_TYPE_FAILED);
                }
            } catch (SecurityException | IllegalArgumentException e) {
                if (insertedId > 0) {
                    SmsRepository.updateSmsType(context, insertedId, Telephony.Sms.MESSAGE_TYPE_FAILED);
                }
            }
        }

        ScheduleSmsScheduler.notifyUpdated(context);
    }
}
