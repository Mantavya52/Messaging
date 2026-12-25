package com.example.messaging;

import android.Manifest;
import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.provider.Telephony;
import android.telephony.SmsManager;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.PopupWindow;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.messaging.ui.DialogFonts;
import com.example.messaging.adapter.ChatAdapter;
import com.example.messaging.adapter.ContactAdapter;
import com.example.messaging.data.ScheduledMessageStore;
import com.example.messaging.data.SmsRepository;
import com.example.messaging.databinding.ActivityChatBinding;
import com.example.messaging.helper.AppPreferences;
import com.example.messaging.helper.LinkSafetyChecker;
import com.example.messaging.helper.ScheduleSmsScheduler;
import com.example.messaging.model.ContactItem;
import com.example.messaging.model.MessageItem;
import com.example.messaging.model.ScheduledMessage;
import com.example.messaging.ui.ConfirmDialog;
import com.example.messaging.ui.DialogSizer;
import com.example.messaging.ui.MenuPopup;
import com.example.messaging.ui.ScheduledMessageUiHelper;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.snackbar.Snackbar;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Conversation thread screen with real SMS loading and sending.
 */
public class ChatActivity extends BaseActivity {

    public static final String EXTRA_THREAD_ID = "extra_thread_id";
    public static final String EXTRA_ADDRESS = "extra_address";
    public static final String EXTRA_SENDER_NAME = "extra_sender_name";
    public static final String EXTRA_DRAFT_TEXT = "extra_draft_text";

    private static final String ACTION_SMS_SENT = "com.example.messaging.ACTION_SMS_SENT";
    private static final String EXTRA_MESSAGE_ID = "extra_message_id";

    private ActivityChatBinding binding;
    private ChatAdapter adapter;
    private ContactAdapter contactAdapter;
    private final List<ContactItem> allContacts = new ArrayList<>();
    private LinearLayoutManager layoutManager;
    private AppPreferences prefs;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private String threadId = "";
    private String address = "";
    private String senderName = "";

    private String pendingSendBody;
    private long pendingRetryMessageId = -1L;
    private long pendingScheduledMillis = 0L;
    private int selectedSimSlot = 1;
    private int selectedSubscriptionId = -1;
    private boolean pendingOpenContactPicker = false;
    private boolean skipNextResumeLoad = false;

