package com.example.messaging;

import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.example.messaging.databinding.ActivityAfterCallPermissionBinding;
import com.example.messaging.helper.AppPreferences;
import com.google.android.material.snackbar.Snackbar;

/**
 * Screen 4: AfterCallPermissionActivity (Figma node 1:75 - Permission_sc).
 * Opens the "Display over other apps" settings screen when btnAgreeContinue is tapped.
 */
public class AfterCallPermissionActivity extends BaseActivity {

    public static final String EXTRA_RETURN_TO_CALLER = "extra_return_to_caller";

    private ActivityAfterCallPermissionBinding binding;
    private AppPreferences prefs;
    private boolean navigated = false;

    private final ActivityResultLauncher<Intent> overlaySettingsLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.StartActivityForResult(),
                    result -> {
                        if (canDrawOverlays()) {
                            finishAndNavigateToMain();
                        } else if (binding != null) {
                            Snackbar.make(
                                    binding.getRoot(),
                                    R.string.desc_permission_overlay,
                                    Snackbar.LENGTH_SHORT
                            ).show();
                        }
                    }
            );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = new AppPreferences(this);

        binding = ActivityAfterCallPermissionBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.btnAgreeContinue.setOnClickListener(v -> openOverlaySettings());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (binding != null && canDrawOverlays()) {
            finishAndNavigateToMain();
        }
    }

    private boolean canDrawOverlays() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this);
    }

    private void openOverlaySettings() {
        if (canDrawOverlays()) {
            finishAndNavigateToMain();
            return;
        }
        Intent intent = new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())
        );
        overlaySettingsLauncher.launch(intent);
    }

    private void finishAndNavigateToMain() {
        if (navigated) {
            return;
        }
        navigated = true;
        prefs.setAfterCallPrompted(true);
        if (getIntent() != null && getIntent().getBooleanExtra(EXTRA_RETURN_TO_CALLER, false)) {
            finish();
            return;
        }
        startActivity(new Intent(AfterCallPermissionActivity.this, MainActivity.class));
        finish();
    }
}
