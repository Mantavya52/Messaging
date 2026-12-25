package com.example.messaging.ui;

import android.graphics.Color;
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
        popup.setElevation(anchor.getResources().getDimension(R.dimen.popup_menu_elevation));

        wireRows(content, popup, listener);

        if (above) {
            content.measure(
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            );
            int yOff = -(anchor.getHeight() + content.getMeasuredHeight());
            popup.showAsDropDown(anchor, 0, yOff, Gravity.END);
        } else {
            popup.showAsDropDown(anchor, 0, 0, Gravity.END);
        }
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
        content.measure(
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        );
        int popupWidth = content.getMeasuredWidth();
        int popupHeight = content.getMeasuredHeight();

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
        int[] rootLoc = new int[2];
        int[] anchorLoc = new int[2];
        root.getLocationInWindow(rootLoc);
        anchor.getLocationInWindow(anchorLoc);

        int screenWidth = root.getResources().getDisplayMetrics().widthPixels;
        int screenHeight = root.getResources().getDisplayMetrics().heightPixels;
        int margin = Math.round(8f * root.getResources().getDisplayMetrics().density);

        // Position the popup to the left of the clock icon (aligned cleanly beside it).
        int x = anchorLoc[0] - popupWidth + margin;
        if (x < margin) {
            x = Math.max(margin, screenWidth - popupWidth - margin);
        }

        // Open upward if there is more space above (or enough space above) so it never hides behind the composer.
        int anchorBottom = anchorLoc[1] + anchor.getHeight();
        int yAbove = anchorBottom - popupHeight + margin;
        int yBelow = anchorLoc[1] - margin;
        int y;
        if (yAbove >= margin) {
            y = yAbove;
        } else if (yBelow + popupHeight <= screenHeight - margin) {
            y = yBelow;
        } else {
            y = Math.max(margin, screenHeight - popupHeight - margin);
        }

        popup.showAtLocation(root, Gravity.NO_GRAVITY, x, y);
        return popup;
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
