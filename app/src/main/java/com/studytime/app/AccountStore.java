package com.studytime.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteDatabase;
import android.util.Patterns;
import java.util.Arrays;
import java.util.Locale;

final class AccountStore implements AutoCloseable {
    private static final String[] PROFILE_COLUMNS = {"id", "display_name", "email", "avatar"};
    private final DatabaseHelper helper;

    AccountStore(Context context) {
        helper = new DatabaseHelper(context, AccountSession.LEGACY);
    }

    Account register(String name, String email, char[] password) {
        String cleanName = validateName(name);
        String cleanEmail = normalizedEmail(email);
        if (cleanEmail.length() > 254 || !Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches()) {
            throw new IllegalArgumentException("Nhập địa chỉ email hợp lệ.");
        }
        validatePassword(password);
        byte[] salt = Passwords.newSalt();
        byte[] hash = Passwords.hash(password, salt, Passwords.ITERATIONS);
        try {
            SQLiteDatabase db = helper.getWritableDatabase();
            db.beginTransaction();
            try {
                boolean firstAccount = android.database.DatabaseUtils.queryNumEntries(db, "accounts") == 0;
                ContentValues values = new ContentValues();
                values.put("display_name", cleanName);
                values.put("email", cleanEmail);
                values.put("salt", salt);
                values.put("password_hash", hash);
                values.put("password_iterations", Passwords.ITERATIONS);
                long id = db.insertOrThrow("accounts", null, values);
                if (firstAccount) {
                    ContentValues owner = new ContentValues();
                    owner.put("account_id", id);
                    for (String table : new String[]{"courses", "exams"}) {
                        db.update(table, owner, "account_id=?", new String[]{"0"});
                    }
                }
                db.setTransactionSuccessful();
                return new Account(id, cleanName, cleanEmail, null);
            } catch (SQLiteConstraintException error) {
                if (emailExists(db, cleanEmail)) {
                    throw new IllegalArgumentException("Email này đã có tài khoản trên thiết bị.");
                }
                throw error;
            } finally {
                db.endTransaction();
            }
        } finally {
            Arrays.fill(hash, (byte) 0);
        }
    }

    Account authenticate(String email, char[] password) {
        if (password.length == 0 || password.length > 128) {
            return null;
        }
        String[] columns = {"id", "display_name", "email", "avatar", "salt", "password_hash", "password_iterations"};
        try (Cursor cursor = helper.getReadableDatabase().query(
                "accounts", columns, "email=?", new String[]{normalizedEmail(email)}, null, null, null)) {
            if (!cursor.moveToFirst() || !Passwords.matches(password, cursor.getBlob(4),
                    cursor.getInt(6), cursor.getBlob(5))) {
                return null;
            }
            return readAccount(cursor);
        }
    }

    Account find(long id) {
        try (Cursor cursor = helper.getReadableDatabase().query(
                "accounts", PROFILE_COLUMNS, "id=?", key(id), null, null, null)) {
            return cursor.moveToFirst() ? readAccount(cursor) : null;
        }
    }

    void updateProfile(long id, String name, byte[] avatar) {
        ContentValues values = new ContentValues();
        values.put("display_name", validateName(name));
        values.put("avatar", avatar);
        if (helper.getWritableDatabase().update("accounts", values, "id=?", key(id)) != 1) {
            throw new IllegalStateException("Tài khoản không còn trên thiết bị.");
        }
    }

    void changePassword(long id, char[] oldPassword, char[] newPassword) {
        validatePassword(newPassword);
        SQLiteDatabase db = helper.getWritableDatabase();
        byte[] oldHash;
        try (Cursor cursor = db.query("accounts", new String[]{"salt", "password_hash", "password_iterations"},
                "id=?", key(id), null, null, null)) {
            if (!cursor.moveToFirst() || oldPassword.length == 0 || oldPassword.length > 128
                    || !Passwords.matches(oldPassword, cursor.getBlob(0), cursor.getInt(2), cursor.getBlob(1))) {
                throw new IllegalArgumentException("Mật khẩu hiện tại chưa đúng.");
            }
            oldHash = cursor.getBlob(1);
        }
        byte[] salt = Passwords.newSalt();
        byte[] newHash = Passwords.hash(newPassword, salt, Passwords.ITERATIONS);
        try {
            var update = db.compileStatement(
                    "UPDATE accounts SET salt=?, password_hash=?, password_iterations=? WHERE id=? AND password_hash=?");
            try {
                update.bindBlob(1, salt);
                update.bindBlob(2, newHash);
                update.bindLong(3, Passwords.ITERATIONS);
                update.bindLong(4, id);
                update.bindBlob(5, oldHash);
                if (update.executeUpdateDelete() != 1) {
                    throw new IllegalStateException("Mật khẩu đã thay đổi. Vui lòng thử lại.");
                }
            } finally {
                update.close();
            }
        } finally {
            Arrays.fill(newHash, (byte) 0);
            Arrays.fill(oldHash, (byte) 0);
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

    private static boolean emailExists(SQLiteDatabase db, String email) {
        try (Cursor cursor = db.query("accounts", new String[]{"id"}, "email=?",
                new String[]{email}, null, null, null)) {
            return cursor.moveToFirst();
        }
    }

    private static Account readAccount(Cursor cursor) {
        return new Account(cursor.getLong(0), cursor.getString(1), cursor.getString(2), cursor.getBlob(3));
    }

    private static String[] key(long id) {
        return new String[]{Long.toString(id)};
    }

    @Override public void close() {
        helper.close();
    }
}
