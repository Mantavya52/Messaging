package com.example.messaging;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Build;
import android.os.Looper;
import android.provider.Settings;


import com.example.messaging.data.SmsRepository;
import com.example.messaging.databinding.ActivitySplashBinding;
import com.example.messaging.helper.AppPreferences;
import com.example.messaging.helper.SmsRoleHelper;

/**
 * Screen 1: SplashActivity (Figma node 1:2 - Splash_sc).
 */
public class SplashActivity extends BaseActivity {

    private static final long SPLASH_DELAY_MS = 1500L;

    private AppPreferences prefs;
    private final Handler navigationHandler = new Handler(Looper.getMainLooper());
    private final Runnable navigateNext = () -> {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        Class<?> nextScreen;
        if (!prefs.isLanguageSelected()) {
            nextScreen = LanguageActivity.class;
        } else if (!SmsRoleHelper.isDefaultSmsApp(this)) {
            nextScreen = PermissionActivity.class;
        } else if (!prefs.isAfterCallPrompted()
                || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this))) {
            nextScreen = AfterCallPermissionActivity.class;
        } else {
            nextScreen = MainActivity.class;
        }
        startActivity(new Intent(SplashActivity.this, nextScreen));
        finish();
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        prefs = new AppPreferences(this);
        prefs.applySavedTheme();
        prefs.applySavedLocale();

        super.onCreate(savedInstanceState);

        ActivitySplashBinding binding = ActivitySplashBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // Warm up conversation & contact caches during the splash delay.
        boolean hasOverlay = Build.VERSION.SDK_INT < Build.VERSION_CODES.M
                || Settings.canDrawOverlays(this);
        if (prefs.isLanguageSelected()
                && SmsRoleHelper.isDefaultSmsApp(this)
                && hasOverlay
                && prefs.isAfterCallPrompted()) {
            SmsRepository.preloadConversations(this);
        }

        navigationHandler.postDelayed(navigateNext, SPLASH_DELAY_MS);
    }

    @Override
    protected void onDestroy() {
        navigationHandler.removeCallbacks(navigateNext);
        super.onDestroy();
    }
}
