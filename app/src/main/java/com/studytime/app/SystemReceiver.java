package com.studytime.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Rebuild alarms after reboot, clock/timezone changes, app updates and exact-alarm permission grants. */
public class SystemReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action) && !Intent.ACTION_TIME_CHANGED.equals(action)
                && !Intent.ACTION_TIMEZONE_CHANGED.equals(action) && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                && !android.app.AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED.equals(action)) return;
        final PendingResult pending = goAsync();
        new Thread(() -> {
            try { ReminderScheduler.scheduleAll(context.getApplicationContext()); }
            finally { pending.finish(); }
        }, "studytime-restore").start();
    }
}
