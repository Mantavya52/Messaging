package com.example.messaging.ui;

import android.content.Context;
import android.content.Intent;

import androidx.annotation.NonNull;

import com.example.messaging.ChatActivity;
import com.example.messaging.R;
import com.example.messaging.model.MessageItem;

import java.util.List;

/**
 * Shared copy/share/forward helpers for screens that select messages.
 */
public final class MessageShareHelper {

    private MessageShareHelper() {
    }

    /** Joins the selected message bodies, one per line. */
    @NonNull
    public static String buildSelectedText(@NonNull List<MessageItem> selected) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < selected.size(); i++) {
            if (i > 0) {
                sb.append('\n');
            }
            sb.append(selected.get(i).getBody());
        }
        return sb.toString();
    }

    /** Opens the system share sheet with plain text. */
    public static void share(@NonNull Context context, @NonNull String text) {
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(Intent.EXTRA_TEXT, text);
        context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.menu_share)));
    }

    /** Opens a new chat with the text prefilled as a draft. */
    public static void forward(@NonNull Context context, @NonNull String text) {
        Intent forwardIntent = new Intent(context, ChatActivity.class);
        forwardIntent.putExtra(ChatActivity.EXTRA_DRAFT_TEXT, text);
        context.startActivity(forwardIntent);
    }
}
