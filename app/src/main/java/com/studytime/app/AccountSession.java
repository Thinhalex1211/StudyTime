package com.studytime.app;

import android.content.Context;
import android.content.Intent;

final class AccountSession {
    static final long SIGNED_OUT = -1;
    static final long LEGACY = 0;
    static final String EXTRA_ACCOUNT = "account_id";
    private static final String PREFS = "studytime_session";
    private static final String ACTIVE_ACCOUNT = "active_account";

    private AccountSession() { }

    static long activeId(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getLong(ACTIVE_ACCOUNT, SIGNED_OUT);
    }

    static void save(Context context, long id) {
        if (!context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong(ACTIVE_ACCOUNT, id).commit()) {
            throw new IllegalStateException("Chưa lưu được phiên đăng nhập");
        }
    }

    static Intent main(Context context) {
        return new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
    }

    static Intent login(Context context) {
        return new Intent(context, AuthActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
    }
}
