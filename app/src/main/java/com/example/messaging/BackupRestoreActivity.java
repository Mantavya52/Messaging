package com.example.messaging;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.messaging.data.SmsBackupStore;
import com.example.messaging.databinding.ActivityBackupRestoreBinding;
import com.example.messaging.helper.SmsRoleHelper;
import com.google.android.material.snackbar.Snackbar;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Backup & Restore screen matching the Figma layout:
 * one-tap local JSON backup and restore of SMS messages in app-internal storage.
 */
public class BackupRestoreActivity extends BaseActivity {

    private ActivityBackupRestoreBinding binding;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private boolean pendingBackup;
    private boolean isBusy;

    private final ActivityResultLauncher<String> readSmsLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),
            granted -> {
                if (granted && pendingBackup) {
                    pendingBackup = false;
                    performBackup();
                } else {
                    pendingBackup = false;
                    Snackbar.make(binding.getRoot(), R.string.msg_sms_permission_required_backup, Snackbar.LENGTH_SHORT).show();
                }
            }
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivityBackupRestoreBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());


        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnMessageBackup.setOnClickListener(v -> onBackupClicked());
        binding.btnRestoreNow.setOnClickListener(v -> onRestoreClicked());
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    private void onBackupClicked() {
        if (isBusy) {
            return;
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            pendingBackup = true;
            readSmsLauncher.launch(Manifest.permission.READ_SMS);
            return;
        }
        performBackup();
    }

    private void performBackup() {
        setBusy(true);
        Snackbar.make(binding.getRoot(), R.string.msg_backup_in_progress, Snackbar.LENGTH_SHORT).show();
        executor.execute(() -> {
            SmsBackupStore.BackupResult result = SmsBackupStore.backupMessages(getApplicationContext());
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                setBusy(false);
                if (result.noPermission) {
                    Snackbar.make(binding.getRoot(), R.string.msg_sms_permission_required_backup, Snackbar.LENGTH_SHORT).show();
                } else if (!result.success) {
                    Snackbar.make(binding.getRoot(), R.string.msg_backup_failed, Snackbar.LENGTH_SHORT).show();
                } else if (result.count == 0) {
                    Snackbar.make(binding.getRoot(), R.string.msg_backup_empty, Snackbar.LENGTH_SHORT).show();
                } else {
                    Snackbar.make(
                            binding.getRoot(),
                            getString(R.string.msg_backup_success, result.count),
                            Snackbar.LENGTH_SHORT
                    ).show();
                }
            });
        });
    }

    private void onRestoreClicked() {
        if (isBusy) {
            return;
        }
        if (!SmsBackupStore.hasBackup(this)) {
            Snackbar.make(binding.getRoot(), R.string.msg_no_backup_found, Snackbar.LENGTH_SHORT).show();
            return;
        }
        if (!SmsRoleHelper.isDefaultSmsApp(this)) {
            Snackbar.make(binding.getRoot(), R.string.msg_default_sms_required_restore, Snackbar.LENGTH_LONG).show();
            return;
        }
        setBusy(true);
        Snackbar.make(binding.getRoot(), R.string.msg_restore_in_progress, Snackbar.LENGTH_SHORT).show();
        executor.execute(() -> {
            SmsBackupStore.RestoreResult result = SmsBackupStore.restoreMessages(getApplicationContext());
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                setBusy(false);
                if (result.noBackup) {
                    Snackbar.make(binding.getRoot(), R.string.msg_no_backup_found, Snackbar.LENGTH_SHORT).show();
                } else if (result.noPermission) {
                    Snackbar.make(binding.getRoot(), R.string.msg_default_sms_required_restore, Snackbar.LENGTH_LONG).show();
                } else if (!result.success) {
                    Snackbar.make(binding.getRoot(), R.string.msg_restore_failed, Snackbar.LENGTH_SHORT).show();
                } else if (result.restoredCount == 0) {
                    Snackbar.make(binding.getRoot(), R.string.msg_restore_up_to_date, Snackbar.LENGTH_SHORT).show();
                } else {
                    Snackbar.make(
                            binding.getRoot(),
                            getString(R.string.msg_restore_success, result.restoredCount),
                            Snackbar.LENGTH_SHORT
                    ).show();
                }
            });
        });
    }

    private void setBusy(boolean busy) {
        isBusy = busy;
        binding.btnMessageBackup.setEnabled(!busy);
        binding.btnRestoreNow.setEnabled(!busy);
        binding.progressBar.setVisibility(busy ? View.VISIBLE : View.INVISIBLE);
    }
}
