package com.studytime.app;

import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.widget.EditText;
import androidx.recyclerview.widget.RecyclerView;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class InboxFlowTest {
    private Context context;
    private long account;

    @Before public void setup() {
        context = RuntimeEnvironment.getApplication();
        context.deleteDatabase("studytime.db");
        try (AccountStore store = new AccountStore(context)) {
            account = store.register("Minh Anh", "inbox@example.com", "MinhAnh#2026".toCharArray()).id;
        }
        AccountSession.save(context, account);
    }

    @Test public void createAndEditReminderFromTheApp() {
        try (ActivityController<ReminderFormActivity> form = Robolectric.buildActivity(ReminderFormActivity.class).setup()) {
            ((EditText) form.get().findViewById(R.id.reminderTitle)).setText("Nộp bài Android");
            ((EditText) form.get().findViewById(R.id.reminderNote)).setText("Nhớ nộp file dự án");
            form.get().findViewById(R.id.saveReminder).performClick();
            assertTrue(form.get().isFinishing());
        }
        try (DatabaseHelper db = new DatabaseHelper(context, account)) {
            assertEquals(1, db.getReminders().size());
            CustomReminder row = db.getReminders().get(0);
            Intent edit = new Intent(context, ReminderFormActivity.class).putExtra("id", row.id);
            try (ActivityController<ReminderFormActivity> form = Robolectric.buildActivity(ReminderFormActivity.class, edit).setup()) {
                ((EditText) form.get().findViewById(R.id.reminderTitle)).setText("Nộp bài tuần 6");
                form.get().findViewById(R.id.saveReminder).performClick();
            }
            assertEquals("Nộp bài tuần 6", db.getReminder(row.id).title);
        }
    }

    @Test public void customAlarmPostsOnceAndRemovingHistoryDoesNotReplayIt() {
        try (DatabaseHelper db = new DatabaseHelper(context, account)) {
            CustomReminder item = new CustomReminder();
            item.title = "Kiểm tra lời nhắc";
            item.atMillis = System.currentTimeMillis() - 1000;
            item.id = db.saveReminder(item);
            ReminderScheduler.scheduleCustom(context, account, item);
            AlarmManager alarms = context.getSystemService(AlarmManager.class);
            var alarm = shadowOf(alarms).getNextScheduledAlarm();
            assertNotNull(alarm);
            Intent event = new Intent(shadowOf(alarm.operation).getSavedIntent());
            ReminderReceiver receiver = new ReminderReceiver();
            receiver.onReceive(context, event);
            receiver.onReceive(context, event);
            assertEquals(1, db.getInbox().size());
            InboxItem received = db.getInbox().get(0);
            assertEquals("Kiểm tra lời nhắc", received.title);
            assertEquals(1, shadowOf(context.getSystemService(NotificationManager.class)).getAllNotifications().size());
            db.deleteInboxItem(received.id);
            ReminderReceiver.dismissInboxItem(context, account, received);
            receiver.onReceive(context, event);
            assertTrue(db.getInbox().isEmpty());

            AccountSession.save(context, account + 1);
            receiver.onReceive(context, event);
            try (DatabaseHelper another = new DatabaseHelper(context, account + 1)) {
                assertTrue(another.getInbox().isEmpty());
            }
        }
    }

    @Test public void tappingSystemNotificationMarksReadAndCanDeleteIt() {
        ReminderReceiver.sendTest(context, account, "Nội dung thông báo thử.");
        try (DatabaseHelper db = new DatabaseHelper(context, account)) {
            InboxItem item = db.getInbox().get(0);
            Intent open = new Intent(context, InboxActivity.class).putExtra(AccountSession.EXTRA_ACCOUNT, account)
                    .putExtra(ReminderReceiver.EXTRA_INBOX, item.id);
            try (ActivityController<InboxActivity> activity = Robolectric.buildActivity(InboxActivity.class, open).setup().visible()) {
                assertEquals(0, db.unreadCount());
                AlertDialog detail = (AlertDialog) ShadowDialog.getLatestDialog();
                detail.getButton(AlertDialog.BUTTON_NEUTRAL).performClick();
                shadowOf(android.os.Looper.getMainLooper()).idle();
                AlertDialog confirm = (AlertDialog) ShadowDialog.getLatestDialog();
                confirm.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
                shadowOf(android.os.Looper.getMainLooper()).idle();
                assertTrue(db.getInbox().isEmpty());
                RecyclerView list = activity.get().findViewById(R.id.inboxList);
                assertEquals(0, list.getAdapter().getItemCount());
            }
        }
    }

    @Test public void logoutCancelsScheduledAndVisibleNotificationsForThatAccount() {
        try (DatabaseHelper db = new DatabaseHelper(context, account)) {
            CustomReminder item = new CustomReminder();
            item.title = "Đến hạn";
            item.atMillis = System.currentTimeMillis() + 120_000;
            item.id = db.saveReminder(item);
            ReminderScheduler.scheduleCustom(context, account, item);
            ReminderReceiver.sendTest(context, account, "Thông báo riêng");
            AlarmManager alarms = context.getSystemService(AlarmManager.class);
            assertFalse(shadowOf(alarms).getScheduledAlarms().isEmpty());
            ReminderScheduler.endSession(context, account);
            assertEquals(AccountSession.SIGNED_OUT, AccountSession.activeId(context));
            assertTrue(shadowOf(alarms).getScheduledAlarms().isEmpty());
            assertEquals(1, db.getInbox().size());
            assertTrue(shadowOf(context.getSystemService(NotificationManager.class)).getAllNotifications().isEmpty());
        }
    }
}
