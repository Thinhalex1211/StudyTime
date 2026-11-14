package com.studytime.app;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Calendar;

public final class ReminderFormActivity extends SignedInActivity {
    private DatabaseHelper db;
    private CustomReminder reminder;
    private Calendar when;
    private EditText title;
    private EditText note;
    private TextView feedback;
    private Button date;
    private Button time;
    private long originalTime;

    @Override protected void onSignedInCreate(Bundle state) {
        long id = getIntent().getLongExtra("id", 0);
        db = new DatabaseHelper(this, accountId);
        reminder = id == 0 ? new CustomReminder() : db.getReminder(id);
        if (reminder == null) {
            Toast.makeText(this, R.string.reminder_unavailable, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        setContentView(R.layout.activity_reminder_form);
        title = findViewById(R.id.reminderTitle);
        note = findViewById(R.id.reminderNote);
        feedback = findViewById(R.id.reminderFeedback);
        date = findViewById(R.id.reminderDate);
        time = findViewById(R.id.reminderTime);
        if (id > 0) ((TextView) findViewById(R.id.reminderFormHeading)).setText(R.string.reminder_edit);
        title.setText(reminder.title);
        note.setText(reminder.note);

        when = Calendar.getInstance();
        if (id == 0) {
            when.add(Calendar.MINUTE, 5);
            when.set(Calendar.SECOND, 0);
            when.set(Calendar.MILLISECOND, 0);
        } else {
            when.setTimeInMillis(reminder.atMillis);
        }
        originalTime = when.getTimeInMillis();
        if (state != null) {
            originalTime = state.getLong("originalTime", originalTime);
            when.setTimeInMillis(state.getLong("selectedTime", originalTime));
        }
        renderWhen();
        date.setOnClickListener(view -> pickDate());
        time.setOnClickListener(view -> pickTime());
        findViewById(R.id.backButton).setOnClickListener(view -> onBackPressed());
        findViewById(R.id.saveReminder).setOnClickListener(view -> save());
    }

    private void pickDate() {
        new DatePickerDialog(this, (picker, year, month, day) -> {
            when.set(Calendar.DAY_OF_MONTH, 1);
            when.set(Calendar.YEAR, year);
            when.set(Calendar.MONTH, month);
            when.set(Calendar.DAY_OF_MONTH, day);
            renderWhen();
        }, when.get(Calendar.YEAR), when.get(Calendar.MONTH), when.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void pickTime() {
        new TimePickerDialog(this, (picker, hour, minute) -> {
            when.set(Calendar.HOUR_OF_DAY, hour);
            when.set(Calendar.MINUTE, minute);
            when.set(Calendar.SECOND, 0);
            when.set(Calendar.MILLISECOND, 0);
            renderWhen();
        }, when.get(Calendar.HOUR_OF_DAY), when.get(Calendar.MINUTE), true).show();
    }

    private void renderWhen() {
        date.setText(TimeUtils.date(when.getTimeInMillis()));
        time.setText(TimeUtils.clock(when.get(Calendar.HOUR_OF_DAY) * 60 + when.get(Calendar.MINUTE)));
        feedback.setVisibility(View.GONE);
    }

    private void save() {
        String entered = title.getText().toString().trim();
        if (entered.isEmpty()) {
            title.setError(getString(R.string.reminder_title_label));
            title.requestFocus();
            return;
        }
        long at = when.getTimeInMillis();
        if (at <= System.currentTimeMillis() && (reminder.id == 0 || at != reminder.atMillis)) {
            feedback.setText(R.string.reminder_when_invalid);
            feedback.setVisibility(View.VISIBLE);
            return;
        }
        CustomReminder updated = new CustomReminder();
        updated.id = reminder.id;
        updated.title = entered;
        updated.note = note.getText().toString();
        updated.atMillis = at;
        try {
            synchronized (ReminderScheduler.class) {
                updated.id = db.saveReminder(updated);
                reminder.id = updated.id;
                if (reminder.atMillis != updated.atMillis) {
                    ReminderScheduler.forgetDelivery(this, accountId, ReminderScheduler.CUSTOM, updated.id);
                    ReminderReceiver.dismiss(this, accountId, ReminderScheduler.CUSTOM, updated.id);
                }
                try {
                    ReminderScheduler.scheduleCustom(this, accountId, updated);
                } catch (IllegalStateException schedulingError) {
                    Toast.makeText(this, R.string.reminder_retry_schedule, Toast.LENGTH_LONG).show();
                    finish();
                    return;
                }
            }
            Toast.makeText(this, R.string.reminder_saved, Toast.LENGTH_SHORT).show();
            finish();
        } catch (RuntimeException error) {
            feedback.setText(R.string.reminder_save_failed);
            feedback.setVisibility(View.VISIBLE);
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (when != null) {
            state.putLong("selectedTime", when.getTimeInMillis());
            state.putLong("originalTime", originalTime);
        }
    }

    @Override public void onBackPressed() {
        if (reminder == null || when == null) {
            super.onBackPressed();
            return;
        }
        boolean changed = !reminder.title.equals(title.getText().toString().trim())
                || !reminder.note.equals(note.getText().toString().trim()) || when.getTimeInMillis() != originalTime;
        if (changed) {
            new AlertDialog.Builder(this).setTitle(R.string.reminder_unsaved)
                    .setNegativeButton(R.string.action_cancel, null)
                    .setPositiveButton(R.string.action_discard, (dialog, choice) -> finish()).show();
        } else {
            super.onBackPressed();
        }
    }

    @Override protected void onDestroy() {
        if (db != null) db.close();
        super.onDestroy();
    }
}
