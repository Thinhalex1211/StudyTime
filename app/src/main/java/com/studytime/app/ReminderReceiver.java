package com.studytime.app;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import java.util.Calendar;

public final class ReminderReceiver extends BroadcastReceiver {
    static final String CHANNEL = "studytime_reminders";
    static final String INBOX_PERMISSION = "com.studytime.app.INBOX_UPDATE";
    static final String INBOX_CHANGED = "com.studytime.app.INBOX_CHANGED";
    static final String EXTRA_INBOX = "inbox_id";

    static void createChannel(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;
        NotificationChannel channel = new NotificationChannel(CHANNEL,
                "Lịch học & kiểm tra", NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("Lời nhắc buổi học, kiểm tra và nhắc riêng của StudyTime");
        manager.createNotificationChannel(channel);
    }

    static boolean canNotify(Context context) {
        if (Build.VERSION.SDK_INT >= 33
                && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null || !manager.areNotificationsEnabled()) return false;
        NotificationChannel channel = manager.getNotificationChannel(CHANNEL);
        return channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    static boolean sendTest(Context context, long account, String message) {
        synchronized (ReminderScheduler.class) {
            if (account != AccountSession.activeId(context) || !ReminderScheduler.enabled(context)) return false;
            try (DatabaseHelper db = new DatabaseHelper(context, account)) {
                return deliver(context, db, ReminderScheduler.TEST, 0, System.currentTimeMillis(),
                        "Thông báo thử", message);
            }
        }
    }

    private static boolean deliver(Context context, DatabaseHelper db, String kind, long id,
                                   long event, String title, String message) {
        long account = db.accountId();
        long now = System.currentTimeMillis();
        long inboxId = db.recordNotification(kind, id, event, now, title, message);
        if (!ReminderScheduler.TEST.equals(kind)) {
            ReminderScheduler.markDelivered(context, account, kind, id, event);
        }
        if (inboxId < 0) return false;
        db.trimInbox();
        context.sendBroadcast(new Intent(INBOX_CHANGED).setPackage(context.getPackageName()));

        createChannel(context);
        if (!canNotify(context)) return false;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        Intent open = new Intent(context, InboxActivity.class)
                .setData(Uri.parse("studytime://inbox/" + account + "/" + inboxId))
                .putExtra(AccountSession.EXTRA_ACCOUNT, account)
                .putExtra(EXTRA_INBOX, inboxId);
        PendingIntent target = PendingIntent.getActivity(context, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification notification = new Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(context.getColor(R.color.primary))
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(new Notification.BigTextStyle().bigText(message))
                .setContentIntent(target)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setWhen(now)
                .build();
        notification.extras.putLong(EXTRA_INBOX, inboxId);
        try {
            manager.notify(tag(account, kind, id), 0, notification);
            return true;
        } catch (SecurityException denied) {
            return false;
        }
    }

    static void dismissAll(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) manager.cancelAll();
    }

    static void dismiss(Context context, long account, String kind, long id) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) manager.cancel(tag(account, kind, id), 0);
    }

    static void dismissInboxItem(Context context, long account, InboxItem item) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;
        String matchingTag = tag(account, item.kind, item.sourceId);
        for (android.service.notification.StatusBarNotification active : manager.getActiveNotifications()) {
            if (matchingTag.equals(active.getTag()) && active.getNotification().extras.getLong(EXTRA_INBOX) == item.id) {
                manager.cancel(active.getTag(), active.getId());
                break;
            }
        }
    }

    private static String tag(long account, String kind, long id) {
        return account + ":" + kind + ":" + id;
    }

    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        synchronized (ReminderScheduler.class) {
            long account = intent.getLongExtra(AccountSession.EXTRA_ACCOUNT, AccountSession.SIGNED_OUT);
            if (account != AccountSession.activeId(context) || !ReminderScheduler.enabled(context)) return;
            long now = System.currentTimeMillis();
            long trigger = intent.getLongExtra(ReminderScheduler.EXTRA_TRIGGER, 0);
            if (trigger <= 0 || now < trigger) return;
            long id = intent.getLongExtra(ReminderScheduler.EXTRA_ID, -1);
            long event = intent.getLongExtra(ReminderScheduler.EXTRA_EVENT, 0);
            int lead = intent.getIntExtra(ReminderScheduler.EXTRA_LEAD, -1);
            String kind = intent.getStringExtra(ReminderScheduler.EXTRA_KIND);
            if (kind == null || event <= 0) return;
            try (DatabaseHelper db = new DatabaseHelper(context, account)) {
                switch (kind) {
                    case ReminderScheduler.COURSE:
                        receiveCourse(context, db, id, event, lead, now);
                        break;
                    case ReminderScheduler.EXAM:
                        receiveExam(context, db, id, event, lead, now);
                        break;
                    case ReminderScheduler.CUSTOM:
                        receiveCustom(context, db, id, event, now);
                        break;
                    case ReminderScheduler.TEST:
                        deliver(context, db, kind, id, event, "Nhắc lịch đã sẵn sàng",
                                "Thông báo thử sau 1 phút của StudyTime.");
                        break;
                    default:
                        break;
                }
            }
        }
    }

    private void receiveCourse(Context context, DatabaseHelper db, long id, long event, int lead, long now) {
        Course course = db.getCourse(id);
        if (course == null || lead < 0 || course.remindMinutes != lead) return;
        Calendar day = Calendar.getInstance();
        day.setTimeInMillis(event);
        Calendar week = ScheduleMath.monday(day);
        if (event != ScheduleMath.atDay(week, course.day, course.startMinutes)) return;
        long account = db.accountId();
        String kind = ReminderScheduler.COURSE;
        long end = ScheduleMath.atDay(week, course.day, course.endMinutes);
        if (now < end && event > ReminderScheduler.lastDelivery(context, account, kind, id)) {
            String message = TimeUtils.clock(course.startMinutes) + " – " + TimeUtils.clock(course.endMinutes)
                    + " · " + TimeUtils.date(event) + placeAndNotes(course.room, course.note);
            deliver(context, db, kind, id, event, "Đến lịch học · " + course.title, message);
        }
        ReminderScheduler.scheduleCourse(context, account, course, event);
    }

    private void receiveExam(Context context, DatabaseHelper db, long id, long event, int lead, long now) {
        Exam exam = db.getExam(id);
        String kind = ReminderScheduler.EXAM;
        if (exam == null || lead < 0 || exam.remindMinutes != lead || exam.atMillis != event
                || (now > event && now - event > 60_000L)
                || ReminderScheduler.wasDelivered(context, db.accountId(), kind, id, event)) return;
        String course = exam.course.isEmpty() ? "" : exam.course + "\n";
        deliver(context, db, kind, id, event, "Lịch kiểm tra · " + exam.title,
                course + TimeUtils.datetime(event) + placeAndNotes(exam.room, exam.note));
    }

    private void receiveCustom(Context context, DatabaseHelper db, long id, long event, long now) {
        CustomReminder reminder = db.getReminder(id);
        String kind = ReminderScheduler.CUSTOM;
        if (reminder == null || reminder.atMillis != event || now - event > ReminderScheduler.CUSTOM_GRACE
                || ReminderScheduler.wasDelivered(context, db.accountId(), kind, id, event)) return;
        String message = TimeUtils.datetime(event);
        if (!reminder.note.isEmpty()) message += "\n" + reminder.note;
        deliver(context, db, kind, id, event, reminder.title, message);
    }

    private static String placeAndNotes(String room, String note) {
        return (room.isEmpty() ? "" : "\nPhòng " + room) + (note.isEmpty() ? "" : "\n" + note);
    }
}