    private final ActivityResultLauncher<Intent> detailsLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == Activity.RESULT_OK
                        && result.getData() != null
                        && result.getData().getBooleanExtra(ChatDetailsActivity.EXTRA_DELETED, false)) {
                    finish();
                } else {
                    updateBlockedBarUi();
                    if (!TextUtils.isEmpty(address)) {
                        String resolved = SmsRepository.resolveContactName(this, address);
                        if (!TextUtils.isEmpty(resolved)) {
                            senderName = resolved;
                        }
                    }
                    updateToolbarUi();
                }
            }
    );

    private final ActivityResultLauncher<Intent> searchContactPickerLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) {
                    return;
                }
                String name = result.getData().getStringExtra(SearchActivity.EXTRA_PICKED_NAME);
                String number = result.getData().getStringExtra(SearchActivity.EXTRA_PICKED_PHONE);
                showShareContactAsDialog(name, number);
            }
    );

    private final ActivityResultLauncher<Intent> pickContactLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) {
                    return;
                }
                Uri contactUri = result.getData().getData();
                if (contactUri == null) {
                    return;
                }
                String[] projection = {
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Phone.NUMBER
                };
                try (Cursor cursor = getContentResolver().query(contactUri, projection, null, null, null)) {
                    if (cursor != null && cursor.moveToFirst()) {
                        String name = cursor.getString(0);
                        String number = cursor.getString(1);
                        showShareContactAsDialog(name, number);
                    }
                } catch (Exception ignored) {
                }
            }
    );

    private final ActivityResultLauncher<String> contactsPermissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),
            granted -> {
                if (granted) {
                    if (pendingOpenContactPicker) {
                        pendingOpenContactPicker = false;
                        showCustomContactPicker();
                    } else {
                        loadContactsAsync();
                    }
                } else {
                    boolean wasPicker = pendingOpenContactPicker;
                    pendingOpenContactPicker = false;
                    if (binding != null) {
                        if (wasPicker) {
                            Snackbar.make(binding.getRoot(), R.string.msg_contacts_permission_required, Snackbar.LENGTH_SHORT).show();
                        } else {
                            binding.tvContactsEmpty.setText(R.string.msg_contacts_permission_required);
                            binding.tvContactsEmpty.setVisibility(View.VISIBLE);
                        }
                    }
                }
            }
    );

    private final ActivityResultLauncher<String> sendPermissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),
            granted -> {
                if (granted && pendingSendBody != null) {
                    String body = pendingSendBody;
                    long retryId = pendingRetryMessageId;
                    pendingSendBody = null;
                    pendingRetryMessageId = -1L;
                    dispatchSms(body, retryId);
                } else {
                    pendingSendBody = null;
                    pendingRetryMessageId = -1L;
                    Snackbar.make(binding.getRoot(), "SMS permission is required to send messages.", Snackbar.LENGTH_SHORT).show();
                }
            }
    );

    private final BroadcastReceiver smsSentReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null || !ACTION_SMS_SENT.equals(intent.getAction())) {
                return;
            }
            long messageId = intent.getLongExtra(EXTRA_MESSAGE_ID, -1L);
            boolean success = getResultCode() == Activity.RESULT_OK;
            int smsType = success ? Telephony.Sms.MESSAGE_TYPE_SENT : Telephony.Sms.MESSAGE_TYPE_FAILED;
            MessageItem.Status status = success ? MessageItem.Status.SENT : MessageItem.Status.FAILED;

            if (messageId > 0) {
                executor.execute(() -> SmsRepository.updateSmsType(getApplicationContext(), messageId, smsType));
                adapter.updateMessageStatus(messageId, status);
            }
            if (!success && binding != null) {
                showRetrySendDialog(messageId);
            }
        }
    };

    private final BroadcastReceiver scheduledUpdatedReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent != null && ScheduleSmsScheduler.ACTION_SCHEDULED_UPDATED.equals(intent.getAction())) {
                loadMessagesAsync();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = new AppPreferences(this);
        binding = ActivityChatBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());


        readIntentExtras();
        setupToolbar();
        setupSelectionControls();
        setupContactsList();
        setupMessageList();
        setupComposer();
        setupBackHandling();
        updateBlockedBarUi();
        registerSmsSentReceiver();

        if (!TextUtils.isEmpty(threadId)) {
            skipNextResumeLoad = true;
            loadMessagesAsync();
        } else if (!TextUtils.isEmpty(address)) {
            skipNextResumeLoad = true;
            resolveExistingThreadForAddress();
        } else {
            enterNewMessageContactsMode();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateBlockedBarUi();
        if (skipNextResumeLoad) {
            skipNextResumeLoad = false;
            return;
        }
        if (!TextUtils.isEmpty(threadId) || !TextUtils.isEmpty(address)) {
            loadMessagesAsync();
        }
    }

    @Override
    protected void onDestroy() {
        try {
            unregisterReceiver(smsSentReceiver);
        } catch (IllegalArgumentException ignored) {
            // Already unregistered.
        }
        try {
            unregisterReceiver(scheduledUpdatedReceiver);
        } catch (IllegalArgumentException ignored) {
            // Already unregistered.
        }
        executor.shutdownNow();
        super.onDestroy();
    }

    private void readIntentExtras() {
        Intent intent = getIntent();
        String extraThreadId = intent.getStringExtra(EXTRA_THREAD_ID);
        String extraAddress = intent.getStringExtra(EXTRA_ADDRESS);
        String extraName = intent.getStringExtra(EXTRA_SENDER_NAME);
        String extraDraft = intent.getStringExtra(EXTRA_DRAFT_TEXT);

        threadId = extraThreadId != null ? extraThreadId : "";
        address = extraAddress != null ? extraAddress : "";
        senderName = extraName != null ? extraName : "";

        if (!TextUtils.isEmpty(extraDraft)) {
            binding.etMessage.setText(extraDraft);
            binding.etMessage.setSelection(extraDraft.length());
        }
    }

    private void setupToolbar() {
        updateToolbarUi();

        boolean isNewMessage = TextUtils.isEmpty(threadId) && TextUtils.isEmpty(address);
        binding.layoutRecipient.setVisibility(isNewMessage ? View.VISIBLE : View.GONE);
        binding.dividerRecipient.setVisibility(isNewMessage ? View.VISIBLE : View.GONE);
        binding.dividerToolbar.setVisibility(isNewMessage ? View.GONE : View.VISIBLE);

        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnCall.setOnClickListener(v -> dialCurrentContact());
        binding.btnMore.setOnClickListener(v -> openChatDetails());
        binding.tvToolbarName.setOnClickListener(v -> openChatDetails());
        binding.ivToolbarAvatar.setOnClickListener(v -> openChatDetails());
        binding.avatarToolbarContainer.setOnClickListener(v -> openChatDetails());
    }

    private void openChatDetails() {
        if (TextUtils.isEmpty(threadId) && TextUtils.isEmpty(address)) {
            return;
        }
        Intent intent = new Intent(this, ChatDetailsActivity.class);
        intent.putExtra(ChatDetailsActivity.EXTRA_THREAD_ID, threadId);
        intent.putExtra(ChatDetailsActivity.EXTRA_ADDRESS, address);
        intent.putExtra(ChatDetailsActivity.EXTRA_SENDER_NAME, senderName);
        detailsLauncher.launch(intent);
    }

    private void updateToolbarUi() {
        boolean isNewMessage = TextUtils.isEmpty(threadId) && TextUtils.isEmpty(address);
        if (isNewMessage) {
            binding.tvToolbarName.setText(R.string.action_new_message);
            binding.tvToolbarSubtitle.setVisibility(View.GONE);
            binding.avatarToolbarContainer.setVisibility(View.GONE);
            binding.btnCall.setVisibility(View.GONE);
            binding.btnMore.setVisibility(View.GONE);
            return;
        }

        binding.avatarToolbarContainer.setVisibility(View.VISIBLE);
        binding.btnMore.setVisibility(View.VISIBLE);

        String displayTitle = !TextUtils.isEmpty(senderName) ? senderName : address;
        binding.tvToolbarName.setText(displayTitle);

        boolean showSubtitle = !TextUtils.isEmpty(address) && !address.equals(displayTitle);
        binding.tvToolbarSubtitle.setVisibility(showSubtitle ? View.VISIBLE : View.GONE);
        if (showSubtitle) {
            binding.tvToolbarSubtitle.setText(address);
        }

        binding.btnCall.setVisibility(!TextUtils.isEmpty(address) ? View.VISIBLE : View.GONE);

        if (!TextUtils.isEmpty(displayTitle)
                && !displayTitle.equals(address)
                && Character.isLetter(displayTitle.charAt(0))) {
            binding.ivToolbarAvatar.setVisibility(View.GONE);
            binding.tvToolbarAvatarInitial.setVisibility(View.VISIBLE);
            binding.tvToolbarAvatarInitial.setText(String.valueOf(Character.toUpperCase(displayTitle.charAt(0))));
        } else {
            binding.tvToolbarAvatarInitial.setVisibility(View.GONE);
            binding.ivToolbarAvatar.setVisibility(View.VISIBLE);
            binding.ivToolbarAvatar.setImageResource(R.drawable.ic_avatar_placeholder);
        }
    }

    private void setupMessageList() {
        adapter = new ChatAdapter(new ArrayList<>(), new ChatAdapter.OnMessageActionListener() {
            @Override
            public void onRetryClick(@NonNull MessageItem message, int position) {
                showRetrySendDialog(message.getBody(), message.getId());
            }

            @Override
            public void onMessageLongClick(@NonNull MessageItem message, int position) {
                if (message.getStatus() == MessageItem.Status.SCHEDULED) {
                    return;
                }
                confirmDeleteMessage(message, position);
            }

            @Override
            public void onMessageLongClick(@NonNull MessageItem message, @NonNull View anchor, int position) {
                if (message.getStatus() == MessageItem.Status.SCHEDULED) {
                    return;
                }
                showMessageActionPopup(message, anchor, position);
            }

            @Override
            public void onScheduleClockClick(@NonNull MessageItem message, @NonNull View anchor, int position) {
                showScheduledMessagePopup(message, anchor);
            }

            @Override
            public void onLinkClick(@NonNull String url, @NonNull MessageItem message, int position) {
                handleMessageLinkClick(url, message);
            }

            @Override
            public void onSelectionChanged(int selectedCount) {
                updateSelectionUi(selectedCount);
            }
        });

        layoutManager = new LinearLayoutManager(this);
        layoutManager.setStackFromEnd(true);
        binding.rvMessages.setLayoutManager(layoutManager);
        binding.rvMessages.setAdapter(adapter);
    }

    private void setupComposer() {
        updateSendButtonIcon(binding.etMessage.getText());
        initDefaultSimSelection();
        updateSimButtonIcon();
        binding.btnSimSwitch.setOnClickListener(v -> showSimPickerPopup());
        binding.btnPlus.setOnClickListener(v -> {
            boolean showing = binding.layoutAttachOptions.getVisibility() == View.VISIBLE;
            setAttachPanelVisible(!showing);
        });

        binding.btnAttachSchedule.setOnClickListener(v -> {
            setAttachPanelVisible(false);
            openSchedulePickerForComposer();
        });

        binding.layoutPendingScheduleText.setOnClickListener(v -> openSchedulePickerForComposer());

        binding.btnClearPendingSchedule.setOnClickListener(v -> setPendingSchedule(0L));

        binding.btnAttachContacts.setOnClickListener(v -> {
            setAttachPanelVisible(false);
            hideKeyboard();
            Intent intent = new Intent(this, SearchActivity.class);
            intent.putExtra(SearchActivity.EXTRA_PICK_MODE, true);
            searchContactPickerLauncher.launch(intent);
        });

        binding.etMessage.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateSendButtonIcon(s);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        binding.btnSend.setOnClickListener(v -> {
            if (!ensureRecipient()) {
                return;
            }
            String text = binding.etMessage.getText() != null
                    ? binding.etMessage.getText().toString().trim()
                    : "";
            if (TextUtils.isEmpty(text)) {
                return;
            }
            if (pendingScheduledMillis > 0L) {
                long scheduledTime = pendingScheduledMillis;
                setPendingSchedule(0L);
                createScheduledMessage(text, scheduledTime);
            } else {
                binding.etMessage.setText("");
                attemptSend(text, -1L);
            }
        });

        binding.btnSend.setOnLongClickListener(v -> {
            if (!ensureRecipient()) {
                return true;
            }
            String text = binding.etMessage.getText() != null
                    ? binding.etMessage.getText().toString().trim()
                    : "";
            if (TextUtils.isEmpty(text)) {
                Snackbar.make(binding.getRoot(), R.string.msg_enter_message_first, Snackbar.LENGTH_SHORT).show();
                return true;
            }
            ScheduledMessageUiHelper.showDateTimePicker(
                    this,
                    0L,
                    binding.getRoot(),
                    scheduledMillis -> createScheduledMessage(text, scheduledMillis)
            );
            return true;
        });

        binding.btnUnblockContact.setOnClickListener(v -> {
            if (!TextUtils.isEmpty(threadId)) {
                prefs.setThreadBlocked(threadId, false);
            }
            if (!TextUtils.isEmpty(address)) {
                prefs.removeBlockedNumber(address);
            }
            updateBlockedBarUi();
            Snackbar.make(binding.getRoot(), R.string.msg_contact_unblocked, Snackbar.LENGTH_SHORT).show();
        });
    }

    private void setAttachPanelVisible(boolean visible) {
        binding.layoutAttachOptions.setVisibility(visible ? View.VISIBLE : View.GONE);
        binding.btnPlus.setImageResource(
                visible ? R.drawable.ic_plus_circle : R.drawable.ic_plus_circle_grey
        );
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && getCurrentFocus() != null) {
            imm.hideSoftInputFromWindow(getCurrentFocus().getWindowToken(), 0);
        }
    }

    private void showCustomContactPicker() {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        View sheet = LayoutInflater.from(this).inflate(R.layout.dialog_pick_contact, null, false);
        DialogSizer.clearFitsSystemWindows(sheet);
        dialog.setContentView(sheet);

        View btnClose = sheet.findViewById(R.id.btnCloseContactPicker);
        EditText etSearch = sheet.findViewById(R.id.etSearchContacts);
        RecyclerView rvPick = sheet.findViewById(R.id.rvPickContacts);
        ProgressBar pbLoading = sheet.findViewById(R.id.pbPickContacts);
        TextView tvEmpty = sheet.findViewById(R.id.tvPickContactsEmpty);

        List<ContactItem> pickerContacts = new ArrayList<>();
        ContactAdapter pickerAdapter = new ContactAdapter(contact -> {
            dialog.dismiss();
            showShareContactAsDialog(contact.getName(), contact.getPhoneNumber());
        });
        rvPick.setLayoutManager(new LinearLayoutManager(this));
        rvPick.setAdapter(pickerAdapter);

        Runnable applyFilter = () -> {
            String query = etSearch.getText() != null
                    ? etSearch.getText().toString().trim().toLowerCase(Locale.getDefault())
                    : "";
            List<ContactItem> filtered;
            if (query.isEmpty()) {
                filtered = new ArrayList<>(pickerContacts);
            } else {
                filtered = new ArrayList<>();
                for (ContactItem item : pickerContacts) {
                    String n = item.getName() != null ? item.getName().toLowerCase(Locale.getDefault()) : "";
                    String p = item.getPhoneNumber() != null ? item.getPhoneNumber().toLowerCase(Locale.getDefault()) : "";
                    if (n.contains(query) || p.contains(query)) {
                        filtered.add(item);
                    }
                }
            }
            pickerAdapter.submitContacts(filtered);
            boolean empty = filtered.isEmpty();
            pbLoading.setVisibility(View.GONE);
            tvEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
            rvPick.setVisibility(empty ? View.GONE : View.VISIBLE);
        };

        final boolean[] isDismissed = {false};
        dialog.setOnDismissListener(d -> isDismissed[0] = true);

        btnClose.setOnClickListener(v -> dialog.dismiss());
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (pbLoading.getVisibility() != View.VISIBLE) {
                    applyFilter.run();
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        // Pre-size sheet to ~85% screen height and expand immediately for smooth scrolling
        int targetHeight = Math.round(getResources().getDisplayMetrics().heightPixels * 0.85f);
        View parent = (View) sheet.getParent();
        if (parent != null) {
            ViewGroup.LayoutParams lp = parent.getLayoutParams();
            lp.height = targetHeight;
            parent.setLayoutParams(lp);
            parent.setBackgroundColor(Color.TRANSPARENT);
            BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(parent);
            behavior.setPeekHeight(targetHeight);
            behavior.setSkipCollapsed(true);
            behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        }

        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }

        if (!allContacts.isEmpty()) {
            pickerContacts.addAll(allContacts);
            applyFilter.run();
        } else {
            pbLoading.setVisibility(View.VISIBLE);
            rvPick.setVisibility(View.GONE);
            tvEmpty.setVisibility(View.GONE);
        }

        dialog.show();

        executor.execute(() -> {
            List<ContactItem> loaded = SmsRepository.loadContacts(getApplicationContext());
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || isDismissed[0]) {
                    return;
                }
                allContacts.clear();
                allContacts.addAll(loaded);
                pickerContacts.clear();
                pickerContacts.addAll(loaded);
                applyFilter.run();
            });
        });
    }

    private void openSchedulePickerForComposer() {
        ScheduledMessageUiHelper.showDateTimePicker(
                this,
                pendingScheduledMillis,
                binding.getRoot(),
                this::setPendingSchedule
        );
    }

    private void setPendingSchedule(long scheduledMillis) {
        pendingScheduledMillis = scheduledMillis;
        boolean hasSchedule = scheduledMillis > 0L;
        binding.layoutPendingSchedule.setVisibility(hasSchedule ? View.VISIBLE : View.GONE);
        binding.dividerPendingSchedule.setVisibility(hasSchedule ? View.VISIBLE : View.GONE);
        binding.composerInputCard.setBackgroundResource(
                hasSchedule ? R.drawable.bg_composer_scheduled : R.drawable.bg_composer_input
        );
        if (hasSchedule) {
            SimpleDateFormat fmt = new SimpleDateFormat("MMM d, yyyy, h:mm a", Locale.getDefault());
            binding.tvPendingScheduleTime.setText(fmt.format(new Date(scheduledMillis)));
        }
    }

    private void showShareContactAsDialog(String name, String number) {
        String safeName = name != null ? name.trim() : "";
        String safeNumber = number != null ? number.trim() : "";
        if (TextUtils.isEmpty(safeName) && TextUtils.isEmpty(safeNumber)) {
            return;
        }
        String[] options = {
                getString(R.string.option_share_contact_file),
                getString(R.string.option_share_contact_text)
        };
        DialogFonts.apply(new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_share_contact_title)
                .setItems(options, (dialog, which) -> {
                    String insertion;
                    if (which == 0) {
                        // Share as file (vCard representation in composer)
                        String baseName = !TextUtils.isEmpty(safeName)
                                ? safeName.replaceAll("[^a-zA-Z0-9._-]", "_")
                                : "contact";
                        insertion = baseName + ".vcf";
                    } else {
                        // Share as text
                        insertion = !TextUtils.isEmpty(safeName) && !TextUtils.isEmpty(safeNumber)
                                ? safeName + ": " + safeNumber
                                : (!TextUtils.isEmpty(safeNumber) ? safeNumber : safeName);
                    }
                    appendTextToComposer(insertion);
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show());
    }

    private void appendTextToComposer(String insertion) {
        if (TextUtils.isEmpty(insertion)) {
            return;
        }
        Editable existing = binding.etMessage.getText();
        if (existing != null && existing.length() > 0) {
            existing.append("\n").append(insertion);
        } else {
            binding.etMessage.setText(insertion);
        }
        if (binding.etMessage.getText() != null) {
            binding.etMessage.setSelection(binding.etMessage.getText().length());
        }
    }

    private void initDefaultSimSelection() {
        List<SubscriptionInfo> subs = getActiveSubscriptions();
        if (!subs.isEmpty()) {
            SubscriptionInfo first = subs.get(0);
            selectedSimSlot = first.getSimSlotIndex() == 1 ? 2 : 1;
            selectedSubscriptionId = first.getSubscriptionId();
        }
    }

    private void updateSimButtonIcon() {
        binding.btnSimSwitch.setImageResource(
                selectedSimSlot == 2 ? R.drawable.ic_sim_2 : R.drawable.ic_sim_1
        );
    }

    private List<SubscriptionInfo> getActiveSubscriptions() {
        List<SubscriptionInfo> result = new ArrayList<>();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE)
                != PackageManager.PERMISSION_GRANTED) {
            return result;
        }
        try {
            SubscriptionManager sm = getSystemService(SubscriptionManager.class);
            if (sm != null) {
                List<SubscriptionInfo> list = sm.getActiveSubscriptionInfoList();
                if (list != null) {
                    result.addAll(list);
                }
            }
        } catch (SecurityException ignored) {
        }
        return result;
    }

    private void showSimPickerPopup() {
        List<SubscriptionInfo> subs = getActiveSubscriptions();
        PopupMenu popup = new PopupMenu(this, binding.btnSimSwitch);
        if (subs.size() >= 2) {
            for (int i = 0; i < subs.size(); i++) {
                SubscriptionInfo info = subs.get(i);
                int slot = info.getSimSlotIndex() + 1;
                CharSequence carrier = info.getDisplayName();
                String label = !TextUtils.isEmpty(carrier) ? "SIM " + slot + " (" + carrier + ")" : "SIM " + slot;
                popup.getMenu().add(0, i, i, label);
            }
            popup.setOnMenuItemClickListener(item -> {
                int idx = item.getItemId();
                if (idx >= 0 && idx < subs.size()) {
                    SubscriptionInfo chosen = subs.get(idx);
                    selectedSimSlot = chosen.getSimSlotIndex() == 1 ? 2 : 1;
                    selectedSubscriptionId = chosen.getSubscriptionId();
                    updateSimButtonIcon();
                    return true;
                }
                return false;
            });
        } else {
            popup.getMenu().add(0, 1, 0, "SIM 1");
            popup.getMenu().add(0, 2, 1, "SIM 2");
            popup.setOnMenuItemClickListener(item -> {
                int slot = item.getItemId();
                selectedSimSlot = slot;
                selectedSubscriptionId = -1;
                if (!subs.isEmpty()) {
                    for (SubscriptionInfo info : subs) {
                        if (info.getSimSlotIndex() + 1 == slot) {
                            selectedSubscriptionId = info.getSubscriptionId();
                            break;
                        }
                    }
                }
                updateSimButtonIcon();
                return true;
            });
        }
        popup.show();
    }

    private void updateSendButtonIcon(CharSequence text) {
        boolean hasText = text != null && !text.toString().trim().isEmpty();
        binding.btnSend.setImageResource(
                hasText ? R.drawable.ic_send_active : R.drawable.ic_send_inactive);
    }

    private void updateBlockedBarUi() {
        boolean isBlocked = (!TextUtils.isEmpty(threadId) && prefs.getBlockedThreadIds().contains(threadId))
                || prefs.isNumberBlocked(address);
        binding.layoutComposer.setVisibility(isBlocked ? View.GONE : View.VISIBLE);
        if (isBlocked) {
            setAttachPanelVisible(false);
        }
        binding.layoutBlockedBar.setVisibility(isBlocked ? View.VISIBLE : View.GONE);
    }

    private boolean ensureRecipient() {
        if (!TextUtils.isEmpty(address)) {
            return true;
        }
        String typedRecipient = binding.etRecipient.getText() != null
                ? binding.etRecipient.getText().toString().trim()
                : "";
        if (TextUtils.isEmpty(typedRecipient)) {
            binding.etRecipient.requestFocus();
            Snackbar.make(binding.getRoot(), R.string.label_search_contacts_hint, Snackbar.LENGTH_SHORT).show();
            return false;
        }
        address = typedRecipient;
        binding.layoutRecipient.setVisibility(View.GONE);
        binding.dividerRecipient.setVisibility(View.GONE);
        binding.dividerToolbar.setVisibility(View.VISIBLE);
        binding.rvContacts.setVisibility(View.GONE);
        binding.tvContactsEmpty.setVisibility(View.GONE);
        binding.rvMessages.setVisibility(View.VISIBLE);
        binding.bottomBarContainer.setVisibility(View.VISIBLE);
        updateToolbarUi();
        return true;
    }

    private void setupSelectionControls() {
        binding.btnCloseSelection.setOnClickListener(v -> adapter.clearSelection());
        binding.btnSelectionCopy.setOnClickListener(v -> {
            List<MessageItem> selected = adapter.getSelectedItems();
            if (selected.isEmpty()) {
                return;
            }
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < selected.size(); i++) {
                if (i > 0) {
                    sb.append('\n');
                }
                sb.append(selected.get(i).getBody());
            }
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("Messages", sb.toString()));
            }
            adapter.clearSelection();
            Snackbar.make(binding.getRoot(), R.string.msg_copied, Snackbar.LENGTH_SHORT).show();
        });
        binding.btnSelectionDelete.setOnClickListener(v -> {
            List<MessageItem> selected = adapter.getSelectedItems();
            if (selected.isEmpty()) {
                return;
            }
            ConfirmDialog.with(this)
                    .title(R.string.dialog_delete_message_title)
                    .message(R.string.dialog_delete_message_body)
                    .buttons(R.string.action_cancel, R.string.action_delete)
                    .onConfirm(checked -> {
                        for (MessageItem item : selected) {
                            prefs.setMessageStarred(item.getId(), false);
                            executor.execute(() -> SmsRepository.deleteMessage(getApplicationContext(), item.getId()));
                        }
                        adapter.clearSelection();
                        loadMessagesAsync();
                    })
                    .show();
        });
        binding.btnSelectionMore.setOnClickListener(v -> showSelectionMenu());
    }

    private void showSelectionMenu() {
        List<MessageItem> selected = adapter.getSelectedItems();
        if (selected.isEmpty()) {
            return;
        }
        boolean allStarred = true;
        for (MessageItem item : selected) {
            if (!prefs.isMessageStarred(item.getId())) {
                allStarred = false;
                break;
            }
        }
        final boolean targetStarred = !allStarred;

        View content = LayoutInflater.from(this).inflate(R.layout.popup_chat_selection_menu, null, false);
        ImageView ivStarIcon = content.findViewById(R.id.ivStarIcon);
        TextView tvStarLabel = content.findViewById(R.id.tvStarLabel);
        if (targetStarred) {
            ivStarIcon.setImageResource(R.drawable.ic_star_outline);
            ivStarIcon.setImageTintList(ContextCompat.getColorStateList(this, R.color.color_text_primary));
            tvStarLabel.setText(R.string.menu_star);
        } else {
            ivStarIcon.setImageResource(R.drawable.ic_action_star);
            ivStarIcon.setImageTintList(ContextCompat.getColorStateList(this, R.color.color_accent_amber));
            tvStarLabel.setText(R.string.menu_unstar);
        }

        PopupWindow popup = new PopupWindow(
                content,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                true
        );
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setElevation(0f); // card in the layout draws its own rounded shadow

        content.findViewById(R.id.menuStar).setOnClickListener(v -> {
            popup.dismiss();
            for (MessageItem item : selected) {
                prefs.setMessageStarred(item.getId(), targetStarred);
                item.setStarred(targetStarred);
            }
            adapter.clearSelection();
            loadMessagesAsync();
            Snackbar.make(
                    binding.getRoot(),
                    targetStarred ? R.string.msg_starred : R.string.msg_unstarred,
                    Snackbar.LENGTH_SHORT
            ).show();
        });
        content.findViewById(R.id.menuShare).setOnClickListener(v -> {
            popup.dismiss();
            shareSelectedMessages(selected);
        });
        content.findViewById(R.id.menuForward).setOnClickListener(v -> {
            popup.dismiss();
            forwardSelectedMessages(selected);
        });

        MenuPopup.showFitted(popup, binding.btnSelectionMore, false);

        // Apply subtle dim backdrop behind the popup card to match design.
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
        forwardIntent.putExtra(EXTRA_DRAFT_TEXT, text);
        startActivity(forwardIntent);
    }

    private void updateSelectionUi(int selectedCount) {
        boolean inSelection = adapter.isSelectionMode();
        if (inSelection) {
            binding.toolbarChat.setVisibility(View.INVISIBLE);
            binding.toolbarSelection.setVisibility(View.VISIBLE);
            binding.tvSelectedCount.setText(getString(R.string.label_selected_count, selectedCount));
        } else {
            binding.toolbarSelection.setVisibility(View.GONE);
            binding.toolbarChat.setVisibility(View.VISIBLE);
        }
    }

    private void setupBackHandling() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (adapter != null && adapter.isSelectionMode()) {
                    adapter.clearSelection();
                } else if (binding.layoutAttachOptions.getVisibility() == View.VISIBLE) {
                    setAttachPanelVisible(false);
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    private void setupContactsList() {
        binding.etRecipient.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        contactAdapter = new ContactAdapter(contact -> {
            address = contact.getPhoneNumber();
            senderName = contact.getName();
            binding.layoutRecipient.setVisibility(View.GONE);
            binding.dividerRecipient.setVisibility(View.GONE);
            binding.dividerToolbar.setVisibility(View.VISIBLE);
            binding.rvContacts.setVisibility(View.GONE);
            binding.tvContactsEmpty.setVisibility(View.GONE);
            binding.rvMessages.setVisibility(View.VISIBLE);
            binding.bottomBarContainer.setVisibility(View.VISIBLE);
            updateToolbarUi();
            updateBlockedBarUi();
            resolveExistingThreadForAddress();
        });
        binding.rvContacts.setLayoutManager(new LinearLayoutManager(this));
        binding.rvContacts.setAdapter(contactAdapter);

        binding.etRecipient.setOnEditorActionListener((v, actionId, event) -> {
            if (ensureRecipient()) {
                updateBlockedBarUi();
                resolveExistingThreadForAddress();
                return true;
            }
            return false;
        });

        binding.etRecipient.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                filterContacts(s != null ? s.toString() : "");
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    private void enterNewMessageContactsMode() {
        binding.rvMessages.setVisibility(View.GONE);
        binding.bottomBarContainer.setVisibility(View.GONE);
        binding.dividerToolbar.setVisibility(View.GONE);
        binding.rvContacts.setVisibility(View.VISIBLE);
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
                == PackageManager.PERMISSION_GRANTED) {
            loadContactsAsync();
        } else {
            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS);
        }
    }

    private void loadContactsAsync() {
        executor.execute(() -> {
            List<ContactItem> loaded = SmsRepository.loadContacts(getApplicationContext());
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                allContacts.clear();
                allContacts.addAll(loaded);
                String query = binding.etRecipient.getText() != null
                        ? binding.etRecipient.getText().toString()
                        : "";
                filterContacts(query);
            });
        });
    }

    private void filterContacts(@NonNull String query) {
        if (binding.rvContacts.getVisibility() != View.VISIBLE) {
            return;
        }
        String trimmed = query.trim().toLowerCase(Locale.getDefault());
        List<ContactItem> filtered;
        if (trimmed.isEmpty()) {
            filtered = new ArrayList<>(allContacts);
        } else {
            filtered = new ArrayList<>();
            for (ContactItem contact : allContacts) {
                if (contact.getName().toLowerCase(Locale.getDefault()).contains(trimmed)
                        || contact.getPhoneNumber().toLowerCase(Locale.getDefault()).contains(trimmed)) {
                    filtered.add(contact);
                }
            }
        }
        contactAdapter.submitContacts(filtered);
        binding.tvContactsEmpty.setText(R.string.empty_contacts);
        binding.tvContactsEmpty.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void showRetrySendDialog(long messageId) {
        String body = null;
        if (adapter != null) {
            for (MessageItem item : adapter.getItems()) {
                if (item.getId() == messageId) {
                    body = item.getBody();
                    break;
                }
            }
        }
        showRetrySendDialog(body, messageId);
    }

    private void showRetrySendDialog(String body, long messageId) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        ConfirmDialog.with(this)
                .title(R.string.dialog_try_again_title)
                .message(R.string.dialog_try_again_message)
                .buttons(R.string.action_cancel, R.string.action_try_again)
                .onConfirm(checked -> {
                    if (!TextUtils.isEmpty(body)) {
                        attemptSend(body, messageId);
                    }
                })
                .show();
    }

    private void createScheduledMessage(@NonNull String body, long scheduledAtMillis) {
        long id = ScheduledMessageStore.nextId(this);
        ScheduledMessage scheduled = new ScheduledMessage(
                id,
                threadId,
                address,
                senderName,
                body,
                scheduledAtMillis
        );
        ScheduledMessageStore.upsert(this, scheduled);
        ScheduleSmsScheduler.schedule(this, scheduled);
        binding.etMessage.setText("");

        Snackbar.make(
                binding.getRoot(),
                getString(R.string.msg_message_scheduled, ScheduleSmsScheduler.formatScheduledTime(scheduledAtMillis)),
                Snackbar.LENGTH_SHORT
        ).show();
        loadMessagesAsync();
    }

    private void showScheduledMessagePopup(@NonNull MessageItem message, @NonNull View anchor) {
        long scheduledId = message.getScheduledId();
        MenuPopup.showBesideAnchor(anchor, R.layout.popup_scheduled_message, itemId -> {
            ScheduledMessage scheduled = ScheduledMessageStore.getById(this, scheduledId);
            if (scheduled == null) {
                loadMessagesAsync();
                return;
            }
            if (itemId == R.id.menuSendNow) {
                ScheduleSmsScheduler.cancel(this, scheduledId);
                ScheduledMessageStore.delete(this, scheduledId);
                loadMessagesAsync();
                attemptSend(scheduled.getBody(), -1L);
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
                            loadMessagesAsync();
                        }
                );
            } else if (itemId == R.id.menuDelete) {
                ScheduleSmsScheduler.cancel(this, scheduledId);
                ScheduledMessageStore.delete(this, scheduledId);
                Snackbar.make(binding.getRoot(), R.string.msg_scheduled_deleted, Snackbar.LENGTH_SHORT).show();
                loadMessagesAsync();
            }
        });
    }

    private void registerSmsSentReceiver() {
        IntentFilter sentFilter = new IntentFilter(ACTION_SMS_SENT);
        IntentFilter scheduledFilter = new IntentFilter(ScheduleSmsScheduler.ACTION_SCHEDULED_UPDATED);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(smsSentReceiver, sentFilter, Context.RECEIVER_NOT_EXPORTED);
            registerReceiver(scheduledUpdatedReceiver, scheduledFilter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(smsSentReceiver, sentFilter);
            registerReceiver(scheduledUpdatedReceiver, scheduledFilter);
        }
    }

    private void resolveExistingThreadForAddress() {
        executor.execute(() -> {
            String foundThreadId = SmsRepository.findThreadIdForAddress(getApplicationContext(), address);
            String resolvedName = TextUtils.isEmpty(senderName)
                    ? SmsRepository.resolveContactName(getApplicationContext(), address)
                    : senderName;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (!TextUtils.isEmpty(resolvedName)) {
                    senderName = resolvedName;
                    updateToolbarUi();
                }
                if (!TextUtils.isEmpty(foundThreadId)) {
                    threadId = foundThreadId;
                    updateBlockedBarUi();
                    loadMessagesAsync();
                }
            });
        });
    }

    private void loadMessagesAsync() {
        final String activeThreadId = threadId;
        final String activeAddress = address;
        executor.execute(() -> {
            List<MessageItem> loaded = new ArrayList<>();
            if (!TextUtils.isEmpty(activeThreadId)) {
                loaded.addAll(SmsRepository.loadMessages(getApplicationContext(), activeThreadId));
            }
            List<ScheduledMessage> scheduledList = ScheduledMessageStore.getForConversation(
                    getApplicationContext(), activeThreadId, activeAddress);
            for (ScheduledMessage scheduled : scheduledList) {
                MessageItem item = new MessageItem(
                        -scheduled.getId(),
                        scheduled.getBody(),
                        scheduled.getScheduledAtMillis(),
                        true,
                        MessageItem.Status.SCHEDULED,
                        ScheduleSmsScheduler.formatScheduledTime(scheduled.getScheduledAtMillis()),
                        null
                );
                item.setScheduledId(scheduled.getId());
                item.setScheduledAtMillis(scheduled.getScheduledAtMillis());
                loaded.add(item);
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                adapter.submitList(loaded);
                if (!loaded.isEmpty()) {
                    binding.rvMessages.scrollToPosition(loaded.size() - 1);
                }
            });
            if (!TextUtils.isEmpty(activeThreadId)) {
                SmsRepository.markThreadAsRead(getApplicationContext(), activeThreadId);
            }
        });
    }

    private void attemptSend(@NonNull String body, long retryMessageId) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            pendingSendBody = body;
            pendingRetryMessageId = retryMessageId;
            sendPermissionLauncher.launch(Manifest.permission.SEND_SMS);
            return;
        }
        dispatchSms(body, retryMessageId);
    }

    private void dispatchSms(@NonNull String body, long existingMessageId) {
        final String targetAddress = address;
        executor.execute(() -> {
            long messageId = existingMessageId;
            if (messageId <= 0) {
                messageId = SmsRepository.insertOutgoingSms(
                        getApplicationContext(),
                        targetAddress,
                        body,
                        Telephony.Sms.MESSAGE_TYPE_OUTBOX
                );
            } else {
                SmsRepository.updateSmsType(
                        getApplicationContext(),
                        messageId,
                        Telephony.Sms.MESSAGE_TYPE_OUTBOX
                );
            }

            if (TextUtils.isEmpty(threadId)) {
                String found = SmsRepository.findThreadIdForAddress(getApplicationContext(), targetAddress);
                if (!TextUtils.isEmpty(found)) {
                    threadId = found;
                }
            }

            final long finalMessageId = messageId;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (existingMessageId > 0) {
                    adapter.updateMessageStatus(existingMessageId, MessageItem.Status.SENDING);
                } else {
                    long now = System.currentTimeMillis();
                    String time = new SimpleDateFormat("h:mm a", Locale.getDefault()).format(new Date(now));
                    MessageItem item = new MessageItem(
                            finalMessageId,
                            body,
                            now,
                            true,
                            MessageItem.Status.SENDING,
                            time,
                            null
                    );
                    adapter.addMessage(item);
                    binding.rvMessages.smoothScrollToPosition(adapter.getItemCount() - 1);
                }
            });

            sendViaSmsManager(targetAddress, body, finalMessageId);
        });
    }

    private void sendViaSmsManager(@NonNull String targetAddress, @NonNull String body, long messageId) {
        try {
            SmsManager smsManager;
            if (selectedSubscriptionId != -1) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SmsManager base = getSystemService(SmsManager.class);
                    smsManager = base != null ? base.createForSubscriptionId(selectedSubscriptionId) : null;
                } else {
                    smsManager = SmsManager.getSmsManagerForSubscriptionId(selectedSubscriptionId);
                }
            } else {
                smsManager = getSystemService(SmsManager.class);
            }
            if (smsManager == null) {
                markMessageFailed(messageId);
                return;
            }

            ArrayList<String> parts = smsManager.divideMessage(body);
            if (parts.size() > 1) {
                ArrayList<PendingIntent> sentIntents = new ArrayList<>();
                for (int i = 0; i < parts.size(); i++) {
                    sentIntents.add(createSentPendingIntent(messageId, i));
                }
                smsManager.sendMultipartTextMessage(targetAddress, null, parts, sentIntents, null);
            } else {
                PendingIntent sentIntent = createSentPendingIntent(messageId, 0);
                smsManager.sendTextMessage(targetAddress, null, body, sentIntent, null);
            }
        } catch (SecurityException | IllegalArgumentException e) {
            markMessageFailed(messageId);
        }
    }

    private PendingIntent createSentPendingIntent(long messageId, int partIndex) {
        Intent sentIntent = new Intent(ACTION_SMS_SENT);
        sentIntent.setPackage(getPackageName());
        sentIntent.putExtra(EXTRA_MESSAGE_ID, messageId);
        int requestCode = (int) ((messageId * 31L + partIndex) & 0x7fffffff);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(this, requestCode, sentIntent, flags);
    }

    private void markMessageFailed(long messageId) {
        if (messageId > 0) {
            SmsRepository.updateSmsType(getApplicationContext(), messageId, Telephony.Sms.MESSAGE_TYPE_FAILED);
        }
        runOnUiThread(() -> {
            if (!isFinishing() && !isDestroyed()) {
                adapter.updateMessageStatus(messageId, MessageItem.Status.FAILED);
                showRetrySendDialog(messageId);
            }
        });
    }

    private void showMessageActionPopup(@NonNull MessageItem message, @NonNull View anchor, int position) {
        boolean isStarred = prefs.isMessageStarred(message.getId());
        MenuPopup.show(
                anchor,
                R.layout.popup_chat_message,
                false,
                content -> {
                    TextView tvStar = content.findViewById(R.id.menuToggleStar);
                    if (tvStar != null) {
                        tvStar.setText(isStarred ? R.string.menu_unstar : R.string.menu_star);
                    }
                },
                itemId -> {
                    if (itemId == R.id.menuToggleStar) {
                        boolean newState = !isStarred;
                        prefs.setMessageStarred(message.getId(), newState);
                        message.setStarred(newState);
                        adapter.updateMessageStarred(message.getId(), newState);
                        Snackbar.make(
                                binding.getRoot(),
                                newState ? R.string.msg_starred : R.string.msg_unstarred,
                                Snackbar.LENGTH_SHORT
                        ).show();
                    } else if (itemId == R.id.menuDelete) {
                        confirmDeleteMessage(message, position);
                    }
                }
        );
    }

    private void confirmDeleteMessage(@NonNull MessageItem message, int position) {
        DialogFonts.apply(new AlertDialog.Builder(this)
                .setTitle(R.string.action_delete)
                .setMessage(message.getBody())
                .setPositiveButton(R.string.action_delete, (d, which) -> {
                    prefs.setMessageStarred(message.getId(), false);
                    executor.execute(() -> SmsRepository.deleteMessage(getApplicationContext(), message.getId()));
                    adapter.removeAt(position);
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show());
    }

    private void handleMessageLinkClick(@NonNull String url, @NonNull MessageItem message) {
        if (message.isOutgoing()) {
            LinkSafetyChecker.openUrlInBrowser(this, url);
            return;
        }

        final String senderAddress = address;
        executor.execute(() -> {
            final boolean isKnownContact = !TextUtils.isEmpty(senderAddress)
                    && !TextUtils.isEmpty(SmsRepository.resolveContactName(getApplicationContext(), senderAddress));
            LinkSafetyChecker.checkUrlAsync(getApplicationContext(), url, result -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (result.riskLevel == LinkSafetyChecker.RiskLevel.HARMFUL) {
                    showHarmfulLinkDialog(result.normalizedUrl);
                } else if (!isKnownContact) {
                    showUnknownSenderLinkDialog(result.normalizedUrl);
                } else {
                    LinkSafetyChecker.openUrlInBrowser(this, result.normalizedUrl);
                }
            });
        });
    }

    private void showUnknownSenderLinkDialog(@NonNull String url) {
        ConfirmDialog.with(this)
                .title(R.string.dialog_unknown_link_title)
                .message(R.string.dialog_unknown_link_message)
                .buttons(R.string.action_cancel, R.string.action_open_link)
                .onConfirm(checked -> LinkSafetyChecker.openUrlInBrowser(this, url))
                .show();
    }

    private void showHarmfulLinkDialog(@NonNull String url) {
        ConfirmDialog.with(this)
                .icon(R.drawable.ic_warning_triangle)
                .title(R.string.dialog_harmful_link_title)
                .message(getString(R.string.dialog_harmful_link_message, url))
                .buttons(R.string.action_cancel, R.string.action_open_anyway)
                .positiveColor(R.color.color_error)
                .onConfirm(checked -> LinkSafetyChecker.openUrlInBrowser(this, url))
                .show();
    }

    private void dialCurrentContact() {
        if (TextUtils.isEmpty(address)) {
            return;
        }
        Intent dialIntent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + address));
        startActivity(dialIntent);
    }

    private void showMoreMenu() {
        PopupMenu menu = new PopupMenu(this, binding.btnMore);
        if (!TextUtils.isEmpty(address)) {
            menu.getMenu().add(0, 1, 0, "Call");
        }
        if (!TextUtils.isEmpty(threadId)) {
            menu.getMenu().add(0, 2, 1, R.string.action_delete);
        }
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                dialCurrentContact();
                return true;
            } else if (item.getItemId() == 2) {
                DialogFonts.apply(new AlertDialog.Builder(this)
                        .setTitle(R.string.action_delete)
                        .setMessage("Delete this entire conversation?")
                        .setPositiveButton(R.string.action_delete, (d, which) ->
                                executor.execute(() -> {
                                    SmsRepository.deleteThread(getApplicationContext(), threadId);
                                    runOnUiThread(this::finish);
                                })
                        )
                        .setNegativeButton(R.string.action_cancel, null)
                        .show());
                return true;
            }
            return false;
        });
        menu.show();
    }
}
