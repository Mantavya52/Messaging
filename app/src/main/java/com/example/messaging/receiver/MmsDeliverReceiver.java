package com.example.messaging.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Required BroadcastReceiver for Default SMS App role (MMS / WAP_PUSH_DELIVER).
 */
public class MmsDeliverReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        // Placeholder for future MMS PDU handling.
    }
}
