package com.example.messaging;

import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;

import androidx.annotation.NonNull;

import com.example.messaging.databinding.ActivitySettingsBinding;
import com.example.messaging.helper.AppPreferences;
import com.google.android.material.snackbar.Snackbar;

import java.util.HashMap;
import java.util.Map;

/**
 * Settings screen matching the Figma Settings design.
 */
public class SettingsActivity extends BaseActivity {

    private ActivitySettingsBinding binding;
    private AppPreferences prefs;

    private static final Map<String, String> LANGUAGE_NAMES = new HashMap<>();

    static {
        LANGUAGE_NAMES.put("en", "English");
        LANGUAGE_NAMES.put("hi", "हिंदी");
        LANGUAGE_NAMES.put("ru", "Русский");
        LANGUAGE_NAMES.put("es", "Española");
        LANGUAGE_NAMES.put("fr", "Français");
        LANGUAGE_NAMES.put("de", "Deutsch");
        LANGUAGE_NAMES.put("in", "Indonesia");
        LANGUAGE_NAMES.put("ja", "日本語");
        LANGUAGE_NAMES.put("zh", "中国人");
        LANGUAGE_NAMES.put("ko", "한국인");
        LANGUAGE_NAMES.put("vi", "Việt Nam");
        LANGUAGE_NAMES.put("pt", "Português");
        LANGUAGE_NAMES.put("ar", "عربي");
        LANGUAGE_NAMES.put("tr", "Türkçe");
        LANGUAGE_NAMES.put("pl", "Polski");
        LANGUAGE_NAMES.put("it", "Italiana");
        LANGUAGE_NAMES.put("fil", "Filipino");
        LANGUAGE_NAMES.put("uk", "українська");
        LANGUAGE_NAMES.put("th", "ไทย");
        LANGUAGE_NAMES.put("af", "Afrikaans");
        LANGUAGE_NAMES.put("bn", "বাংলা");
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = new AppPreferences(this);
        binding = ActivitySettingsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());


        setupVersionLabel();
        setupClickListeners();
        updateSummaryLabels();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (binding != null && prefs != null) {
            updateSummaryLabels();
        }
    }

    private void setupVersionLabel() {
        String versionName = "1.0";
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (info.versionName != null && !info.versionName.isEmpty()) {
                versionName = info.versionName;
            }
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        binding.tvAppVersion.setText(getString(R.string.settings_version_format, versionName));
    }

    private void setupClickListeners() {
        binding.btnBack.setOnClickListener(v -> finish());

        binding.rowLanguage.setOnClickListener(v -> {
            Intent intent = new Intent(this, LanguageActivity.class);
            intent.putExtra(LanguageActivity.EXTRA_FROM_SETTINGS, true);
            startActivity(intent);
        });

        binding.rowThemeMode.setOnClickListener(v ->
                startActivity(new Intent(this, ThemeModeActivity.class))
        );

        binding.rowFontSize.setOnClickListener(v ->
                startActivity(new Intent(this, FontSizeActivity.class))
        );

        binding.rowAfterCall.setOnClickListener(v ->
                startActivity(new Intent(this, AfterCallFeaturesActivity.class))
        );

        binding.rowSwipeActions.setOnClickListener(v ->
                startActivity(new Intent(this, SwipeActionsActivity.class))
        );

        binding.rowRateUs.setOnClickListener(v -> showComingSoon(R.string.settings_rate_us));
        binding.rowShare.setOnClickListener(v -> showComingSoon(R.string.settings_share_with_friends));
        binding.rowPrivacyPolicy.setOnClickListener(v -> showComingSoon(R.string.settings_privacy_policy));
    }

    private void updateSummaryLabels() {
        String langCode = prefs.getLanguageCode();
        binding.tvLanguageValue.setText(getLanguageDisplayName(langCode));

        int themeMode = prefs.getThemeMode();
        if (themeMode == AppPreferences.THEME_LIGHT) {
            binding.tvThemeValue.setText(R.string.theme_light_mode);
        } else if (themeMode == AppPreferences.THEME_DARK) {
            binding.tvThemeValue.setText(R.string.theme_dark_mode);
        } else {
            binding.tvThemeValue.setText(R.string.theme_system_default);
        }

        int fontSize = prefs.getFontSize();
        if (fontSize == AppPreferences.FONT_SMALL) {
            binding.tvFontSizeValue.setText(R.string.font_size_small);
        } else if (fontSize == AppPreferences.FONT_LARGE) {
            binding.tvFontSizeValue.setText(R.string.font_size_large);
        } else if (fontSize == AppPreferences.FONT_EXTRA_LARGE) {
            binding.tvFontSizeValue.setText(R.string.font_size_extra_large);
        } else {
            binding.tvFontSizeValue.setText(R.string.font_size_normal);
        }
    }

    @NonNull
    private String getLanguageDisplayName(String code) {
        if (code != null && LANGUAGE_NAMES.containsKey(code)) {
            return LANGUAGE_NAMES.get(code);
        }
        return "English";
    }

    private void showComingSoon(int labelRes) {
        Snackbar.make(
                binding.getRoot(),
                getString(R.string.msg_coming_soon, getString(labelRes)),
                Snackbar.LENGTH_SHORT
        ).show();
    }
}
