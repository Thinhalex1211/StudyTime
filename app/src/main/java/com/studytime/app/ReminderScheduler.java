package com.studytime.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import java.util.Calendar;

public final class ReminderScheduler {
    static final String EXTRA_KIND = "kind";
    static final String EXTRA_ID = "id";
    static final String EXTRA_EVENT = "event_at";
    static final String EXTRA_TRIGGER = "trigger_at";
    static final String EXTRA_LEAD = "lead_minutes";
    static final String COURSE = "course";
    static final String EXAM = "exam";
    static final String CUSTOM = "custom";
    static final String TEST = "test";
    static final long CUSTOM_GRACE = 90 * 60_000L;

    private ReminderScheduler() { }

    static boolean enabled(Context context) {
        return enabled(context, AccountSession.activeId(context));
    }

    private static boolean enabled(Context context, long account) {
        return account > 0 && context.getSharedPreferences("studytime", Context.MODE_PRIVATE)
                .getBoolean("reminders:" + account, true);
    }

    static void setEnabled(Context context, long account, boolean enabled) {
        context.getSharedPreferences("studytime", Context.MODE_PRIVATE).edit()
                .putBoolean("reminders:" + account, enabled).apply();
    }

    private static boolean canSchedule(Context context, long account) {
        return AccountSession.activeId(context) == account && enabled(context, account);
    }

    private static Intent alarmIntent(Context context, long account, String kind, long id) {
        return new Intent(context, ReminderReceiver.class)
                .setAction("com.studytime.app.REMINDER")
                .setData(Uri.parse("studytime://alarm/" + account + "/" + kind + "/" + id))
                .putExtra(AccountSession.EXTRA_ACCOUNT, account)
                .putExtra(EXTRA_KIND, kind)
                .putExtra(EXTRA_ID, id);
    }

