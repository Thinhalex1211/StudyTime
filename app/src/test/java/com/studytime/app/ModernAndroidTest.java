package com.studytime.app;

import android.Manifest;
import android.app.AlarmManager;
import android.content.Context;
import android.view.View;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import static org.robolectric.Shadows.shadowOf;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk = 35)
public class ModernAndroidTest {
    private Context c;
    private long account;
    @Before public void setup() {
        c = RuntimeEnvironment.getApplication();
        c.deleteDatabase("studytime.db");
        try (AccountStore store = new AccountStore(c)) {
            account = store.register("Minh Anh", "demo@example.com", "MinhAnhTest123".toCharArray()).id;
        }
        AccountSession.save(c, account);
    }

    @Test public void deniedExactAlarmFallsBackWithoutCrash() {
        AlarmManager alarms = c.getSystemService(AlarmManager.class); shadowOf(alarms).setCanScheduleExactAlarms(false);
        Course course = new Course(); course.id = 1; course.title = "Android 15";
        ReminderScheduler.scheduleCourse(c, account, course); assertEquals(1, shadowOf(alarms).getScheduledAlarms().size());
    }
    @Test public void deniedNotificationPermissionIsHandled() {
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(Manifest.permission.POST_NOTIFICATIONS);
        assertFalse(ReminderReceiver.canNotify(c));
        assertFalse(ReminderReceiver.sendTest(c, account, "Lưu trong hộp thông báo"));
        try (DatabaseHelper db = new DatabaseHelper(c, account)) {
            assertEquals(1, db.getInbox().size());
        }
        assertEquals(0, shadowOf(c.getSystemService(android.app.NotificationManager.class)).getAllNotifications().size());
    }
    @Test public void mainStartsOnAndroid15() {
        try (ActivityController<MainActivity> a = Robolectric.buildActivity(MainActivity.class).setup().visible()) {
            assertEquals(View.VISIBLE, a.get().findViewById(R.id.emptyState).getVisibility());
        }
    }
}
