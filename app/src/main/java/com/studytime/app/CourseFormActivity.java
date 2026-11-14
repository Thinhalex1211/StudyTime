package com.studytime.app;

import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

public class CourseFormActivity extends SignedInActivity {
    private static final int[] DEFAULT_REMIND_VALUES = {-1, 0, 5, 10, 15, 30, 60};
    private static final String[] REMIND_LABELS = {"Tắt nhắc lịch", "Đúng giờ học", "Trước 5 phút", "Trước 10 phút", "Trước 15 phút", "Trước 30 phút", "Trước 1 giờ"};
    private DatabaseHelper db; private Course course;
    private EditText title, code, teacher, room, note;
    private Spinner day, remind, color;
    private Button start, end; private String original;
    private int savedDay, savedStart;
    private int[] reminderValues;

    @Override protected void onSignedInCreate(Bundle b) {
        setContentView(R.layout.activity_course_form); db = new DatabaseHelper(this, accountId);
        title = findViewById(R.id.inputTitle); code = findViewById(R.id.inputCode); teacher = findViewById(R.id.inputTeacher);
        room = findViewById(R.id.inputRoom); note = findViewById(R.id.inputNote);
        day = findViewById(R.id.inputDay); remind = findViewById(R.id.inputRemind); color = findViewById(R.id.inputColor);
        start = findViewById(R.id.startButton); end = findViewById(R.id.endButton);
        day.setAdapter(adapter(TimeUtils.DAYS));
        color.setAdapter(adapter(new String[]{"Tím · Sáng tạo", "Xanh ngọc · Tập trung", "Cam · Năng lượng", "Xanh dương · Khám phá", "Hồng · Cảm hứng"}));
        long id = getIntent().getLongExtra("id", 0), copy = getIntent().getLongExtra("copyId", 0);
        course = id > 0 ? db.getCourse(id) : copy > 0 ? db.getCourse(copy) : new Course();
        if (course == null) { Toast.makeText(this, "Buổi học không còn tồn tại", Toast.LENGTH_SHORT).show(); finish(); return; }
        if (copy > 0) course.id = 0;
        if (id == 0 && copy == 0) course.day = getIntent().getIntExtra("day", TimeUtils.dowToIndex(java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK)) + 1);
        savedDay = course.day;
        savedStart = course.startMinutes;
        ((TextView) findViewById(R.id.formTitle)).setText(id > 0 ? "Chỉnh sửa buổi học" : copy > 0 ? "Thêm buổi tương tự" : "Thêm buổi học");
        title.setText(course.title); code.setText(course.code); teacher.setText(course.teacher); room.setText(course.room); note.setText(course.note);
        day.setSelection(Math.max(0, Math.min(6, course.day - 1))); color.setSelection(Math.floorMod(course.color, Ui.COLORS.length));
        reminderValues = Ui.bindReminderOptions(remind, DEFAULT_REMIND_VALUES, REMIND_LABELS, course.remindMinutes);
        original = snapshot();
        if (b != null) {
            course.startMinutes = b.getInt("start", course.startMinutes); course.endMinutes = b.getInt("end", course.endMinutes);
            original = b.getString("original", original);
        }
        refreshTime(); start.setOnClickListener(v -> pick(true)); end.setOnClickListener(v -> pick(false));
        findViewById(R.id.backButton).setOnClickListener(v -> onBackPressed());
        findViewById(R.id.saveButton).setOnClickListener(v -> save());
    }
    private ArrayAdapter<String> adapter(String[] labels) {
        ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, labels);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); return a;
    }
    private void refreshTime() { start.setText(TimeUtils.clock(course.startMinutes)); end.setText(TimeUtils.clock(course.endMinutes)); }
    private void pick(boolean first) {
        int n = first ? course.startMinutes : course.endMinutes;
        new TimePickerDialog(this, (p, hour, minute) -> {
            if (first) course.startMinutes = hour * 60 + minute; else course.endMinutes = hour * 60 + minute; refreshTime();
        }, n / 60, n % 60, true).show();
    }
    private String snapshot() {
        return title.getText() + "\u0000" + code.getText() + "\u0000" + teacher.getText() + "\u0000" + room.getText() + "\u0000" + note.getText()
                + "|" + day.getSelectedItemPosition() + "|" + remind.getSelectedItemPosition() + "|" + color.getSelectedItemPosition()
                + "|" + course.startMinutes + "|" + course.endMinutes;
    }
    @Override protected void onSaveInstanceState(Bundle b) {
        if (course == null) { super.onSaveInstanceState(b); return; }
        b.putInt("start", course.startMinutes); b.putInt("end", course.endMinutes); b.putString("original", original); super.onSaveInstanceState(b);
    }
    @Override public void onBackPressed() {
        if (course != null && !snapshot().equals(original)) {
            new AlertDialog.Builder(this).setTitle("Bỏ thay đổi?").setMessage("Thông tin bạn vừa nhập chưa được lưu.")
                    .setNegativeButton("Nhập tiếp", null).setPositiveButton("Bỏ thay đổi", (d, w) -> finish()).show();
        } else super.onBackPressed();
    }
    private void save() {
        if (title.getText().toString().trim().isEmpty()) { title.setError("Nhập tên môn học"); title.requestFocus(); return; }
        course.title = title.getText().toString().trim(); course.code = code.getText().toString().trim();
        course.teacher = teacher.getText().toString().trim(); course.room = room.getText().toString().trim(); course.note = note.getText().toString().trim();
        course.day = day.getSelectedItemPosition() + 1; course.color = color.getSelectedItemPosition(); course.remindMinutes = reminderValues[remind.getSelectedItemPosition()];
        try { DatabaseHelper.validateCourse(course); }
        catch (IllegalArgumentException e) { new AlertDialog.Builder(this).setMessage(e.getMessage()).setPositiveButton("Sửa lại", null).show(); return; }
        if (db.hasOverlap(course.day, course.startMinutes, course.endMinutes, course.id)) {
            new AlertDialog.Builder(this).setTitle("Lịch học bị trùng giờ").setMessage("Ngày này đã có buổi học trùng thời gian. Bạn vẫn muốn lưu?")
                    .setNegativeButton("Sửa lại", null).setPositiveButton("Vẫn lưu", (d, w) -> persist()).show();
        } else persist();
    }
    private void persist() {
        try {
            synchronized (ReminderScheduler.class) {
                course.id = db.saveCourse(course);
                if (course.day != savedDay || course.startMinutes != savedStart) {
                    ReminderScheduler.forgetDelivery(this, accountId, ReminderScheduler.COURSE, course.id);
                }
                ReminderReceiver.dismiss(this, accountId, ReminderScheduler.COURSE, course.id);
                ReminderScheduler.scheduleCourse(this, accountId, course);
            }
            Toast.makeText(this, course.remindMinutes >= 0 && (!ReminderReceiver.canNotify(this) || !ReminderScheduler.enabled(this))
                    ? "Đã lưu. Bật nhắc lịch và quyền thông báo trong Cài đặt." : "Đã lưu buổi học", Toast.LENGTH_LONG).show(); finish();
        } catch (android.database.SQLException | IllegalStateException e) {
            new AlertDialog.Builder(this).setTitle("Chưa lưu được").setMessage("Dữ liệu vẫn đang ở biểu mẫu. Hãy kiểm tra dung lượng máy và thử lại.").setPositiveButton("Đóng", null).show();
        }
    }
    @Override protected void onDestroy() { if (db != null) db.close(); super.onDestroy(); }
}
