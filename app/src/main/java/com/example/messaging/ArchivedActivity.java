package com.example.messaging;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.messaging.adapter.ConversationAdapter;
import com.example.messaging.data.SmsRepository;
import com.example.messaging.databinding.ActivityArchivedBinding;
import com.example.messaging.helper.AppPreferences;
import com.example.messaging.model.ConversationItem;
import com.example.messaging.ui.ConfirmDialog;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Archived conversations screen with empty state and multi-select Unarchive / Delete actions.
 */
public class ArchivedActivity extends BaseActivity {

    private ActivityArchivedBinding binding;
    private ConversationAdapter adapter;
    private AppPreferences prefs;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = new AppPreferences(this);
        binding = ActivityArchivedBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());


        setupToolbar();
        setupList();
        setupSelectionControls();
        setupBackHandling();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadArchivedAsync();
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    private void setupToolbar() {
        binding.btnBack.setOnClickListener(v -> finish());
    }

    private void setupList() {
        adapter = new ConversationAdapter(new ArrayList<>(), new ConversationAdapter.OnConversationActionListener() {
            @Override
            public void onConversationClick(@NonNull ConversationItem item) {
                Intent chatIntent = new Intent(ArchivedActivity.this, ChatActivity.class);
                chatIntent.putExtra(ChatActivity.EXTRA_THREAD_ID, item.getId());
                chatIntent.putExtra(ChatActivity.EXTRA_ADDRESS, item.getAddress());
                chatIntent.putExtra(ChatActivity.EXTRA_SENDER_NAME, item.getSenderName());
                startActivity(chatIntent);
            }

            @Override
            public void onCopyOtpClick(@NonNull ConversationItem item, @NonNull String otpCode) {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("OTP", otpCode));
                }
                Snackbar.make(binding.getRoot(), "Copied " + otpCode, Snackbar.LENGTH_SHORT).show();
            }

            @Override
            public void onSelectionChanged(int selectedCount) {
                updateSelectionUi(selectedCount);
            }
        });

        binding.rvArchived.setLayoutManager(new LinearLayoutManager(this));
        binding.rvArchived.setAdapter(adapter);
    }

    private void setupSelectionControls() {
        binding.btnCloseSelection.setOnClickListener(v -> adapter.clearSelection());
        binding.btnSelectAll.setOnClickListener(v -> adapter.toggleSelectAll());

        binding.btnBarUnarchive.setOnClickListener(v -> {
            List<ConversationItem> selected = adapter.getSelectedItems();
            if (selected.isEmpty()) {
                return;
            }
            ConfirmDialog.with(this)
                    .title(R.string.dialog_unarchive_title)
                    .message(R.string.dialog_unarchive_message)
                    .buttons(R.string.action_cancel, R.string.action_unarchive)
                    .onConfirm(optionChecked -> unarchiveConversations(selected))
                    .show();
        });

        binding.btnBarDelete.setOnClickListener(v -> {
            List<ConversationItem> selected = adapter.getSelectedItems();
            if (selected.isEmpty()) {
                return;
            }
            ConfirmDialog.with(this)
                    .title(R.string.dialog_bin_title)
                    .message(R.string.dialog_bin_message)
                    .option(R.string.dialog_bin_option, false)
                    .buttons(R.string.action_cancel, R.string.action_delete)
                    .onConfirm(permanent -> deleteConversations(selected, permanent))
                    .show();
        });
    }

    private void setupBackHandling() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (adapter != null && adapter.isSelectionMode()) {
                    adapter.clearSelection();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    private void loadArchivedAsync() {
        executor.execute(() -> {
            List<ConversationItem> loaded = SmsRepository.loadArchivedConversations(getApplicationContext());
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                adapter.submitList(loaded);
                updateEmptyState(loaded.isEmpty());
                if (adapter.isSelectionMode()) {
                    adapter.clearSelection();
                }
            });
        });
    }

    private void updateEmptyState(boolean isEmpty) {
        binding.tvEmptyState.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        binding.rvArchived.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
    }

    private void updateSelectionUi(int selectedCount) {
        boolean inSelection = adapter.isSelectionMode();
        if (inSelection) {
            binding.headerArchived.setVisibility(View.INVISIBLE);
            binding.headerSelection.setVisibility(View.VISIBLE);
            binding.selectionBar.setVisibility(View.VISIBLE);
            binding.tvSelectedCount.setText(getString(R.string.label_selected_count, selectedCount));
            binding.btnSelectAll.setImageResource(
                    adapter.isAllSelected() ? R.drawable.ic_radio_selected : R.drawable.ic_radio_unselected
            );
        } else {
            binding.headerSelection.setVisibility(View.GONE);
            binding.headerArchived.setVisibility(View.VISIBLE);
            binding.selectionBar.setVisibility(View.GONE);
        }
    }

    private void unarchiveConversations(@NonNull List<ConversationItem> items) {
        List<String> ids = new ArrayList<>(items.size());
        for (ConversationItem item : items) {
            ids.add(item.getId());
            prefs.setThreadArchived(item.getId(), false);
        }
        adapter.clearSelection();
        loadArchivedAsync();

        String msg = items.size() == 1 ? "Conversation unarchived" : items.size() + " conversations unarchived";
        Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_LONG)
                .setAction("Undo", v -> {
                    for (String id : ids) {
                        prefs.setThreadArchived(id, true);
                    }
                    loadArchivedAsync();
                })
                .show();
    }

    private void deleteConversations(@NonNull List<ConversationItem> items, boolean permanent) {
        List<String> ids = new ArrayList<>(items.size());
        for (ConversationItem item : items) {
            ids.add(item.getId());
        }
        adapter.clearSelection();
        if (!permanent) {
            for (String id : ids) {
                prefs.setThreadArchived(id, false);
                prefs.setThreadInRecycleBin(id, true);
            }
            loadArchivedAsync();
            String msg = ids.size() == 1
                    ? getString(R.string.msg_moved_to_bin)
                    : getString(R.string.msg_moved_to_bin_plural, ids.size());
            Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_SHORT).show();
            return;
        }
        executor.execute(() -> {
            for (String id : ids) {
                prefs.setThreadArchived(id, false);
                SmsRepository.deleteThread(getApplicationContext(), id);
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                loadArchivedAsync();
                String msg = ids.size() == 1 ? "Conversation deleted" : ids.size() + " conversations deleted";
                Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_SHORT).show();
            });
        });
    }
}
