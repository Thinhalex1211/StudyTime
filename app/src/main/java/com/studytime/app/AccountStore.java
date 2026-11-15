package com.studytime.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Base64;
import android.util.Patterns;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutionException;

final class AccountStore implements AutoCloseable {
    private static final String[] PROFILE_COLUMNS = {"id", "display_name", "email", "avatar"};
    private static final String USERS_COLLECTION = "users";

    private final DatabaseHelper helper;
    private final FirebaseAuth auth;
    private final FirebaseFirestore firestore;

    AccountStore(Context context) {
        helper = new DatabaseHelper(context, AccountSession.LEGACY);
        auth = FirebaseAuth.getInstance();
        firestore = FirebaseFirestore.getInstance();
    }

    Account register(String name, String email, char[] password) {
        String cleanName = validateName(name);
        String cleanEmail = normalizedEmail(email);
        if (cleanEmail.length() > 254 || !Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            throw new IllegalArgumentException("Nhập địa chỉ email hợp lệ.");
        }
        validatePassword(password);

        String rawPassword = new String(password);
        try {
            //  Create an account on Firebase Authentication
            AuthResult result = Tasks.await(auth.createUserWithEmailAndPassword(cleanEmail, rawPassword));
            FirebaseUser user = result.getUser();
            if (user == null) {
                throw new IllegalStateException("Không thể khởi tạo người dùng trên Firebase.");
            }

            //  Update display name in Firebase Auth
            UserProfileChangeRequest profileUpdates = new UserProfileChangeRequest.Builder()
                    .setDisplayName(cleanName)
                    .build();
            Tasks.await(user.updateProfile(profileUpdates));

            // Save profile information to Cloud Firestore
            Map<String, Object> userDoc = new HashMap<>();
            userDoc.put("uid", user.getUid());
            userDoc.put("display_name", cleanName);
            userDoc.put("email", cleanEmail);
            userDoc.put("created_at", System.currentTimeMillis());
            Tasks.await(firestore.collection(USERS_COLLECTION).document(user.getUid()).set(userDoc));

            //  Synchronize with the local SQLite database to retrieve the long-type ID used for class schedules/exams.
            return upsertLocalAccount(cleanName, cleanEmail, password, null);

        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof FirebaseAuthException) {
                String code = ((FirebaseAuthException) cause).getErrorCode();
                if ("ERROR_EMAIL_ALREADY_IN_USE".equals(code)) {
                    throw new IllegalArgumentException("Email này đã được đăng ký trên hệ thống.");
                }
                if ("ERROR_INVALID_EMAIL".equals(code)) {
                    throw new IllegalArgumentException("Nhập địa chỉ email hợp lệ.");
                }
                if ("ERROR_WEAK_PASSWORD".equals(code)) {
                    throw new IllegalArgumentException("Mật khẩu quá yếu (cần ít nhất 8 ký tự).");
                }
            }
            throw new RuntimeException(cause != null ? cause : e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        }
    }

    Account authenticate(String email, char[] password) {
        if (password.length == 0 || password.length > 128) {
            return null;
        }
        String cleanEmail = normalizedEmail(email);
        String rawPassword = new String(password);

        try {
            // Sign in via Firebase Authentication
            AuthResult result = Tasks.await(auth.signInWithEmailAndPassword(cleanEmail, rawPassword));
            FirebaseUser user = result.getUser();
            if (user == null) {
                return null;
            }

            // Retrieve the display name and avatar from Cloud Firestore (if available)
            String displayName = user.getDisplayName();
            byte[] avatarBytes = null;

            DocumentSnapshot doc = Tasks.await(
                    firestore.collection(USERS_COLLECTION).document(user.getUid()).get()
            );
            if (doc.exists()) {
                String remoteName = doc.getString("display_name");
                if (remoteName != null && !remoteName.trim().isEmpty()) {
                    displayName = remoteName.trim();
                }
                String avatarBase64 = doc.getString("avatar_base64");
                if (avatarBase64 != null && !avatarBase64.isEmpty()) {
                    avatarBytes = Base64.decode(avatarBase64, Base64.DEFAULT);
                }
            }

            if (displayName == null || displayName.trim().isEmpty()) {
                int at = cleanEmail.indexOf('@');
                displayName = at > 0 ? cleanEmail.substring(0, at) : "Sinh viên";
            }

            // Synchronize to local SQLite and return the Account
            return upsertLocalAccount(displayName, cleanEmail, password, avatarBytes);

        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof FirebaseAuthException) {
                String code = ((FirebaseAuthException) cause).getErrorCode();
                if ("ERROR_USER_NOT_FOUND".equals(code)
                        || "ERROR_WRONG_PASSWORD".equals(code)
                        || "ERROR_INVALID_CREDENTIAL".equals(code)
                        || "ERROR_INVALID_EMAIL".equals(code)) {
                    return null;
                }
            }
            throw new RuntimeException(cause != null ? cause : e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        }
    }

    Account find(long id) {
        try (Cursor cursor = helper.getReadableDatabase().query(
                "accounts", PROFILE_COLUMNS, "id=?", key(id), null, null, null)) {
            return cursor.moveToFirst() ? readAccount(cursor) : null;
        }
    }

