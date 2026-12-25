package com.example.messaging.adapter;

import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.messaging.R;
import com.example.messaging.databinding.ItemScheduledMessageBinding;
import com.example.messaging.helper.ScheduleSmsScheduler;
import com.example.messaging.model.ScheduledMessage;

import java.util.List;

/**
 * Adapter displaying scheduled SMS entries in ScheduleMessagesActivity.
 */
public class ScheduledMessageAdapter extends RecyclerView.Adapter<ScheduledMessageAdapter.ViewHolder> {

    public interface OnScheduledActionListener {
        void onItemClick(@NonNull ScheduledMessage message);

        void onClockClick(@NonNull ScheduledMessage message, @NonNull View anchor);
    }

    private final List<ScheduledMessage> items;
    private final OnScheduledActionListener listener;

    public ScheduledMessageAdapter(
            @NonNull List<ScheduledMessage> items,
            @NonNull OnScheduledActionListener listener
    ) {
        this.items = items;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        return new ViewHolder(ItemScheduledMessageBinding.inflate(inflater, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(items.get(position));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public void submitList(@NonNull List<ScheduledMessage> newItems) {
        items.clear();
        items.addAll(newItems);
        notifyDataSetChanged();
    }

    final class ViewHolder extends RecyclerView.ViewHolder {

        private final ItemScheduledMessageBinding binding;

        ViewHolder(@NonNull ItemScheduledMessageBinding binding) {
            super(binding.getRoot());
            this.binding = binding;

            binding.getRoot().setOnClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) {
                    listener.onItemClick(items.get(pos));
                }
            });

            binding.btnScheduleClock.setOnClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) {
                    listener.onClockClick(items.get(pos), v);
                }
            });
        }

        void bind(@NonNull ScheduledMessage item) {
            String displayName = item.getDisplayName();
            binding.tvRecipientName.setText(displayName);
            binding.tvMessagePreview.setText(item.getBody());
            binding.tvScheduledTime.setText(binding.getRoot().getContext().getString(
                    R.string.label_will_be_sent,
                    ScheduleSmsScheduler.formatScheduledTime(item.getScheduledAtMillis())
            ));

            if (!TextUtils.isEmpty(displayName)
                    && !displayName.equals(item.getAddress())
                    && Character.isLetter(displayName.charAt(0))) {
                binding.ivAvatar.setVisibility(View.GONE);
                binding.tvAvatarInitial.setVisibility(View.VISIBLE);
                binding.tvAvatarInitial.setText(String.valueOf(Character.toUpperCase(displayName.charAt(0))));
            } else {
                binding.tvAvatarInitial.setVisibility(View.GONE);
                binding.ivAvatar.setVisibility(View.VISIBLE);
                binding.ivAvatar.setImageResource(R.drawable.ic_avatar_placeholder);
            }
        }
    }
}
