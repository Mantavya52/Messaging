package com.example.messaging.adapter;

import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.messaging.R;
import com.example.messaging.databinding.ItemStarredIncomingBinding;
import com.example.messaging.databinding.ItemStarredOutgoingBinding;
import com.example.messaging.model.MessageItem;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Adapter for StarredActivity displaying starred incoming and outgoing bubbles
 * with date chips, star indicator, SIM badge, and multi-select highlighting.
 */
public class StarredAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int VIEW_TYPE_INCOMING = 0;
    private static final int VIEW_TYPE_OUTGOING = 1;

    public interface OnSelectionListener {
        void onSelectionChanged(int selectedCount);
    }

    private final List<MessageItem> items;
    private final Set<Long> selectedIds = new HashSet<>();
    private final OnSelectionListener listener;

    public StarredAdapter(
            @NonNull List<MessageItem> items,
            @NonNull OnSelectionListener listener
    ) {
        this.items = items;
        this.listener = listener;
    }

    @Override
    public int getItemViewType(int position) {
        return items.get(position).isOutgoing() ? VIEW_TYPE_OUTGOING : VIEW_TYPE_INCOMING;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == VIEW_TYPE_OUTGOING) {
            return new OutgoingViewHolder(ItemStarredOutgoingBinding.inflate(inflater, parent, false));
        }
        return new IncomingViewHolder(ItemStarredIncomingBinding.inflate(inflater, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        MessageItem item = items.get(position);
        boolean selected = selectedIds.contains(item.getId());
        if (holder instanceof OutgoingViewHolder) {
            ((OutgoingViewHolder) holder).bind(item, selected);
        } else if (holder instanceof IncomingViewHolder) {
            ((IncomingViewHolder) holder).bind(item, selected);
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public void submitList(@NonNull List<MessageItem> newItems) {
        items.clear();
        items.addAll(newItems);
        // Drop any selected IDs that are no longer present.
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

    public int getSelectedCount() {
        return selectedIds.size();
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

    private void bindDateHeader(@NonNull TextView tvDateHeader, @NonNull MessageItem item) {
        if (item.getDateHeader() != null && !item.getDateHeader().isEmpty()) {
            tvDateHeader.setVisibility(View.VISIBLE);
            tvDateHeader.setText(item.getDateHeader());
        } else {
            tvDateHeader.setVisibility(View.GONE);
        }
    }

    private void bindBubbleSelectionState(
            @NonNull TextView tvMessageBody,
            boolean outgoing,
            boolean selected
    ) {
        tvMessageBody.setBackgroundResource(
                outgoing ? R.drawable.bg_bubble_outgoing : R.drawable.bg_bubble_incoming
        );
        if (selected) {
            int selectedBg = ContextCompat.getColor(tvMessageBody.getContext(), R.color.color_primary);
            int selectedText = ContextCompat.getColor(tvMessageBody.getContext(), R.color.white);
            ViewCompat.setBackgroundTintList(tvMessageBody, ColorStateList.valueOf(selectedBg));
            tvMessageBody.setTextColor(selectedText);
        } else {
            int normalText = ContextCompat.getColor(tvMessageBody.getContext(), R.color.color_text_primary);
            ViewCompat.setBackgroundTintList(tvMessageBody, null);
            tvMessageBody.setTextColor(normalText);
        }
    }

    private void bindClickListeners(@NonNull View target) {
        target.setOnClickListener(v -> {
            if (isSelectionMode()) {
                RecyclerView.ViewHolder vh = findViewHolder(v);
                if (vh != null) {
                    toggleSelection(vh.getBindingAdapterPosition());
                }
            }
        });
        target.setOnLongClickListener(v -> {
            RecyclerView.ViewHolder vh = findViewHolder(v);
            if (vh != null) {
                toggleSelection(vh.getBindingAdapterPosition());
                return true;
            }
            return false;
        });
    }

    private RecyclerView.ViewHolder findViewHolder(@NonNull View v) {
        View current = v;
        while (current != null && !(current.getParent() instanceof RecyclerView)) {
            if (current.getParent() instanceof View) {
                current = (View) current.getParent();
            } else {
                return null;
            }
        }
        if (current != null && current.getParent() instanceof RecyclerView) {
            return ((RecyclerView) current.getParent()).getChildViewHolder(current);
        }
        return null;
    }

    final class OutgoingViewHolder extends RecyclerView.ViewHolder {

        private final ItemStarredOutgoingBinding binding;

        OutgoingViewHolder(@NonNull ItemStarredOutgoingBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
            bindClickListeners(binding.tvMessageBody);
            bindClickListeners(binding.getRoot());
        }

        void bind(@NonNull MessageItem item, boolean selected) {
            bindDateHeader(binding.tvDateHeader, item);
            binding.tvMessageBody.setText(item.getBody());
            bindBubbleSelectionState(binding.tvMessageBody, true, selected);
            binding.tvMetaTime.setText(item.getFormattedTime());
            bindSimBadge(binding.ivSim, item.getSimSlot());
        }

        private void bindSimBadge(@NonNull ImageView ivSim, int simSlot) {
            if (simSlot == 2) {
                ivSim.setVisibility(View.VISIBLE);
                ivSim.setImageResource(R.drawable.ic_sim_2);
            } else if (simSlot == 1) {
                ivSim.setVisibility(View.VISIBLE);
                ivSim.setImageResource(R.drawable.ic_sim_1);
            } else {
                ivSim.setVisibility(View.GONE);
            }
        }
    }

    final class IncomingViewHolder extends RecyclerView.ViewHolder {

        private final ItemStarredIncomingBinding binding;

        IncomingViewHolder(@NonNull ItemStarredIncomingBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
            bindClickListeners(binding.tvMessageBody);
            bindClickListeners(binding.getRoot());
        }

        void bind(@NonNull MessageItem item, boolean selected) {
            bindDateHeader(binding.tvDateHeader, item);
            binding.tvMessageBody.setText(item.getBody());
            bindBubbleSelectionState(binding.tvMessageBody, false, selected);
            binding.tvMetaTime.setText(item.getFormattedTime());
        }
    }
}
