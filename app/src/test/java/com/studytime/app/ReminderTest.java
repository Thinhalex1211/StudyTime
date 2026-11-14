package com.studytime.app;

import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import java.util.Calendar;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.robolectric.Shadows.shadowOf;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk = 28)
public class ReminderTest {
    private Context c; private AlarmManager alarms;
    private final long account = 17;
    @Before public void setup() { c = RuntimeEnvironment.getApplication(); c.deleteDatabase("studytime.db"); alarms = c.getSystemService(AlarmManager.class);
        c.getSharedPreferences("reminder_delivery", Context.MODE_PRIVATE).edit().clear().commit();
        c.getSharedPreferences("studytime", Context.MODE_PRIVATE).edit().clear().commit();
        AccountSession.save(c, account);
    }
    @Test public void courseAndExamHaveSeparateAlarmIdentity() {
        Course course = new Course(); course.id = 1; course.title = "Java";
        Exam exam = new Exam(); exam.id = 1; exam.title = "Thi"; exam.atMillis = System.currentTimeMillis() + 86400000;
        ReminderScheduler.scheduleCourse(c, account, course); ReminderScheduler.scheduleExam(c, account, exam); assertEquals(2, shadowOf(alarms).getScheduledAlarms().size());
        ReminderScheduler.cancel(c, account, ReminderScheduler.COURSE, 1); assertEquals(1, shadowOf(alarms).getScheduledAlarms().size());
    }
    @Test public void editAndDisableDoNotLeaveOldAlarms() {
        Course course = new Course(); course.id = 2; course.title = "Java";
        ReminderScheduler.scheduleCourse(c, account, course); course.startMinutes = 13 * 60;
        ReminderScheduler.scheduleCourse(c, account, course); assertEquals(1, shadowOf(alarms).getScheduledAlarms().size());
        course.remindMinutes = -1; ReminderScheduler.scheduleCourse(c, account, course); assertEquals(0, shadowOf(alarms).getScheduledAlarms().size());
    }
    @Test public void resumingDoesNotRepeatDeliveredExam() {
        Exam exam = new Exam(); exam.id = 3; exam.title = "Thi"; exam.atMillis = System.currentTimeMillis() + 30 * 60000;
        ReminderScheduler.markDelivered(c, account, ReminderScheduler.EXAM, exam.id, exam.atMillis);
        ReminderScheduler.scheduleExam(c, account, exam); assertEquals(0, shadowOf(alarms).getScheduledAlarms().size());
    }
    @Test public void pastExamNeverSchedules() {
        Exam exam = new Exam(); exam.id = 4; exam.atMillis = System.currentTimeMillis() - 1000;
        ReminderScheduler.scheduleExam(c, account, exam); assertEquals(0, shadowOf(alarms).getScheduledAlarms().size());
    }
    @Test public void globalSwitchCancelsExistingCourseAndExamAlarms() {
        try (DatabaseHelper db = new DatabaseHelper(c)) { db.insertDemo(); }
        ReminderScheduler.scheduleAll(c); assertEquals(8, shadowOf(alarms).getScheduledAlarms().size());
        ReminderScheduler.setEnabled(c, account, false);
        ReminderScheduler.scheduleAll(c); assertEquals(0, shadowOf(alarms).getScheduledAlarms().size());
    }
    @Test public void openingAppNearClassTimeKeepsReminderAndSchedulesTheFollowingWeek() {
        Calendar now = Calendar.getInstance();
        int minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        Calendar date = (Calendar) now.clone();
        Course course = new Course();
        course.title = "Lập trình Android";
        if (minute >= 23 * 60 + 49) {
            date.add(Calendar.DAY_OF_YEAR, 1);
            course.startMinutes = 0;
        } else {
            course.startMinutes = minute + 10;
        }
        course.day = TimeUtils.dowToIndex(date.get(Calendar.DAY_OF_WEEK)) + 1;
        course.endMinutes = Math.min(course.startMinutes + 45, 1439);
        long event = ScheduleMath.atDay(ScheduleMath.monday(date), course.day, course.startMinutes);
        try (DatabaseHelper db = new DatabaseHelper(c)) {
            course.id = db.saveCourse(course);
        }

        ReminderScheduler.scheduleAll(c);
        ReminderScheduler.scheduleAll(c);
        var pending = shadowOf(alarms).getNextScheduledAlarm();
        assertNotNull(pending);
        Intent alarm = new Intent(shadowOf(pending.operation).getSavedIntent());
        assertEquals(event, alarm.getLongExtra(ReminderScheduler.EXTRA_EVENT, 0));
        assertTrue(pending.getTriggerAtMs() < event);
        new ReminderReceiver().onReceive(c, alarm);
        assertTrue(ReminderScheduler.wasDelivered(c, account, ReminderScheduler.COURSE, course.id, event));

        ReminderScheduler.scheduleAll(c);
        var next = shadowOf(alarms).getNextScheduledAlarm();
        assertNotNull(next);
        Calendar followingWeek = ScheduleMath.monday(date);
        followingWeek.add(Calendar.WEEK_OF_YEAR, 1);
        long followingEvent = ScheduleMath.atDay(followingWeek, course.day, course.startMinutes);
        assertEquals(followingEvent - 15 * 60_000L, next.getTriggerAtMs());
        NotificationManager notifications = c.getSystemService(NotificationManager.class);
        assertEquals(1, shadowOf(notifications).getAllNotifications().size());
    }
    @Test public void outdatedExamReminderIsIgnoredAfterLeadTimeChanges() {
        Exam exam = new Exam();
        exam.title = "Giữa kỳ";
        exam.atMillis = System.currentTimeMillis() + 30 * 60_000L;
        try (DatabaseHelper db = new DatabaseHelper(c)) {
            exam.id = db.saveExam(exam);
            ReminderScheduler.scheduleExam(c, account, exam);
            var pending = shadowOf(alarms).getNextScheduledAlarm();
            assertNotNull(pending);
            Intent oldAlarm = new Intent(shadowOf(pending.operation).getSavedIntent());

            exam.remindMinutes = 0;
            db.saveExam(exam);
            ReminderScheduler.scheduleExam(c, account, exam);
            oldAlarm.putExtra(ReminderScheduler.EXTRA_TRIGGER, System.currentTimeMillis() - 1000);
            new ReminderReceiver().onReceive(c, oldAlarm);
        }
        NotificationManager notifications = c.getSystemService(NotificationManager.class);
        assertEquals(0, shadowOf(notifications).getAllNotifications().size());
        var updated = shadowOf(alarms).getNextScheduledAlarm();
        assertNotNull(updated);
        assertEquals(exam.atMillis, updated.getTriggerAtMs());
    }
}
