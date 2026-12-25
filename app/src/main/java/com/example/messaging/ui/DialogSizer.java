package com.example.messaging.ui;

import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;

import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.messaging.R;

/**
 * Sizes custom dialog windows so they fill phones but don't stretch
 * edge-to-edge on tablets or in landscape, and keeps them clear of the
 * status bar, navigation bar and display cutouts.
 */
public final class DialogSizer {

    private DialogSizer() {
    }

    public static void apply(@Nullable Window window) {
        if (window == null) {
            return;
        }
        DisplayMetrics dm = window.getContext().getResources().getDisplayMetrics();
        int maxWidth = window.getContext().getResources().getDimensionPixelSize(R.dimen.dialog_max_width);
        int width = Math.min(dm.widthPixels, maxWidth);
        window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);

        // On edge-to-edge devices the dialog can draw under system bars; pad by the bars.
        View decor = window.getDecorView();
        clearFitsSystemWindows(decor);
        ViewCompat.setOnApplyWindowInsetsListener(decor, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            int imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            v.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, imeBottom));
            return WindowInsetsCompat.CONSUMED;
        });
    }

    /**
     * The app theme sets android:fitsSystemWindows=true, which every view inherits. In
     * popup/dialog windows (seen on Android 10) that replaces each view's own padding with
     * the window insets, so text ends up stuck to the edge. Turn it off for the whole tree.
     */
    public static void clearFitsSystemWindows(@Nullable View view) {
        if (view == null) {
            return;
        }
        view.setFitsSystemWindows(false);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                clearFitsSystemWindows(group.getChildAt(i));
            }
        }
    }
}
