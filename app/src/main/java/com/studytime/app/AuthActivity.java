package com.studytime.app;

import android.os.Bundle;
import android.text.Editable;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class AuthActivity extends BaseActivity {
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private boolean register;
    private boolean busy;
    private EditText name;
    private EditText email;
    private EditText password;
    private EditText confirm;
    private TextView error;
    private Button submit;
    private Button otherMode;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (AccountSession.activeId(this) > 0) {
            startActivity(AccountSession.main(this));
            finish();
            return;
        }
        com.google.firebase.auth.FirebaseAuth.getInstance().signOut();
        setContentView(R.layout.activity_auth);
        findViewById(R.id.authBanner).setClipToOutline(true);
        name = findViewById(R.id.authName);
        email = findViewById(R.id.authEmail);
        password = findViewById(R.id.authPassword);
        confirm = findViewById(R.id.authConfirm);
        error = findViewById(R.id.authError);
        submit = findViewById(R.id.authSubmit);
        otherMode = findViewById(R.id.authOtherMode);
        register = state != null && state.getBoolean("register");
        renderMode();
        otherMode.setOnClickListener(view -> {
            register = !register;
            password.getText().clear();
            confirm.getText().clear();
            renderMode();
        });
        submit.setOnClickListener(view -> submit());
    }

    @Override protected void onStart() {
        super.onStart();
        if (!isFinishing() && AccountSession.activeId(this) > 0) {
            startActivity(AccountSession.main(this));
            finish();
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("register", register);
    }

    private void renderMode() {
        findViewById(R.id.authNameGroup).setVisibility(register ? View.VISIBLE : View.GONE);
        findViewById(R.id.authConfirmGroup).setVisibility(register ? View.VISIBLE : View.GONE);
        ((TextView) findViewById(R.id.authTitle)).setText(register ? R.string.auth_create : R.string.auth_login);
        ((TextView) findViewById(R.id.authHint)).setText(register ? R.string.auth_new_hint : R.string.auth_login_hint);
        submit.setText(register ? R.string.auth_create : R.string.auth_login);
        otherMode.setText(register ? R.string.auth_have_account : R.string.auth_create_account);
        error.setVisibility(View.GONE);
        password.setAutofillHints(register ? "newPassword" : View.AUTOFILL_HINT_PASSWORD);
        email.setAutofillHints(View.AUTOFILL_HINT_EMAIL_ADDRESS);
    }

    private void submit() {
        if (busy) return;
        String displayName = name.getText().toString();
        String address = email.getText().toString();
        char[] secret = readPassword(password);
        if (register) {
            char[] repeated = readPassword(confirm);
            boolean same = Arrays.equals(secret, repeated);
            Arrays.fill(repeated, '\0');
            if (!same) {
                Arrays.fill(secret, '\0');
                showError(getString(R.string.password_mismatch));
                return;
            }
        }
        boolean creating = register;
        setBusy(true);
        error.setVisibility(View.GONE);
        IO.execute(() -> {
            Account account;
            try (AccountStore store = new AccountStore(getApplicationContext())) {
                account = creating ? store.register(displayName, address, secret) : store.authenticate(address, secret);
            } catch (IllegalArgumentException invalid) {
                runOnUiThread(() -> showError(invalid.getMessage()));
                return;
            } catch (RuntimeException failure) {
                runOnUiThread(() -> showError(getString(R.string.auth_error)));
                return;
            } finally {
                Arrays.fill(secret, '\0');
            }
            if (account == null) {
                runOnUiThread(() -> showError(getString(R.string.auth_invalid)));
                return;
            }
            try (DatabaseHelper dbHelper = new DatabaseHelper(getApplicationContext(), account.id)) {
                FirestoreSync.pullAllToLocal(dbHelper);
            } catch (Exception syncError) {
                runOnUiThread(() -> showError("Không thể đồng bộ dữ liệu: " + syncError.getMessage()));
                return;
            }
            runOnUiThread(() -> acceptAccount(account));
        });
    }

    private void acceptAccount(Account account) {
        if (isFinishing() || isDestroyed()) return;
        try {
            AccountSession.save(this, account.id);
        } catch (IllegalStateException failure) {
            showError(getString(R.string.auth_error));
            return;
        }
        password.getText().clear();
        confirm.getText().clear();
        InputMethodManager keyboard = getSystemService(InputMethodManager.class);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(submit.getWindowToken(), 0);
        startActivity(AccountSession.main(this));
        finish();
    }

    private void showError(String message) {
        if (isFinishing() || isDestroyed()) return;
        setBusy(false);
        error.setText(message);
        error.setVisibility(View.VISIBLE);
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        submit.setEnabled(!busy);
        otherMode.setEnabled(!busy);
        findViewById(R.id.authProgress).setVisibility(busy ? View.VISIBLE : View.GONE);
    }

    static char[] readPassword(EditText field) {
        Editable text = field.getText();
        char[] value = new char[text.length()];
        text.getChars(0, text.length(), value, 0);
        return value;
    }
}
