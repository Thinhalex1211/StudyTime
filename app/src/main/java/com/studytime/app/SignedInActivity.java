package com.studytime.app;

import android.os.Bundle;

abstract class SignedInActivity extends BaseActivity {
    protected long accountId;
    private boolean opened;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        accountId = AccountSession.activeId(this);
        if (accountId <= 0) {
            startActivity(AccountSession.login(this));
            finish();
            return;
        }
        long intended = getIntent().getLongExtra(AccountSession.EXTRA_ACCOUNT, accountId);
        if (intended != accountId || (state != null && state.getLong(AccountSession.EXTRA_ACCOUNT, accountId) != accountId)) {
            startActivity(AccountSession.main(this));
            finish();
            return;
        }
        opened = true;
        onSignedInCreate(state);
    }

    protected abstract void onSignedInCreate(Bundle state);

    @Override protected void onResume() {
        super.onResume();
        if (!opened) {
            return;
        }
        if (accountId != AccountSession.activeId(this)) {
            finish();
            return;
        }
        onSignedInResume();
    }

    protected void onSignedInResume() { }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putLong(AccountSession.EXTRA_ACCOUNT, accountId);
    }
}
