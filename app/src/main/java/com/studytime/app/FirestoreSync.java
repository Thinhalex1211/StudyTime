package com.studytime.app;

import android.content.ContentValues;
import android.database.sqlite.SQLiteDatabase;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.HashMap;
import java.util.Map;

public final class FirestoreSync {

    private static DocumentReference userDoc() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return null;
        return FirebaseFirestore.getInstance().collection("users").document(user.getUid());
    }

    // --- 1. ĐẨY DỮ LIỆU LÊN FIRESTORE (PUSH) ---

    public static void pushCourse(Course c) {
        DocumentReference doc = userDoc();
        if (doc == null || c.id <= 0) return;
        Map<String, Object> map = new HashMap<>();
        map.put("id", c.id);
        map.put("title", c.title);
        map.put("code", c.code);
        map.put("teacher", c.teacher);
        map.put("room", c.room);
        map.put("note", c.note);
        map.put("day", c.day);
        map.put("startMinutes", c.startMinutes);
        map.put("endMinutes", c.endMinutes);
        map.put("remindMinutes", c.remindMinutes);
        map.put("color", c.color);
        doc.collection("courses").document(String.valueOf(c.id)).set(map);
    }

    public static void pushExam(Exam e) {
        DocumentReference doc = userDoc();
        if (doc == null || e.id <= 0) return;
        Map<String, Object> map = new HashMap<>();
        map.put("id", e.id);
        map.put("title", e.title);
        map.put("course", e.course);
        map.put("room", e.room);
        map.put("note", e.note);
        map.put("atMillis", e.atMillis);
        map.put("remindMinutes", e.remindMinutes);
        doc.collection("exams").document(String.valueOf(e.id)).set(map);
    }

    public static void pushReminder(CustomReminder r) {
        DocumentReference doc = userDoc();
        if (doc == null || r.id <= 0) return;
        Map<String, Object> map = new HashMap<>();
        map.put("id", r.id);
        map.put("title", r.title);
        map.put("note", r.note);
        map.put("atMillis", r.atMillis);
        doc.collection("custom_reminders").document(String.valueOf(r.id)).set(map);
    }

    public static void deleteItem(String collection, long id) {
        DocumentReference doc = userDoc();
        if (doc == null || id <= 0) return;
        doc.collection(collection).document(String.valueOf(id)).delete();
    }

    // --- 2. KÉO TOÀN BỘ DỮ LIỆU TỪ FIRESTORE VỀ SQLITE (PULL) ---

    public static void pullAllToLocal(DatabaseHelper helper) throws Exception {
        DocumentReference doc = userDoc();
        if (doc == null) return;

        QuerySnapshot coursesSnap = Tasks.await(doc.collection("courses").get());
        QuerySnapshot examsSnap = Tasks.await(doc.collection("exams").get());
        QuerySnapshot remindersSnap = Tasks.await(doc.collection("custom_reminders").get());

        // Nếu tài khoản trên cloud chưa có dữ liệu nhưng dưới máy đã có sẵn, đẩy dữ liệu dưới máy lên
        if (coursesSnap.isEmpty() && examsSnap.isEmpty() && remindersSnap.isEmpty()) {
            for (Course c : helper.getCourses()) pushCourse(c);
            for (Exam e : helper.getExams()) pushExam(e);
            for (CustomReminder r : helper.getReminders()) pushReminder(r);
            return;
        }

        SQLiteDatabase db = helper.getWritableDatabase();
        long accId = helper.accountId();
        db.beginTransaction();
        try {
            helper.clearSchedule();

            for (DocumentSnapshot d : coursesSnap.getDocuments()) {
                ContentValues v = new ContentValues();
                v.put("id", d.getLong("id"));
                v.put("account_id", accId);
                v.put("title", str(d, "title"));
                v.put("code", str(d, "code"));
                v.put("teacher", str(d, "teacher"));
                v.put("room", str(d, "room"));
                v.put("note", str(d, "note"));
                v.put("day", num(d, "day", 1));
                v.put("start_min", num(d, "startMinutes", 420));
                v.put("end_min", num(d, "endMinutes", 540));
                v.put("remind_min", num(d, "remindMinutes", 15));
                v.put("color", num(d, "color", 0));
                db.insertWithOnConflict("courses", null, v, SQLiteDatabase.CONFLICT_REPLACE);
            }

            for (DocumentSnapshot d : examsSnap.getDocuments()) {
                ContentValues v = new ContentValues();
                v.put("id", d.getLong("id"));
                v.put("account_id", accId);
                v.put("title", str(d, "title"));
                v.put("course", str(d, "course"));
                v.put("room", str(d, "room"));
                v.put("note", str(d, "note"));
                v.put("at_ms", num(d, "atMillis", 0));
                v.put("remind_min", num(d, "remindMinutes", 1440));
                db.insertWithOnConflict("exams", null, v, SQLiteDatabase.CONFLICT_REPLACE);
            }

            for (DocumentSnapshot d : remindersSnap.getDocuments()) {
                ContentValues v = new ContentValues();
                v.put("id", d.getLong("id"));
                v.put("account_id", accId);
                v.put("title", str(d, "title"));
                v.put("note", str(d, "note"));
                v.put("at_ms", num(d, "atMillis", 0));
                db.insertWithOnConflict("custom_reminders", null, v, SQLiteDatabase.CONFLICT_REPLACE);
            }

            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private static String str(DocumentSnapshot d, String key) {
        String val = d.getString(key);
        return val != null ? val : "";
    }

    private static long num(DocumentSnapshot d, String key, long def) {
        Long val = d.getLong(key);
        return val != null ? val : def;
    }
}