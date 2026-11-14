package com.studytime.app;

public class Course {
    public long id;
    public String title = "", code = "", teacher = "", room = "", note = "";
    public int day = 1; // 1 = Monday ... 7 = Sunday; one row is one weekly session.
    public int startMinutes = 7 * 60;
    public int endMinutes = 9 * 60;
    public int remindMinutes = 15; // -1 = off
    public int color = 0; // Stable palette index, independent of list position.
}
