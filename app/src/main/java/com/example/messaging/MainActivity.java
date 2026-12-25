package com.example.messaging;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.messaging.adapter.ConversationAdapter;
import com.example.messaging.data.SmsRepository;
import com.example.messaging.databinding.ActivityMainBinding;
import com.example.messaging.helper.AppPreferences;
import com.example.messaging.model.ConversationItem;
import com.example.messaging.ui.ConfirmDialog;
import com.example.messaging.ui.MenuPopup;
import com.google.android.material.snackbar.BaseTransientBottomBar;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Screen 5: MainActivity - Home conversation list (Figma node 1:1140 - Home_sc).
 */
public class MainActivity extends BaseActivity {

    private ActivityMainBinding binding;
    private ConversationAdapter adapter;
    private AppPreferences prefs;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final List<ConversationItem> allConversations = new ArrayList<>();
    private String currentQuery = "";
    private boolean skipNextResumeLoad = false;

    private final ActivityResultLauncher<String[]> smsPermissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(),
            result -> loadConversationsAsync()
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = new AppPreferences(this);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setupConversationList();
        setupSwipeActions();
        setupControls();
        setupSelectionControls();
        setupBackHandling();
        setupSearch();
        handleSendToIntent(getIntent());
        List<ConversationItem> cached = SmsRepository.getCachedConversations();
        if (cached != null && !cached.isEmpty() && hasReadSmsPermission()) {
            allConversations.addAll(cached);
            applyFilter(currentQuery);
        }
        skipNextResumeLoad = true;
        ensurePermissionsAndLoad();
    }

    private void handleSendToIntent(Intent intent) {
        if (intent == null) {
            return;
        }
        String action = intent.getAction();
        if (!Intent.ACTION_SENDTO.equals(action) && !Intent.ACTION_SEND.equals(action)) {
            return;
        }
        Uri data = intent.getData();
        String address = data != null ? data.getSchemeSpecificPart() : "";
        String draftBody = intent.getStringExtra("sms_body");
        if (TextUtils.isEmpty(draftBody)) {
            draftBody = intent.getStringExtra(Intent.EXTRA_TEXT);
        }
        Intent chatIntent = new Intent(this, ChatActivity.class);
        if (!TextUtils.isEmpty(address)) {
            chatIntent.putExtra(ChatActivity.EXTRA_ADDRESS, address);
        }
        if (!TextUtils.isEmpty(draftBody)) {
            chatIntent.putExtra(ChatActivity.EXTRA_DRAFT_TEXT, draftBody);
        }
        startActivity(chatIntent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (skipNextResumeLoad) {
            skipNextResumeLoad = false;
            return;
        }
        if (hasReadSmsPermission()) {
            loadConversationsAsync();
        }
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    private boolean hasReadSmsPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void ensurePermissionsAndLoad() {
        List<String> needed = new ArrayList<>();
        if (!hasReadSmsPermission()) {
            needed.add(Manifest.permission.READ_SMS);
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.READ_CONTACTS);
        }
        if (needed.isEmpty()) {
            loadConversationsAsync();
        } else {
            smsPermissionLauncher.launch(needed.toArray(new String[0]));
        }
    }

    private void loadConversationsAsync() {
        if (!hasReadSmsPermission()) {
            updateEmptyState(true, "Grant SMS permission to view your conversations.");
            return;
        }
        executor.execute(() -> {
            List<ConversationItem> loaded = SmsRepository.loadConversations(getApplicationContext());
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                allConversations.clear();
                allConversations.addAll(loaded);
                applyFilter(currentQuery);
            });
        });
    }

    private void applyFilter(@NonNull String query) {
        currentQuery = query.trim();
        if (currentQuery.isEmpty()) {
            adapter.submitList(new ArrayList<>(allConversations));
            updateEmptyState(allConversations.isEmpty(), "No conversations yet.");
            return;
        }

        String lower = currentQuery.toLowerCase(Locale.getDefault());
        List<ConversationItem> filtered = new ArrayList<>();
        for (ConversationItem item : allConversations) {
            if (item.getSenderName().toLowerCase(Locale.getDefault()).contains(lower)
                    || item.getPreviewText().toLowerCase(Locale.getDefault()).contains(lower)) {
                filtered.add(item);
            }
        }
        adapter.submitList(filtered);
        updateEmptyState(filtered.isEmpty(), "No matching conversations.");
    }

    private void updateEmptyState(boolean isEmpty, @NonNull String message) {
        binding.tvEmptyState.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        if (isEmpty) {
            binding.tvEmptyState.setText(message);
        }
    }

    private void setupConversationList() {
        adapter = new ConversationAdapter(new ArrayList<>(), new ConversationAdapter.OnConversationActionListener() {
            @Override
            public void onConversationClick(@NonNull ConversationItem item) {
                Intent chatIntent = new Intent(MainActivity.this, ChatActivity.class);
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

        LinearLayoutManager layoutManager = new LinearLayoutManager(this);
        binding.rvConversations.setLayoutManager(layoutManager);
        binding.rvConversations.setAdapter(adapter);

        binding.rvConversations.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (adapter.isSelectionMode()) {
                    binding.btnScrollTop.setVisibility(View.GONE);
                    return;
                }
                int firstVisible = layoutManager.findFirstVisibleItemPosition();
                binding.btnScrollTop.setVisibility(firstVisible > 1 ? View.VISIBLE : View.GONE);
            }
        });
    }

    private void setupSwipeActions() {
        final int deleteColor = ContextCompat.getColor(this, R.color.color_error);
        final int archiveColor = ContextCompat.getColor(this, R.color.color_primary);
        final int whiteColor = ContextCompat.getColor(this, R.color.white);
        final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float density = getResources().getDisplayMetrics().density;
        final int iconSizePx = Math.round(27 * density); // 80px xxhdpi asset / 3 ≈ 26.7dp
        final int iconMarginPx = Math.round(20 * density);

        ItemTouchHelper.SimpleCallback swipeCallback = new ItemTouchHelper.SimpleCallback(
                0,
                ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT
        ) {
            @Override
            public int getSwipeDirs(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
                if (adapter != null && adapter.isSelectionMode()) {
                    return 0;
                }
                int dirs = 0;
                if (!AppPreferences.SWIPE_NONE.equals(prefs.getSwipeRightAction())) {
                    dirs |= ItemTouchHelper.RIGHT;
                }
                if (!AppPreferences.SWIPE_NONE.equals(prefs.getSwipeLeftAction())) {
                    dirs |= ItemTouchHelper.LEFT;
                }
                return dirs;
            }

            @Override
            public boolean onMove(
                    @NonNull RecyclerView recyclerView,
                    @NonNull RecyclerView.ViewHolder viewHolder,
                    @NonNull RecyclerView.ViewHolder target
            ) {
                return false;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
                int position = viewHolder.getBindingAdapterPosition();
                if (position == RecyclerView.NO_POSITION) {
                    return;
                }
                ConversationItem item = adapter.getItemAt(position);
                String action = direction == ItemTouchHelper.RIGHT
                        ? prefs.getSwipeRightAction()
                        : prefs.getSwipeLeftAction();

                if (AppPreferences.SWIPE_NONE.equals(action)) {
                    adapter.notifyItemChanged(position);
                    return;
                }

                if (AppPreferences.SWIPE_MARK_READ.equals(action) || AppPreferences.SWIPE_MARK_UNREAD.equals(action)) {
                    boolean markRead = AppPreferences.SWIPE_MARK_READ.equals(action);
                    adapter.notifyItemChanged(position);
                    executor.execute(() -> {
                        if (markRead) {
                            SmsRepository.markThreadAsRead(getApplicationContext(), item.getId());
                        } else {
                            SmsRepository.markThreadAsUnread(getApplicationContext(), item.getId());
                        }
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            loadConversationsAsync();
                            Snackbar.make(binding.getRoot(),
                                    markRead ? "Marked as read" : "Marked as unread",
                                    Snackbar.LENGTH_SHORT).show();
                        });
                    });
                    return;
                }

                adapter.removeAt(position);
                allConversations.remove(item);

                final String message;
                if (AppPreferences.SWIPE_DELETE.equals(action)) {
                    message = getString(R.string.msg_moved_to_bin);
                    prefs.setThreadInRecycleBin(item.getId(), true);
                } else if (AppPreferences.SWIPE_BLOCK.equals(action)) {
                    message = "Conversation blocked";
                    prefs.setThreadBlocked(item.getId(), true);
                    if (!TextUtils.isEmpty(item.getAddress())) {
                        prefs.addBlockedNumber(item.getAddress());
                    }
                } else {
                    message = "Conversation archived";
                    prefs.setThreadArchived(item.getId(), true);
                }

                Snackbar snackbar = Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG)
                        .setAction("Undo", v -> {
                            if (AppPreferences.SWIPE_DELETE.equals(action)) {
                                prefs.setThreadInRecycleBin(item.getId(), false);
                            } else if (AppPreferences.SWIPE_BLOCK.equals(action)) {
                                prefs.setThreadBlocked(item.getId(), false);
                                if (!TextUtils.isEmpty(item.getAddress())) {
                                    prefs.removeBlockedNumber(item.getAddress());
                                }
                            } else {
                                prefs.setThreadArchived(item.getId(), false);
                            }
                            allConversations.add(Math.min(position, allConversations.size()), item);
                            adapter.restoreAt(position, item);
                            updateEmptyState(false, "");
                        });

                snackbar.show();
                updateEmptyState(adapter.getItemCount() == 0,
                        currentQuery.isEmpty() ? "No conversations yet." : "No matching conversations.");
            }

            @Override
            public void onChildDraw(
                    @NonNull Canvas c,
                    @NonNull RecyclerView recyclerView,
                    @NonNull RecyclerView.ViewHolder viewHolder,
                    float dX,
                    float dY,
                    int actionState,
                    boolean isCurrentlyActive
            ) {
                View itemView = viewHolder.itemView;
                if (actionState == ItemTouchHelper.ACTION_STATE_SWIPE && dX != 0) {
                    float top = itemView.getTop();
                    float bottom = itemView.getBottom() - density; // preserve divider line

                    if (dX > 0) {
                        String rightAction = prefs.getSwipeRightAction();
                        if (!AppPreferences.SWIPE_NONE.equals(rightAction)) {
                            bgPaint.setColor(deleteColor);
                            RectF bg = new RectF(itemView.getLeft(), top, itemView.getLeft() + dX, bottom);
                            c.drawRect(bg, bgPaint);

                            Drawable icon = ContextCompat.getDrawable(MainActivity.this,
                                    SwipeActionsActivity.getActionIconRes(rightAction));
                            if (icon != null) {
                                icon = DrawableCompat.wrap(icon.mutate());
                                DrawableCompat.setTint(icon, whiteColor);
                                int saveCount = c.save();
                                c.clipRect(bg);
                                int iconTop = itemView.getTop() + (itemView.getHeight() - iconSizePx) / 2;
                                int iconLeft = itemView.getLeft() + iconMarginPx;
                                icon.setBounds(
                                        iconLeft,
                                        iconTop,
                                        iconLeft + iconSizePx,
                                        iconTop + iconSizePx
                                );
                                icon.draw(c);
                                c.restoreToCount(saveCount);
                            }
                        }
                    } else {
                        String leftAction = prefs.getSwipeLeftAction();
                        if (!AppPreferences.SWIPE_NONE.equals(leftAction)) {
                            bgPaint.setColor(archiveColor);
                            RectF bg = new RectF(itemView.getRight() + dX, top, itemView.getRight(), bottom);
                            c.drawRect(bg, bgPaint);

                            Drawable icon = ContextCompat.getDrawable(MainActivity.this,
                                    SwipeActionsActivity.getActionIconRes(leftAction));
                            if (icon != null) {
                                icon = DrawableCompat.wrap(icon.mutate());
                                DrawableCompat.setTint(icon, whiteColor);
                                int saveCount = c.save();
                                c.clipRect(bg);
                                int iconTop = itemView.getTop() + (itemView.getHeight() - iconSizePx) / 2;
                                int iconRight = itemView.getRight() - iconMarginPx;
                                icon.setBounds(
                                        iconRight - iconSizePx,
                                        iconTop,
                                        iconRight,
                                        iconTop + iconSizePx
                                );
                                icon.draw(c);
                                c.restoreToCount(saveCount);
                            }
                        }
                    }
                }
                super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive);
            }
        };

        new ItemTouchHelper(swipeCallback).attachToRecyclerView(binding.rvConversations);
    }

    private void setupControls() {
        binding.btnScrollTop.setOnClickListener(v ->
                binding.rvConversations.smoothScrollToPosition(0)
        );
        binding.btnSearch.setOnClickListener(v -> openSearch());
        binding.btnCloseSearch.setOnClickListener(v -> closeSearch());
        binding.btnMore.setOnClickListener(v -> showHomeMoreMenu());
        binding.fabNewMessage.setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, ChatActivity.class))
        );
    }

    private void showHomeMoreMenu() {
        MenuPopup.show(binding.btnMore, R.layout.popup_home_menu, false, itemId -> {
            if (itemId == R.id.menuArchived) {
                startActivity(new Intent(MainActivity.this, ArchivedActivity.class));
            } else if (itemId == R.id.menuMarkAllRead) {
                markAllConversationsAsRead();
            } else if (itemId == R.id.menuSchedule) {
                startActivity(new Intent(MainActivity.this, ScheduleMessagesActivity.class));
            } else if (itemId == R.id.menuStarred) {
                startActivity(new Intent(MainActivity.this, StarredActivity.class));
            } else if (itemId == R.id.menuBackup) {
                startActivity(new Intent(MainActivity.this, BackupRestoreActivity.class));
            } else if (itemId == R.id.menuBlocked) {
                startActivity(new Intent(MainActivity.this, BlockedActivity.class));
            } else if (itemId == R.id.menuRecycleBin) {
                startActivity(new Intent(MainActivity.this, RecycleBinActivity.class));
            } else if (itemId == R.id.menuSettings) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });
    }

    private void markAllConversationsAsRead() {
        executor.execute(() -> {
            SmsRepository.markAllAsRead(getApplicationContext());
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                loadConversationsAsync();
                Snackbar.make(binding.getRoot(), R.string.msg_all_marked_read, Snackbar.LENGTH_SHORT).show();
            });
        });
    }

    private void showComingSoon(int labelRes) {
        Snackbar.make(
                binding.getRoot(),
                getString(R.string.msg_coming_soon, getString(labelRes)),
                Snackbar.LENGTH_SHORT
        ).show();
    }

    private void setupSelectionControls() {
        binding.btnCloseSelection.setOnClickListener(v -> adapter.clearSelection());
        binding.btnSelectAll.setOnClickListener(v -> adapter.toggleSelectAll());

        binding.btnBarArchive.setOnClickListener(v -> {
            List<ConversationItem> selected = adapter.getSelectedItems();
            if (selected.isEmpty()) {
                return;
            }
            ConfirmDialog.with(this)
                    .title(R.string.dialog_archive_title)
                    .message(R.string.dialog_archive_message)
                    .buttons(R.string.action_cancel, R.string.action_archive)
                    .onConfirm(optionChecked -> archiveConversations(selected))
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

        binding.btnBarMenu.setOnClickListener(v -> {
            List<ConversationItem> selected = adapter.getSelectedItems();
            if (selected.isEmpty()) {
                return;
            }
            boolean allPinned = allPinned(selected);
            boolean hasUnread = hasUnread(selected);
            boolean allMuted = allMuted(selected);

            MenuPopup.show(
                    binding.btnBarMenu,
                    R.layout.popup_select_menu,
                    true,
                    content -> {
                        TextView tvPin = content.findViewById(R.id.menuPin);
                        TextView tvMarkRead = content.findViewById(R.id.menuMarkRead);
                        TextView tvMute = content.findViewById(R.id.menuMute);
                        if (tvPin != null) {
                            tvPin.setText(allPinned ? R.string.menu_unpin_from_top : R.string.menu_pin_to_top);
                        }
                        if (tvMarkRead != null) {
                            tvMarkRead.setText(hasUnread ? R.string.menu_mark_as_read : R.string.menu_mark_as_unread);
                        }
                        if (tvMute != null) {
                            tvMute.setText(allMuted ? R.string.menu_unmute : R.string.menu_mute);
                        }
                    },
                    itemId -> {
                        if (itemId == R.id.menuPin) {
                            togglePinConversations(selected, !allPinned);
                        } else if (itemId == R.id.menuMarkRead) {
                            markConversationsReadState(selected, hasUnread);
                        } else if (itemId == R.id.menuBlock) {
                            ConfirmDialog.with(this)
                                    .title(R.string.dialog_block_title)
                                    .message(R.string.dialog_block_message)
                                    .option(R.string.dialog_block_option, false)
                                    .buttons(R.string.action_cancel, R.string.action_block)
                                    .onConfirm(alsoDelete -> blockConversations(selected, alsoDelete))
                                    .show();
                        } else if (itemId == R.id.menuMute) {
                            toggleMuteConversations(selected, !allMuted);
                        }
                    }
            );
        });
    }

    private void setupBackHandling() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (adapter != null && adapter.isSelectionMode()) {
                    adapter.clearSelection();
                } else if (binding.searchBarContainer.getVisibility() == View.VISIBLE) {
                    closeSearch();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    private void updateSelectionUi(int selectedCount) {
        boolean inSelection = adapter.isSelectionMode();
        if (inSelection) {
            if (binding.searchBarContainer.getVisibility() == View.VISIBLE) {
                closeSearch();
            }
            binding.headerHome.setVisibility(View.INVISIBLE);
            binding.headerSelection.setVisibility(View.VISIBLE);
            binding.selectionBar.setVisibility(View.VISIBLE);
            binding.fabNewMessage.setVisibility(View.GONE);
            binding.btnScrollTop.setVisibility(View.GONE);
            binding.tvSelectedCount.setText(getString(R.string.label_selected_count, selectedCount));
            binding.btnSelectAll.setImageResource(
                    adapter.isAllSelected() ? R.drawable.ic_radio_selected : R.drawable.ic_radio_unselected
            );
        } else {
            binding.headerSelection.setVisibility(View.GONE);
            binding.headerHome.setVisibility(View.VISIBLE);
            binding.selectionBar.setVisibility(View.GONE);
            binding.fabNewMessage.setVisibility(View.VISIBLE);
        }
    }

    private boolean allPinned(@NonNull List<ConversationItem> items) {
        for (ConversationItem item : items) {
            if (!item.isPinned()) {
                return false;
            }
        }
        return !items.isEmpty();
    }

    private boolean hasUnread(@NonNull List<ConversationItem> items) {
        for (ConversationItem item : items) {
            if (item.getUnreadCount() > 0) {
                return true;
            }
        }
        return false;
    }

    private boolean allMuted(@NonNull List<ConversationItem> items) {
        for (ConversationItem item : items) {
            if (!item.isMuted()) {
                return false;
            }
        }
        return !items.isEmpty();
    }

    private void archiveConversations(@NonNull List<ConversationItem> items) {
        List<String> ids = new ArrayList<>(items.size());
        for (ConversationItem item : items) {
            ids.add(item.getId());
            prefs.setThreadArchived(item.getId(), true);
        }
        adapter.clearSelection();
        loadConversationsAsync();

        String msg = items.size() == 1 ? "Conversation archived" : items.size() + " conversations archived";
        Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_LONG)
                .setAction("Undo", v -> {
                    for (String id : ids) {
                        prefs.setThreadArchived(id, false);
                    }
                    loadConversationsAsync();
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
                prefs.setThreadInRecycleBin(id, true);
            }
            loadConversationsAsync();
            String msg = ids.size() == 1
                    ? getString(R.string.msg_moved_to_bin)
                    : getString(R.string.msg_moved_to_bin_plural, ids.size());
            Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_SHORT).show();
            return;
        }
        executor.execute(() -> {
            for (String id : ids) {
                SmsRepository.deleteThread(getApplicationContext(), id);
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                loadConversationsAsync();
                String msg = ids.size() == 1 ? "Conversation deleted" : ids.size() + " conversations deleted";
                Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_SHORT).show();
            });
        });
    }

    private void togglePinConversations(@NonNull List<ConversationItem> items, boolean pin) {
        for (ConversationItem item : items) {
            prefs.setThreadPinned(item.getId(), pin);
        }
        adapter.clearSelection();
        loadConversationsAsync();
        Snackbar.make(binding.getRoot(),
                pin ? "Pinned to top" : "Unpinned from top",
                Snackbar.LENGTH_SHORT).show();
    }

    private void toggleMuteConversations(@NonNull List<ConversationItem> items, boolean mute) {
        for (ConversationItem item : items) {
            prefs.setThreadMuted(item.getId(), mute);
        }
        adapter.clearSelection();
        loadConversationsAsync();
        Snackbar.make(binding.getRoot(),
                mute ? "Conversation muted" : "Conversation unmuted",
                Snackbar.LENGTH_SHORT).show();
    }

    private void markConversationsReadState(@NonNull List<ConversationItem> items, boolean markAsRead) {
        List<String> ids = new ArrayList<>(items.size());
        for (ConversationItem item : items) {
            ids.add(item.getId());
        }
        adapter.clearSelection();
        executor.execute(() -> {
            for (String id : ids) {
                if (markAsRead) {
                    SmsRepository.markThreadAsRead(getApplicationContext(), id);
                } else {
                    SmsRepository.markThreadAsUnread(getApplicationContext(), id);
                }
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                loadConversationsAsync();
                Snackbar.make(binding.getRoot(),
                        markAsRead ? "Marked as read" : "Marked as unread",
                        Snackbar.LENGTH_SHORT).show();
            });
        });
    }

    private void blockConversations(@NonNull List<ConversationItem> items, boolean alsoDelete) {
        List<String> ids = new ArrayList<>(items.size());
        for (ConversationItem item : items) {
            ids.add(item.getId());
            prefs.setThreadBlocked(item.getId(), true);
            if (!TextUtils.isEmpty(item.getAddress())) {
                prefs.addBlockedNumber(item.getAddress());
            }
        }
        adapter.clearSelection();
        if (alsoDelete) {
            executor.execute(() -> {
                for (String id : ids) {
                    SmsRepository.deleteThread(getApplicationContext(), id);
                }
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    loadConversationsAsync();
                    Snackbar.make(binding.getRoot(), "Blocked and deleted", Snackbar.LENGTH_SHORT).show();
                });
            });
        } else {
            loadConversationsAsync();
            String msg = ids.size() == 1 ? "Conversation blocked" : ids.size() + " conversations blocked";
            Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_SHORT).show();
        }
    }

    private void setupSearch() {
        binding.etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                applyFilter(s != null ? s.toString() : "");
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    private void openSearch() {
        startActivity(new Intent(MainActivity.this, SearchActivity.class));
    }

    private void closeSearch() {
        binding.etSearch.setText("");
        binding.searchBarContainer.setVisibility(View.GONE);
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(binding.etSearch.getWindowToken(), 0);
        }
        applyFilter("");
    }
}
