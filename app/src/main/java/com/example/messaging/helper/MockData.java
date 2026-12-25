package com.example.messaging.helper;

import androidx.annotation.NonNull;

import com.example.messaging.model.ConversationItem;
import com.example.messaging.model.ConversationItem.Status;

import java.util.ArrayList;
import java.util.List;

/**
 * Sample data for the UI-first phase. Mirrors the conversations shown in the Figma Home_sc frames.
 */
public final class MockData {

    private MockData() {
    }

    @NonNull
    public static List<ConversationItem> conversations() {
        List<ConversationItem> list = new ArrayList<>();
        list.add(new ConversationItem("m1", "Robert Fox", "Hello, dear...", "Yesterday",
                null, Status.DRAFT, 0, false, false, null));
        list.add(new ConversationItem("m2", "+1 541 2XX 91XX",
                "Hi Sophia, Have you got the project report PDF?", "10:45 AM",
                null, Status.NORMAL, 0, true, true, null));
        list.add(new ConversationItem("m3", "TM-GMR458",
                "Hi, your LIM account OTP code is:4584. Do not share this....", "Yesterday",
                null, Status.NORMAL, 2, false, false, "4584"));
        list.add(new ConversationItem("m4", "Guy Hawkins",
                "Hi Sophia, Have you got the project report PDF?", "7:15 AM",
                "G", Status.NORMAL, 1, false, true, null));
        list.add(new ConversationItem("m5", "+1 245 8XX 80XX", "Hello, dear", "10-03-2025",
                null, Status.FAILED, 0, false, false, null));
        list.add(new ConversationItem("m6", "Dianne Russell",
                "Hi Sophia, Have you got the project report PDF?", "06-03-2025",
                "D", Status.NORMAL, 0, false, false, null));
        list.add(new ConversationItem("m7", "MG-4584HG",
                "We are waiting to hear from you! click www.bitmg.com/45/lead to...", "10-03-2025",
                "M", Status.NORMAL, 0, false, false, null));
        return list;
    }
}
