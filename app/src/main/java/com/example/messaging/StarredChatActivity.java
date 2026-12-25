package com.example.messaging;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.PopupWindow;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.messaging.adapter.StarredAdapter;
import com.example.messaging.data.SmsRepository;
import com.example.messaging.databinding.ActivityStarredChatBinding;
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
 * Per-conversation starred message bubble view matching the Figma screenshots
 * (header with contact avatar/name, date chips, star icon, SIM badge, multi-select
 * Copy/Delete, and overflow menu with Unstar/Share/Forward).
 */
public class StarredChatActivity extends BaseActivity {

    public static final String EXTRA_THREAD_ID = "extra_thread_id";
    public static final String EXTRA_ADDRESS = "extra_address";
    public static final String EXTRA_SENDER_NAME = "extra_sender_name";

    private ActivityStarredChatBinding binding;
    private StarredAdapter adapter;
    private AppPreferences prefs;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private String threadId = "";
    private String address = "";
    private String senderName = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = new AppPreferences(this);
        binding = ActivityStarredChatBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());


        threadId = safeExtra(EXTRA_THREAD_ID);
        address = safeExtra(EXTRA_ADDRESS);
        senderName = safeExtra(EXTRA_SENDER_NAME);

        setupToolbar();
        setupList();
        setupSelectionActions();
        setupBackHandling();
        loadStarredForThreadAsync();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadStarredForThreadAsync();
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
        if (TextUtils.isEmpty(displayName)) {
            displayName = getString(R.string.title_starred);
        }
        binding.tvTitle.setText(displayName);

        if (!displayName.equals(address) && !displayName.isEmpty() && Character.isLetter(displayName.charAt(0))) {
            binding.ivToolbarAvatar.setVisibility(View.GONE);
            binding.tvToolbarAvatarInitial.setVisibility(View.VISIBLE);
            binding.tvToolbarAvatarInitial.setText(String.valueOf(Character.toUpperCase(displayName.charAt(0))));
        } else {
            binding.tvToolbarAvatarInitial.setVisibility(View.GONE);
            binding.ivToolbarAvatar.setVisibility(View.VISIBLE);
            binding.ivToolbarAvatar.setImageResource(R.drawable.ic_avatar_placeholder);
        }
    }

    private void setupList() {
        adapter = new StarredAdapter(new ArrayList<>(), this::updateSelectionUi);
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

    private void loadStarredForThreadAsync() {
        if (TextUtils.isEmpty(threadId)) {
            finish();
            return;
        }
        executor.execute(() -> {
            List<MessageItem> loaded = SmsRepository.loadStarredMessagesForThread(
                    getApplicationContext(), threadId);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (loaded.isEmpty()) {
                    finish();
                    return;
                }
                adapter.submitList(loaded);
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
                loadStarredForThreadAsync();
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
        loadStarredForThreadAsync();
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
