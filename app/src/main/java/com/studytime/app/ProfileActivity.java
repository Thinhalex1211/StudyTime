package com.studytime.app;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ProfileActivity extends SignedInActivity {
    private static final int PICK_IMAGE = 40;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private Account profile;
    private byte[] selectedAvatar;
    private boolean busy;
    private EditText name;
    private Button save;

    @Override protected void onSignedInCreate(Bundle state) {
        try (AccountStore accounts = new AccountStore(this)) {
            profile = accounts.find(accountId);
        }
        if (profile == null) {
            logout();
            return;
        }
        setContentView(R.layout.activity_profile);
        name = findViewById(R.id.profileName);
        save = findViewById(R.id.saveProfile);
        name.setText(profile.name);
        ((TextView) findViewById(R.id.profileEmail)).setText(profile.email);
        selectedAvatar = state == null ? profile.avatar : state.getByteArray("selectedAvatar");
        renderAvatar();
        findViewById(R.id.backButton).setOnClickListener(view -> onBackPressed());
        findViewById(R.id.chooseAvatar).setOnClickListener(view -> chooseImage());
        findViewById(R.id.removeAvatar).setOnClickListener(view -> {
            selectedAvatar = null;
            renderAvatar();
        });
        save.setOnClickListener(view -> saveProfile());
        findViewById(R.id.changePassword).setOnClickListener(view -> changePassword());
        findViewById(R.id.signOut).setOnClickListener(view -> new AlertDialog.Builder(this)
                .setTitle(R.string.profile_sign_out)
                .setMessage(R.string.logout_explanation)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.profile_sign_out, (dialog, which) -> logout()).show());
        findViewById(R.id.profileSettings).setOnClickListener(view -> startActivity(new Intent(this, SettingsActivity.class)));
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putByteArray("selectedAvatar", selectedAvatar);
    }

    @Override protected void onDestroy() {
        io.shutdown();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (busy) return;
        if (profile != null && name != null && (!profile.name.equals(name.getText().toString().trim())
                || !Arrays.equals(profile.avatar, selectedAvatar))) {
            new AlertDialog.Builder(this).setTitle(R.string.profile_unsaved)
                    .setNegativeButton(R.string.action_cancel, null)
                    .setPositiveButton(R.string.action_discard, (dialog, which) -> finish()).show();
        } else {
            super.onBackPressed();
        }
    }

    private void chooseImage() {
        if (busy) return;
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                startActivityForResult(new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"), PICK_IMAGE);
                return;
            } catch (ActivityNotFoundException ignored) {
                // Tablets and emulator images may only provide the document picker.
            }
        }
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), PICK_IMAGE);
        } catch (ActivityNotFoundException unavailable) {
            toast(getString(R.string.avatar_picker_unavailable));
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_IMAGE || resultCode != RESULT_OK || data == null || data.getData() == null
                || accountId != AccountSession.activeId(this)) return;
        Uri uri = data.getData();
        setBusy(true);
        io.execute(() -> {
            try {
                byte[] thumbnail = AvatarImage.fromUri(getContentResolver(), uri);
                show(() -> {
                    selectedAvatar = thumbnail;
                    renderAvatar();
                });
            } catch (Exception failure) {
                show(() -> toast(getString(R.string.avatar_error)));
            }
        });
    }

    private void renderAvatar() {
        AvatarImage.show(findViewById(R.id.profileAvatarImage), findViewById(R.id.profileInitials),
                selectedAvatar, profile.initials());
        findViewById(R.id.removeAvatar).setVisibility(selectedAvatar == null ? View.GONE : View.VISIBLE);
    }

    private void saveProfile() {
        if (busy) return;
        String newName = name.getText().toString();
        byte[] avatar = selectedAvatar;
        setBusy(true);
        io.execute(() -> {
            try (AccountStore accounts = new AccountStore(getApplicationContext())) {
                accounts.updateProfile(accountId, newName, avatar);
                Account updated = accounts.find(accountId);
                show(() -> {
                    profile = updated;
                    name.setText(updated.name);
                    renderAvatar();
                    toast(getString(R.string.profile_saved));
                });
            } catch (IllegalArgumentException error) {
                show(() -> name.setError(error.getMessage()));
            } catch (RuntimeException error) {
                show(() -> toast(getString(R.string.profile_save_error)));
            }
        });
    }

    private void changePassword() {
        if (busy) return;
        View content = getLayoutInflater().inflate(R.layout.dialog_password, null);
        EditText current = content.findViewById(R.id.currentPassword);
        EditText next = content.findViewById(R.id.newPassword);
        EditText confirm = content.findViewById(R.id.confirmPassword);
        TextView feedback = content.findViewById(R.id.passwordFeedback);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.profile_change_password)
                .setView(content)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_save, null).create();
        dialog.setOnShowListener(ignored -> {
            Button apply = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            apply.setOnClickListener(view -> {
                char[] oldValue = AuthActivity.readPassword(current);
                char[] newValue = AuthActivity.readPassword(next);
                char[] repeated = AuthActivity.readPassword(confirm);
                boolean same = Arrays.equals(newValue, repeated);
                Arrays.fill(repeated, '\0');
                if (!same) {
                    Arrays.fill(oldValue, '\0');
                    Arrays.fill(newValue, '\0');
                    feedback.setText(R.string.password_mismatch);
                    return;
                }
                setBusy(true);
                apply.setEnabled(false);
                dialog.setCancelable(false);
                dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);
                io.execute(() -> {
                    try (AccountStore accounts = new AccountStore(getApplicationContext())) {
                        accounts.changePassword(accountId, oldValue, newValue);
                        show(() -> {
                            dialog.dismiss();
                            toast(getString(R.string.password_changed));
                        });
                    } catch (RuntimeException error) {
                        show(() -> {
                            feedback.setText(error instanceof IllegalArgumentException ? error.getMessage()
                                    : getString(R.string.profile_save_error));
                            apply.setEnabled(true);
                            dialog.setCancelable(true);
                            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(true);
                        });
                    } finally {
                        Arrays.fill(oldValue, '\0');
                        Arrays.fill(newValue, '\0');
                    }
                });
            });
        });
        dialog.show();
    }

    private void show(Runnable action) {
        runOnUiThread(() -> {
            if (!isFinishing() && !isDestroyed() && accountId == AccountSession.activeId(this)) {
                setBusy(false);
                action.run();
            }
        });
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        save.setEnabled(!busy);
        findViewById(R.id.signOut).setEnabled(!busy);
        findViewById(R.id.changePassword).setEnabled(!busy);
        findViewById(R.id.profileSettings).setEnabled(!busy);
        findViewById(R.id.removeAvatar).setEnabled(!busy);
        findViewById(R.id.chooseAvatar).setEnabled(!busy);
        findViewById(R.id.profileProgress).setVisibility(busy ? View.VISIBLE : View.GONE);
    }

    private void logout() {
        if (busy) return;
        try {
            ReminderScheduler.endSession(this, accountId);
            startActivity(AccountSession.login(this));
            finish();
        } catch (RuntimeException failure) {
            toast(getString(R.string.profile_save_error));
        }
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }
}
