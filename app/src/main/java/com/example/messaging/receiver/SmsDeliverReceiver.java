package com.example.messaging.receiver;

import android.content.BroadcastReceiver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;

/**
 * Required BroadcastReceiver for Default SMS App role.
 * Receives SMS_DELIVER intents and persists incoming messages into the SMS Inbox.
 */
public class SmsDeliverReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Telephony.Sms.Intents.SMS_DELIVER_ACTION.equals(intent.getAction())) {
            return;
        }

        SmsMessage[] messages = Telephony.Sms.Intents.getMessagesFromIntent(intent);
        if (messages == null || messages.length == 0) {
            return;
        }

        String sender = messages[0].getDisplayOriginatingAddress();
        long timestamp = messages[0].getTimestampMillis();
        StringBuilder bodyBuilder = new StringBuilder();
        for (SmsMessage sms : messages) {
            if (sms != null && sms.getMessageBody() != null) {
                bodyBuilder.append(sms.getMessageBody());
            }
        }

        ContentValues values = new ContentValues();
        values.put(Telephony.Sms.ADDRESS, sender);
        values.put(Telephony.Sms.BODY, bodyBuilder.toString());
        values.put(Telephony.Sms.DATE, timestamp > 0 ? timestamp : System.currentTimeMillis());
        values.put(Telephony.Sms.READ, 0);
        values.put(Telephony.Sms.SEEN, 0);

        try {
            context.getContentResolver().insert(Telephony.Sms.Inbox.CONTENT_URI, values);
        } catch (SecurityException ignored) {
            // Ignored if app lost default SMS role mid-delivery.
        }
    }
}
