package com.example.messaging.adapter;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.ForegroundColorSpan;
import android.text.style.MetricAffectingSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.messaging.R;
import com.example.messaging.databinding.ItemConversationBinding;
import com.example.messaging.model.ConversationItem;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Adapter for Home_sc (MainActivity) conversation list supporting all UI states:
 * normal, draft, failed, unread badge, muted, pinned, initial avatar, and OTP copy button.
 */
public class ConversationAdapter extends RecyclerView.Adapter<ConversationAdapter.ConversationViewHolder> {

    public interface OnConversationActionListener {
        void onConversationClick(@NonNull ConversationItem item);

        void onCopyOtpClick(@NonNull ConversationItem item, @NonNull String otpCode);

        /** Called whenever selection mode starts/ends or the selected set changes. */
        void onSelectionChanged(int selectedCount);
    }

    private final Set<String> selectedIds = new HashSet<>();
    private boolean selectionMode = false;

    public boolean isSelectionMode() {
        return selectionMode;
    }

    public int getSelectedCount() {
        return selectedIds.size();
    }

    public boolean isAllSelected() {
        return !items.isEmpty() && selectedIds.size() == items.size();
    }

    @NonNull
    public List<ConversationItem> getSelectedItems() {
        List<ConversationItem> result = new ArrayList<>();
        for (ConversationItem item : items) {
            if (selectedIds.contains(item.getId())) {
                result.add(item);
            }
        }
        return result;
    }

    public void clearSelection() {
        selectionMode = false;
        selectedIds.clear();
        notifyDataSetChanged();
        listener.onSelectionChanged(0);
    }

    public void toggleSelectAll() {
        if (isAllSelected()) {
            selectedIds.clear();
            selectionMode = false;
        } else {
            for (ConversationItem item : items) {
                selectedIds.add(item.getId());
            }
        }
        notifyDataSetChanged();
        listener.onSelectionChanged(selectedIds.size());
    }

    private void toggleSelected(@NonNull ConversationItem item, int position) {
        if (!selectedIds.remove(item.getId())) {
            selectedIds.add(item.getId());
        } else if (selectedIds.isEmpty()) {
            selectionMode = false;
        }
        notifyItemChanged(position);
        listener.onSelectionChanged(selectedIds.size());
    }

    private final List<ConversationItem> items;
    private final OnConversationActionListener listener;
    private boolean blockedMode = false;

    public void setBlockedMode(boolean blockedMode) {
        this.blockedMode = blockedMode;
        notifyDataSetChanged();
    }

    public ConversationAdapter(
            @NonNull List<ConversationItem> items,
            @NonNull OnConversationActionListener listener
    ) {
        this.items = items;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ConversationViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemConversationBinding binding = ItemConversationBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new ConversationViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ConversationViewHolder holder, int position) {
        holder.bind(items.get(position));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    @NonNull
    public ConversationItem getItemAt(int position) {
        return items.get(position);
    }

    public void removeAt(int position) {
        if (position < 0 || position >= items.size()) {
            return;
        }
        items.remove(position);
        notifyItemRemoved(position);
    }

    public void restoreAt(int position, @NonNull ConversationItem item) {
        int safePos = Math.max(0, Math.min(position, items.size()));
        items.add(safePos, item);
        notifyItemInserted(safePos);
    }

    public void submitList(@NonNull List<ConversationItem> newItems) {
        items.clear();
        items.addAll(newItems);
        notifyDataSetChanged();
    }

    final class ConversationViewHolder extends RecyclerView.ViewHolder {

        private final ItemConversationBinding binding;

        ConversationViewHolder(@NonNull ItemConversationBinding binding) {
            super(binding.getRoot());
            this.binding = binding;

            binding.getRoot().setOnClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos == RecyclerView.NO_POSITION) {
                    return;
                }
                if (selectionMode) {
                    toggleSelected(items.get(pos), pos);
                } else {
                    listener.onConversationClick(items.get(pos));
                }
            });

