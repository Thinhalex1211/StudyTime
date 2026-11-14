package com.studytime.app;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.os.Build;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;

import android.os.Parcelable;
import android.view.View;
import android.widget.Button;
import android.widget.RadioGroup;
import android.widget.TextView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;

public final class InboxActivity extends SignedInActivity {
    private DatabaseHelper db;
    private RecyclerView list;
    private RadioGroup tabs;
    private boolean reminders;
    private long openItem;
    private boolean listening;
    private final BroadcastReceiver inboxChanges = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            render(true);
        }
    };

    @Override protected void onSignedInCreate(Bundle state) {
        setContentView(R.layout.activity_inbox);
        db = new DatabaseHelper(this, accountId);
        list = findViewById(R.id.inboxList);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setItemAnimator(null);
        tabs = findViewById(R.id.inboxTabs);
        reminders = state != null && state.getBoolean("reminders");
        openItem = state == null ? getIntent().getLongExtra(ReminderReceiver.EXTRA_INBOX, 0)
                : state.getLong("openItem");
        tabs.check(reminders ? R.id.tabReminders : R.id.tabReceived);
        tabs.setOnCheckedChangeListener((group, id) -> {
            reminders = id == R.id.tabReminders;
            render(false);
        });
        findViewById(R.id.backButton).setOnClickListener(view -> finish());
        findViewById(R.id.inboxSettings).setOnClickListener(view -> settings());
        findViewById(R.id.inboxPermission).setOnClickListener(view -> settings());
        findViewById(R.id.addReminder).setOnClickListener(view -> editReminder(0));
    }

    @Override protected void onSignedInResume() {
        render(true);
        if (openItem > 0) {
            long id = openItem;
            openItem = 0;
            for (InboxItem item : db.getInbox()) {
                if (item.id == id) {
                    showDetail(item);
                    break;
                }
            }
        }
        if (!listening) {
            IntentFilter events = new IntentFilter(ReminderReceiver.INBOX_CHANGED);
            int flags = Build.VERSION.SDK_INT >= 33 ? Context.RECEIVER_NOT_EXPORTED : 0;
            registerReceiver(inboxChanges, events, ReminderReceiver.INBOX_PERMISSION, null, flags);
            listening = true;
        }
    }

    @Override protected void onPause() {
        if (listening) {
            unregisterReceiver(inboxChanges);
            listening = false;
        }
        super.onPause();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("reminders", reminders);
        state.putLong("openItem", openItem);
    }

    @Override protected void onDestroy() {
        if (db != null) db.close();
        super.onDestroy();
    }

    private void render(boolean preserveScroll) {
        if (isFinishing() || db == null) return;
        boolean paused = !ReminderScheduler.enabled(this);
        Button permission = findViewById(R.id.inboxPermission);
        permission.setVisibility(paused || !ReminderReceiver.canNotify(this) ? View.VISIBLE : View.GONE);
        permission.setText(paused ? R.string.inbox_paused : R.string.inbox_enable_system);

        List<InboxAdapter.Row> rows = reminders ? scheduledRows() : receivedRows();
        Parcelable scroll = preserveScroll ? list.getLayoutManager().onSaveInstanceState() : null;
        list.setAdapter(new InboxAdapter(rows));
        if (scroll != null) list.getLayoutManager().onRestoreInstanceState(scroll);
        list.setVisibility(rows.isEmpty() ? View.GONE : View.VISIBLE);
        findViewById(R.id.inboxEmpty).setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
        ((TextView) findViewById(R.id.inboxEmptyTitle)).setText(reminders ? R.string.reminders_empty_title : R.string.inbox_empty_title);
        ((TextView) findViewById(R.id.inboxEmptyNote)).setText(reminders ? R.string.reminders_empty_note : R.string.inbox_empty_note);
    }

    private List<InboxAdapter.Row> receivedRows() {
        List<InboxAdapter.Row> rows = new ArrayList<>();
        for (InboxItem item : db.getInbox()) {
            rows.add(new InboxAdapter.Row(item.id, item.title, item.message, TimeUtils.datetime(item.receivedAt),
                    item.read ? "" : getString(R.string.inbox_new), () -> showDetail(item),
                    item.read ? null : () -> markRead(item), () -> deleteMessage(item), false));
        }
        return rows;
    }

    private List<InboxAdapter.Row> scheduledRows() {
        List<InboxAdapter.Row> rows = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (CustomReminder reminder : db.getReminders()) {
            boolean delivered = ReminderScheduler.wasDelivered(this, accountId, ReminderScheduler.CUSTOM,
                    reminder.id, reminder.atMillis);
            int status = delivered ? R.string.reminder_delivered : now >= reminder.atMillis ? R.string.reminder_past
                    : ReminderScheduler.enabled(this) ? R.string.reminder_pending : R.string.inbox_paused;
            rows.add(new InboxAdapter.Row(reminder.id, reminder.title, reminder.note, TimeUtils.datetime(reminder.atMillis),
                    getString(status), () -> editReminder(reminder.id), null,
                    () -> deleteReminder(reminder), true));
        }
        return rows;
    }

    private void showDetail(InboxItem item) {
        markRead(item);
        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
                .setTitle(item.title)
                .setMessage(item.message + "\n\n" + TimeUtils.datetime(item.receivedAt))
                .setNegativeButton(R.string.action_close, null)
                .setNeutralButton(R.string.action_delete, (d, w) -> deleteMessage(item));
        Intent source = findSource(item);
        if (source != null) {
            dialog.setPositiveButton(R.string.inbox_open_source, (d, w) -> startActivity(source));
        }
        dialog.show();
    }

    private Intent findSource(InboxItem item) {
        Class<?> target;
        switch (item.kind) {
            case ReminderScheduler.COURSE:
                target = db.getCourse(item.sourceId) != null ? CourseFormActivity.class : null;
                break;
            case ReminderScheduler.EXAM:
                target = db.getExam(item.sourceId) != null ? ExamFormActivity.class : null;
                break;
            case ReminderScheduler.CUSTOM:
                target = db.getReminder(item.sourceId) != null ? ReminderFormActivity.class : null;
                break;
            default:
                return null;
        }
        return target == null ? null : new Intent(this, target).putExtra("id", item.sourceId);
    }

    private void markRead(InboxItem item) {
        db.markRead(item.id);
        ReminderReceiver.dismissInboxItem(this, accountId, item);
        render(true);
    }

    private void deleteMessage(InboxItem item) {
        new AlertDialog.Builder(this).setTitle(R.string.inbox_delete_title).setMessage(R.string.inbox_delete_note)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_delete, (dialog, choice) -> {
                    db.deleteInboxItem(item.id);
                    ReminderReceiver.dismissInboxItem(this, accountId, item);
                    render(true);
                }).show();
    }

    private void editReminder(long id) {
        tabs.check(R.id.tabReminders);
        startActivity(new Intent(this, ReminderFormActivity.class).putExtra("id", id));
    }

    private void deleteReminder(CustomReminder reminder) {
        new AlertDialog.Builder(this).setTitle(R.string.reminder_delete_title)
                .setMessage(getString(R.string.reminder_delete_note, reminder.title))
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_delete, (dialog, choice) -> {
                    synchronized (ReminderScheduler.class) {
                        db.deleteReminder(reminder.id);
                        ReminderScheduler.remove(this, accountId, ReminderScheduler.CUSTOM, reminder.id);
                    }
                    render(true);
                }).show();
    }

    private void settings() {
        startActivity(new Intent(this, SettingsActivity.class));
    }
}
