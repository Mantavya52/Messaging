package com.example.messaging;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.PopupWindow;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.messaging.adapter.StarredListAdapter;
import com.example.messaging.data.SmsRepository;
import com.example.messaging.databinding.ActivityStarredBinding;
import com.example.messaging.helper.AppPreferences;
import com.example.messaging.model.MessageItem;
import com.example.messaging.ui.ConfirmDialog;
import com.example.messaging.ui.MenuPopup;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Starred messages hub matching Google Messages style:
 * - Empty state: "Your starred messages will appear here"
 * - Populated state: flat list of starred messages (avatar, sender name, preview, time, star icon)
 * - Tap row -> opens StarredChatActivity for that contact's starred bubbles
 * - Tap star icon -> quickly unstar with Undo
 * - Long-press row -> multi-select with Copy, Delete, and overflow menu (Unstar, Share, Forward)
 */
public class StarredActivity extends BaseActivity {

    private ActivityStarredBinding binding;
    private StarredListAdapter adapter;
    private AppPreferences prefs;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = new AppPreferences(this);
        binding = ActivityStarredBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());


        setupToolbar();
        setupList();
        setupSelectionActions();
        setupBackHandling();
        loadStarredAsync();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadStarredAsync();
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    private void setupToolbar() {
        binding.btnBack.setOnClickListener(v -> finish());
        binding.avatarToolbarContainer.setVisibility(View.GONE);
        binding.tvTitle.setText(R.string.title_starred);
    }

    private void setupList() {
        adapter = new StarredListAdapter(new ArrayList<>(), new StarredListAdapter.OnStarredRowListener() {
            @Override
            public void onRowClick(@NonNull MessageItem item) {
                Intent intent = new Intent(StarredActivity.this, StarredChatActivity.class);
                intent.putExtra(StarredChatActivity.EXTRA_THREAD_ID, item.getThreadId());
                intent.putExtra(StarredChatActivity.EXTRA_ADDRESS, item.getAddress());
                intent.putExtra(StarredChatActivity.EXTRA_SENDER_NAME, item.getSenderName());
                startActivity(intent);
            }

            @Override
            public void onStarClick(@NonNull MessageItem item, int position) {
                long messageId = item.getId();
                prefs.setMessageStarred(messageId, false);
                loadStarredAsync();
                Snackbar.make(binding.getRoot(), R.string.msg_unstarred, Snackbar.LENGTH_LONG)
                        .setAction("Undo", v -> {
                            prefs.setMessageStarred(messageId, true);
                            loadStarredAsync();
                        })
                        .show();
            }

            @Override
            public void onSelectionChanged(int selectedCount) {
                updateSelectionUi(selectedCount);
            }
        });
        binding.rvStarredMessages.setLayoutManager(new LinearLayoutManager(this));
        binding.rvStarredMessages.setAdapter(adapter);
    }

    private void setupSelectionActions() {
        binding.btnCloseSelection.setOnClickListener(v -> adapter.clearSelection());
        binding.btnCopy.setOnClickListener(v -> copySelectedMessages());
        binding.btnDelete.setOnClickListener(v -> confirmDeleteSelectedMessages());
        binding.btnMoreSelection.setOnClickListener(v -> showSelectionMenu());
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

    private void loadStarredAsync() {
        executor.execute(() -> {
            List<MessageItem> loaded = SmsRepository.loadStarredMessages(getApplicationContext());
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                adapter.submitList(loaded);
                boolean isEmpty = loaded.isEmpty();
                binding.tvEmptyState.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
                binding.rvStarredMessages.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
                binding.dividerToolbar.setVisibility(View.GONE);
            });
        });
    }

    private void updateSelectionUi(int selectedCount) {
        boolean inSelection = selectedCount > 0;
        if (inSelection) {
            binding.headerNormal.setVisibility(View.INVISIBLE);
            binding.headerSelection.setVisibility(View.VISIBLE);
            binding.tvSelectedCount.setText(getString(R.string.label_selected_count, selectedCount));
        } else {
            binding.headerSelection.setVisibility(View.GONE);
            binding.headerNormal.setVisibility(View.VISIBLE);
        }
    }

    @NonNull
    private String buildSelectedText(@NonNull List<MessageItem> selected) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < selected.size(); i++) {
            if (i > 0) {
                sb.append('\n');
            }
            sb.append(selected.get(i).getBody());
        }
        return sb.toString();
    }

    private void copySelectedMessages() {
        List<MessageItem> selected = adapter.getSelectedItems();
        if (selected.isEmpty()) {
            return;
        }
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("Starred messages", buildSelectedText(selected)));
        }
        adapter.clearSelection();
        Snackbar.make(binding.getRoot(), R.string.msg_copied, Snackbar.LENGTH_SHORT).show();
    }

    private void confirmDeleteSelectedMessages() {
        List<MessageItem> selected = adapter.getSelectedItems();
        if (selected.isEmpty()) {
            return;
        }
        ConfirmDialog.with(this)
                .title(R.string.dialog_delete_message_title)
                .message(R.string.dialog_delete_message_body)
                .buttons(R.string.action_cancel, R.string.action_delete)
                .onConfirm(optionChecked -> deleteSelectedMessages(selected))
                .show();
    }

    private void deleteSelectedMessages(@NonNull List<MessageItem> selected) {
        Set<String> idsToUnstar = new HashSet<>();
        for (MessageItem item : selected) {
            idsToUnstar.add(String.valueOf(item.getId()));
        }
        adapter.clearSelection();
        executor.execute(() -> {
            for (MessageItem item : selected) {
                SmsRepository.deleteMessage(getApplicationContext(), item.getId());
            }
            prefs.removeStarredMessages(idsToUnstar);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                loadStarredAsync();
                String msg = selected.size() == 1
                        ? getString(R.string.msg_deleted)
                        : getString(R.string.msg_deleted_plural, selected.size());
                Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_SHORT).show();
            });
        });
    }

    private void showSelectionMenu() {
        List<MessageItem> selected = adapter.getSelectedItems();
        if (selected.isEmpty()) {
            return;
        }

        View content = LayoutInflater.from(this).inflate(R.layout.popup_starred_menu, null, false);
        PopupWindow popup = new PopupWindow(
                content,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                true
        );
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setElevation(0f); // card in the layout draws its own rounded shadow

        content.findViewById(R.id.menuUnstar).setOnClickListener(v -> {
            popup.dismiss();
            unstarSelectedMessages(selected);
        });
        content.findViewById(R.id.menuShare).setOnClickListener(v -> {
            popup.dismiss();
            shareSelectedMessages(selected);
        });
        content.findViewById(R.id.menuForward).setOnClickListener(v -> {
            popup.dismiss();
            forwardSelectedMessages(selected);
        });

        MenuPopup.showFitted(popup, binding.btnMoreSelection, false);

        // Apply subtle dim backdrop behind the popup card to match Figma.
        View container = popup.getContentView().getRootView();
        if (container != null && container.getLayoutParams() instanceof WindowManager.LayoutParams) {
            WindowManager.LayoutParams wmParams = (WindowManager.LayoutParams) container.getLayoutParams();
            wmParams.flags |= WindowManager.LayoutParams.FLAG_DIM_BEHIND;
            wmParams.dimAmount = 0.12f;
            WindowManager wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
            if (wm != null) {
                wm.updateViewLayout(container, wmParams);
            }
        }
    }

    private void unstarSelectedMessages(@NonNull List<MessageItem> selected) {
        Set<String> ids = new HashSet<>();
        for (MessageItem item : selected) {
            ids.add(String.valueOf(item.getId()));
        }
        prefs.removeStarredMessages(ids);
        adapter.clearSelection();
        loadStarredAsync();
        String msg = selected.size() == 1
                ? getString(R.string.msg_unstarred)
                : getString(R.string.msg_unstarred_plural, selected.size());
        Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_SHORT).show();
    }

    private void shareSelectedMessages(@NonNull List<MessageItem> selected) {
        String text = buildSelectedText(selected);
        adapter.clearSelection();
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("text/plain");
        shareIntent.putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(shareIntent, getString(R.string.menu_share)));
    }

    private void forwardSelectedMessages(@NonNull List<MessageItem> selected) {
        String text = buildSelectedText(selected);
        adapter.clearSelection();
        Intent forwardIntent = new Intent(this, ChatActivity.class);
        forwardIntent.putExtra(ChatActivity.EXTRA_DRAFT_TEXT, text);
        startActivity(forwardIntent);
    }
}
