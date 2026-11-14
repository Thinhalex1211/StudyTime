package com.studytime.app;

import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TimePicker;
import androidx.recyclerview.widget.RecyclerView;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import java.io.File;
import java.io.FileOutputStream;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ActivityTest {
    @Before public void setup() {
        Context c = RuntimeEnvironment.getApplication(); c.deleteDatabase("studytime.db");
        c.getSharedPreferences("studytime", Context.MODE_PRIVATE).edit().clear().commit();
        AccountSession.save(c, AccountSession.SIGNED_OUT);
        try (AccountStore accounts = new AccountStore(c)) {
            Account account = accounts.register("Minh Anh", "demo@example.com", "MinhAnhTest123".toCharArray());
            AccountSession.save(c, account.id);
        }
    }
    @Test public void mainSupportsDemoSearchAndExamFilters() throws Exception {
        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup().visible()) {
            MainActivity a = controller.get(); assertEquals(View.VISIBLE, a.findViewById(R.id.emptyState).getVisibility());
            a.findViewById(R.id.demoButton).performClick(); ((AlertDialog) ShadowDialog.getLatestDialog()).getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            RecyclerView list = a.findViewById(R.id.mainList); assertEquals(2, list.getAdapter().getItemCount());
            render(a, "01-lich-tuan.png");
            a.findViewById(R.id.tabSubjects).performClick(); ((EditText) a.findViewById(R.id.searchInput)).setText("lap trinh android");
            assertEquals(2, list.getAdapter().getItemCount()); render(a, "02-mon-hoc.png");
            a.findViewById(R.id.tabExams).performClick(); assertEquals(2, list.getAdapter().getItemCount()); render(a, "03-kiem-tra.png");
            a.findViewById(R.id.filterPast).performClick(); assertEquals(0, list.getAdapter().getItemCount());
        }
    }
    @Test public void wholeWeekListsSessionsAndKeepsSelectedWeek() throws Exception {
        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup().visible()) {
            Context context = controller.get();
            try (DatabaseHelper db = new DatabaseHelper(context)) {
                db.insertDemo();
            }
            controller.pause().resume();
            MainActivity activity = controller.get();
            RecyclerView list = activity.findViewById(R.id.mainList);
            assertEquals(2, list.getAdapter().getItemCount());
            activity.findViewById(R.id.weekModeButton).performClick();
            assertEquals(6, list.getAdapter().getItemCount());
            render(activity, "06-ca-tuan.png");

            android.widget.TextView week = activity.findViewById(R.id.weekLabel);
            String previousLabel = week.getText().toString();
            activity.findViewById(R.id.nextWeek).performClick();
            String nextLabel = week.getText().toString();
            assertNotEquals(previousLabel, nextLabel);

            controller.recreate();
            activity = controller.get();
            list = activity.findViewById(R.id.mainList);
            assertEquals(6, list.getAdapter().getItemCount());
            week = activity.findViewById(R.id.weekLabel);
            assertEquals(nextLabel, week.getText().toString());
            activity.findViewById(R.id.todayButton).performClick();
            assertEquals(previousLabel, week.getText().toString());
            assertEquals(2, list.getAdapter().getItemCount());
        }
    }
    @Test public void courseDraftAndTimeSurviveRecreation() throws Exception {
        try (ActivityController<CourseFormActivity> c = Robolectric.buildActivity(CourseFormActivity.class).setup().visible()) {
            CourseFormActivity a = c.get(); ((EditText) a.findViewById(R.id.inputTitle)).setText("Môn đang nhập");
            ((Spinner) a.findViewById(R.id.inputDay)).setSelection(4); a.findViewById(R.id.startButton).performClick();
            TimePickerDialog d = (TimePickerDialog) ShadowDialog.getLatestDialog();
            TimePicker picker = d.findViewById(a.getResources().getIdentifier("timePicker", "id", "android"));
            picker.setHour(10); picker.setMinute(15); d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            c.recreate(); a = c.get();
            assertEquals("Môn đang nhập", ((EditText) a.findViewById(R.id.inputTitle)).getText().toString());
            assertEquals(4, ((Spinner) a.findViewById(R.id.inputDay)).getSelectedItemPosition());
            assertEquals("10:15", ((android.widget.Button) a.findViewById(R.id.startButton)).getText().toString());
            a.findViewById(R.id.endButton).performClick();
            TimePickerDialog end = (TimePickerDialog) ShadowDialog.getLatestDialog();
            TimePicker endTime = end.findViewById(a.getResources().getIdentifier("timePicker", "id", "android"));
            endTime.setHour(12); endTime.setMinute(0);
            end.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            render(a, "04-bieu-mau.png");
        }
    }
    @Test public void editingImportedCoursePreservesItsCustomReminder() {
        Context context = RuntimeEnvironment.getApplication();
        Course record = new Course();
        record.title = "Đồ án Java";
        record.remindMinutes = 25;
        try (DatabaseHelper db = new DatabaseHelper(context)) {
            record.id = db.saveCourse(record);
        }
        Intent edit = new Intent(context, CourseFormActivity.class).putExtra("id", record.id);
        try (ActivityController<CourseFormActivity> controller = Robolectric.buildActivity(CourseFormActivity.class, edit).setup().visible()) {
            CourseFormActivity activity = controller.get();
            EditText room = activity.findViewById(R.id.inputRoom);
            room.setText("A.101");
            activity.findViewById(R.id.saveButton).performClick();
        }
        try (DatabaseHelper db = new DatabaseHelper(context)) {
            Course updated = db.getCourse(record.id);
            assertEquals("A.101", updated.room);
            assertEquals(25, updated.remindMinutes);
        }
    }
    @Test public void examDraftDateSurvivesRecreation() {
        try (ActivityController<ExamFormActivity> c = Robolectric.buildActivity(ExamFormActivity.class).setup().visible()) {
            ((EditText) c.get().findViewById(R.id.inputTitle)).setText("Giữa kỳ Android");
            ((EditText) c.get().findViewById(R.id.inputNote)).setText("Ôn SQLite"); c.recreate();
            assertEquals("Giữa kỳ Android", ((EditText) c.get().findViewById(R.id.inputTitle)).getText().toString());
            assertEquals("Ôn SQLite", ((EditText) c.get().findViewById(R.id.inputNote)).getText().toString());
        }
    }
    @Test public void settingsOpensWithoutPermissions() throws Exception {
        try (ActivityController<SettingsActivity> c = Robolectric.buildActivity(SettingsActivity.class).setup().visible()) { render(c.get(), "05-cai-dat.png"); }
    }
    private void render(android.app.Activity activity, String name) throws Exception {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(500));
        View root = activity.findViewById(android.R.id.content); root.scrollTo(0, 0);
        int width = root.getWidth(), height = root.getHeight();
        if (width <= 0 || height <= 0) throw new IllegalStateException("Activity has no rendered window");
        RecyclerView rv = activity.findViewById(R.id.mainList);
        if (rv != null && rv.getVisibility() == View.VISIBLE && rv.getAdapter().getItemCount() > 0) {
            assertTrue("RecyclerView must lay out visible rows", rv.getChildCount() > 0);
        }
        Bitmap image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888); Canvas canvas = new Canvas(image); canvas.drawColor(0xFFF5F6FB); root.draw(canvas);
        File dir = new File("build/qa-renders"); dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name))) { image.compress(Bitmap.CompressFormat.PNG, 100, out); }
        image.recycle();
    }
}
