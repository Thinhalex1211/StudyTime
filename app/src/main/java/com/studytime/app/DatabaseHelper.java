package com.studytime.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public final class DatabaseHelper extends SQLiteOpenHelper {
    private static final int VERSION = 3;
    private final long accountId;

    public DatabaseHelper(Context context) {
        this(context, Math.max(AccountSession.LEGACY, AccountSession.activeId(context)));
    }

    DatabaseHelper(Context context, long accountId) {
        super(context, "studytime.db", null, VERSION);
        this.accountId = accountId;
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE courses (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, code TEXT NOT NULL DEFAULT '', teacher TEXT NOT NULL DEFAULT '', room TEXT NOT NULL DEFAULT '', day INTEGER NOT NULL CHECK(day BETWEEN 1 AND 7), start_min INTEGER NOT NULL CHECK(start_min BETWEEN 0 AND 1439), end_min INTEGER NOT NULL CHECK(end_min > start_min AND end_min <= 1439), remind_min INTEGER NOT NULL, color INTEGER NOT NULL DEFAULT 0, note TEXT NOT NULL DEFAULT '', account_id INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE exams (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, course TEXT NOT NULL DEFAULT '', room TEXT NOT NULL DEFAULT '', note TEXT NOT NULL DEFAULT '', at_ms INTEGER NOT NULL, remind_min INTEGER NOT NULL, account_id INTEGER NOT NULL DEFAULT 0)");
        createAccountTables(db);
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE courses ADD COLUMN color INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE courses ADD COLUMN note TEXT NOT NULL DEFAULT ''");
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE courses ADD COLUMN account_id INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE exams ADD COLUMN account_id INTEGER NOT NULL DEFAULT 0");
            db.execSQL("DROP INDEX IF EXISTS courses_day_time");
            db.execSQL("DROP INDEX IF EXISTS exams_time");
            createAccountTables(db);
        }
    }

    private void createAccountTables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE accounts (id INTEGER PRIMARY KEY AUTOINCREMENT, display_name TEXT NOT NULL, email TEXT NOT NULL UNIQUE, salt BLOB NOT NULL, password_hash BLOB NOT NULL, password_iterations INTEGER NOT NULL, avatar BLOB)");
        db.execSQL("CREATE TABLE custom_reminders (id INTEGER PRIMARY KEY AUTOINCREMENT, account_id INTEGER NOT NULL, title TEXT NOT NULL, note TEXT NOT NULL, at_ms INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE inbox (id INTEGER PRIMARY KEY AUTOINCREMENT, account_id INTEGER NOT NULL, kind TEXT NOT NULL, source_id INTEGER NOT NULL, event_at INTEGER NOT NULL, received_at INTEGER NOT NULL, title TEXT NOT NULL, message TEXT NOT NULL, is_read INTEGER NOT NULL DEFAULT 0, UNIQUE(account_id, kind, source_id, event_at))");
        db.execSQL("CREATE INDEX courses_owner_day_time ON courses(account_id, day, start_min)");
        db.execSQL("CREATE INDEX exams_owner_time ON exams(account_id, at_ms)");
        db.execSQL("CREATE INDEX reminders_owner_time ON custom_reminders(account_id, at_ms)");
        db.execSQL("CREATE INDEX inbox_owner_time ON inbox(account_id, received_at DESC)");
    }

    long accountId() {
        return accountId;
    }

    private String[] arguments(long... extra) {
        String[] args = new String[extra.length + 1];
        args[0] = Long.toString(accountId);
        for (int i = 0; i < extra.length; i++) {
            args[i + 1] = Long.toString(extra[i]);
        }
        return args;
    }

    private static Course courseFrom(Cursor c) {
        Course course = new Course();
        course.id = number(c, "id");
        course.title = text(c, "title");
        course.code = text(c, "code");
        course.teacher = text(c, "teacher");
        course.room = text(c, "room");
        course.note = text(c, "note");
        course.color = (int) number(c, "color");
        course.day = (int) number(c, "day");
        course.startMinutes = (int) number(c, "start_min");
        course.endMinutes = (int) number(c, "end_min");
        course.remindMinutes = (int) number(c, "remind_min");
        return course;
    }

    private static Exam examFrom(Cursor c) {
        Exam exam = new Exam();
        exam.id = number(c, "id");
        exam.title = text(c, "title");
        exam.course = text(c, "course");
        exam.room = text(c, "room");
        exam.note = text(c, "note");
        exam.atMillis = number(c, "at_ms");
        exam.remindMinutes = (int) number(c, "remind_min");
        return exam;
    }

    private static CustomReminder reminderFrom(Cursor c) {
        CustomReminder reminder = new CustomReminder();
        reminder.id = number(c, "id");
        reminder.title = text(c, "title");
        reminder.note = text(c, "note");
        reminder.atMillis = number(c, "at_ms");
        return reminder;
    }

    private static InboxItem inboxFrom(Cursor c) {
        InboxItem item = new InboxItem();
        item.id = number(c, "id");
        item.kind = text(c, "kind");
        item.sourceId = number(c, "source_id");
        item.eventAt = number(c, "event_at");
        item.receivedAt = number(c, "received_at");
        item.title = text(c, "title");
        item.message = text(c, "message");
        item.read = number(c, "is_read") != 0;
        return item;
    }

    private static String text(Cursor c, String column) {
        return c.getString(c.getColumnIndexOrThrow(column));
    }

    private static long number(Cursor c, String column) {
        return c.getLong(c.getColumnIndexOrThrow(column));
    }

    public List<Course> getCourses() {
        List<Course> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("courses", null, "account_id=?", arguments(),
                null, null, "day, start_min, title")) {
            while (c.moveToNext()) result.add(courseFrom(c));
        }
        return result;
    }

    public List<Course> getCoursesByDay(int day) {
        List<Course> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("courses", null, "account_id=? AND day=?", arguments(day),
                null, null, "start_min, title")) {
            while (c.moveToNext()) result.add(courseFrom(c));
        }
        return result;
    }

    public Course getCourse(long id) {
        try (Cursor c = row("courses", id)) {
            return c.moveToFirst() ? courseFrom(c) : null;
        }
    }

    public List<Exam> getExams() {
        List<Exam> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("exams", null, "account_id=?", arguments(),
                null, null, "at_ms, title")) {
            while (c.moveToNext()) result.add(examFrom(c));
        }
        return result;
    }

    public Exam getExam(long id) {
        try (Cursor c = row("exams", id)) {
            return c.moveToFirst() ? examFrom(c) : null;
        }
    }

    List<CustomReminder> getReminders() {
        List<CustomReminder> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("custom_reminders", null, "account_id=?", arguments(),
                null, null, "at_ms, id")) {
            while (c.moveToNext()) result.add(reminderFrom(c));
        }
        return result;
    }

    CustomReminder getReminder(long id) {
        try (Cursor c = row("custom_reminders", id)) {
            return c.moveToFirst() ? reminderFrom(c) : null;
        }
    }

    private Cursor row(String table, long id) {
        return getReadableDatabase().query(table, null, "account_id=? AND id=?", arguments(id), null, null, null);
    }

    private static void length(String value, int max, String field) {
        if (value == null || value.length() > max) {
            throw new IllegalArgumentException(field + " không hợp lệ");
        }
    }

    public static void validateCourse(Course course) {
        length(course.title, 120, "Tên môn");
        length(course.code, 30, "Mã môn");
        length(course.teacher, 100, "Giảng viên");
        length(course.room, 80, "Phòng");
        length(course.note, 1000, "Ghi chú");
        if (course.title.trim().isEmpty()) {
            throw new IllegalArgumentException("Vui lòng nhập tên môn học");
        }
        if (course.day < 1 || course.day > 7 || course.startMinutes < 0
                || course.endMinutes > 1439 || course.endMinutes <= course.startMinutes) {
            throw new IllegalArgumentException("Giờ kết thúc phải sau giờ bắt đầu trong cùng ngày");
        }
        if (course.color < 0 || course.color >= Ui.COLORS.length
                || course.remindMinutes < -1 || course.remindMinutes > 10080) {
            throw new IllegalArgumentException("Tùy chọn nhắc lịch không hợp lệ");
        }
    }

    public static void validateExam(Exam exam) {
        length(exam.title, 120, "Tên kiểm tra");
        length(exam.course, 120, "Môn học");
        length(exam.room, 80, "Phòng");
        length(exam.note, 1000, "Ghi chú");
        if (exam.title.trim().isEmpty() || exam.atMillis <= 0
                || exam.remindMinutes < -1 || exam.remindMinutes > 10080) {
            throw new IllegalArgumentException("Thông tin kiểm tra không hợp lệ");
        }
    }

    static void validateReminder(CustomReminder reminder) {
        length(reminder.title, 120, "Tiêu đề");
        length(reminder.note, 1000, "Nội dung");
        if (reminder.title.trim().isEmpty() || reminder.atMillis <= 0) {
            throw new IllegalArgumentException("Nhập tiêu đề và thời điểm nhắc.");
        }
    }

    public long saveCourse(Course course) {
        validateCourse(course);
        ContentValues values = new ContentValues();
        values.put("title", course.title.trim());
        values.put("code", course.code.trim());
        values.put("teacher", course.teacher.trim());
        values.put("room", course.room.trim());
        values.put("day", course.day);
        values.put("start_min", course.startMinutes);
        values.put("end_min", course.endMinutes);
        values.put("remind_min", course.remindMinutes);
        values.put("color", course.color);
        values.put("note", course.note.trim());
        long savedId = save("courses", course.id, values);
        course.id = savedId;
        FirestoreSync.pushCourse(course); // Đẩy lên Firestore
        return savedId;
    }

    public long saveExam(Exam exam) {
        validateExam(exam);
        ContentValues values = new ContentValues();
        values.put("title", exam.title.trim());
        values.put("course", exam.course.trim());
        values.put("room", exam.room.trim());
        values.put("note", exam.note.trim());
        values.put("at_ms", exam.atMillis);
        values.put("remind_min", exam.remindMinutes);
        long savedId = save("exams", exam.id, values);
        exam.id = savedId;
        FirestoreSync.pushExam(exam); // Đẩy lên Firestore
        return savedId;
    }

    long saveReminder(CustomReminder reminder) {
        validateReminder(reminder);
        ContentValues values = new ContentValues();
        values.put("title", reminder.title.trim());
        values.put("note", reminder.note.trim());
        values.put("at_ms", reminder.atMillis);
        long savedId = save("custom_reminders", reminder.id, values);
        reminder.id = savedId;
        FirestoreSync.pushReminder(reminder); // Đẩy lên Firestore
        return savedId;
    }

    private long save(String table, long id, ContentValues values) {
        SQLiteDatabase db = getWritableDatabase();
        if (id == 0) {
            values.put("account_id", accountId);
            return db.insertOrThrow(table, null, values);
        }
        if (db.update(table, values, "account_id=? AND id=?", arguments(id)) != 1) {
            throw new IllegalStateException("Mục này không còn trong tài khoản.");
        }
        return id;
    }

    public void deleteCourse(long id) {
        delete("courses", id);
        FirestoreSync.deleteItem("courses", id);
    }

    public void deleteExam(long id) {
        delete("exams", id);
        FirestoreSync.deleteItem("exams", id);
    }

    void deleteReminder(long id) {
        delete("custom_reminders", id);
        FirestoreSync.deleteItem("custom_reminders", id);
    }
    void deleteInboxItem(long id) { delete("inbox", id); }

    private void delete(String table, long id) {
        getWritableDatabase().delete(table, "account_id=? AND id=?", arguments(id));
    }

    void clearSchedule() {
        SQLiteDatabase db = getWritableDatabase();
        for (String table : new String[]{"courses", "exams", "custom_reminders"}) {
            db.delete(table, "account_id=?", arguments());
        }
    }

    public boolean hasOverlap(int day, int start, int end, long exceptId) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT 1 FROM courses WHERE account_id=? AND day=? AND id!=? AND start_min<? AND end_min>? LIMIT 1",
                arguments(day, exceptId, end, start))) {
            return c.moveToFirst();
        }
    }

    long recordNotification(String kind, long sourceId, long eventAt, long receivedAt, String title, String message) {
        ContentValues values = new ContentValues();
        values.put("account_id", accountId);
        values.put("kind", kind);
        values.put("source_id", sourceId);
        values.put("event_at", eventAt);
        values.put("received_at", receivedAt);
        values.put("title", title);
        values.put("message", message);
        return getWritableDatabase().insertWithOnConflict("inbox", null, values, SQLiteDatabase.CONFLICT_IGNORE);
    }

    List<InboxItem> getInbox() {
        List<InboxItem> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().query("inbox", null, "account_id=?", arguments(),
                null, null, "received_at DESC, id DESC")) {
            while (c.moveToNext()) result.add(inboxFrom(c));
        }
        return result;
    }

    long unreadCount() {
        return DatabaseUtils.queryNumEntries(getReadableDatabase(), "inbox", "account_id=? AND is_read=0", arguments());
    }

    void markRead(long id) {
        ContentValues values = new ContentValues();
        values.put("is_read", 1);
        getWritableDatabase().update("inbox", values, "account_id=? AND id=?", arguments(id));
    }

    /** Keeps up to the most recent 300 visible notifications for this account. */
    void trimInbox() {
        getWritableDatabase().execSQL("DELETE FROM inbox WHERE account_id=? AND id IN "
                + "(SELECT id FROM inbox WHERE account_id=? ORDER BY received_at DESC, id DESC LIMIT -1 OFFSET 300)",
                new Object[]{accountId, accountId});
    }

    /** Adds sample schedule only where this account has no courses or exams. */
    public boolean insertDemo() {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if (!getCourses().isEmpty() || !getExams().isEmpty()) return false;
            String[] names = {"Lập trình Android", "Cơ sở dữ liệu", "Tiếng Anh chuyên ngành",
                    "Cấu trúc dữ liệu", "Mạng máy tính", "Lập trình Android"};
            String[] codes = {"IT304", "IT202", "EN201", "IT203", "IT305", "IT304"};
            String[] teachers = {"Nguyễn Minh Anh", "Trần Hoàng Nam", "Lê Thu Hà",
                    "Phạm Đức Minh", "Võ Thanh Tùng", "Nguyễn Minh Anh"};
            int today = TimeUtils.dowToIndex(Calendar.getInstance().get(Calendar.DAY_OF_WEEK)) + 1;
            for (int i = 0; i < names.length; i++) {
                Course course = new Course();
                course.title = names[i];
                course.code = codes[i];
                course.teacher = teachers[i];
                course.day = (today - 1 + i / 2) % 7 + 1;
                course.startMinutes = (i % 2 == 0 ? 7 : 13) * 60 + 30;
                course.endMinutes = course.startMinutes + 120;
                course.room = i % 2 == 0 ? "A.201" : "B.304";
                course.color = i % 5;
                course.note = i == 0 ? "Mang laptop và chuẩn bị Android Studio." : "";
                saveCourse(course);
            }
            for (int i = 0; i < 2; i++) {
                Exam exam = new Exam();
                exam.title = i == 0 ? "Kiểm tra giữa kỳ" : "Bảo vệ bài tập lớn";
                exam.course = names[i];
                exam.room = "A.401";
                exam.note = i == 0 ? "Ôn Activity, SQLite và RecyclerView." : "Chuẩn bị slide và demo ứng dụng.";
                Calendar at = Calendar.getInstance();
                at.add(Calendar.DAY_OF_YEAR, 3 + i * 4);
                at.set(Calendar.HOUR_OF_DAY, 9);
                at.set(Calendar.MINUTE, 0);
                at.set(Calendar.SECOND, 0);
                at.set(Calendar.MILLISECOND, 0);
                exam.atMillis = at.getTimeInMillis();
                exam.remindMinutes = 1440;
                saveExam(exam);
            }
            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }
}
