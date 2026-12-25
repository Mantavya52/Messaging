package com.example.messaging;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.example.messaging.databinding.ActivityPermissionBinding;
import com.example.messaging.helper.AppPreferences;
import com.example.messaging.helper.SmsRoleHelper;
import com.google.android.material.snackbar.Snackbar;

/**
 * Screen 3: PermissionActivity - Default SMS App (Figma node 1:5 - Permission_sc).
 */
public class PermissionActivity extends BaseActivity {

    private ActivityPermissionBinding binding;
    private AppPreferences prefs;

    private final ActivityResultLauncher<Intent> defaultSmsLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (SmsRoleHelper.isDefaultSmsApp(this)) {
                    navigateNext();
                } else {
                    Snackbar.make(
                            binding.getRoot(),
                            R.string.desc_permission_default_sms,
                            Snackbar.LENGTH_SHORT
                    ).show();
                }
            }
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = new AppPreferences(this);
        if (SmsRoleHelper.isDefaultSmsApp(this)) {
            navigateNext();
            return;
        }

        binding = ActivityPermissionBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());


        binding.btnSetDefaultSms.setOnClickListener(v -> requestDefaultSmsRole());
    }

    private void requestDefaultSmsRole() {
        Intent roleIntent = SmsRoleHelper.createRequestDefaultSmsIntent(this);
        if (roleIntent != null) {
            defaultSmsLauncher.launch(roleIntent);
        } else {
            // Device does not support SMS role (e.g., Wi-Fi-only tablet).
            navigateNext();
        }
    }

    private void navigateNext() {
        Class<?> nextScreen;
        boolean needsOverlay = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && !Settings.canDrawOverlays(this);
        if (!prefs.isAfterCallPrompted() || needsOverlay) {
            nextScreen = AfterCallPermissionActivity.class;
        } else {
            nextScreen = MainActivity.class;
        }
        startActivity(new Intent(PermissionActivity.this, nextScreen));
        finish();
    }
}
