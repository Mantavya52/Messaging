package com.example.messaging.ui;

import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.PopupWindow;

import androidx.annotation.IdRes;
import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;

import com.example.messaging.R;

/**
 * Reusable card-style popup menu. The layout's clickable rows are wired generically,
 * so each menu is just an XML file whose rows have ids.
 */
public final class MenuPopup {

    public interface OnItemClickListener {
        void onItemClick(@IdRes int itemId);
    }

    public interface OnConfigureListener {
        void onConfigure(@NonNull View content);
    }

    private MenuPopup() {
    }

    /**
     * @param above if true the popup opens upward from the anchor (for bottom bars),
     *              otherwise it drops down aligned to the anchor's end edge.
     */
    @NonNull
    public static PopupWindow show(
            @NonNull View anchor,
            @LayoutRes int layoutRes,
            boolean above,
            @NonNull OnItemClickListener listener
    ) {
        return show(anchor, layoutRes, above, null, listener);
    }

    @NonNull
    public static PopupWindow show(
            @NonNull View anchor,
            @LayoutRes int layoutRes,
            boolean above,
            @androidx.annotation.Nullable OnConfigureListener configureListener,
            @NonNull OnItemClickListener listener
    ) {
        View content = LayoutInflater.from(anchor.getContext()).inflate(layoutRes, null, false);
        if (configureListener != null) {
            configureListener.onConfigure(content);
        }
        PopupWindow popup = new PopupWindow(
                content,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                true
        );
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setElevation(0f); // card in the layout draws its own rounded shadow

        wireRows(content, popup, listener);

        showFitted(popup, anchor, above);
        return popup;
    }

    /**
     * Shows a card-style popup beside the given anchor (to its left), opening upward
     * when near the bottom of the screen or downward when near the top.
     * Used for the scheduled-message clock icon on the right edge of chat bubbles/rows.
     */
    @NonNull
    public static PopupWindow showBesideAnchor(
            @NonNull View anchor,
            @LayoutRes int layoutRes,
            @NonNull OnItemClickListener listener
    ) {
        View content = LayoutInflater.from(anchor.getContext()).inflate(layoutRes, null, false);

        PopupWindow popup = new PopupWindow(
                content,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                false
        );
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);
        popup.setOutsideTouchable(true);
        popup.setTouchable(true);
        popup.setElevation(0f);

        wireRows(content, popup, listener);

        View root = anchor.getRootView();
        Rect frame = visibleFrameInWindow(root);
        int margin = dp(root, 8);
        int[] size = measureFitted(popup, frame, margin);
        int popupWidth = size[0];
        int popupHeight = size[1];

        int[] anchorLoc = new int[2];
        anchor.getLocationInWindow(anchorLoc);

        // Position the popup to the left of the clock icon (aligned cleanly beside it).
        int x = anchorLoc[0] - popupWidth + margin;

        // Open upward if there is space above so it never hides behind the composer.
        int anchorBottom = anchorLoc[1] + anchor.getHeight();
        int yAbove = anchorBottom - popupHeight + margin;
        int yBelow = anchorLoc[1] - margin;
        int y = yAbove >= frame.top + margin ? yAbove : yBelow;

        x = clamp(x, frame.left + margin, frame.right - margin - popupWidth);
        y = clamp(y, frame.top + margin, frame.bottom - margin - popupHeight);

        popup.showAtLocation(root, Gravity.NO_GRAVITY, x, y);
        return popup;
    }

    /**
     * Shows an already-built popup next to the anchor, aligned to its end edge, sized and
     * positioned so it always stays inside the visible screen area (system bars, keyboard,
     * split-screen, landscape, tablets). Flips above/below depending on available space.
     */
    public static void showFitted(@NonNull PopupWindow popup, @NonNull View anchor, boolean preferAbove) {
        View root = anchor.getRootView();
        Rect frame = visibleFrameInWindow(root);
        int margin = dp(root, 4);
        int[] size = measureFitted(popup, frame, margin);
        int w = size[0];
        int h = size[1];

        int[] loc = new int[2];
        anchor.getLocationInWindow(loc);
        int anchorLeft = loc[0];
        int anchorTop = loc[1];
        int anchorRight = anchorLeft + anchor.getWidth();
        int anchorBottom = anchorTop + anchor.getHeight();

        boolean rtl = anchor.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        int x = rtl ? anchorLeft : anchorRight - w;

        int spaceAbove = anchorTop - frame.top;
        int spaceBelow = frame.bottom - anchorBottom;
        boolean fitsAbove = spaceAbove >= h;
        boolean fitsBelow = spaceBelow >= h;
        boolean openAbove;
        if (preferAbove) {
            openAbove = fitsAbove || (!fitsBelow && spaceAbove >= spaceBelow);
        } else {
            openAbove = !fitsBelow && (fitsAbove || spaceAbove > spaceBelow);
        }
        int y = openAbove ? anchorTop - h : anchorBottom;

        x = clamp(x, frame.left + margin, frame.right - margin - w);
        y = clamp(y, frame.top + margin, frame.bottom - margin - h);

        popup.showAtLocation(root, Gravity.NO_GRAVITY, x, y);
    }

    /** Measures the popup content within the available area and fixes the popup size. */
    private static int[] measureFitted(PopupWindow popup, Rect frame, int margin) {
        View content = popup.getContentView();
        // Stop the theme's fitsSystemWindows from wiping the popup's padding on some devices.
        DialogSizer.clearFitsSystemWindows(content);
        int maxW = Math.max(0, frame.width() - 2 * margin);
        int maxH = Math.max(0, frame.height() - 2 * margin);
        content.measure(
                View.MeasureSpec.makeMeasureSpec(maxW, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(maxH, View.MeasureSpec.AT_MOST)
        );
        int w = Math.min(content.getMeasuredWidth(), maxW);
        int h = Math.min(content.getMeasuredHeight(), maxH);
        popup.setWidth(w);
        popup.setHeight(h);
        return new int[]{w, h};
    }

    /** Visible part of the window (excludes system bars and keyboard), in window coordinates. */
    private static Rect visibleFrameInWindow(View root) {
        Rect frame = new Rect();
        root.getWindowVisibleDisplayFrame(frame);
        int[] rootOnScreen = new int[2];
        root.getLocationOnScreen(rootOnScreen);
        frame.offset(-rootOnScreen[0], -rootOnScreen[1]);
        frame.intersect(0, 0, root.getWidth(), root.getHeight());
        if (frame.isEmpty()) {
            frame.set(0, 0, root.getWidth(), root.getHeight());
        }
        return frame;
    }


    private static int clamp(int value, int min, int max) {
        if (max < min) {
            return min;
        }
        return Math.max(min, Math.min(value, max));
    }

    private static int dp(View view, int value) {
        return Math.round(value * view.getResources().getDisplayMetrics().density);
    }

    private static void wireRows(View view, PopupWindow popup, OnItemClickListener listener) {
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                wireRows(group.getChildAt(i), popup, listener);
            }
        } else if (view.getId() != View.NO_ID) {
            view.setOnClickListener(v -> {
                popup.dismiss();
                listener.onItemClick(v.getId());
            });
        }
    }
}
