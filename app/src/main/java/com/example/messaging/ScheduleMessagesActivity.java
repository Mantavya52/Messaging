package com.example.messaging;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Telephony;
import android.telephony.SmsManager;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.messaging.adapter.ScheduledMessageAdapter;
import com.example.messaging.data.ScheduledMessageStore;
import com.example.messaging.data.SmsRepository;
import com.example.messaging.databinding.ActivityScheduleMessagesBinding;
import com.example.messaging.helper.ScheduleSmsScheduler;
import com.example.messaging.model.ScheduledMessage;
import com.example.messaging.ui.MenuPopup;
import com.example.messaging.ui.ScheduledMessageUiHelper;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Displays all scheduled SMS messages with an empty state and "+" button to compose a new one.
 */
public class ScheduleMessagesActivity extends BaseActivity {

    private ActivityScheduleMessagesBinding binding;
    private ScheduledMessageAdapter adapter;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private final BroadcastReceiver scheduledUpdatedReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent != null && ScheduleSmsScheduler.ACTION_SCHEDULED_UPDATED.equals(intent.getAction())) {
                loadScheduledMessages();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivityScheduleMessagesBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());


        binding.btnBack.setOnClickListener(v -> finish());
        binding.fabAddSchedule.setOnClickListener(v ->
                startActivity(new Intent(ScheduleMessagesActivity.this, ChatActivity.class))
        );

        setupList();
        registerUpdatedReceiver();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadScheduledMessages();
    }

    @Override
    protected void onDestroy() {
        try {
            unregisterReceiver(scheduledUpdatedReceiver);
        } catch (IllegalArgumentException ignored) {
            // Already unregistered.
        }
        executor.shutdownNow();
        super.onDestroy();
    }

    private void registerUpdatedReceiver() {
        IntentFilter filter = new IntentFilter(ScheduleSmsScheduler.ACTION_SCHEDULED_UPDATED);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(scheduledUpdatedReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(scheduledUpdatedReceiver, filter);
        }
    }

    private void setupList() {
        adapter = new ScheduledMessageAdapter(new ArrayList<>(), new ScheduledMessageAdapter.OnScheduledActionListener() {
            @Override
            public void onItemClick(@NonNull ScheduledMessage message) {
                Intent chatIntent = new Intent(ScheduleMessagesActivity.this, ChatActivity.class);
                chatIntent.putExtra(ChatActivity.EXTRA_THREAD_ID, message.getThreadId());
                chatIntent.putExtra(ChatActivity.EXTRA_ADDRESS, message.getAddress());
                chatIntent.putExtra(ChatActivity.EXTRA_SENDER_NAME, message.getSenderName());
                startActivity(chatIntent);
            }

            @Override
            public void onClockClick(@NonNull ScheduledMessage message, @NonNull View anchor) {
                showScheduledPopup(message, anchor);
            }
        });

        binding.rvScheduledMessages.setLayoutManager(new LinearLayoutManager(this));
        binding.rvScheduledMessages.setAdapter(adapter);
    }

    private void loadScheduledMessages() {
        List<ScheduledMessage> list = ScheduledMessageStore.getAll(this);
        adapter.submitList(list);
        boolean isEmpty = list.isEmpty();
        binding.tvEmptyState.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        binding.rvScheduledMessages.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
    }

    private void showScheduledPopup(@NonNull ScheduledMessage initial, @NonNull View anchor) {
        long scheduledId = initial.getId();
        MenuPopup.showBesideAnchor(anchor, R.layout.popup_scheduled_message, itemId -> {
            ScheduledMessage scheduled = ScheduledMessageStore.getById(this, scheduledId);
            if (scheduled == null) {
                loadScheduledMessages();
                return;
            }
            if (itemId == R.id.menuSendNow) {
                sendNow(scheduled);
            } else if (itemId == R.id.menuCopy) {
                ScheduledMessageUiHelper.copyToClipboard(this, scheduled.getBody(), binding.getRoot());
            } else if (itemId == R.id.menuEdit) {
                ScheduledMessageUiHelper.showEditDialog(
                        this,
                        scheduled,
                        binding.getRoot(),
                        (newBody, newTimeMillis) -> {
                            ScheduledMessage updated = new ScheduledMessage(
                                    scheduled.getId(),
                                    scheduled.getThreadId(),
                                    scheduled.getAddress(),
                                    scheduled.getSenderName(),
                                    newBody,
                                    newTimeMillis
                            );
                            ScheduledMessageStore.upsert(this, updated);
                            ScheduleSmsScheduler.schedule(this, updated);
                            Snackbar.make(binding.getRoot(), R.string.msg_scheduled_updated, Snackbar.LENGTH_SHORT).show();
                            loadScheduledMessages();
                        }
                );
            } else if (itemId == R.id.menuDelete) {
                ScheduleSmsScheduler.cancel(this, scheduledId);
                ScheduledMessageStore.delete(this, scheduledId);
                Snackbar.make(binding.getRoot(), R.string.msg_scheduled_deleted, Snackbar.LENGTH_SHORT).show();
                loadScheduledMessages();
            }
        });
    }

    private void sendNow(@NonNull ScheduledMessage scheduled) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            Snackbar.make(binding.getRoot(), "SMS permission is required to send messages.", Snackbar.LENGTH_SHORT).show();
            return;
        }
        ScheduleSmsScheduler.cancel(this, scheduled.getId());
        ScheduledMessageStore.delete(this, scheduled.getId());
        loadScheduledMessages();

        executor.execute(() -> {
            long insertedId = SmsRepository.insertOutgoingSms(
                    getApplicationContext(),
                    scheduled.getAddress(),
                    scheduled.getBody(),
                    Telephony.Sms.MESSAGE_TYPE_OUTBOX
            );
            try {
                SmsManager smsManager = getSystemService(SmsManager.class);
                if (smsManager != null) {
                    ArrayList<String> parts = smsManager.divideMessage(scheduled.getBody());
                    if (parts.size() > 1) {
                        smsManager.sendMultipartTextMessage(scheduled.getAddress(), null, parts, null, null);
                    } else {
                        smsManager.sendTextMessage(scheduled.getAddress(), null, scheduled.getBody(), null, null);
                    }
                    if (insertedId > 0) {
                        SmsRepository.updateSmsType(getApplicationContext(), insertedId, Telephony.Sms.MESSAGE_TYPE_SENT);
                    }
                }
            } catch (SecurityException | IllegalArgumentException e) {
                if (insertedId > 0) {
                    SmsRepository.updateSmsType(getApplicationContext(), insertedId, Telephony.Sms.MESSAGE_TYPE_FAILED);
                }
            }
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    Snackbar.make(binding.getRoot(), "Message sent", Snackbar.LENGTH_SHORT).show();
                }
            });
        });
    }
}
