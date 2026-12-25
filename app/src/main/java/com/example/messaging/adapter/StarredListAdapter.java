package com.example.messaging.adapter;

import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.messaging.R;
import com.example.messaging.databinding.ItemStarredMessageBinding;
import com.example.messaging.model.MessageItem;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Adapter for StarredActivity displaying a flat list of starred messages
 * (avatar, sender name, message preview, timestamp, amber star icon) matching
 * the Google Messages style Figma list.
 */
public class StarredListAdapter extends RecyclerView.Adapter<StarredListAdapter.StarredRowViewHolder> {

    public interface OnStarredRowListener {
        void onRowClick(@NonNull MessageItem item);

        void onStarClick(@NonNull MessageItem item, int position);

        void onSelectionChanged(int selectedCount);
    }

    private final List<MessageItem> items;
    private final Set<Long> selectedIds = new HashSet<>();
    private final OnStarredRowListener listener;

    public StarredListAdapter(
            @NonNull List<MessageItem> items,
            @NonNull OnStarredRowListener listener
    ) {
        this.items = items;
        this.listener = listener;
    }

    @NonNull
    @Override
    public StarredRowViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        return new StarredRowViewHolder(ItemStarredMessageBinding.inflate(inflater, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull StarredRowViewHolder holder, int position) {
        MessageItem item = items.get(position);
        holder.bind(item, selectedIds.contains(item.getId()));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public void submitList(@NonNull List<MessageItem> newItems) {
        items.clear();
        items.addAll(newItems);
        Set<Long> validIds = new HashSet<>();
        for (MessageItem item : newItems) {
            validIds.add(item.getId());
        }
        selectedIds.retainAll(validIds);
        notifyDataSetChanged();
        listener.onSelectionChanged(selectedIds.size());
    }

    public boolean isSelectionMode() {
        return !selectedIds.isEmpty();
    }

    public void clearSelection() {
        if (selectedIds.isEmpty()) {
            return;
        }
        selectedIds.clear();
        notifyDataSetChanged();
        listener.onSelectionChanged(0);
    }

    @NonNull
    public List<MessageItem> getSelectedItems() {
        List<MessageItem> selected = new ArrayList<>();
        for (MessageItem item : items) {
            if (selectedIds.contains(item.getId())) {
                selected.add(item);
            }
        }
        return selected;
    }

    private void toggleSelection(int position) {
        if (position < 0 || position >= items.size()) {
            return;
        }
        long id = items.get(position).getId();
        if (selectedIds.contains(id)) {
            selectedIds.remove(id);
        } else {
            selectedIds.add(id);
        }
        notifyItemChanged(position);
        listener.onSelectionChanged(selectedIds.size());
    }

    final class StarredRowViewHolder extends RecyclerView.ViewHolder {

        private final ItemStarredMessageBinding binding;

        StarredRowViewHolder(@NonNull ItemStarredMessageBinding binding) {
            super(binding.getRoot());
            this.binding = binding;

            binding.getRoot().setOnClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos == RecyclerView.NO_POSITION) {
                    return;
                }
                if (isSelectionMode()) {
                    toggleSelection(pos);
                } else {
                    listener.onRowClick(items.get(pos));
                }
            });

            binding.getRoot().setOnLongClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) {
                    toggleSelection(pos);
                    return true;
                }
                return false;
            });

            binding.btnUnstar.setOnClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos == RecyclerView.NO_POSITION) {
                    return;
                }
                if (isSelectionMode()) {
                    toggleSelection(pos);
                } else {
                    listener.onStarClick(items.get(pos), pos);
                }
            });
        }

        void bind(@NonNull MessageItem item, boolean selected) {
            String displayName = item.getSenderName();
            String address = item.getAddress();
            if (TextUtils.isEmpty(displayName)) {
                displayName = !TextUtils.isEmpty(address) ? address : "Unknown";
            }

            binding.tvSenderName.setText(displayName);
            binding.tvMessagePreview.setText(item.getBody());
            binding.tvTimestamp.setText(item.getFormattedTime());

            if (!displayName.equals(address) && !displayName.isEmpty() && Character.isLetter(displayName.charAt(0))) {
                binding.ivAvatar.setVisibility(View.GONE);
                binding.tvAvatarInitial.setVisibility(View.VISIBLE);
                binding.tvAvatarInitial.setText(String.valueOf(Character.toUpperCase(displayName.charAt(0))));
            } else {
                binding.tvAvatarInitial.setVisibility(View.GONE);
                binding.ivAvatar.setVisibility(View.VISIBLE);
                binding.ivAvatar.setImageResource(R.drawable.ic_avatar_placeholder);
            }

            if (selected) {
                int bgColor = ContextCompat.getColor(
                        binding.getRoot().getContext(), R.color.color_surface_pressed);
                binding.rowContent.setBackgroundColor(bgColor);
            } else {
                binding.rowContent.setBackgroundColor(android.graphics.Color.TRANSPARENT);
            }
        }
    }
}
