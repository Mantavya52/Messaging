package com.example.messaging;

import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.messaging.databinding.ActivityAfterCallBinding;
import com.example.messaging.helper.AfterCallHelper;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Full-screen after-call summary screen displaying call details and quick actions.
 */
public class AfterCallActivity extends BaseActivity {

    public static final String EXTRA_CALL_TYPE = "extra_call_type";
    public static final String EXTRA_PHONE_NUMBER = "extra_phone_number";
    public static final String EXTRA_DURATION_SECONDS = "extra_duration_seconds";
    public static final String EXTRA_TIMESTAMP = "extra_timestamp";

    private ActivityAfterCallBinding binding;
    private String phoneNumber = "";
    private String displayName = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                            | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            );
        }

        binding = ActivityAfterCallBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        AfterCallHelper.cancelNotification(this);

        binding.btnClose.setOnClickListener(v -> finish());
        bindIntent(getIntent());
    }

    @Override
    protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        AfterCallHelper.cancelNotification(this);
        bindIntent(intent);
    }

    private void bindIntent(@Nullable Intent intent) {
        if (intent == null) {
            finish();
            return;
        }

        int callType = intent.getIntExtra(EXTRA_CALL_TYPE, AfterCallHelper.CALL_TYPE_COMPLETE);
        String rawNumber = intent.getStringExtra(EXTRA_PHONE_NUMBER);
        phoneNumber = rawNumber != null ? rawNumber.trim() : "";
        long durationSeconds = intent.getLongExtra(EXTRA_DURATION_SECONDS, 0L);
        long timestamp = intent.getLongExtra(EXTRA_TIMESTAMP, System.currentTimeMillis());

        int iconRes;
        if (callType == AfterCallHelper.CALL_TYPE_MISSED) {
            iconRes = R.drawable.ic_after_call_missed;
        } else if (callType == AfterCallHelper.CALL_TYPE_NO_ANSWER) {
            iconRes = R.drawable.ic_after_call_no_answer;
        } else {
            iconRes = R.drawable.ic_after_call_complete;
        }
        binding.ivCallTypeIcon.setImageResource(iconRes);
        binding.tvCallTypeTitle.setText(AfterCallHelper.getCallTypeTitleRes(callType));

        String contactName = AfterCallHelper.resolveContactName(this, phoneNumber);
        if (contactName != null && !contactName.isEmpty()) {
            displayName = contactName;
            binding.tvDisplayName.setText(contactName);
            binding.tvPhoneNumber.setText(phoneNumber);
            binding.tvPhoneNumber.setVisibility(phoneNumber.isEmpty() ? View.GONE : View.VISIBLE);
            binding.tvAvatarInitial.setText(getInitial(contactName));
        } else if (!phoneNumber.isEmpty()) {
            displayName = phoneNumber;
            binding.tvDisplayName.setText(phoneNumber);
            binding.tvPhoneNumber.setVisibility(View.GONE);
            binding.tvAvatarInitial.setText("#");
        } else {
            displayName = getString(R.string.after_call_unknown_number);
            binding.tvDisplayName.setText(displayName);
            binding.tvPhoneNumber.setVisibility(View.GONE);
            binding.tvAvatarInitial.setText("?");
        }

        SimpleDateFormat timeFormat = new SimpleDateFormat("hh:mm a", Locale.getDefault());
        String timeText = timeFormat.format(new Date(timestamp));
        if (callType == AfterCallHelper.CALL_TYPE_COMPLETE && durationSeconds > 0L) {
            String durationText = getString(
                    R.string.after_call_duration_label,
                    AfterCallHelper.formatDuration(durationSeconds)
            );
            binding.tvCallMeta.setText(timeText + "  •  " + durationText);
        } else {
            binding.tvCallMeta.setText(timeText);
        }

        boolean hasNumber = !phoneNumber.isEmpty();
        binding.btnActionCall.setEnabled(hasNumber);
        binding.btnActionCall.setAlpha(hasNumber ? 1f : 0.45f);
        binding.btnActionMessage.setEnabled(hasNumber);
        binding.btnActionMessage.setAlpha(hasNumber ? 1f : 0.45f);
        binding.sectionQuickMessages.setVisibility(hasNumber ? View.VISIBLE : View.GONE);

        binding.btnActionCall.setOnClickListener(v -> {
            if (phoneNumber.isEmpty()) {
                return;
            }
            Intent dialIntent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phoneNumber));
            startActivity(dialIntent);
            finish();
        });

        binding.btnActionMessage.setOnClickListener(v -> openChat(null));

        binding.quickReply1.setOnClickListener(v -> openChat(getString(R.string.after_call_quick_reply_1)));
        binding.quickReply2.setOnClickListener(v -> openChat(getString(R.string.after_call_quick_reply_2)));
        binding.quickReply3.setOnClickListener(v -> openChat(getString(R.string.after_call_quick_reply_3)));
    }

    private void openChat(@Nullable String draftText) {
        if (phoneNumber.isEmpty()) {
            return;
        }
        Intent chatIntent = new Intent(this, ChatActivity.class);
        chatIntent.putExtra(ChatActivity.EXTRA_ADDRESS, phoneNumber);
        chatIntent.putExtra(ChatActivity.EXTRA_SENDER_NAME, displayName);
        if (draftText != null && !draftText.isEmpty()) {
            chatIntent.putExtra(ChatActivity.EXTRA_DRAFT_TEXT, draftText);
        }
        startActivity(chatIntent);
        finish();
    }

    @NonNull
    private String getInitial(@NonNull String name) {
        String trimmed = name.trim();
        if (trimmed.isEmpty()) {
            return "?";
        }
        return trimmed.substring(0, 1).toUpperCase(Locale.getDefault());
    }
}
