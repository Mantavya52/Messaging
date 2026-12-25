package com.example.messaging;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.messaging.adapter.ChatAdapter;
import com.example.messaging.data.SmsRepository;
import com.example.messaging.databinding.ActivityRecycleBinChatBinding;
import com.example.messaging.helper.AppPreferences;
import com.example.messaging.model.MessageItem;
import com.example.messaging.ui.ConfirmDialog;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Read-only conversation preview inside Recycle bin with bottom Restore and Delete actions.
 */
public class RecycleBinChatActivity extends BaseActivity {

    public static final String EXTRA_THREAD_ID = "extra_thread_id";
    public static final String EXTRA_ADDRESS = "extra_address";
    public static final String EXTRA_SENDER_NAME = "extra_sender_name";
    public static final String EXTRA_AVATAR_INITIAL = "extra_avatar_initial";

    private ActivityRecycleBinChatBinding binding;
    private ChatAdapter adapter;
    private AppPreferences prefs;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private String threadId = "";
    private String address = "";
    private String senderName = "";
    private String avatarInitial = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = new AppPreferences(this);
        binding = ActivityRecycleBinChatBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());


        threadId = safeExtra(EXTRA_THREAD_ID);
        address = safeExtra(EXTRA_ADDRESS);
        senderName = safeExtra(EXTRA_SENDER_NAME);
        avatarInitial = safeExtra(EXTRA_AVATAR_INITIAL);

        setupToolbar();
        setupList();
        setupActions();
        loadMessagesAsync();
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    private String safeExtra(String key) {
        String val = getIntent().getStringExtra(key);
        return val != null ? val : "";
    }

    private void setupToolbar() {
        binding.btnBack.setOnClickListener(v -> finish());
        String displayName = !TextUtils.isEmpty(senderName) ? senderName : address;
        binding.tvToolbarName.setText(displayName);

        if (!TextUtils.isEmpty(avatarInitial)) {
            binding.ivToolbarAvatar.setVisibility(View.GONE);
            binding.tvToolbarAvatarInitial.setVisibility(View.VISIBLE);
            binding.tvToolbarAvatarInitial.setText(avatarInitial);
        } else {
            binding.tvToolbarAvatarInitial.setVisibility(View.GONE);
            binding.ivToolbarAvatar.setVisibility(View.VISIBLE);
            binding.ivToolbarAvatar.setImageResource(R.drawable.ic_avatar_placeholder);
        }
    }

    private void setupList() {
        adapter = new ChatAdapter(new ArrayList<>(), new ChatAdapter.OnMessageActionListener() {
            @Override
            public void onRetryClick(@NonNull MessageItem message, int position) {
                // Read-only preview inside Recycle bin.
            }

            @Override
            public void onMessageLongClick(@NonNull MessageItem message, int position) {
                // Read-only preview inside Recycle bin.
            }

            @Override
            public void onScheduleClockClick(@NonNull MessageItem message, @NonNull View anchor, int position) {
                // Read-only preview inside Recycle bin.
            }
        });

        LinearLayoutManager lm = new LinearLayoutManager(this);
        lm.setStackFromEnd(true);
        binding.rvMessages.setLayoutManager(lm);
        binding.rvMessages.setAdapter(adapter);
    }

    private void setupActions() {
        binding.btnRestore.setOnClickListener(v -> ConfirmDialog.with(this)
                .title(R.string.dialog_restore_conversation_title)
                .message(R.string.dialog_restore_conversation_message)
                .buttons(R.string.action_cancel, R.string.action_restore)
                .onConfirm(optionChecked -> {
                    if (!TextUtils.isEmpty(threadId)) {
                        prefs.setThreadInRecycleBin(threadId, false);
                    }
                    finish();
                })
                .show());

        binding.btnDelete.setOnClickListener(v -> ConfirmDialog.with(this)
                .title(R.string.dialog_delete_conversation_title)
                .message(R.string.dialog_delete_conversation_message)
                .buttons(R.string.action_cancel, R.string.action_delete)
                .onConfirm(optionChecked -> permanentlyDeleteAndClose())
                .show());
    }

    private void permanentlyDeleteAndClose() {
        if (TextUtils.isEmpty(threadId)) {
            finish();
            return;
        }
        executor.execute(() -> {
            prefs.setThreadInRecycleBin(threadId, false);
            SmsRepository.deleteThread(getApplicationContext(), threadId);
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    finish();
                }
            });
        });
    }

    private void loadMessagesAsync() {
        if (TextUtils.isEmpty(threadId)) {
            return;
        }
        executor.execute(() -> {
            List<MessageItem> loaded = SmsRepository.loadMessages(getApplicationContext(), threadId);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                adapter.submitList(loaded);
                if (!loaded.isEmpty()) {
                    binding.rvMessages.scrollToPosition(loaded.size() - 1);
                }
            });
        });
    }
}
