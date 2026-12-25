package com.example.messaging.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.messaging.databinding.ItemBlockedNumberBinding;

import java.util.List;

/**
 * Adapter for the Blocked numbers list.
 */
public class BlockedNumberAdapter extends RecyclerView.Adapter<BlockedNumberAdapter.ViewHolder> {

    public interface OnRemoveClickListener {
        void onRemoveClick(@NonNull String number);
    }

    private final List<String> numbers;
    private final OnRemoveClickListener listener;

    public BlockedNumberAdapter(
            @NonNull List<String> numbers,
            @NonNull OnRemoveClickListener listener
    ) {
        this.numbers = numbers;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemBlockedNumberBinding binding = ItemBlockedNumberBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new ViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(numbers.get(position));
    }

    @Override
    public int getItemCount() {
        return numbers.size();
    }

    public void submitList(@NonNull List<String> newNumbers) {
        numbers.clear();
        numbers.addAll(newNumbers);
        notifyDataSetChanged();
    }

    final class ViewHolder extends RecyclerView.ViewHolder {

        private final ItemBlockedNumberBinding binding;

        ViewHolder(@NonNull ItemBlockedNumberBinding binding) {
            super(binding.getRoot());
            this.binding = binding;

            binding.btnRemove.setOnClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) {
                    listener.onRemoveClick(numbers.get(pos));
                }
            });
        }

        void bind(@NonNull String number) {
            binding.tvPhoneNumber.setText(number);
        }
    }
}
