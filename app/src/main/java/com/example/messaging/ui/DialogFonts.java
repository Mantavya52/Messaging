package com.example.messaging.ui;

import android.graphics.Typeface;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

/**
 * Applies the app's font weights to a shown AppCompat AlertDialog, whose title,
 * message and buttons use text styles the theme cannot override.
 */
public final class DialogFonts {

    private DialogFonts() {
    }

    @NonNull
    public static AlertDialog apply(@NonNull AlertDialog dialog) {
        Typeface bold = Typeface.create("sans-serif", Typeface.BOLD);
        Typeface medium = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        setTypeface(dialog.findViewById(androidx.appcompat.R.id.alertTitle), bold);
        setTypeface(dialog.findViewById(android.R.id.message), medium);
        setTypeface(dialog.getButton(AlertDialog.BUTTON_POSITIVE), bold);
        setTypeface(dialog.getButton(AlertDialog.BUTTON_NEGATIVE), bold);
        setTypeface(dialog.getButton(AlertDialog.BUTTON_NEUTRAL), bold);
        return dialog;
    }

    private static void setTypeface(TextView view, @NonNull Typeface typeface) {
        if (view != null) {
            view.setTypeface(typeface);
        }
    }
}
