package com.studytime.app;

import org.junit.Test;
import java.util.Calendar;
import java.util.TimeZone;
import static org.junit.Assert.*;

public class ScheduleMathTest {
    private Calendar at(String zone, int y, int month, int d, int h, int min) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone(zone)); c.clear(); c.set(y, month - 1, d, h, min); return c;
    }
    @Test public void mondayStartDoesNotMutateInput() {
        Calendar sunday = at("Asia/Ho_Chi_Minh", 2026, 11, 8, 13, 20); long original = sunday.getTimeInMillis();
        assertEquals(at("Asia/Ho_Chi_Minh", 2026, 11, 2, 0, 0).getTimeInMillis(), ScheduleMath.monday(sunday).getTimeInMillis());
        assertEquals(original, sunday.getTimeInMillis());
    }
    @Test public void todayReminderInFuture() {
        assertEquals(at("UTC", 2026, 11, 2, 7, 45).getTimeInMillis(), ScheduleMath.nextReminder(at("UTC", 2026, 11, 2, 7, 30), 1, 8 * 60, 15));
    }
    @Test public void alreadyDeliveredTriggerMovesToNextWeek() {
        assertEquals(at("UTC", 2026, 11, 9, 7, 45).getTimeInMillis(), ScheduleMath.nextReminder(at("UTC", 2026, 11, 2, 7, 45), 1, 8 * 60, 15));
    }
    @Test public void sundayReminderForMondayMidnightClass() {
        assertEquals(at("UTC", 2026, 11, 8, 23, 10).getTimeInMillis(), ScheduleMath.nextReminder(at("UTC", 2026, 11, 8, 23, 0), 1, 10, 60));
    }
    @Test public void futureWeekChosenAfterLeadHasPassed() {
        assertEquals(at("UTC", 2026, 11, 9, 7, 45).getTimeInMillis(), ScheduleMath.nextReminder(at("UTC", 2026, 11, 2, 7, 50), 1, 8 * 60, 15));
    }
    @Test public void sundayAndYearBoundary() {
        assertEquals(at("UTC", 2027, 1, 3, 9, 0).getTimeInMillis(), ScheduleMath.nextStart(at("UTC", 2026, 12, 31, 23, 0), 7, 9 * 60));
    }
    @Test public void preservesLocalClockAcrossSpringDst() {
        long first = ScheduleMath.nextReminder(at("America/New_York", 2026, 3, 1, 7, 0), 7, 8 * 60, 15);
        Calendar delivered = at("America/New_York", 2026, 3, 1, 7, 45); assertEquals(delivered.getTimeInMillis(), first);
        long next = ScheduleMath.nextReminder(delivered, 7, 8 * 60, 15);
        assertEquals(at("America/New_York", 2026, 3, 8, 7, 45).getTimeInMillis(), next);
        assertEquals(167 * 60 * 60_000L, next - first);
    }
    @Test public void preservesLocalClockAcrossFallDst() {
        Calendar delivered = at("America/New_York", 2026, 10, 25, 7, 45);
        long next = ScheduleMath.nextReminder(delivered, 7, 8 * 60, 15);
        assertEquals(at("America/New_York", 2026, 11, 1, 7, 45).getTimeInMillis(), next);
        assertEquals(169 * 60 * 60_000L, next - delivered.getTimeInMillis());
    }
    @Test public void dstGapDoesNotChangeTheFollowingWeeksRequestedTime() {
        long next = ScheduleMath.nextReminder(at("America/New_York", 2026, 3, 8, 4, 0), 7, 2 * 60 + 30, 0);
        assertEquals(at("America/New_York", 2026, 3, 15, 2, 30).getTimeInMillis(), next);
    }
    @Test public void adjacentClassesAreNotOverlap() { assertFalse(ScheduleMath.overlaps(420, 540, 540, 600)); }
    @Test public void containmentAndPartialOverlap() { assertTrue(ScheduleMath.overlaps(420, 540, 480, 600)); assertTrue(ScheduleMath.overlaps(420, 600, 450, 500)); }
    @Test(expected = IllegalArgumentException.class) public void rejectsInvalidDay() { ScheduleMath.nextStart(Calendar.getInstance(), 8, 420); }
    @Test public void mappingAndVietnameseSearch() {
        for (int day = 1; day <= 7; day++) assertEquals(day, TimeUtils.dowToIndex(TimeUtils.indexToDow(day)) + 1);
        assertEquals("lap trinh di dong", TimeUtils.normalize("Lập trình di Động"));
    }
}
