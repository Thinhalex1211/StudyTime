package com.studytime.app;

import java.util.Calendar;

/** Pure Java date math. Use local calendar days, never a fixed 7 * 24h across DST. */
public final class ScheduleMath {
    private ScheduleMath() { }

    public static Calendar monday(Calendar input) {
        Calendar result = (Calendar) input.clone();
        result.add(Calendar.DAY_OF_YEAR, -((result.get(Calendar.DAY_OF_WEEK) + 5) % 7));
        result.set(Calendar.HOUR_OF_DAY, 0);
        result.set(Calendar.MINUTE, 0);
        result.set(Calendar.SECOND, 0);
        result.set(Calendar.MILLISECOND, 0);
        return result;
    }

    /** day: 1=Monday ... 7=Sunday. Returns the next start strictly after now. */
    public static long nextStart(Calendar now, int day, int startMinutes) {
        return nextReminder(now, day, startMinutes, 0) ;
    }

    /** Returns the next weekly reminder strictly after now, including a reminder on the previous day. */
    public static long nextReminder(Calendar now, int day, int startMinutes, int leadMinutes) {
        if (day < 1 || day > 7 || startMinutes < 0 || startMinutes > 1439 || leadMinutes < 0) {
            throw new IllegalArgumentException("Invalid weekly schedule");
        }
        Calendar event = monday(now);
        event.add(Calendar.DAY_OF_YEAR, day - 1);
        event.set(Calendar.HOUR_OF_DAY, startMinutes / 60);
        event.set(Calendar.MINUTE, startMinutes % 60);
        long trigger = event.getTimeInMillis() - leadMinutes * 60_000L;
        while (trigger <= now.getTimeInMillis()) {
            event.add(Calendar.WEEK_OF_YEAR, 1);
            event.set(Calendar.HOUR_OF_DAY, startMinutes / 60);
            event.set(Calendar.MINUTE, startMinutes % 60);
            trigger = event.getTimeInMillis() - leadMinutes * 60_000L;
        }
        return trigger;
    }

    public static long atDay(Calendar monday, int day, int minutes) {
        Calendar event = (Calendar) monday.clone();
        event.add(Calendar.DAY_OF_YEAR, day - 1);
        event.set(Calendar.HOUR_OF_DAY, minutes / 60);
        event.set(Calendar.MINUTE, minutes % 60);
        event.set(Calendar.SECOND, 0);
        event.set(Calendar.MILLISECOND, 0);
        return event.getTimeInMillis();
    }

    public static boolean overlaps(int startA, int endA, int startB, int endB) {
        return startA < endB && endA > startB;
    }
}
