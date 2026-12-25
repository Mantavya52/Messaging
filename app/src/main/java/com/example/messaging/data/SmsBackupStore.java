package com.example.messaging.data;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.Telephony;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

/**
 * Local app-internal JSON backup and restore store for SMS messages.
 */
public final class SmsBackupStore {

    private static final String BACKUP_FILE_NAME = "sms_backup.json";
    private static final int BACKUP_VERSION = 1;

    private SmsBackupStore() {
    }

    public static final class BackupResult {
        public final int count;
        public final boolean success;
        public final boolean noPermission;

        BackupResult(int count, boolean success, boolean noPermission) {
            this.count = count;
            this.success = success;
            this.noPermission = noPermission;
        }
    }

    public static final class RestoreResult {
        public final int restoredCount;
        public final int totalInBackup;
        public final boolean success;
        public final boolean noBackup;
        public final boolean noPermission;

        RestoreResult(int restoredCount, int totalInBackup, boolean success, boolean noBackup, boolean noPermission) {
            this.restoredCount = restoredCount;
            this.totalInBackup = totalInBackup;
            this.success = success;
            this.noBackup = noBackup;
            this.noPermission = noPermission;
        }
    }

    @NonNull
    public static File getBackupFile(@NonNull Context context) {
        return new File(context.getApplicationContext().getFilesDir(), BACKUP_FILE_NAME);
    }

    public static boolean hasBackup(@NonNull Context context) {
        File file = getBackupFile(context);
        return file.exists() && file.length() > 0;
    }

