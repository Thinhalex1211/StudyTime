package com.studytime.app;

import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public final class TimeUtils {
    public static final Locale VI = new Locale("vi", "VN");
    public static final String[] DAYS = {"Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy", "Chủ Nhật"};
    public static final String[] SHORT_DAYS = {"T2", "T3", "T4", "T5", "T6", "T7", "CN"};
    private TimeUtils() { }
    public static String clock(int minutes) { return String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60); }
    public static int dowToIndex(int dow) { return (dow + 5) % 7; }
    public static int indexToDow(int day) { return day % 7 + 1; }
    public static Calendar mondayOfWeek(Calendar calendar) { return ScheduleMath.monday(calendar); }
    public static String date(long at) { return new SimpleDateFormat("dd/MM/yyyy", VI).format(new Date(at)); }
    public static String datetime(long at) { return new SimpleDateFormat("HH:mm · dd/MM/yyyy", VI).format(new Date(at)); }
    public static String smallDate(long at) { return new SimpleDateFormat("dd/MM", VI).format(new Date(at)); }
    public static String range(Calendar monday) {
        Calendar sunday = (Calendar) monday.clone(); sunday.add(Calendar.DAY_OF_YEAR, 6);
        return smallDate(monday.getTimeInMillis()) + " – " + new SimpleDateFormat("dd/MM/yyyy", VI).format(sunday.getTime());
    }
    public static String dayName(int day) { return DAYS[Math.max(0, Math.min(6, day - 1))]; }
    public static boolean sameDay(long a, long b) {
        Calendar x = Calendar.getInstance(), y = Calendar.getInstance(); x.setTimeInMillis(a); y.setTimeInMillis(b);
        return x.get(Calendar.ERA) == y.get(Calendar.ERA) && x.get(Calendar.YEAR) == y.get(Calendar.YEAR)
                && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR);
    }
    public static String reminder(int min) {
        if (min < 0) return "Tắt nhắc lịch";
        if (min == 0) return "Nhắc đúng giờ";
        if (min % 1440 == 0) return "Trước " + min / 1440 + " ngày";
        if (min % 60 == 0) return "Trước " + min / 60 + " giờ";
        return "Trước " + min + " phút";
    }
    public static String normalize(String value) {
        return Normalizer.normalize(value.toLowerCase(VI), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replace('đ', 'd').trim();
    }
}
