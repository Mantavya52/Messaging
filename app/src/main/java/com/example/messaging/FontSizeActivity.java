package com.example.messaging;

import android.os.Bundle;


import com.example.messaging.databinding.ActivityFontSizeBinding;
import com.example.messaging.helper.AppPreferences;

/**
 * Font size selection screen (Small / Normal / Large / Extra large).
 */
public class FontSizeActivity extends BaseActivity {

    private ActivityFontSizeBinding binding;
    private AppPreferences prefs;
    private int selectedSize;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = new AppPreferences(this);
        selectedSize = prefs.getFontSize();

        binding = ActivityFontSizeBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());


        binding.btnBack.setOnClickListener(v -> finish());
        binding.rowSmall.setOnClickListener(v -> selectSize(AppPreferences.FONT_SMALL));
        binding.rowNormal.setOnClickListener(v -> selectSize(AppPreferences.FONT_NORMAL));
        binding.rowLarge.setOnClickListener(v -> selectSize(AppPreferences.FONT_LARGE));
        binding.rowExtraLarge.setOnClickListener(v -> selectSize(AppPreferences.FONT_EXTRA_LARGE));

        binding.btnDoneContainer.setOnClickListener(v -> {
            prefs.setFontSize(selectedSize);
            finish();
        });

        updateSelectionUi();
    }

    private void selectSize(int size) {
        selectedSize = size;
        updateSelectionUi();
    }

    private void updateSelectionUi() {
        binding.ivRadioSmall.setImageResource(
                selectedSize == AppPreferences.FONT_SMALL
                        ? R.drawable.ic_radio_selected : R.drawable.ic_radio_unselected
        );
        binding.ivRadioNormal.setImageResource(
                selectedSize == AppPreferences.FONT_NORMAL
                        ? R.drawable.ic_radio_selected : R.drawable.ic_radio_unselected
        );
        binding.ivRadioLarge.setImageResource(
                selectedSize == AppPreferences.FONT_LARGE
                        ? R.drawable.ic_radio_selected : R.drawable.ic_radio_unselected
        );
        binding.ivRadioExtraLarge.setImageResource(
                selectedSize == AppPreferences.FONT_EXTRA_LARGE
                        ? R.drawable.ic_radio_selected : R.drawable.ic_radio_unselected
        );
    }
}
