package com.example.messaging;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.example.messaging.databinding.ActivityBlockedBinding;

/**
 * Blocked hub screen linking to Blocked numbers and Blocked messages.
 */
public class BlockedActivity extends BaseActivity {

    private ActivityBlockedBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivityBlockedBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());


        binding.btnBack.setOnClickListener(v -> finish());
        binding.rowBlockedNumbers.setOnClickListener(v ->
                startActivity(new Intent(this, BlockedNumbersActivity.class))
        );
        binding.rowBlockedMessages.setOnClickListener(v ->
                startActivity(new Intent(this, BlockedMessagesActivity.class))
        );
    }
}
