package com.example.messaging.ui;

import android.app.DatePickerDialog;
import android.app.Dialog;
import android.app.TimePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.example.messaging.R;
import com.example.messaging.helper.ScheduleSmsScheduler;
import com.example.messaging.model.ScheduledMessage;
import com.google.android.material.snackbar.Snackbar;

import java.util.Calendar;

/**
 * Shared dialogs and helpers for picking schedule date/time, editing a scheduled SMS,
 * and copying text to clipboard.
 */
public final class ScheduledMessageUiHelper {

    public interface OnDateTimeSelectedListener {
        void onDateTimeSelected(long millis);
    }

    public interface OnEditSavedListener {
        void onSaved(@NonNull String newBody, long newScheduledAtMillis);
    }

    private ScheduledMessageUiHelper() {
    }

    public static void showDateTimePicker(
            @NonNull Context context,
            long initialMillis,
            @NonNull View snackbarAnchor,
            @NonNull OnDateTimeSelectedListener listener
    ) {
        Calendar initial = Calendar.getInstance();
        if (initialMillis > System.currentTimeMillis()) {
            initial.setTimeInMillis(initialMillis);
        } else {
            initial.add(Calendar.HOUR_OF_DAY, 1);
            initial.set(Calendar.SECOND, 0);
            initial.set(Calendar.MILLISECOND, 0);
        }

        DatePickerDialog datePicker = new DatePickerDialog(
                context,
                (view, year, month, dayOfMonth) -> {
                    Calendar picked = Calendar.getInstance();
                    picked.set(Calendar.YEAR, year);
                    picked.set(Calendar.MONTH, month);
                    picked.set(Calendar.DAY_OF_MONTH, dayOfMonth);

                    TimePickerDialog timePicker = new TimePickerDialog(
                            context,
                            (timeView, hourOfDay, minute) -> {
                                picked.set(Calendar.HOUR_OF_DAY, hourOfDay);
                                picked.set(Calendar.MINUTE, minute);
                                picked.set(Calendar.SECOND, 0);
                                picked.set(Calendar.MILLISECOND, 0);

                                if (picked.getTimeInMillis() <= System.currentTimeMillis()) {
                                    Snackbar.make(snackbarAnchor,
                                            R.string.msg_schedule_future_required,
                                            Snackbar.LENGTH_SHORT).show();
                                    return;
                                }
                                listener.onDateTimeSelected(picked.getTimeInMillis());
                            },
                            initial.get(Calendar.HOUR_OF_DAY),
                            initial.get(Calendar.MINUTE),
                            false
                    );
                    timePicker.show();
                },
                initial.get(Calendar.YEAR),
                initial.get(Calendar.MONTH),
                initial.get(Calendar.DAY_OF_MONTH)
        );
        datePicker.getDatePicker().setMinDate(System.currentTimeMillis() - 1000L);
        datePicker.show();
    }

    public static void showEditDialog(
            @NonNull Context context,
            @NonNull ScheduledMessage message,
            @NonNull View snackbarAnchor,
            @NonNull OnEditSavedListener listener
    ) {
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        View view = dialog.getLayoutInflater().inflate(R.layout.dialog_edit_scheduled, null, false);
        dialog.setContentView(view);

        EditText etBody = view.findViewById(R.id.etScheduledBody);
        TextView tvTime = view.findViewById(R.id.tvScheduledTime);
        TextView btnNegative = view.findViewById(R.id.btnDialogNegative);
        TextView btnPositive = view.findViewById(R.id.btnDialogPositive);

        etBody.setText(message.getBody());
        etBody.setSelection(message.getBody().length());

        final long[] selectedTime = {message.getScheduledAtMillis()};
        tvTime.setText(ScheduleSmsScheduler.formatScheduledTime(selectedTime[0]));

        tvTime.setOnClickListener(v -> showDateTimePicker(
                context,
                selectedTime[0],
                snackbarAnchor,
                millis -> {
                    selectedTime[0] = millis;
                    tvTime.setText(ScheduleSmsScheduler.formatScheduledTime(millis));
                }
        ));

        btnNegative.setOnClickListener(v -> dialog.dismiss());
        btnPositive.setOnClickListener(v -> {
            String newBody = etBody.getText() != null ? etBody.getText().toString().trim() : "";
            if (TextUtils.isEmpty(newBody)) {
                etBody.setError(context.getString(R.string.msg_enter_message_first));
                Toast.makeText(context, R.string.msg_enter_message_first, Toast.LENGTH_SHORT).show();
                return;
            }
            if (selectedTime[0] <= System.currentTimeMillis()) {
                Toast.makeText(context, R.string.msg_schedule_future_required, Toast.LENGTH_SHORT).show();
                return;
            }
            dialog.dismiss();
            listener.onSaved(newBody, selectedTime[0]);
        });

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            window.setGravity(Gravity.BOTTOM);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        dialog.show();
    }

    public static void copyToClipboard(@NonNull Context context, @NonNull String text, @NonNull View snackbarAnchor) {
        ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("SMS", text));
        }
        Snackbar.make(snackbarAnchor, R.string.msg_copied, Snackbar.LENGTH_SHORT).show();
    }
}
