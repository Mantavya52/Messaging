package com.example.messaging;

import android.content.Intent;
import android.os.Bundle;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.example.messaging.databinding.ActivityAfterCallFeaturesBinding;
import com.example.messaging.helper.AfterCallHelper;
import com.example.messaging.helper.AppPreferences;
import com.example.messaging.ui.ConfirmDialog;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.snackbar.Snackbar;

/**
 * After call features toggle screen (Missed call / No answer / Complete call).
 */
public class AfterCallFeaturesActivity extends BaseActivity {

    private static final int TOGGLE_NONE = 0;
    private static final int TOGGLE_MISSED = AfterCallHelper.CALL_TYPE_MISSED;
    private static final int TOGGLE_NO_ANSWER = AfterCallHelper.CALL_TYPE_NO_ANSWER;
    private static final int TOGGLE_COMPLETE = AfterCallHelper.CALL_TYPE_COMPLETE;

    private ActivityAfterCallFeaturesBinding binding;
    private AppPreferences prefs;
    private int pendingToggle = TOGGLE_NONE;
    private boolean updatingSwitches = false;
    private boolean openedOverlayThisVisit = false;

    private final ActivityResultLauncher<String[]> permissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(),
            result -> {
                if (AfterCallHelper.hasRequiredPermissions(this)) {
                    if (pendingToggle != TOGGLE_NONE) {
                        applyToggle(pendingToggle, true);
                        pendingToggle = TOGGLE_NONE;
                    }
                    maybeOpenOverlayPermissionScreen();
                } else {
                    if (pendingToggle != TOGGLE_NONE) {
                        applyToggle(pendingToggle, false);
                        pendingToggle = TOGGLE_NONE;
                    }
                    Snackbar.make(
                            binding.getRoot(),
                            R.string.after_call_permission_required_msg,
                            Snackbar.LENGTH_LONG
                    ).show();
                }
            }
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = new AppPreferences(this);
        binding = ActivityAfterCallFeaturesBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.btnBack.setOnClickListener(v -> finish());

        syncSwitchesFromPrefs();

        binding.switchMissedCall.setOnCheckedChangeListener((buttonView, isChecked) ->
                onToggleChanged(TOGGLE_MISSED, isChecked)
        );
        binding.switchNoAnswer.setOnCheckedChangeListener((buttonView, isChecked) ->
                onToggleChanged(TOGGLE_NO_ANSWER, isChecked)
        );
        binding.switchCompleteCall.setOnCheckedChangeListener((buttonView, isChecked) ->
                onToggleChanged(TOGGLE_COMPLETE, isChecked)
        );

        binding.rowMissedCall.setOnClickListener(v -> binding.switchMissedCall.toggle());
        binding.rowNoAnswer.setOnClickListener(v -> binding.switchNoAnswer.toggle());
        binding.rowCompleteCall.setOnClickListener(v -> binding.switchCompleteCall.toggle());

        if (isAnyToggleEnabled()) {
            if (!AfterCallHelper.hasRequiredPermissions(this)) {
                showPermissionDialog(TOGGLE_NONE);
            } else {
                maybeOpenOverlayPermissionScreen();
            }
        }
    }

    private void onToggleChanged(int toggleType, boolean isChecked) {
        if (updatingSwitches) {
            return;
        }
        if (isChecked && !AfterCallHelper.hasRequiredPermissions(this)) {
            setSwitchCheckedSilently(toggleType, false);
            showPermissionDialog(toggleType);
            return;
        }
        applyToggle(toggleType, isChecked);
        if (isChecked) {
            maybeOpenOverlayPermissionScreen();
        }
    }

    private void maybeOpenOverlayPermissionScreen() {
        if (openedOverlayThisVisit || AfterCallHelper.canLaunchDirectly(this)) {
            return;
        }
        openedOverlayThisVisit = true;
        Intent intent = new Intent(this, AfterCallPermissionActivity.class);
        intent.putExtra(AfterCallPermissionActivity.EXTRA_RETURN_TO_CALLER, true);
        startActivity(intent);
    }

    private void showPermissionDialog(int toggleToEnableAfterGrant) {
        pendingToggle = toggleToEnableAfterGrant;
        ConfirmDialog.with(this)
                .title(R.string.after_call_permission_title)
                .message(R.string.after_call_permission_message)
                .buttons(R.string.action_cancel, R.string.after_call_permission_allow)
                .onConfirm(ignored -> {
                    String[] missing = AfterCallHelper.getMissingPermissions(this);
                    if (missing.length > 0) {
                        permissionLauncher.launch(missing);
                    } else if (pendingToggle != TOGGLE_NONE) {
                        applyToggle(pendingToggle, true);
                        pendingToggle = TOGGLE_NONE;
                    }
                })
                .show();
    }

    private void applyToggle(int toggleType, boolean enabled) {
        if (toggleType == TOGGLE_MISSED) {
            prefs.setAfterCallMissedEnabled(enabled);
        } else if (toggleType == TOGGLE_NO_ANSWER) {
            prefs.setAfterCallNoAnswerEnabled(enabled);
        } else if (toggleType == TOGGLE_COMPLETE) {
            prefs.setAfterCallCompleteEnabled(enabled);
        }
        setSwitchCheckedSilently(toggleType, enabled);
    }

    private void setSwitchCheckedSilently(int toggleType, boolean checked) {
        MaterialSwitch target = null;
        if (toggleType == TOGGLE_MISSED) {
            target = binding.switchMissedCall;
        } else if (toggleType == TOGGLE_NO_ANSWER) {
            target = binding.switchNoAnswer;
        } else if (toggleType == TOGGLE_COMPLETE) {
            target = binding.switchCompleteCall;
        }
        if (target == null) {
            return;
        }
        updatingSwitches = true;
        target.setChecked(checked);
        updatingSwitches = false;
    }

    private void syncSwitchesFromPrefs() {
        updatingSwitches = true;
        binding.switchMissedCall.setChecked(prefs.isAfterCallMissedEnabled());
        binding.switchNoAnswer.setChecked(prefs.isAfterCallNoAnswerEnabled());
        binding.switchCompleteCall.setChecked(prefs.isAfterCallCompleteEnabled());
        updatingSwitches = false;
    }

    private boolean isAnyToggleEnabled() {
        return prefs.isAfterCallMissedEnabled()
                || prefs.isAfterCallNoAnswerEnabled()
                || prefs.isAfterCallCompleteEnabled();
    }
}