            binding.getRoot().setOnLongClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos == RecyclerView.NO_POSITION || selectionMode) {
                    return false;
                }
                selectionMode = true;
                selectedIds.add(items.get(pos).getId());
                notifyDataSetChanged();
                listener.onSelectionChanged(selectedIds.size());
                return true;
            });

            binding.btnCopyOtp.setOnClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) {
                    ConversationItem item = items.get(pos);
                    if (item.getOtpCode() != null) {
                        listener.onCopyOtpClick(item, item.getOtpCode());
                    }
                }
            });
        }

        void bind(@NonNull ConversationItem item) {
            // Selected rows show a blue check circle in place of the avatar
            boolean selected = selectionMode && selectedIds.contains(item.getId());
            binding.ivSelected.setVisibility(selected ? View.VISIBLE : View.GONE);

            // Avatar: blocked icon vs initial letter circle vs default placeholder icon
            if (blockedMode) {
                binding.tvAvatarInitial.setVisibility(View.GONE);
                binding.ivAvatar.setVisibility(View.VISIBLE);
                // Placeholder icon: replace with exported ic_blocked_avatar
                binding.ivAvatar.setImageResource(R.drawable.ic_blocked_avatar);
            } else if (item.getAvatarInitial() != null && !item.getAvatarInitial().isEmpty()) {
                binding.ivAvatar.setVisibility(View.GONE);
                binding.tvAvatarInitial.setVisibility(View.VISIBLE);
                binding.tvAvatarInitial.setText(item.getAvatarInitial());
            } else {
                binding.tvAvatarInitial.setVisibility(View.GONE);
                binding.ivAvatar.setVisibility(View.VISIBLE);
                binding.ivAvatar.setImageResource(R.drawable.ic_avatar_placeholder);
            }

            binding.tvSenderName.setText(item.getSenderName());
            binding.tvTimestamp.setText(item.getTimestamp());

            // Preview styling based on Draft / Failed / Unread / Read
            android.content.Context ctx = binding.getRoot().getContext();
            int primaryTextColor = ContextCompat.getColor(ctx, R.color.color_text_primary);
            int secondaryTextColor = ContextCompat.getColor(ctx, R.color.color_text_secondary);
            int primaryColor = ContextCompat.getColor(ctx, R.color.color_primary);
            int errorColor = ContextCompat.getColor(ctx, R.color.color_error);
            Typeface regularFont = Typeface.create("sans-serif-medium", Typeface.NORMAL);
            Typeface mediumFont = com.example.messaging.ui.DialogFonts.semibold();

            if (item.getStatus() == ConversationItem.Status.DRAFT) {
                String prefix = ctx.getString(R.string.label_draft_prefix);
                SpannableStringBuilder ssb = new SpannableStringBuilder(prefix + item.getPreviewText());
                ssb.setSpan(
                        new ForegroundColorSpan(primaryColor),
                        0,
                        prefix.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                );
                if (mediumFont != null) {
                    ssb.setSpan(
                            new CustomTypefaceSpan(mediumFont),
                            0,
                            prefix.length(),
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    );
                }
                ssb.setSpan(
                        new ForegroundColorSpan(secondaryTextColor),
                        prefix.length(),
                        ssb.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                );
                binding.tvPreview.setTypeface(regularFont);
                binding.tvPreview.setText(ssb);
            } else if (item.getStatus() == ConversationItem.Status.FAILED) {
                String prefix = ctx.getString(R.string.label_failed_prefix) + " : ";
                SpannableStringBuilder ssb = new SpannableStringBuilder(prefix + item.getPreviewText());
                ssb.setSpan(
                        new ForegroundColorSpan(errorColor),
                        0,
                        prefix.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                );
                if (mediumFont != null) {
                    ssb.setSpan(
                            new CustomTypefaceSpan(mediumFont),
                            0,
                            prefix.length(),
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    );
                }
                ssb.setSpan(
                        new ForegroundColorSpan(primaryTextColor),
                        prefix.length(),
                        ssb.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                );
                binding.tvPreview.setTypeface(regularFont);
                binding.tvPreview.setText(ssb);
            } else {
                boolean isUnread = item.getUnreadCount() > 0;
                binding.tvPreview.setText(item.getPreviewText());
                binding.tvPreview.setTextColor(isUnread ? primaryTextColor : secondaryTextColor);
                binding.tvPreview.setTypeface(regularFont);
            }

            // Status icons & unread badge
            binding.ivMuted.setVisibility(item.isMuted() ? View.VISIBLE : View.GONE);
            binding.ivPinned.setVisibility(item.isPinned() ? View.VISIBLE : View.GONE);

            if (item.getUnreadCount() > 0) {
                binding.tvUnreadBadge.setVisibility(View.VISIBLE);
                binding.tvUnreadBadge.setText(item.getUnreadCount() > 99 ? "99+" : String.valueOf(item.getUnreadCount()));
            } else {
                binding.tvUnreadBadge.setVisibility(View.GONE);
            }

            // Optional OTP copy button
            if (item.getOtpCode() != null && !item.getOtpCode().isEmpty()) {
                binding.btnCopyOtp.setVisibility(View.VISIBLE);
                binding.btnCopyOtp.setText(
                        binding.getRoot().getContext().getString(R.string.label_copy_otp, item.getOtpCode())
                );
            } else {
                binding.btnCopyOtp.setVisibility(View.GONE);
            }
        }
    }

    private static final class CustomTypefaceSpan extends MetricAffectingSpan {
        private final Typeface typeface;

        CustomTypefaceSpan(@NonNull Typeface typeface) {
            this.typeface = typeface;
        }

        @Override
        public void updateMeasureState(@NonNull TextPaint textPaint) {
            textPaint.setTypeface(typeface);
        }

        @Override
        public void updateDrawState(@NonNull TextPaint textPaint) {
            textPaint.setTypeface(typeface);
        }
    }
}
