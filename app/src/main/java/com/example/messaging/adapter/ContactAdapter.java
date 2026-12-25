package com.example.messaging.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.messaging.databinding.ItemContactBinding;
import com.example.messaging.databinding.ItemContactHeaderBinding;
import com.example.messaging.model.ContactItem;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Adapter displaying contacts grouped alphabetically with section headers (A, B, C...).
 */
public class ContactAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int VIEW_TYPE_HEADER = 0;
    private static final int VIEW_TYPE_CONTACT = 1;

    public interface OnContactClickListener {
        void onContactClick(@NonNull ContactItem contact);
    }

    private static final class Row {
        final boolean isHeader;
        final String header;
        final ContactItem contact;

        Row(String header) {
            this.isHeader = true;
            this.header = header;
            this.contact = null;
        }

        Row(ContactItem contact) {
            this.isHeader = false;
            this.header = null;
            this.contact = contact;
        }
    }

    private final List<Row> rows = new ArrayList<>();
    private final OnContactClickListener listener;

    public ContactAdapter(@NonNull OnContactClickListener listener) {
        this.listener = listener;
    }

    public void submitContacts(@NonNull List<ContactItem> contacts) {
        rows.clear();
        String lastHeader = null;
        for (ContactItem contact : contacts) {
            String name = contact.getName().trim();
            String header;
            if (!name.isEmpty() && Character.isLetter(name.charAt(0))) {
                header = String.valueOf(name.charAt(0)).toUpperCase(Locale.getDefault());
            } else {
                header = "#";
            }
            if (!header.equals(lastHeader)) {
                rows.add(new Row(header));
                lastHeader = header;
            }
            rows.add(new Row(contact));
        }
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        return rows.get(position).isHeader ? VIEW_TYPE_HEADER : VIEW_TYPE_CONTACT;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == VIEW_TYPE_HEADER) {
            return new HeaderViewHolder(ItemContactHeaderBinding.inflate(inflater, parent, false));
        }
        return new ContactViewHolder(ItemContactBinding.inflate(inflater, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Row row = rows.get(position);
        if (holder instanceof HeaderViewHolder && row.header != null) {
            ((HeaderViewHolder) holder).bind(row.header);
        } else if (holder instanceof ContactViewHolder && row.contact != null) {
            ((ContactViewHolder) holder).bind(row.contact);
        }
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    static final class HeaderViewHolder extends RecyclerView.ViewHolder {
        private final ItemContactHeaderBinding binding;

        HeaderViewHolder(@NonNull ItemContactHeaderBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(@NonNull String header) {
            binding.tvSectionHeader.setText(header);
        }
    }

    final class ContactViewHolder extends RecyclerView.ViewHolder {
        private final ItemContactBinding binding;

        ContactViewHolder(@NonNull ItemContactBinding binding) {
            super(binding.getRoot());
            this.binding = binding;

            binding.getRoot().setOnClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) {
                    Row row = rows.get(pos);
                    if (!row.isHeader && row.contact != null) {
                        listener.onContactClick(row.contact);
                    }
                }
            });
        }

        void bind(@NonNull ContactItem contact) {
            binding.tvContactName.setText(contact.getName());
            binding.tvContactPhone.setText(contact.getPhoneNumber());
        }
    }
}
