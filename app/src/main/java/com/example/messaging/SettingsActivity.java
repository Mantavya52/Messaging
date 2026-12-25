package com.example.messaging;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.FileProvider;

import com.example.messaging.databinding.ActivitySettingsBinding;
import com.example.messaging.helper.AppPreferences;
import com.google.android.material.snackbar.Snackbar;

import java.io.File;
import java.io.FileOutputStream;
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

        binding.rowRateUs.setOnClickListener(v -> gotoStore(this));
        binding.rowShare.setOnClickListener(v -> shareApp());
        binding.rowPrivacyPolicy.setOnClickListener(v -> Toast.makeText(
                this, "Privacy Policy", Toast.LENGTH_SHORT).show());
    }

    private void shareApp() {
        Bitmap bm = BitmapFactory.decodeResource(getResources(), R.drawable.banner);
        File f = new File(getExternalCacheDir(), "image.png");
        try (FileOutputStream outStream = new FileOutputStream(f)) {
            bm.compress(Bitmap.CompressFormat.PNG, 100, outStream);
            outStream.flush();
        } catch (Exception e) {
            e.printStackTrace();
            return;
        }
        Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", f);
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("image/*");
        shareIntent.putExtra(Intent.EXTRA_TEXT,
                "https://play.google.com/store/apps/details?id=" + getPackageName());
        shareIntent.putExtra(Intent.EXTRA_STREAM, uri);
        shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(shareIntent, "Share Image using"));
    }

    public static void gotoStore(Context context) {
        Uri uri = Uri.parse("market://details?id=" + context.getPackageName());
        Intent myAppLinkToMarket = new Intent(Intent.ACTION_VIEW, uri);
        try {
            myAppLinkToMarket.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(myAppLinkToMarket);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(context, "Please Check Internet Connection", Toast.LENGTH_LONG).show();
        }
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