    private static void setAlarm(Context context, long account, String kind, long id, long when, long event, int lead) {
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        if (alarms == null) return;
        Intent intent = alarmIntent(context, account, kind, id)
                .putExtra(EXTRA_EVENT, event)
                .putExtra(EXTRA_TRIGGER, when)
                .putExtra(EXTRA_LEAD, lead);
        PendingIntent pending = PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pending);
                return;
            } catch (SecurityException denied) {
                // The special access can be revoked between checking and setting the alarm.
            }
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pending);
    }

    static synchronized void cancel(Context context, long account, String kind, long id) {
        PendingIntent pending = PendingIntent.getBroadcast(context, 0, alarmIntent(context, account, kind, id),
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (pending == null) return;
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        if (alarms != null) alarms.cancel(pending);
        pending.cancel();
    }

    static synchronized void remove(Context context, long account, String kind, long id) {
        cancel(context, account, kind, id);
        forgetDelivery(context, account, kind, id);
        ReminderReceiver.dismiss(context, account, kind, id);
    }

    static void scheduleCourse(Context context, long account, Course course) {
        scheduleCourse(context, account, course, 0);
    }

    static synchronized void scheduleCourse(Context context, long account, Course course, long handledEvent) {
        if (!canSchedule(context, account) || course.remindMinutes < 0) {
            cancel(context, account, COURSE, course.id);
            return;
        }
        long now = System.currentTimeMillis();
        Calendar current = Calendar.getInstance();
        current.setTimeInMillis(now);
        Calendar week = ScheduleMath.monday(current);
        if (ScheduleMath.atDay(week, course.day, course.endMinutes) <= now) {
            week.add(Calendar.WEEK_OF_YEAR, 1);
        }
        long event = ScheduleMath.atDay(week, course.day, course.startMinutes);
        long lastHandled = Math.max(handledEvent, lastDelivery(context, account, COURSE, course.id));
        if (event <= lastHandled) {
            Calendar latest = Calendar.getInstance();
            latest.setTimeInMillis(lastHandled);
            week = ScheduleMath.monday(latest);
            event = ScheduleMath.atDay(week, course.day, course.startMinutes);
            if (event <= lastHandled) {
                week.add(Calendar.WEEK_OF_YEAR, 1);
                event = ScheduleMath.atDay(week, course.day, course.startMinutes);
            }
        }
        long trigger = Math.max(now, event - course.remindMinutes * 60_000L);
        setAlarm(context, account, COURSE, course.id, trigger, event, course.remindMinutes);
    }

    static synchronized void scheduleExam(Context context, long account, Exam exam) {
        long now = System.currentTimeMillis();
        if (!canSchedule(context, account) || exam.remindMinutes < 0 || exam.atMillis <= now
                || wasDelivered(context, account, EXAM, exam.id, exam.atMillis)) {
            cancel(context, account, EXAM, exam.id);
            return;
        }
        long trigger = Math.max(now, exam.atMillis - exam.remindMinutes * 60_000L);
        setAlarm(context, account, EXAM, exam.id, trigger, exam.atMillis, exam.remindMinutes);
    }

    static synchronized void scheduleCustom(Context context, long account, CustomReminder reminder) {
        long now = System.currentTimeMillis();
        if (!canSchedule(context, account) || reminder.atMillis < now - CUSTOM_GRACE
                || wasDelivered(context, account, CUSTOM, reminder.id, reminder.atMillis)) {
            cancel(context, account, CUSTOM, reminder.id);
            return;
        }
        setAlarm(context, account, CUSTOM, reminder.id, Math.max(now, reminder.atMillis), reminder.atMillis, 0);
    }

    static boolean wasDelivered(Context context, long account, String kind, long id, long event) {
        return lastDelivery(context, account, kind, id) == event;
    }

    static long lastDelivery(Context context, long account, String kind, long id) {
        return context.getSharedPreferences("reminder_delivery", Context.MODE_PRIVATE)
                .getLong(deliveryKey(account, kind, id), -1);
    }

    static void markDelivered(Context context, long account, String kind, long id, long event) {
        context.getSharedPreferences("reminder_delivery", Context.MODE_PRIVATE).edit()
                .putLong(deliveryKey(account, kind, id), event).apply();
    }

    static void forgetDelivery(Context context, long account, String kind, long id) {
        context.getSharedPreferences("reminder_delivery", Context.MODE_PRIVATE).edit()
                .remove(deliveryKey(account, kind, id)).apply();
    }

    private static String deliveryKey(long account, String kind, long id) {
        return account + ":" + kind + ":" + id;
    }

    static synchronized void scheduleTest(Context context, long account) {
        if (!canSchedule(context, account)) return;
        long when = System.currentTimeMillis() + 60_000L;
        setAlarm(context, account, TEST, 0, when, when, 0);
    }

    static synchronized void scheduleAll(Context context) {
        long account = AccountSession.activeId(context);
        if (account <= 0) return;
        try (DatabaseHelper db = new DatabaseHelper(context, account)) {
            for (Course course : db.getCourses()) scheduleCourse(context, account, course);
            for (Exam exam : db.getExams()) scheduleExam(context, account, exam);
            for (CustomReminder reminder : db.getReminders()) scheduleCustom(context, account, reminder);
        }
        if (!enabled(context, account)) {
            cancel(context, account, TEST, 0);
            ReminderReceiver.dismissAll(context);
        }
    }

    static synchronized void endSession(Context context, long account) {
        if (AccountSession.activeId(context) != account) return;
        try (DatabaseHelper db = new DatabaseHelper(context, account)) {
            var courses = db.getCourses();
            var exams = db.getExams();
            var reminders = db.getReminders();
            AccountSession.save(context, AccountSession.SIGNED_OUT);
            for (Course course : courses) cancel(context, account, COURSE, course.id);
            for (Exam exam : exams) cancel(context, account, EXAM, exam.id);
            for (CustomReminder reminder : reminders) cancel(context, account, CUSTOM, reminder.id);
            cancel(context, account, TEST, 0);
        }
        ReminderReceiver.dismissAll(context);
    }
}