    @NonNull
    public static BackupResult backupMessages(@NonNull Context context) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            return new BackupResult(0, false, true);
        }

        String[] projection = {
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE,
                Telephony.Sms.DATE_SENT,
                Telephony.Sms.READ,
                Telephony.Sms.SEEN,
                Telephony.Sms.TYPE,
                Telephony.Sms.STATUS,
                Telephony.Sms.SUBJECT
        };

        JSONArray messagesArray = new JSONArray();
        ContentResolver resolver = context.getContentResolver();

        try (Cursor cursor = resolver.query(
                Telephony.Sms.CONTENT_URI,
                projection,
                null,
                null,
                Telephony.Sms.DATE + " ASC"
        )) {
            if (cursor != null) {
                int idxAddress = cursor.getColumnIndex(Telephony.Sms.ADDRESS);
                int idxBody = cursor.getColumnIndex(Telephony.Sms.BODY);
                int idxDate = cursor.getColumnIndex(Telephony.Sms.DATE);
                int idxDateSent = cursor.getColumnIndex(Telephony.Sms.DATE_SENT);
                int idxRead = cursor.getColumnIndex(Telephony.Sms.READ);
                int idxSeen = cursor.getColumnIndex(Telephony.Sms.SEEN);
                int idxType = cursor.getColumnIndex(Telephony.Sms.TYPE);
                int idxStatus = cursor.getColumnIndex(Telephony.Sms.STATUS);
                int idxSubject = cursor.getColumnIndex(Telephony.Sms.SUBJECT);

                while (cursor.moveToNext()) {
                    JSONObject obj = new JSONObject();
                    obj.put("address", idxAddress >= 0 ? safeString(cursor.getString(idxAddress)) : "");
                    obj.put("body", idxBody >= 0 ? safeString(cursor.getString(idxBody)) : "");
                    obj.put("date", idxDate >= 0 ? cursor.getLong(idxDate) : 0L);
                    obj.put("date_sent", idxDateSent >= 0 ? cursor.getLong(idxDateSent) : 0L);
                    obj.put("read", idxRead >= 0 ? cursor.getInt(idxRead) : 1);
                    obj.put("seen", idxSeen >= 0 ? cursor.getInt(idxSeen) : 1);
                    obj.put("type", idxType >= 0 ? cursor.getInt(idxType) : Telephony.Sms.MESSAGE_TYPE_INBOX);
                    obj.put("status", idxStatus >= 0 ? cursor.getInt(idxStatus) : Telephony.Sms.STATUS_NONE);
                    if (idxSubject >= 0) {
                        String subject = cursor.getString(idxSubject);
                        if (!TextUtils.isEmpty(subject)) {
                            obj.put("subject", subject);
                        }
                    }
                    messagesArray.put(obj);
                }
            }

            JSONObject root = new JSONObject();
            root.put("version", BACKUP_VERSION);
            root.put("createdAt", System.currentTimeMillis());
            root.put("count", messagesArray.length());
            root.put("messages", messagesArray);

            File file = getBackupFile(context);
            try (FileOutputStream fos = new FileOutputStream(file, false)) {
                fos.write(root.toString().getBytes(StandardCharsets.UTF_8));
                fos.flush();
            }
            return new BackupResult(messagesArray.length(), true, false);
        } catch (SecurityException e) {
            return new BackupResult(0, false, true);
        } catch (JSONException | IOException e) {
            return new BackupResult(0, false, false);
        }
    }

    @NonNull
    public static RestoreResult restoreMessages(@NonNull Context context) {
        if (!hasBackup(context)) {
            return new RestoreResult(0, 0, false, true, false);
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            return new RestoreResult(0, 0, false, false, true);
        }

        File file = getBackupFile(context);
        String jsonText;
        try {
            jsonText = readFile(file);
        } catch (IOException e) {
            return new RestoreResult(0, 0, false, false, false);
        }

        JSONArray messagesArray;
        try {
            JSONObject root = new JSONObject(jsonText);
            messagesArray = root.optJSONArray("messages");
            if (messagesArray == null) {
                return new RestoreResult(0, 0, false, true, false);
            }
        } catch (JSONException e) {
            return new RestoreResult(0, 0, false, false, false);
        }

        ContentResolver resolver = context.getContentResolver();
        Set<String> existingKeys = loadExistingKeys(resolver);
        int restored = 0;

        for (int i = 0; i < messagesArray.length(); i++) {
            JSONObject obj = messagesArray.optJSONObject(i);
            if (obj == null) {
                continue;
            }
            String address = obj.optString("address", "");
            String body = obj.optString("body", "");
            long date = obj.optLong("date", 0L);
            long dateSent = obj.optLong("date_sent", 0L);
            int read = obj.optInt("read", 1);
            int seen = obj.optInt("seen", 1);
            int type = obj.optInt("type", Telephony.Sms.MESSAGE_TYPE_INBOX);
            int status = obj.optInt("status", Telephony.Sms.STATUS_NONE);
            String subject = obj.optString("subject", null);

            String key = buildKey(address, date, type, body);
            if (existingKeys.contains(key)) {
                continue;
            }

            ContentValues values = new ContentValues();
            values.put(Telephony.Sms.ADDRESS, address);
            values.put(Telephony.Sms.BODY, body);
            values.put(Telephony.Sms.DATE, date);
            values.put(Telephony.Sms.DATE_SENT, dateSent);
            values.put(Telephony.Sms.READ, read);
            values.put(Telephony.Sms.SEEN, seen);
            values.put(Telephony.Sms.TYPE, type);
            values.put(Telephony.Sms.STATUS, status);
            if (!TextUtils.isEmpty(subject)) {
                values.put(Telephony.Sms.SUBJECT, subject);
            }

            try {
                Uri inserted = resolver.insert(Telephony.Sms.CONTENT_URI, values);
                if (inserted != null) {
                    existingKeys.add(key);
                    restored++;
                }
            } catch (SecurityException e) {
                return new RestoreResult(restored, messagesArray.length(), false, false, true);
            } catch (IllegalArgumentException ignored) {
                // Skip malformed entry
            }
        }

        return new RestoreResult(restored, messagesArray.length(), true, false, false);
    }

    @NonNull
    private static Set<String> loadExistingKeys(@NonNull ContentResolver resolver) {
        Set<String> keys = new HashSet<>();
        String[] projection = {
                Telephony.Sms.ADDRESS,
                Telephony.Sms.DATE,
                Telephony.Sms.TYPE,
                Telephony.Sms.BODY
        };
        try (Cursor c = resolver.query(Telephony.Sms.CONTENT_URI, projection, null, null, null)) {
            if (c != null) {
                int idxAddress = c.getColumnIndex(Telephony.Sms.ADDRESS);
                int idxDate = c.getColumnIndex(Telephony.Sms.DATE);
                int idxType = c.getColumnIndex(Telephony.Sms.TYPE);
                int idxBody = c.getColumnIndex(Telephony.Sms.BODY);
                while (c.moveToNext()) {
                    String address = idxAddress >= 0 ? safeString(c.getString(idxAddress)) : "";
                    long date = idxDate >= 0 ? c.getLong(idxDate) : 0L;
                    int type = idxType >= 0 ? c.getInt(idxType) : 0;
                    String body = idxBody >= 0 ? safeString(c.getString(idxBody)) : "";
                    keys.add(buildKey(address, date, type, body));
                }
            }
        } catch (SecurityException | IllegalArgumentException ignored) {
            // Return whatever keys were collected.
        }
        return keys;
    }

    @NonNull
    private static String buildKey(@NonNull String address, long date, int type, @NonNull String body) {
        return address.trim() + "|" + date + "|" + type + "|" + body;
    }

    @NonNull
    private static String safeString(String value) {
        return value != null ? value : "";
    }

    @NonNull
    private static String readFile(@NonNull File file) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
        }
        return sb.toString();
    }
}
