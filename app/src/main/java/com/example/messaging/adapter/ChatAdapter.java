package com.example.messaging.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.messaging.R;
import com.example.messaging.databinding.ItemMessageIncomingBinding;
import com.example.messaging.databinding.ItemMessageOutgoingBinding;
import com.example.messaging.helper.LinkSafetyChecker;
import com.example.messaging.model.MessageItem;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Adapter for ChatActivity displaying incoming and outgoing SMS bubbles
 * with date separator chips, timestamps, sending state, and failed tap-to-retry.
 */
public class ChatAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int VIEW_TYPE_INCOMING = 0;
    private static final int VIEW_TYPE_OUTGOING = 1;

    public interface OnMessageActionListener {
        void onRetryClick(@NonNull MessageItem message, int position);

        void onMessageLongClick(@NonNull MessageItem message, int position);

        default void onMessageLongClick(@NonNull MessageItem message, @NonNull View anchor, int position) {
            onMessageLongClick(message, position);
        }

        void onScheduleClockClick(@NonNull MessageItem message, @NonNull View anchor, int position);

        default void onLinkClick(@NonNull String url, @NonNull MessageItem message, int position) {
        }

        default void onSelectionChanged(int selectedCount) {
        }
    }

    private final List<MessageItem> items;
    private final OnMessageActionListener listener;
    private final Set<Long> selectedIds = new HashSet<>();
    private boolean selectionMode = false;

    public boolean isSelectionMode() {
        return selectionMode;
    }

    public int getSelectedCount() {
        return selectedIds.size();
    }

    @NonNull
    public List<MessageItem> getItems() {
        return items;
    }

    @NonNull
    public List<MessageItem> getSelectedItems() {
        List<MessageItem> result = new ArrayList<>();
        for (MessageItem item : items) {
            if (selectedIds.contains(item.getId())) {
                result.add(item);
            }
        }
        return result;
    }

    public void clearSelection() {
        if (!selectionMode && selectedIds.isEmpty()) {
            return;
        }
        selectionMode = false;
        selectedIds.clear();
        notifyDataSetChanged();
        listener.onSelectionChanged(0);
    }

    private void toggleSelection(long messageId, int position) {
        if (!selectedIds.remove(messageId)) {
            selectedIds.add(messageId);
        } else if (selectedIds.isEmpty()) {
            selectionMode = false;
        }
        notifyItemChanged(position);
        listener.onSelectionChanged(selectedIds.size());
    }

    private void startSelection(long messageId) {
        selectionMode = true;
        selectedIds.add(messageId);
        notifyDataSetChanged();
        listener.onSelectionChanged(selectedIds.size());
    }

    public ChatAdapter(
            @NonNull List<MessageItem> items,
            @NonNull OnMessageActionListener listener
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
            return new OutgoingViewHolder(ItemMessageOutgoingBinding.inflate(inflater, parent, false));
        }
        return new IncomingViewHolder(ItemMessageIncomingBinding.inflate(inflater, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        MessageItem item = items.get(position);
        if (holder instanceof OutgoingViewHolder) {
            ((OutgoingViewHolder) holder).bind(item);
        } else if (holder instanceof IncomingViewHolder) {
            ((IncomingViewHolder) holder).bind(item);
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public void submitList(@NonNull List<MessageItem> newItems) {
        items.clear();
        items.addAll(newItems);
        notifyDataSetChanged();
    }

    public void addMessage(@NonNull MessageItem item) {
        items.add(item);
        notifyItemInserted(items.size() - 1);
    }

    public void updateMessageStatus(long messageId, @NonNull MessageItem.Status status) {
        for (int i = items.size() - 1; i >= 0; i--) {
            if (items.get(i).getId() == messageId) {
                items.get(i).setStatus(status);
                notifyItemChanged(i);
                return;
            }
        }
    }

    public void updateMessageStarred(long messageId, boolean starred) {
        for (int i = items.size() - 1; i >= 0; i--) {
            if (items.get(i).getId() == messageId) {
                items.get(i).setStarred(starred);
                notifyItemChanged(i);
                return;
            }
        }
    }

    public void removeAt(int position) {
        if (position < 0 || position >= items.size()) {
            return;
        }
        items.remove(position);
        notifyItemRemoved(position);
    }

    private void bindDateHeader(@NonNull TextView tvDateHeader, @NonNull MessageItem item) {
        if (item.getDateHeader() != null && !item.getDateHeader().isEmpty()) {
            tvDateHeader.setVisibility(View.VISIBLE);
            tvDateHeader.setText(item.getDateHeader());
        } else {
            tvDateHeader.setVisibility(View.GONE);
        }
    }

    final class OutgoingViewHolder extends RecyclerView.ViewHolder {

        private final ItemMessageOutgoingBinding binding;

        OutgoingViewHolder(@NonNull ItemMessageOutgoingBinding binding) {
            super(binding.getRoot());
            this.binding = binding;

            View.OnClickListener retryClick = v -> {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) {
                    MessageItem item = items.get(pos);
                    if (selectionMode) {
                        toggleSelection(item.getId(), pos);
                    } else if (item.getStatus() == MessageItem.Status.FAILED) {
                        listener.onRetryClick(item, pos);
                    }
                }
            };
            binding.tvMetaStatus.setOnClickListener(retryClick);
            binding.tvMessageBody.setOnClickListener(retryClick);
            itemView.setOnClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION && selectionMode) {
                    toggleSelection(items.get(pos).getId(), pos);
                }
            });

            binding.tvMessageBody.setOnLongClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) {
                    MessageItem item = items.get(pos);
                    if (item.getStatus() == MessageItem.Status.SCHEDULED) {
                        return false;
                    }
                    if (selectionMode) {
                        toggleSelection(item.getId(), pos);
                    } else {
                        startSelection(item.getId());
                    }
                    return true;
                }
                return false;
            });

            binding.btnScheduleClock.setOnClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) {
                    listener.onScheduleClockClick(items.get(pos), v, pos);
                }
            });
        }

        void bind(@NonNull MessageItem item) {
            bindDateHeader(binding.tvDateHeader, item);
            boolean selected = selectionMode && selectedIds.contains(item.getId());
            int primaryTextColor = ContextCompat.getColor(
                    binding.getRoot().getContext(), R.color.color_text_primary);
            int whiteColor = ContextCompat.getColor(
                    binding.getRoot().getContext(), R.color.white);
            binding.tvMessageBody.setBackgroundResource(
                    selected ? R.drawable.bg_bubble_outgoing_selected : R.drawable.bg_bubble_outgoing);
            binding.tvMessageBody.setTextColor(selected ? whiteColor : primaryTextColor);
            LinkSafetyChecker.applyClickableLinks(binding.tvMessageBody, item.getBody(), url -> {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) {
                    if (selectionMode) {
                        toggleSelection(items.get(pos).getId(), pos);
                    } else {
                        listener.onLinkClick(url, items.get(pos), pos);
                    }
                }
            });

            int secondaryColor = ContextCompat.getColor(
                    binding.getRoot().getContext(), R.color.color_text_secondary);
            int errorColor = ContextCompat.getColor(
                    binding.getRoot().getContext(), R.color.color_error);

            if (item.getStatus() == MessageItem.Status.SCHEDULED) {
                binding.btnScheduleClock.setVisibility(View.VISIBLE);
                binding.ivSim.setVisibility(View.GONE);
                binding.tvMetaStatus.setText(binding.getRoot().getContext().getString(
                        R.string.label_will_be_sent, item.getFormattedTime()));
                binding.tvMetaStatus.setTextColor(errorColor);
            } else if (item.getStatus() == MessageItem.Status.SENDING) {
                binding.btnScheduleClock.setVisibility(View.GONE);
                binding.ivSim.setVisibility(View.GONE);
                binding.tvMetaStatus.setText(R.string.label_sending);
                binding.tvMetaStatus.setTextColor(secondaryColor);
            } else if (item.getStatus() == MessageItem.Status.FAILED) {
                binding.btnScheduleClock.setVisibility(View.GONE);
                binding.tvMetaStatus.setText(binding.getRoot().getContext().getString(
                        R.string.label_failed_tap_retry, item.getFormattedTime()));
                binding.tvMetaStatus.setTextColor(errorColor);
                binding.ivSim.setVisibility(View.VISIBLE);
                binding.ivSim.setImageResource(
                        item.getSimSlot() == 2 ? R.drawable.ic_sim_2 : R.drawable.ic_sim_1);
            } else {
                binding.btnScheduleClock.setVisibility(View.GONE);
                binding.ivSim.setVisibility(View.GONE);
                binding.tvMetaStatus.setText(item.getFormattedTime());
                binding.tvMetaStatus.setTextColor(secondaryColor);
            }
            binding.ivStar.setVisibility(item.isStarred() ? View.VISIBLE : View.GONE);
        }
    }

    final class IncomingViewHolder extends RecyclerView.ViewHolder {

        private final ItemMessageIncomingBinding binding;

        IncomingViewHolder(@NonNull ItemMessageIncomingBinding binding) {
            super(binding.getRoot());
            this.binding = binding;

            binding.tvMessageBody.setOnClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION && selectionMode) {
                    toggleSelection(items.get(pos).getId(), pos);
                }
            });
            itemView.setOnClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION && selectionMode) {
                    toggleSelection(items.get(pos).getId(), pos);
                }
            });

            binding.tvMessageBody.setOnLongClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) {
                    MessageItem item = items.get(pos);
                    if (selectionMode) {
                        toggleSelection(item.getId(), pos);
                    } else {
                        startSelection(item.getId());
                    }
                    return true;
                }
                return false;
            });
        }

        void bind(@NonNull MessageItem item) {
            bindDateHeader(binding.tvDateHeader, item);
            boolean selected = selectionMode && selectedIds.contains(item.getId());
            int primaryTextColor = ContextCompat.getColor(
                    binding.getRoot().getContext(), R.color.color_text_primary);
            int whiteColor = ContextCompat.getColor(
                    binding.getRoot().getContext(), R.color.white);
            binding.tvMessageBody.setBackgroundResource(
                    selected ? R.drawable.bg_bubble_incoming_selected : R.drawable.bg_bubble_incoming);
            binding.tvMessageBody.setTextColor(selected ? whiteColor : primaryTextColor);
            LinkSafetyChecker.applyClickableLinks(binding.tvMessageBody, item.getBody(), url -> {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) {
                    if (selectionMode) {
                        toggleSelection(items.get(pos).getId(), pos);
                    } else {
                        listener.onLinkClick(url, items.get(pos), pos);
                    }
                }
            });
            binding.tvMetaStatus.setText(item.getFormattedTime());
            binding.ivStar.setVisibility(item.isStarred() ? View.VISIBLE : View.GONE);
        }
    }
}
