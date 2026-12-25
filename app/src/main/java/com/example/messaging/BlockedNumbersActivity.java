package com.example.messaging;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.messaging.adapter.BlockedNumberAdapter;
import com.example.messaging.databinding.ActivityBlockedNumbersBinding;
import com.example.messaging.helper.AppPreferences;
import com.example.messaging.ui.ConfirmDialog;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Blocked numbers management screen with empty state, live search filtering,
 * remove button, and add-number dialog.
 */
public class BlockedNumbersActivity extends BaseActivity {

    private ActivityBlockedNumbersBinding binding;
    private BlockedNumberAdapter adapter;
    private AppPreferences prefs;

    private final List<String> allNumbers = new ArrayList<>();
    private String currentQuery = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = new AppPreferences(this);
        binding = ActivityBlockedNumbersBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());


        binding.btnBack.setOnClickListener(v -> finish());
        binding.fabAddNumber.setOnClickListener(v -> showAddNumberDialog());

        adapter = new BlockedNumberAdapter(new ArrayList<>(), this::confirmRemoveNumber);
        binding.rvBlockedNumbers.setLayoutManager(new LinearLayoutManager(this));
        binding.rvBlockedNumbers.setAdapter(adapter);

        setupSearch();
        setupBackHandling();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadNumbers();
    }

    private void loadNumbers() {
        allNumbers.clear();
        allNumbers.addAll(prefs.getBlockedNumbers());
        Collections.sort(allNumbers);
        applyFilter(currentQuery);
    }

    private void applyFilter(@NonNull String query) {
        currentQuery = query.trim();
        List<String> filtered;
        if (currentQuery.isEmpty()) {
            filtered = new ArrayList<>(allNumbers);
        } else {
            String normalizedQuery = AppPreferences.normalizeNumber(currentQuery).toLowerCase(Locale.getDefault());
            String rawLower = currentQuery.toLowerCase(Locale.getDefault());
            filtered = new ArrayList<>();
            for (String number : allNumbers) {
                String normalizedNumber = AppPreferences.normalizeNumber(number).toLowerCase(Locale.getDefault());
                String numberLower = number.toLowerCase(Locale.getDefault());
                if ((!normalizedQuery.isEmpty() && normalizedNumber.contains(normalizedQuery))
                        || numberLower.contains(rawLower)) {
                    filtered.add(number);
                }
            }
        }

        adapter.submitList(filtered);
        boolean isEmpty = filtered.isEmpty();
        binding.tvEmptyState.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        binding.rvBlockedNumbers.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
        if (isEmpty) {
            binding.tvEmptyState.setText(
                    currentQuery.isEmpty() ? R.string.empty_blocked_numbers : R.string.empty_blocked_numbers_search
            );
        }
    }

    private void setupSearch() {
        binding.btnSearch.setOnClickListener(v -> openSearch());
        binding.btnCloseSearch.setOnClickListener(v -> closeSearch());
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
        binding.searchBarContainer.setVisibility(View.VISIBLE);
        binding.etSearch.requestFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.showSoftInput(binding.etSearch, InputMethodManager.SHOW_IMPLICIT);
        }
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

    private void setupBackHandling() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (binding.searchBarContainer.getVisibility() == View.VISIBLE) {
                    closeSearch();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    private void confirmRemoveNumber(@NonNull String number) {
        ConfirmDialog.with(this)
                .title(R.string.dialog_unblock_number_title)
                .message(getString(R.string.dialog_unblock_number_message, number))
                .buttons(R.string.action_cancel, R.string.action_unblock)
                .onConfirm(optionChecked -> {
                    prefs.removeBlockedNumber(number);
                    loadNumbers();
                    Snackbar.make(binding.getRoot(), R.string.msg_number_unblocked, Snackbar.LENGTH_SHORT).show();
                })
                .show();
    }

    private void showAddNumberDialog() {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_add_blocked_number, null);
        dialog.setContentView(view);

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        EditText etNumber = view.findViewById(R.id.etPhoneNumber);
        view.findViewById(R.id.btnDialogNegative).setOnClickListener(v -> dialog.dismiss());
        view.findViewById(R.id.btnDialogPositive).setOnClickListener(v -> {
            String raw = etNumber.getText() != null ? etNumber.getText().toString().trim() : "";
            if (raw.isEmpty()) {
                etNumber.requestFocus();
                Snackbar.make(binding.getRoot(), R.string.msg_enter_valid_number, Snackbar.LENGTH_SHORT).show();
                return;
            }
            boolean added = prefs.addBlockedNumber(raw);
            dialog.dismiss();
            if (added) {
                loadNumbers();
                Snackbar.make(binding.getRoot(), R.string.msg_number_blocked, Snackbar.LENGTH_SHORT).show();
            } else {
                Snackbar.make(binding.getRoot(), R.string.msg_number_already_blocked, Snackbar.LENGTH_SHORT).show();
            }
        });

        dialog.show();
    }
}
