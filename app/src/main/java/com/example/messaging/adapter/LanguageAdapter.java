package com.example.messaging.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.messaging.R;
import com.example.messaging.databinding.ItemLanguageBinding;
import com.example.messaging.model.LanguageItem;

import java.util.List;

/**
 * Adapter for Screen 2 (LanguageActivity) single-choice language list.
 */
public class LanguageAdapter extends RecyclerView.Adapter<LanguageAdapter.LanguageViewHolder> {

    public interface OnLanguageSelectedListener {
        void onLanguageSelected(@NonNull LanguageItem item, int position);
    }

    private final List<LanguageItem> items;
    private final OnLanguageSelectedListener listener;
    private int selectedPosition;

    public LanguageAdapter(
            @NonNull List<LanguageItem> items,
            int initialSelectedPosition,
            @NonNull OnLanguageSelectedListener listener
    ) {
        this.items = items;
        this.selectedPosition = initialSelectedPosition;
        this.listener = listener;
    }

    @NonNull
    @Override
    public LanguageViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemLanguageBinding binding = ItemLanguageBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new LanguageViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull LanguageViewHolder holder, int position) {
        holder.bind(items.get(position), position == selectedPosition);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public int getSelectedPosition() {
        return selectedPosition;
    }

    @NonNull
    public LanguageItem getSelectedItem() {
        return items.get(selectedPosition);
    }

    public boolean hasSelection() {
        return selectedPosition != RecyclerView.NO_POSITION;
    }

    private void selectPosition(int newPosition) {
        if (newPosition == RecyclerView.NO_POSITION || newPosition == selectedPosition) {
            return;
        }
        int previous = selectedPosition;
        selectedPosition = newPosition;
        if (previous != RecyclerView.NO_POSITION) {
            notifyItemChanged(previous);
        }
        notifyItemChanged(selectedPosition);
        listener.onLanguageSelected(items.get(selectedPosition), selectedPosition);
    }

    final class LanguageViewHolder extends RecyclerView.ViewHolder {

        private final ItemLanguageBinding binding;

        LanguageViewHolder(@NonNull ItemLanguageBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
            binding.getRoot().setOnClickListener(v -> selectPosition(getBindingAdapterPosition()));
        }

        void bind(@NonNull LanguageItem item, boolean isSelected) {
            binding.ivFlag.setImageResource(item.getFlagResId());
            binding.tvLanguageName.setText(item.getDisplayName());

            int bgColor = ContextCompat.getColor(
                    binding.getRoot().getContext(),
                    isSelected ? R.color.color_surface_variant : R.color.transparent
            );
            binding.getRoot().setBackgroundColor(bgColor);

            binding.ivRadio.setImageResource(
                    isSelected ? R.drawable.ic_radio_selected : R.drawable.ic_radio_unselected
            );
            binding.getRoot().setSelected(isSelected);
        }
    }
}