    void updateProfile(long id, String name, byte[] avatar) {
        String cleanName = validateName(name);

        // 1. Cập nhật trên Firebase Auth & Cloud Firestore
        FirebaseUser user = auth.getCurrentUser();
        if (user != null) {
            try {
                Tasks.await(user.updateProfile(
                        new UserProfileChangeRequest.Builder().setDisplayName(cleanName).build()
                ));
                Map<String, Object> updates = new HashMap<>();
                updates.put("display_name", cleanName);
                updates.put("avatar_base64", avatar != null ? Base64.encodeToString(avatar, Base64.NO_WRAP) : null);
                Tasks.await(firestore.collection(USERS_COLLECTION).document(user.getUid())
                        .set(updates, SetOptions.merge()));
            } catch (ExecutionException | InterruptedException e) {
                if (e instanceof InterruptedException) Thread.currentThread().interrupt();
                throw new RuntimeException("Không thể đồng bộ hồ sơ lên Firebase.", e);
            }
        }

        // 2. Cập nhật SQLite cục bộ
        ContentValues values = new ContentValues();
        values.put("display_name", cleanName);
        values.put("avatar", avatar);
        if (helper.getWritableDatabase().update("accounts", values, "id=?", key(id)) != 1) {
            throw new IllegalStateException("Tài khoản không còn trên thiết bị.");
        }
    }

    void changePassword(long id, char[] oldPassword, char[] newPassword) {
        validatePassword(newPassword);
        if (oldPassword.length == 0 || oldPassword.length > 128) {
            throw new IllegalArgumentException("Mật khẩu hiện tại chưa đúng.");
        }

        FirebaseUser user = auth.getCurrentUser();
        if (user == null || user.getEmail() == null) {
            throw new IllegalStateException("Phiên đăng nhập Firebase đã hết hạn. Vui lòng đăng nhập lại.");
        }

        try {
            // 1. Xác thực lại mật khẩu cũ trên Firebase và cập nhật mật khẩu mới
            AuthCredential credential = EmailAuthProvider.getCredential(user.getEmail(), new String(oldPassword));
            Tasks.await(user.reauthenticate(credential));
            Tasks.await(user.updatePassword(new String(newPassword)));
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof FirebaseAuthException) {
                throw new IllegalArgumentException("Mật khẩu hiện tại chưa đúng.");
            }
            throw new RuntimeException(cause != null ? cause : e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        }

        // 2. Cập nhật lại hash trong SQLite cục bộ
        byte[] salt = Passwords.newSalt();
        byte[] newHash = Passwords.hash(newPassword, salt, Passwords.ITERATIONS);
        try {
            ContentValues values = new ContentValues();
            values.put("salt", salt);
            values.put("password_hash", newHash);
            values.put("password_iterations", Passwords.ITERATIONS);
            helper.getWritableDatabase().update("accounts", values, "id=?", key(id));
        } finally {
            Arrays.fill(newHash, (byte) 0);
        }
    }

    private Account upsertLocalAccount(String cleanName, String cleanEmail, char[] password, byte[] remoteAvatar) {
        byte[] salt = Passwords.newSalt();
        byte[] hash = Passwords.hash(password, salt, Passwords.ITERATIONS);
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            long existingId = -1;
            byte[] existingAvatar = null;
            try (Cursor cursor = db.query("accounts", new String[]{"id", "avatar"},
                    "email=?", new String[]{cleanEmail}, null, null, null)) {
                if (cursor.moveToFirst()) {
                    existingId = cursor.getLong(0);
                    existingAvatar = cursor.getBlob(1);
                }
            }

            byte[] finalAvatar = remoteAvatar != null ? remoteAvatar : existingAvatar;
            ContentValues values = new ContentValues();
            values.put("display_name", cleanName);
            values.put("email", cleanEmail);
            values.put("salt", salt);
            values.put("password_hash", hash);
            values.put("password_iterations", Passwords.ITERATIONS);
            if (finalAvatar != null) {
                values.put("avatar", finalAvatar);
            }

            long id;
            if (existingId > 0) {
                db.update("accounts", values, "id=?", key(existingId));
                id = existingId;
            } else {
                boolean firstAccount = android.database.DatabaseUtils.queryNumEntries(db, "accounts") == 0;
                id = db.insertOrThrow("accounts", null, values);
                if (firstAccount) {
                    ContentValues owner = new ContentValues();
                    owner.put("account_id", id);
                    for (String table : new String[]{"courses", "exams"}) {
                        db.update(table, owner, "account_id=?", new String[]{"0"});
                    }
                }
            }
            db.setTransactionSuccessful();
            return new Account(id, cleanName, cleanEmail, finalAvatar);
        } finally {
            db.endTransaction();
            Arrays.fill(hash, (byte) 0);
        }
    }

    private static String validateName(String name) {
        String clean = name.trim();
        if (clean.isEmpty() || clean.length() > 60) {
            throw new IllegalArgumentException("Tên hiển thị cần từ 1 đến 60 ký tự.");
        }
        return clean;
    }

    private static void validatePassword(char[] password) {
        if (password.length < 8 || password.length > 128) {
            throw new IllegalArgumentException("Mật khẩu cần từ 8 đến 128 ký tự.");
        }
    }

    private static String normalizedEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static Account readAccount(Cursor cursor) {
        return new Account(cursor.getLong(0), cursor.getString(1), cursor.getString(2), cursor.getBlob(3));
    }

    private static String[] key(long id) {
        return new String[]{Long.toString(id)};
    }

    @Override
    public void close() {
        helper.close();
    }
}