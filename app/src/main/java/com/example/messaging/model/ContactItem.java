package com.example.messaging.model;

import androidx.annotation.NonNull;

/**
 * Simple model representing a device contact with a phone number.
 */
public class ContactItem {

    private final String name;
    private final String phoneNumber;

    public ContactItem(@NonNull String name, @NonNull String phoneNumber) {
        this.name = name;
        this.phoneNumber = phoneNumber;
    }

    @NonNull
    public String getName() {
        return name;
    }

    @NonNull
    public String getPhoneNumber() {
        return phoneNumber;
    }
}
