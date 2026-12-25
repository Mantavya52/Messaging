package com.example.messaging;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.EditorInfo;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.messaging.adapter.ContactAdapter;
import com.example.messaging.data.SmsRepository;
import com.example.messaging.databinding.ActivitySearchBinding;
import com.example.messaging.model.ContactItem;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * In-app search screen displaying contacts grouped alphabetically (A, B, C...).
 */
public class SearchActivity extends BaseActivity {

    public static final String EXTRA_PICK_MODE = "extra_pick_mode";
    public static final String EXTRA_PICKED_NAME = "extra_picked_name";
    public static final String EXTRA_PICKED_PHONE = "extra_picked_phone";

    private ActivitySearchBinding binding;
    private ContactAdapter contactAdapter;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final List<ContactItem> allContacts = new ArrayList<>();

    private final ActivityResultLauncher<String> contactsPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    loadContactsAsync();
                } else {
                    updateEmptyState(true, getString(R.string.msg_contacts_permission_required));
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivitySearchBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setupToolbar();
        setupContactsList();
        ensureContactsPermissionAndLoad();
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    private void setupToolbar() {
        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnClearSearch.setOnClickListener(v -> binding.etSearch.setText(""));

        binding.etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                applyFilter(v.getText() != null ? v.getText().toString() : "");
                return true;
            }
            return false;
        });

        binding.etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String query = s != null ? s.toString() : "";
                binding.btnClearSearch.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
                applyFilter(query);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    private void setupContactsList() {
        boolean pickMode = getIntent() != null && getIntent().getBooleanExtra(EXTRA_PICK_MODE, false);
        contactAdapter = new ContactAdapter(contact -> {
            if (pickMode) {
                Intent result = new Intent();
                result.putExtra(EXTRA_PICKED_NAME, contact.getName());
                result.putExtra(EXTRA_PICKED_PHONE, contact.getPhoneNumber());
                setResult(RESULT_OK, result);
                finish();
                return;
            }
            Intent chatIntent = new Intent(SearchActivity.this, ChatActivity.class);
            chatIntent.putExtra(ChatActivity.EXTRA_ADDRESS, contact.getPhoneNumber());
            chatIntent.putExtra(ChatActivity.EXTRA_SENDER_NAME, contact.getName());
            startActivity(chatIntent);
            finish();
        });
        binding.rvContacts.setLayoutManager(new LinearLayoutManager(this));
        binding.rvContacts.setAdapter(contactAdapter);
    }

    private void ensureContactsPermissionAndLoad() {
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
                String currentQuery = binding.etSearch.getText() != null
                        ? binding.etSearch.getText().toString()
                        : "";
                applyFilter(currentQuery);
            });
        });
    }

    private void applyFilter(@NonNull String query) {
        String trimmed = query.trim().toLowerCase(Locale.getDefault());
        String digitsOnly = trimmed.replaceAll("[^0-9]", "");
        List<ContactItem> filtered;

        if (trimmed.isEmpty()) {
            filtered = new ArrayList<>(allContacts);
        } else {
            filtered = new ArrayList<>();
            for (ContactItem contact : allContacts) {
                String nameLower = contact.getName().toLowerCase(Locale.getDefault());
                String phoneLower = contact.getPhoneNumber().toLowerCase(Locale.getDefault());
                String phoneDigits = phoneLower.replaceAll("[^0-9]", "");

                boolean matchesName = nameLower.contains(trimmed);
                boolean matchesPhone = phoneLower.contains(trimmed)
                        || (!digitsOnly.isEmpty() && phoneDigits.contains(digitsOnly));

                if (matchesName || matchesPhone) {
                    filtered.add(contact);
                }
            }
        }

        contactAdapter.submitContacts(filtered);
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
                != PackageManager.PERMISSION_GRANTED) {
            updateEmptyState(true, getString(R.string.msg_contacts_permission_required));
        } else {
            updateEmptyState(filtered.isEmpty(), getString(R.string.empty_contacts));
        }
    }

    private void updateEmptyState(boolean isEmpty, @NonNull String message) {
        binding.tvEmptyState.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        if (isEmpty) {
            binding.tvEmptyState.setText(message);
        }
    }
}
