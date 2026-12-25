package com.example.messaging;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;

import com.example.messaging.databinding.ActivitySwipeActionsBinding;
import com.example.messaging.databinding.DialogSwipeActionBinding;
import com.example.messaging.helper.AppPreferences;

/**
 * Swipe actions customization screen (Right swipe / Left swipe).
 */
public class SwipeActionsActivity extends BaseActivity {

    private ActivitySwipeActionsBinding binding;
    private AppPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = new AppPreferences(this);
        binding = ActivitySwipeActionsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());


        binding.btnBack.setOnClickListener(v -> finish());
        binding.btnCustomizeRight.setOnClickListener(v -> showActionPicker(true));
        binding.btnCustomizeLeft.setOnClickListener(v -> showActionPicker(false));

        updatePreviews();
    }

    private void updatePreviews() {
        String rightAction = prefs.getSwipeRightAction();
        String leftAction = prefs.getSwipeLeftAction();

        bindPreview(rightAction, binding.tvRightActionLabel, binding.rightActionPanel, binding.ivRightActionIcon);
        bindPreview(leftAction, binding.tvLeftActionLabel, binding.leftActionPanel, binding.ivLeftActionIcon);
    }

    private void bindPreview(
            @NonNull String action,
            @NonNull TextView labelView,
            @NonNull View panelView,
            @NonNull ImageView iconView
    ) {
        labelView.setText(getActionLabelRes(action));
        if (AppPreferences.SWIPE_NONE.equals(action)) {
            panelView.setVisibility(View.GONE);
        } else {
            panelView.setVisibility(View.VISIBLE);
            iconView.setImageResource(getActionIconRes(action));
        }
    }

    private void showActionPicker(boolean isRightSwipe) {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        DialogSwipeActionBinding b = DialogSwipeActionBinding.inflate(dialog.getLayoutInflater());
        dialog.setContentView(b.getRoot());

        b.tvDialogTitle.setText(isRightSwipe
                ? R.string.swipe_right_dialog_title : R.string.swipe_left_dialog_title);

        final String[] selected = {isRightSwipe
                ? prefs.getSwipeRightAction() : prefs.getSwipeLeftAction()};

        Runnable updateRadios = () -> {
            b.ivRadioNone.setImageResource(AppPreferences.SWIPE_NONE.equals(selected[0])
                    ? R.drawable.ic_radio_selected : R.drawable.ic_radio_unselected);
            b.ivRadioArchive.setImageResource(AppPreferences.SWIPE_ARCHIVE.equals(selected[0])
                    ? R.drawable.ic_radio_selected : R.drawable.ic_radio_unselected);
            b.ivRadioDelete.setImageResource(AppPreferences.SWIPE_DELETE.equals(selected[0])
                    ? R.drawable.ic_radio_selected : R.drawable.ic_radio_unselected);
            b.ivRadioBlock.setImageResource(AppPreferences.SWIPE_BLOCK.equals(selected[0])
                    ? R.drawable.ic_radio_selected : R.drawable.ic_radio_unselected);
            b.ivRadioMarkRead.setImageResource(AppPreferences.SWIPE_MARK_READ.equals(selected[0])
                    ? R.drawable.ic_radio_selected : R.drawable.ic_radio_unselected);
            b.ivRadioMarkUnread.setImageResource(AppPreferences.SWIPE_MARK_UNREAD.equals(selected[0])
                    ? R.drawable.ic_radio_selected : R.drawable.ic_radio_unselected);
        };
        updateRadios.run();

        b.optionNone.setOnClickListener(v -> {
            selected[0] = AppPreferences.SWIPE_NONE;
            updateRadios.run();
        });
        b.optionArchive.setOnClickListener(v -> {
            selected[0] = AppPreferences.SWIPE_ARCHIVE;
            updateRadios.run();
        });
        b.optionDelete.setOnClickListener(v -> {
            selected[0] = AppPreferences.SWIPE_DELETE;
            updateRadios.run();
        });
        b.optionBlock.setOnClickListener(v -> {
            selected[0] = AppPreferences.SWIPE_BLOCK;
            updateRadios.run();
        });
        b.optionMarkRead.setOnClickListener(v -> {
            selected[0] = AppPreferences.SWIPE_MARK_READ;
            updateRadios.run();
        });
        b.optionMarkUnread.setOnClickListener(v -> {
            selected[0] = AppPreferences.SWIPE_MARK_UNREAD;
            updateRadios.run();
        });

        b.btnCancel.setOnClickListener(v -> dialog.dismiss());
        b.btnDone.setOnClickListener(v -> {
            if (isRightSwipe) {
                prefs.setSwipeRightAction(selected[0]);
            } else {
                prefs.setSwipeLeftAction(selected[0]);
            }
            updatePreviews();
            dialog.dismiss();
        });

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            window.setGravity(Gravity.BOTTOM);
        }
        dialog.show();
    }

    @StringRes
    public static int getActionLabelRes(@NonNull String action) {
        switch (action) {
            case AppPreferences.SWIPE_NONE:
                return R.string.swipe_action_none;
            case AppPreferences.SWIPE_ARCHIVE:
                return R.string.swipe_action_archive;
            case AppPreferences.SWIPE_BLOCK:
                return R.string.swipe_action_block;
            case AppPreferences.SWIPE_MARK_READ:
                return R.string.swipe_action_mark_read;
            case AppPreferences.SWIPE_MARK_UNREAD:
                return R.string.swipe_action_mark_unread;
            case AppPreferences.SWIPE_DELETE:
            default:
                return R.string.swipe_action_delete;
        }
    }

    @DrawableRes
    public static int getActionIconRes(@NonNull String action) {
        switch (action) {
            case AppPreferences.SWIPE_ARCHIVE:
                return R.drawable.ic_swipe_archive;
            case AppPreferences.SWIPE_BLOCK:
                // Missing dedicated white swipe icon: reuse ic_action_block (or export ic_swipe_block)
                return R.drawable.ic_swipe_block;
            case AppPreferences.SWIPE_MARK_READ:
                // Missing dedicated white swipe icon: reuse ic_action_mark_read (or export ic_swipe_mark_read)
                return R.drawable.ic_swipe_mark_read;
            case AppPreferences.SWIPE_MARK_UNREAD:
                // Missing dedicated white swipe icon: reuse ic_action_mark_read (or export ic_swipe_mark_unread)
                return R.drawable.ic_swipe_mark_unread;
            case AppPreferences.SWIPE_DELETE:
            default:
                return R.drawable.ic_swipe_delete;
        }
    }
}
