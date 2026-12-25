package com.example.messaging.ui;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;

import com.example.messaging.R;
import com.example.messaging.databinding.DialogConfirmBinding;

/**
 * Reusable confirmation dialog matching the Figma dialogs
 * (Archive Conversation / Move to bin / Block Numbers): title, message,
 * optional checkbox/radio row, and "negative | positive" text buttons.
 */
public final class ConfirmDialog {

    public interface OnConfirmListener {
        void onConfirm(boolean optionChecked);
    }

    private final Context context;
    private int title;
    private int icon;
    private int positiveColor;
    private int message;
    private CharSequence messageText;
    private int option;
    private boolean optionChecked;
    private int negative = R.string.action_cancel;
    private int positive;
    private OnConfirmListener listener;

    private ConfirmDialog(@NonNull Context context) {
        this.context = context;
    }

    @NonNull
    public static ConfirmDialog with(@NonNull Context context) {
        return new ConfirmDialog(context);
    }

    @NonNull
    public ConfirmDialog title(@StringRes int title) {
        this.title = title;
        return this;
    }

    /** Optional icon displayed above the title. */
    @NonNull
    public ConfirmDialog icon(@DrawableRes int icon) {
        this.icon = icon;
        return this;
    }

    /** Optional text color override for the positive button. */
    @NonNull
    public ConfirmDialog positiveColor(@ColorRes int colorRes) {
        this.positiveColor = colorRes;
        return this;
    }

    @NonNull
    public ConfirmDialog message(@StringRes int message) {
        this.message = message;
        this.messageText = null;
        return this;
    }

    @NonNull
    public ConfirmDialog message(@NonNull CharSequence message) {
        this.messageText = message;
        this.message = 0;
        return this;
    }

    /** Adds a tappable option row (check circle) under the message. */
    @NonNull
    public ConfirmDialog option(@StringRes int label, boolean initiallyChecked) {
        this.option = label;
        this.optionChecked = initiallyChecked;
        return this;
    }

    @NonNull
    public ConfirmDialog buttons(@StringRes int negative, @StringRes int positive) {
        this.negative = negative;
        this.positive = positive;
        return this;
    }

    @NonNull
    public ConfirmDialog onConfirm(@NonNull OnConfirmListener listener) {
        this.listener = listener;
        return this;
    }

    public void show() {
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        DialogConfirmBinding b = DialogConfirmBinding.inflate(dialog.getLayoutInflater());
        dialog.setContentView(b.getRoot());

        if (icon != 0) {
            b.ivDialogIcon.setVisibility(View.VISIBLE);
            b.ivDialogIcon.setImageResource(icon);
        }
        b.tvDialogTitle.setText(title);
        if (messageText != null) {
            b.tvDialogMessage.setText(messageText);
        } else {
            b.tvDialogMessage.setText(message);
        }
        b.btnDialogNegative.setText(negative);
        b.btnDialogPositive.setText(positive);
        if (positiveColor != 0) {
            b.btnDialogPositive.setTextColor(ContextCompat.getColor(context, positiveColor));
        }

        final boolean[] checked = {optionChecked};
        if (option != 0) {
            b.layoutDialogOption.setVisibility(View.VISIBLE);
            b.tvDialogOption.setText(option);
            b.ivDialogOption.setImageResource(checked[0]
                    ? R.drawable.ic_radio_selected : R.drawable.ic_radio_unselected);
            b.layoutDialogOption.setOnClickListener(v -> {
                checked[0] = !checked[0];
                b.ivDialogOption.setImageResource(checked[0]
                        ? R.drawable.ic_radio_selected : R.drawable.ic_radio_unselected);
            });
        }

        b.btnDialogNegative.setOnClickListener(v -> dialog.dismiss());
        b.btnDialogPositive.setOnClickListener(v -> {
            dialog.dismiss();
            if (listener != null) {
                listener.onConfirm(checked[0]);
            }
        });

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            window.setGravity(Gravity.BOTTOM);
        }
        dialog.show();
    }
}
