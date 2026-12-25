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
import com.example.messaging.databinding.ActivityRecycleBinBinding;
import com.example.messaging.helper.AppPreferences;
import com.example.messaging.model.ConversationItem;
import com.example.messaging.ui.ConfirmDialog;
import com.example.messaging.ui.MenuPopup;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Recycle bin screen matching the Figma layout:
 * empty state, deleted conversation list, overflow "Empty" menu,
 * and multi-select Restore / Delete actions.
 */
public class RecycleBinActivity extends BaseActivity {

    private ActivityRecycleBinBinding binding;
    private ConversationAdapter adapter;
    private AppPreferences prefs;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final List<ConversationItem> currentItems = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = new AppPreferences(this);
        binding = ActivityRecycleBinBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());


        setupToolbar();
        setupList();
        setupSelectionControls();
        setupBackHandling();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadBinAsync();
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    private void setupToolbar() {
        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnMore.setOnClickListener(v -> showOverflowMenu());
    }

    private void showOverflowMenu() {
        MenuPopup.show(binding.btnMore, R.layout.popup_recycle_bin_menu, false, itemId -> {
            if (itemId == R.id.menuEmpty) {
                if (currentItems.isEmpty()) {
                    return;
                }
                ConfirmDialog.with(this)
                        .title(R.string.dialog_empty_bin_title)
                        .message(R.string.dialog_empty_bin_message)
                        .buttons(R.string.action_cancel, R.string.action_empty)
                        .onConfirm(optionChecked -> emptyRecycleBin())
                        .show();
            }
        });
    }

    private void setupList() {
        adapter = new ConversationAdapter(new ArrayList<>(), new ConversationAdapter.OnConversationActionListener() {
            @Override
            public void onConversationClick(@NonNull ConversationItem item) {
                Intent intent = new Intent(RecycleBinActivity.this, RecycleBinChatActivity.class);
                intent.putExtra(RecycleBinChatActivity.EXTRA_THREAD_ID, item.getId());
                intent.putExtra(RecycleBinChatActivity.EXTRA_ADDRESS, item.getAddress());
                intent.putExtra(RecycleBinChatActivity.EXTRA_SENDER_NAME, item.getSenderName());
                intent.putExtra(RecycleBinChatActivity.EXTRA_AVATAR_INITIAL, item.getAvatarInitial());
                startActivity(intent);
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

        binding.rvRecycleBin.setLayoutManager(new LinearLayoutManager(this));
        binding.rvRecycleBin.setAdapter(adapter);
    }

    private void setupSelectionControls() {
        binding.btnCloseSelection.setOnClickListener(v -> adapter.clearSelection());
        binding.btnSelectAll.setOnClickListener(v -> adapter.toggleSelectAll());

        binding.btnBarRestore.setOnClickListener(v -> {
            List<ConversationItem> selected = adapter.getSelectedItems();
            if (selected.isEmpty()) {
                return;
            }
            ConfirmDialog.with(this)
                    .title(R.string.dialog_restore_conversation_title)
                    .message(R.string.dialog_restore_conversation_message)
                    .buttons(R.string.action_cancel, R.string.action_restore)
                    .onConfirm(optionChecked -> restoreConversations(selected))
                    .show();
        });

        binding.btnBarDelete.setOnClickListener(v -> {
            List<ConversationItem> selected = adapter.getSelectedItems();
            if (selected.isEmpty()) {
                return;
            }
            ConfirmDialog.with(this)
                    .title(R.string.dialog_delete_conversation_title)
                    .message(R.string.dialog_delete_conversation_message)
                    .buttons(R.string.action_cancel, R.string.action_delete)
                    .onConfirm(optionChecked -> permanentlyDeleteConversations(selected))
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

    private void loadBinAsync() {
        executor.execute(() -> {
            List<ConversationItem> loaded = SmsRepository.loadRecycleBinConversations(getApplicationContext());
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                currentItems.clear();
                currentItems.addAll(loaded);
                adapter.submitList(new ArrayList<>(loaded));
                updateEmptyState(loaded.isEmpty());
                if (adapter.isSelectionMode()) {
                    adapter.clearSelection();
                }
            });
        });
    }

    private void updateEmptyState(boolean isEmpty) {
        binding.tvEmptyState.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        binding.rvRecycleBin.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
    }

    private void updateSelectionUi(int selectedCount) {
        boolean inSelection = adapter.isSelectionMode();
        if (inSelection) {
            binding.headerRecycleBin.setVisibility(View.INVISIBLE);
            binding.headerSelection.setVisibility(View.VISIBLE);
            binding.selectionBar.setVisibility(View.VISIBLE);
            binding.tvSelectedCount.setText(getString(R.string.label_selected_count, selectedCount));
            binding.btnSelectAll.setImageResource(
                    adapter.isAllSelected() ? R.drawable.ic_radio_selected : R.drawable.ic_radio_unselected
            );
        } else {
            binding.headerSelection.setVisibility(View.GONE);
            binding.headerRecycleBin.setVisibility(View.VISIBLE);
            binding.selectionBar.setVisibility(View.GONE);
        }
    }

    private void restoreConversations(@NonNull List<ConversationItem> items) {
        for (ConversationItem item : items) {
            prefs.setThreadInRecycleBin(item.getId(), false);
        }
        adapter.clearSelection();
        loadBinAsync();
        String msg = items.size() == 1
                ? getString(R.string.msg_restored_from_bin)
                : getString(R.string.msg_restored_from_bin_plural, items.size());
        Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_SHORT).show();
    }

    private void permanentlyDeleteConversations(@NonNull List<ConversationItem> items) {
        List<String> ids = new ArrayList<>(items.size());
        for (ConversationItem item : items) {
            ids.add(item.getId());
        }
        adapter.clearSelection();
        executor.execute(() -> {
            for (String id : ids) {
                prefs.setThreadInRecycleBin(id, false);
                SmsRepository.deleteThread(getApplicationContext(), id);
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                loadBinAsync();
                String msg = ids.size() == 1
                        ? getString(R.string.msg_permanently_deleted)
                        : getString(R.string.msg_permanently_deleted_plural, ids.size());
                Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_SHORT).show();
            });
        });
    }

    private void emptyRecycleBin() {
        Set<String> binIds = prefs.getRecycleBinThreadIds();
        adapter.clearSelection();
        executor.execute(() -> {
            for (String id : binIds) {
                SmsRepository.deleteThread(getApplicationContext(), id);
            }
            prefs.clearRecycleBinThreadIds();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                loadBinAsync();
                Snackbar.make(binding.getRoot(), R.string.msg_bin_emptied, Snackbar.LENGTH_SHORT).show();
            });
        });
    }
}
