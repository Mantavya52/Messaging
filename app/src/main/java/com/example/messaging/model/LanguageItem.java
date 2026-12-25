package com.example.messaging.model;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;

/**
 * UI model representing a selectable language entry.
 */
public final class LanguageItem {

    @NonNull
    private final String code;
    @NonNull
    private final String displayName;
    @DrawableRes
    private final int flagResId;

    public LanguageItem(
            @NonNull String code,
            @NonNull String displayName,
            @DrawableRes int flagResId
    ) {
        this.code = code;
        this.displayName = displayName;
        this.flagResId = flagResId;
    }

    @NonNull
    public String getCode() {
        return code;
    }

    @NonNull
    public String getDisplayName() {
        return displayName;
    }

    @DrawableRes
    public int getFlagResId() {
        return flagResId;
    }
}
