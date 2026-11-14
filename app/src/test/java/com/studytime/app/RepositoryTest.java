package com.studytime.app;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk = 28)
public class RepositoryTest {
    private Context context; private DatabaseHelper db;
    @Before public void setUp() { context = RuntimeEnvironment.getApplication(); context.deleteDatabase("studytime.db"); AccountSession.save(context, AccountSession.SIGNED_OUT); db = new DatabaseHelper(context); }
    @After public void tearDown() { db.close(); context.deleteDatabase("studytime.db"); }
    private Course course(String title, int day, int start) { Course c = new Course(); c.title = title; c.day = day; c.startMinutes = start; c.endMinutes = start + 60; return c; }
    @Test public void courseCrudPersistsAfterReopen() {
        Course c = course("Lập trình Android", 2, 420); c.teacher = "Nguyễn Minh Anh"; c.note = "Mang laptop"; c.color = 3;
        c.id = db.saveCourse(c); c.room = "A201"; db.saveCourse(c); db.close(); db = new DatabaseHelper(context);
        Course saved = db.getCourse(c.id); assertEquals("A201", saved.room); assertEquals(c.note, saved.note); assertEquals(3, saved.color);
        db.deleteCourse(c.id); assertNull(db.getCourse(c.id));
    }
    @Test public void sortsSessionsAndExcludesSelfInConflictCheck() {
        Course a = course("Chiều", 1, 780); a.id = db.saveCourse(a);
        Course b = course("Sáng", 1, 420); b.id = db.saveCourse(b);
        assertEquals("Sáng", db.getCoursesByDay(1).get(0).title);
        assertFalse(db.hasOverlap(1, 420, 480, b.id)); assertTrue(db.hasOverlap(1, 450, 500, 0));
        assertFalse(db.hasOverlap(1, 480, 540, 0)); assertFalse(db.hasOverlap(2, 420, 480, 0));
    }
    @Test public void examCrudAndHistoryIndependentFromCourse() {
        Course c = course("CSDL", 1, 420); c.id = db.saveCourse(c);
        Exam e = new Exam(); e.title = "Giữa kỳ"; e.course = "CSDL"; e.atMillis = 1800000000000L; e.id = db.saveExam(e);
        e.note = "Ôn chương 1"; db.saveExam(e); db.deleteCourse(c.id);
        assertEquals("Ôn chương 1", db.getExam(e.id).note); assertEquals("CSDL", db.getExam(e.id).course);
        db.deleteExam(e.id); assertTrue(db.getExams().isEmpty());
    }
    @Test public void demoIsAtomicAndNeverDuplicates() {
        assertTrue(db.insertDemo()); assertEquals(6, db.getCourses().size()); assertEquals(2, db.getExams().size());
        assertFalse(db.insertDemo()); assertEquals(6, db.getCourses().size());
    }
    @Test public void backupRoundTrip() throws Exception {
        db.insertDemo(); BackupManager.Data backup = BackupManager.parse(BackupManager.exportJson(db));
        BackupManager.replace(context, db, backup); assertEquals(6, db.getCourses().size()); assertEquals(2, db.getExams().size());
        assertEquals("Lập trình Android", db.getCourses().stream().filter(c -> c.code.equals("IT304")).findFirst().get().title);
    }
    @Test public void invalidBackupLeavesDatabaseIntact() throws Exception {
        db.insertDemo(); String backup = BackupManager.exportJson(db).replace("\"day\": 1", "\"day\": 9");
        // Guaranteed invalid independent of the weekday on which this test runs.
        org.json.JSONObject json = new org.json.JSONObject(backup); json.getJSONArray("courses").getJSONObject(0).put("end", 1);
        try { BackupManager.parse(json.toString()); fail("Should reject invalid time"); } catch (IllegalArgumentException expected) { }
        assertEquals(6, db.getCourses().size());
    }
    @Test public void rollbackProtectsExistingDataOnInsertFailure() {
        Course old = course("Original", 1, 420); old.id = db.saveCourse(old);
        db.getWritableDatabase().execSQL("CREATE TRIGGER reject_bad BEFORE INSERT ON courses WHEN NEW.title='FAIL' BEGIN SELECT RAISE(ABORT, 'test failure'); END");
        BackupManager.Data data = new BackupManager.Data(); data.courses.add(course("New", 2, 420)); data.courses.add(course("FAIL", 3, 420));
        try { BackupManager.replace(context, db, data); fail("Must fail"); } catch (android.database.SQLException expected) { }
        assertEquals(1, db.getCourses().size()); assertEquals("Original", db.getCourse(old.id).title);
    }
    @Test public void migrationRetainsVersionOneData() {
        db.close(); context.deleteDatabase("studytime.db");
        SQLiteDatabase legacy = context.openOrCreateDatabase("studytime.db", 0, null);
        legacy.execSQL("CREATE TABLE courses (id INTEGER PRIMARY KEY AUTOINCREMENT,title TEXT NOT NULL,code TEXT NOT NULL DEFAULT '',teacher TEXT NOT NULL DEFAULT '',room TEXT NOT NULL DEFAULT '',day INTEGER NOT NULL,start_min INTEGER NOT NULL,end_min INTEGER NOT NULL,remind_min INTEGER NOT NULL)");
        legacy.execSQL("CREATE TABLE exams (id INTEGER PRIMARY KEY AUTOINCREMENT,title TEXT NOT NULL,course TEXT NOT NULL DEFAULT '',room TEXT NOT NULL DEFAULT '',note TEXT NOT NULL DEFAULT '',at_ms INTEGER NOT NULL,remind_min INTEGER NOT NULL)");
        legacy.execSQL("INSERT INTO courses(title,day,start_min,end_min,remind_min) VALUES('Môn cũ',1,420,540,15)"); legacy.setVersion(1); legacy.close();
        db = new DatabaseHelper(context); Course c = db.getCourses().get(0); assertEquals("Môn cũ", c.title); assertEquals("", c.note); assertEquals(0, c.color);
        assertEquals(3, db.getReadableDatabase().getVersion());
    }
    @Test(expected = IllegalArgumentException.class) public void rejectsEmptyTitle() { db.saveCourse(new Course()); }
}
