package com.studytime.app;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Versioned JSON, bounded input, complete validation before the transactional replacement. */
public final class BackupManager {
    public static final int MAX_BYTES = 2 * 1024 * 1024;
    public static final class Data {
        public final List<Course> courses = new ArrayList<>();
        public final List<Exam> exams = new ArrayList<>();
        final List<CustomReminder> reminders = new ArrayList<>();
    }
    private BackupManager() { }
    public static String exportJson(DatabaseHelper db) throws JSONException {
        JSONObject root = new JSONObject(); root.put("app", "StudyTime"); root.put("version", 2);
        JSONArray courses = new JSONArray(), exams = new JSONArray();
        for (Course c : db.getCourses()) courses.put(new JSONObject().put("title", c.title).put("code", c.code).put("teacher", c.teacher)
                .put("room", c.room).put("day", c.day).put("start", c.startMinutes).put("end", c.endMinutes).put("remind", c.remindMinutes).put("color", c.color).put("note", c.note));
        for (Exam e : db.getExams()) exams.put(new JSONObject().put("title", e.title).put("course", e.course).put("room", e.room)
                .put("at", e.atMillis).put("remind", e.remindMinutes).put("note", e.note));
        JSONArray reminders = new JSONArray();
        for (CustomReminder reminder : db.getReminders()) {
            reminders.put(new JSONObject().put("title", reminder.title)
                    .put("note", reminder.note).put("at", reminder.atMillis));
        }
        return root.put("courses", courses).put("exams", exams).put("reminders", reminders).toString(2);
    }
    public static String readBounded(InputStream in) throws IOException {
        if (in == null) throw new IOException("Không mở được tệp");
        ByteArrayOutputStream out = new ByteArrayOutputStream(); byte[] buffer = new byte[8192]; int read;
        while ((read = in.read(buffer)) != -1) {
            if (out.size() + read > MAX_BYTES) throw new IOException("Tệp vượt quá 2 MB");
            out.write(buffer, 0, read);
        }
        return out.toString(StandardCharsets.UTF_8.name());
    }
    public static Data parse(String json) throws JSONException {
        JSONObject root = new JSONObject(json);
        int version = root.getInt("version");
        if (!"StudyTime".equals(root.getString("app")) || (version != 1 && version != 2)) {
            throw new JSONException("Sai định dạng hoặc phiên bản bản sao lưu");
        }
        JSONArray cs = root.getJSONArray("courses"), es = root.getJSONArray("exams");
        JSONArray reminders = version == 2 ? root.getJSONArray("reminders") : new JSONArray();
        if (cs.length() + es.length() + reminders.length() > 3000) throw new JSONException("Tối đa 3.000 mục cho mỗi bản sao lưu");
        Data data = new Data();
        for (int i = 0; i < cs.length(); i++) {
            JSONObject o = cs.getJSONObject(i); Course c = new Course();
            c.title = o.getString("title"); c.code = o.getString("code"); c.teacher = o.getString("teacher"); c.room = o.getString("room");
            c.day = o.getInt("day"); c.startMinutes = o.getInt("start"); c.endMinutes = o.getInt("end"); c.remindMinutes = o.getInt("remind");
            c.color = o.getInt("color"); c.note = o.getString("note"); DatabaseHelper.validateCourse(c); data.courses.add(c);
        }
        for (int i = 0; i < es.length(); i++) {
            JSONObject o = es.getJSONObject(i); Exam e = new Exam(); e.title = o.getString("title"); e.course = o.getString("course");
            e.room = o.getString("room"); e.note = o.getString("note"); e.atMillis = o.getLong("at"); e.remindMinutes = o.getInt("remind");
            DatabaseHelper.validateExam(e); data.exams.add(e);
        }
        for (int i = 0; i < reminders.length(); i++) {
            JSONObject item = reminders.getJSONObject(i);
            CustomReminder reminder = new CustomReminder();
            reminder.title = item.getString("title");
            reminder.note = item.getString("note");
            reminder.atMillis = item.getLong("at");
            DatabaseHelper.validateReminder(reminder);
            data.reminders.add(reminder);
        }
        return data;
    }
    public static void replace(Context context, DatabaseHelper helper, Data data) {
        // Revalidate mutable objects, even if the caller didn't use parse().
        for (Course c : data.courses) DatabaseHelper.validateCourse(c);
        for (Exam e : data.exams) DatabaseHelper.validateExam(e);
        for (CustomReminder reminder : data.reminders) DatabaseHelper.validateReminder(reminder);
        List<Course> oldCourses;
        List<Exam> oldExams;
        List<CustomReminder> oldReminders;
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            oldCourses = helper.getCourses();
            oldExams = helper.getExams();
            oldReminders = helper.getReminders();
            helper.clearSchedule();
            for (Course course : data.courses) { course.id = 0; helper.saveCourse(course); }
            for (Exam exam : data.exams) { exam.id = 0; helper.saveExam(exam); }
            for (CustomReminder reminder : data.reminders) { reminder.id = 0; helper.saveReminder(reminder); }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        long account = helper.accountId();
        for (Course course : oldCourses) ReminderScheduler.remove(context, account, ReminderScheduler.COURSE, course.id);
        for (Exam exam : oldExams) ReminderScheduler.remove(context, account, ReminderScheduler.EXAM, exam.id);
        for (CustomReminder reminder : oldReminders) {
            ReminderScheduler.remove(context, account, ReminderScheduler.CUSTOM, reminder.id);
        }
        ReminderScheduler.scheduleAll(context);
    }
}
