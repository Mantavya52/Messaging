package com.example.messaging;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.text.TextUtils;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.example.messaging.data.SmsRepository;
import com.example.messaging.databinding.ActivityChatDetailsBinding;
import com.example.messaging.helper.AppPreferences;
import com.example.messaging.ui.ConfirmDialog;
import com.google.android.material.snackbar.Snackbar;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Contact / conversation details screen opened from ChatActivity's toolbar
 * (btnMore, tvToolbarName, or ivToolbarAvatar).
 * Supports three states matching the Figma reference images:
 * 1. Saved contact (initial avatar, Edit, active Call/Message/Block, phone row)
 * 2. Unsaved number (placeholder avatar, Add, active Call/Message/Block/Unblock, phone row)
 * 3. Company/alphanumeric sender ID (placeholder avatar, Call & Add disabled, no phone row)
 */
public class ChatDetailsActivity extends BaseActivity {

    public static final String EXTRA_THREAD_ID = "extra_thread_id";
    public static final String EXTRA_ADDRESS = "extra_address";
    public static final String EXTRA_SENDER_NAME = "extra_sender_name";
    public static final String EXTRA_DELETED = "extra_deleted";

    private ActivityChatDetailsBinding binding;
    private AppPreferences prefs;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private String threadId = "";
    private String address = "";
    private String senderName = "";
    private boolean isCompanySender = false;
    private boolean isSavedContact = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityChatDetailsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        prefs = new AppPreferences(this);

        Intent intent = getIntent();
        if (intent != null) {
            threadId = safe(intent.getStringExtra(EXTRA_THREAD_ID));
            address = safe(intent.getStringExtra(EXTRA_ADDRESS));
            senderName = safe(intent.getStringExtra(EXTRA_SENDER_NAME));
        }

