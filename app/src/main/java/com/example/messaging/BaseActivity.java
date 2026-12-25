package com.example.messaging;

import android.content.Context;
import android.content.res.Configuration;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.messaging.helper.AppPreferences;

/**
 * Base activity applying the user's selected font scale app-wide and recreating
 * if the font scale changes while the activity was stopped.
 */
public abstract class BaseActivity extends AppCompatActivity {

    private float appliedFontScale = 1.0f;

    @Override
    protected void attachBaseContext(@NonNull Context newBase) {
        appliedFontScale = AppPreferences.getSavedFontScale(newBase);
        Configuration config = new Configuration(newBase.getResources().getConfiguration());
        if (Math.abs(config.fontScale - appliedFontScale) > 0.001f) {
            config.fontScale = appliedFontScale;
            Context scaledContext = newBase.createConfigurationContext(config);
            super.attachBaseContext(scaledContext);
        } else {
            super.attachBaseContext(newBase);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        float latestScale = AppPreferences.getSavedFontScale(this);
        if (Math.abs(latestScale - appliedFontScale) > 0.001f) {
            recreate();
        }
    }
}
