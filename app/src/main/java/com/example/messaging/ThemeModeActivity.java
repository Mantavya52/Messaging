package com.example.messaging;

import android.os.Bundle;


import com.example.messaging.databinding.ActivityThemeModeBinding;
import com.example.messaging.helper.AppPreferences;

/**
 * Theme mode selection screen (Light / Dark / System default).
 */
public class ThemeModeActivity extends BaseActivity {

    private ActivityThemeModeBinding binding;
    private AppPreferences prefs;
    private int selectedMode;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = new AppPreferences(this);
        selectedMode = prefs.getThemeMode();

        binding = ActivityThemeModeBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());


        binding.btnBack.setOnClickListener(v -> finish());
        binding.rowLightMode.setOnClickListener(v -> selectMode(AppPreferences.THEME_LIGHT));
        binding.rowDarkMode.setOnClickListener(v -> selectMode(AppPreferences.THEME_DARK));
        binding.rowSystemDefault.setOnClickListener(v -> selectMode(AppPreferences.THEME_SYSTEM));

        binding.btnDoneContainer.setOnClickListener(v -> {
            prefs.setThemeMode(selectedMode);
            finish();
        });

        updateSelectionUi();
    }

    private void selectMode(int mode) {
        selectedMode = mode;
        updateSelectionUi();
    }

    private void updateSelectionUi() {
        binding.ivRadioLight.setImageResource(
                selectedMode == AppPreferences.THEME_LIGHT
                        ? R.drawable.ic_radio_selected : R.drawable.ic_radio_unselected
        );
        binding.ivRadioDark.setImageResource(
                selectedMode == AppPreferences.THEME_DARK
                        ? R.drawable.ic_radio_selected : R.drawable.ic_radio_unselected
        );
        binding.ivRadioSystem.setImageResource(
                selectedMode == AppPreferences.THEME_SYSTEM
                        ? R.drawable.ic_radio_selected : R.drawable.ic_radio_unselected
        );
    }
}