        setupClicks();
        bindState();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshContactName();
        bindState();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }

    private void refreshContactName() {
        if (TextUtils.isEmpty(address)) {
            return;
        }
        String resolved = SmsRepository.resolveContactName(this, address);
        if (!TextUtils.isEmpty(resolved)) {
            senderName = resolved;
        }
    }

    private void bindState() {
        isCompanySender = isAlphanumericSender(address);
        String resolvedName = !TextUtils.isEmpty(senderName) ? senderName : "";
        isSavedContact = !isCompanySender
                && !TextUtils.isEmpty(resolvedName)
                && !resolvedName.equals(address);

        String displayTitle = isSavedContact ? resolvedName : (!TextUtils.isEmpty(address) ? address : resolvedName);
        binding.tvDisplayName.setText(displayTitle);

        // Avatar
        if (isSavedContact) {
            String initial = displayTitle.substring(0, 1).toUpperCase(Locale.getDefault());
            binding.tvAvatarLetter.setText(initial);
            binding.tvAvatarLetter.setVisibility(View.VISIBLE);
            binding.ivAvatarPlaceholder.setVisibility(View.GONE);
        } else {
            binding.tvAvatarLetter.setVisibility(View.GONE);
            binding.ivAvatarPlaceholder.setVisibility(View.VISIBLE);
        }

        // Call action (disabled for company sender IDs)
        setActionEnabled(binding.actionCall, !isCompanySender);

        // Message action (always enabled)
        setActionEnabled(binding.actionMessage, true);

        // Edit vs Add action (disabled Add for company sender IDs)
        if (isSavedContact) {
            binding.ivActionEditOrAdd.setImageResource(R.drawable.ic_edit);
            binding.ivActionEditOrAdd.setBackground(null);
            binding.ivActionEditOrAdd.setPadding(0, 0, 0, 0);
            binding.ivActionEditOrAdd.setContentDescription(getString(R.string.action_edit));
            binding.tvActionEditOrAdd.setText(R.string.action_edit);
            setActionEnabled(binding.actionEditOrAdd, true);
        } else {
            // Placeholder icon until ic_add_contact is exported from Figma
            binding.ivActionEditOrAdd.setImageResource(R.drawable.ic_edit);
            binding.ivActionEditOrAdd.setBackground(null);
            binding.ivActionEditOrAdd.setPadding(0, 0, 0, 0);
            binding.ivActionEditOrAdd.setContentDescription(getString(R.string.action_add));
            binding.tvActionEditOrAdd.setText(R.string.action_add);
            setActionEnabled(binding.actionEditOrAdd, !isCompanySender);
        }

        // Block / Unblock action
        boolean blocked = isConversationBlocked();
        if (blocked) {
            int pad = Math.round(13f * getResources().getDisplayMetrics().density);
            binding.ivActionBlock.setImageResource(R.drawable.ic_action_unblock);
            binding.ivActionBlock.setImageTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.color_icon_tint)));
            binding.ivActionBlock.setBackgroundResource(R.drawable.bg_action_tile);
            binding.ivActionBlock.setPadding(pad, pad, pad, pad);
            binding.ivActionBlock.setContentDescription(getString(R.string.action_unblock));
            binding.tvActionBlock.setText(R.string.action_unblock);
        } else {
            binding.ivActionBlock.setImageResource(R.drawable.ic_action_block);
            binding.ivActionBlock.setImageTintList(null);
            binding.ivActionBlock.setBackground(null);
            binding.ivActionBlock.setPadding(0, 0, 0, 0);
            binding.ivActionBlock.setContentDescription(getString(R.string.action_block));
            binding.tvActionBlock.setText(R.string.action_block);
        }

        // Phone number row (hidden for company sender IDs)
        if (isCompanySender || TextUtils.isEmpty(address)) {
            binding.rowPhoneNumber.setVisibility(View.GONE);
        } else {
            binding.rowPhoneNumber.setVisibility(View.VISIBLE);
            binding.tvPhoneNumber.setText(address);
        }

        // Archive / Unarchive row
        boolean archived = !TextUtils.isEmpty(threadId) && prefs.getArchivedThreadIds().contains(threadId);
        if (archived) {
            binding.ivArchiveIcon.setImageResource(R.drawable.ic_action_unarchive);
            binding.tvArchiveLabel.setText(R.string.action_unarchive);
        } else {
            binding.ivArchiveIcon.setImageResource(R.drawable.ic_action_archive);
            binding.tvArchiveLabel.setText(R.string.action_archive);
        }

        // Hide Archive / Delete if there is no thread yet
        boolean hasThread = !TextUtils.isEmpty(threadId);
        binding.rowArchive.setVisibility(hasThread ? View.VISIBLE : View.GONE);
        binding.rowDelete.setVisibility(hasThread ? View.VISIBLE : View.GONE);
    }

    private void setActionEnabled(@NonNull View container, boolean enabled) {
        container.setEnabled(enabled);
        container.setClickable(enabled);
        container.setAlpha(enabled ? 1f : 0.35f);
    }

    private void setupClicks() {
        binding.btnBack.setOnClickListener(v -> finish());

        binding.actionCall.setOnClickListener(v -> {
            if (isCompanySender || TextUtils.isEmpty(address)) {
                return;
            }
            startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + address)));
        });

        binding.actionMessage.setOnClickListener(v -> finish());

        binding.actionEditOrAdd.setOnClickListener(v -> {
            if (isCompanySender || TextUtils.isEmpty(address)) {
                return;
            }
            if (isSavedContact) {
                openEditContact(address);
            } else {
                openAddContact(address);
            }
        });

        binding.actionBlock.setOnClickListener(v -> toggleBlock());

        binding.btnCopyNumber.setOnClickListener(v -> {
            if (TextUtils.isEmpty(address)) {
                return;
            }
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("Phone number", address));
            }
            Snackbar.make(binding.getRoot(), R.string.msg_copied, Snackbar.LENGTH_SHORT).show();
        });

        binding.rowArchive.setOnClickListener(v -> {
            if (TextUtils.isEmpty(threadId)) {
                return;
            }
            boolean archived = prefs.getArchivedThreadIds().contains(threadId);
            prefs.setThreadArchived(threadId, !archived);
            bindState();
        });

        binding.rowDelete.setOnClickListener(v -> {
            if (TextUtils.isEmpty(threadId)) {
                return;
            }
            ConfirmDialog.with(this)
                    .title(R.string.action_delete_conversation)
                    .message(R.string.dialog_bin_message)
                    .buttons(R.string.action_cancel, R.string.action_delete)
                    .onConfirm(checked -> executor.execute(() -> {
                        SmsRepository.deleteThread(getApplicationContext(), threadId);
                        runOnUiThread(() -> {
                            Intent result = new Intent();
                            result.putExtra(EXTRA_DELETED, true);
                            setResult(RESULT_OK, result);
                            finish();
                        });
                    }))
                    .show();
        });
    }

    private void toggleBlock() {
        boolean blocked = isConversationBlocked();
        if (blocked) {
            if (!TextUtils.isEmpty(threadId)) {
                prefs.setThreadBlocked(threadId, false);
            }
            if (!TextUtils.isEmpty(address)) {
                prefs.removeBlockedNumber(address);
            }
            bindState();
        } else {
            ConfirmDialog.with(this)
                    .title(R.string.dialog_block_title)
                    .message(R.string.dialog_block_message)
                    .buttons(R.string.action_cancel, R.string.action_block)
                    .onConfirm(checked -> {
                        if (!TextUtils.isEmpty(threadId)) {
                            prefs.setThreadBlocked(threadId, true);
                        }
                        if (!TextUtils.isEmpty(address)) {
                            prefs.addBlockedNumber(address);
                        }
                        bindState();
                    })
                    .show();
        }
    }

    private boolean isConversationBlocked() {
        if (!TextUtils.isEmpty(threadId) && prefs.getBlockedThreadIds().contains(threadId)) {
            return true;
        }
        return !TextUtils.isEmpty(address) && prefs.isNumberBlocked(address);
    }

    private void openAddContact(@NonNull String phoneNumber) {
        Intent intent = new Intent(ContactsContract.Intents.Insert.ACTION);
        intent.setType(ContactsContract.RawContacts.CONTENT_TYPE);
        intent.putExtra(ContactsContract.Intents.Insert.PHONE, phoneNumber);
        try {
            startActivity(intent);
        } catch (Exception ignored) {
        }
    }

    private void openEditContact(@NonNull String phoneNumber) {
        Uri contactUri = lookupContactUri(phoneNumber);
        Intent intent;
        if (contactUri != null) {
            intent = new Intent(Intent.ACTION_EDIT, contactUri);
        } else {
            intent = new Intent(Intent.ACTION_INSERT_OR_EDIT);
            intent.setType(ContactsContract.Contacts.CONTENT_ITEM_TYPE);
            intent.putExtra(ContactsContract.Intents.Insert.PHONE, phoneNumber);
        }
        try {
            startActivity(intent);
        } catch (Exception ignored) {
        }
    }

    private Uri lookupContactUri(@NonNull String phoneNumber) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
                != PackageManager.PERMISSION_GRANTED) {
            return null;
        }
        Uri lookupUri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(phoneNumber)
        );
        String[] projection = {
                ContactsContract.PhoneLookup._ID,
                ContactsContract.PhoneLookup.LOOKUP_KEY
        };
        ContentResolver resolver = getContentResolver();
        try (Cursor c = resolver.query(lookupUri, projection, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                long id = c.getLong(0);
                String lookupKey = c.getString(1);
                return ContactsContract.Contacts.getLookupUri(id, lookupKey);
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static boolean isAlphanumericSender(String value) {
        if (TextUtils.isEmpty(value)) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            if (Character.isLetter(value.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private static String safe(String value) {
        return value != null ? value : "";
    }
}
