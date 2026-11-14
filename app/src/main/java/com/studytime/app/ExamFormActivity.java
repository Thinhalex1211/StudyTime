package com.studytime.app;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Calendar;
import java.util.LinkedHashSet;
import java.util.Set;

public class ExamFormActivity extends SignedInActivity {
    private static final int[] DEFAULT_REMIND_VALUES = {-1, 0, 15, 30, 60, 1440, 2880};
    private static final String[] REMIND_LABELS = {"Tắt nhắc lịch", "Đúng giờ kiểm tra", "Trước 15 phút", "Trước 30 phút", "Trước 1 giờ", "Trước 1 ngày", "Trước 2 ngày"};
    private DatabaseHelper db; private Exam exam; private EditText title, room, note; private AutoCompleteTextView course;
    private Spinner remind; private Calendar when; private Button dateButton, timeButton; private String original;
    private long oldAt; private int oldRemind;
    private int[] reminderValues;

    @Override protected void onSignedInCreate(Bundle b) {
        setContentView(R.layout.activity_exam_form); db = new DatabaseHelper(this, accountId);
        title = findViewById(R.id.inputTitle); course = findViewById(R.id.inputCourse); room = findViewById(R.id.inputRoom); note = findViewById(R.id.inputNote);
        dateButton = findViewById(R.id.dateButton); timeButton = findViewById(R.id.timeButton); remind = findViewById(R.id.inputRemind);
        Set<String> names = new LinkedHashSet<>(); for (Course c : db.getCourses()) names.add(c.title);
        course.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, names.toArray(new String[0])));
        long id = getIntent().getLongExtra("id", 0); exam = id == 0 ? new Exam() : db.getExam(id);
        if (exam == null) { Toast.makeText(this, "Lịch kiểm tra không còn tồn tại", Toast.LENGTH_SHORT).show(); finish(); return; }
        when = Calendar.getInstance();
        if (id == 0) { when.add(Calendar.DAY_OF_YEAR, 1); when.set(Calendar.HOUR_OF_DAY, 9); when.set(Calendar.MINUTE, 0); }
        else { ((TextView) findViewById(R.id.formTitle)).setText(R.string.edit_exam_title); when.setTimeInMillis(exam.atMillis); }
        when.set(Calendar.SECOND, 0); when.set(Calendar.MILLISECOND, 0);
        oldAt = exam.atMillis; oldRemind = exam.remindMinutes;
        title.setText(exam.title); course.setText(exam.course, false); room.setText(exam.room); note.setText(exam.note);
        reminderValues = Ui.bindReminderOptions(remind, DEFAULT_REMIND_VALUES, REMIND_LABELS, exam.remindMinutes);
        original = snapshot();
        if (b != null) { when.setTimeInMillis(b.getLong("when", when.getTimeInMillis())); original = b.getString("original", original); }
        updateDateTime();
        dateButton.setOnClickListener(v -> new DatePickerDialog(this, (picker, year, month, day) -> {
            when.set(Calendar.DAY_OF_MONTH, 1); when.set(Calendar.YEAR, year); when.set(Calendar.MONTH, month); when.set(Calendar.DAY_OF_MONTH, day); updateDateTime();
        }, when.get(Calendar.YEAR), when.get(Calendar.MONTH), when.get(Calendar.DAY_OF_MONTH)).show());
        timeButton.setOnClickListener(v -> new TimePickerDialog(this, (picker, hour, minute) -> {
            when.set(Calendar.HOUR_OF_DAY, hour); when.set(Calendar.MINUTE, minute); updateDateTime();
        }, when.get(Calendar.HOUR_OF_DAY), when.get(Calendar.MINUTE), true).show());
        findViewById(R.id.saveButton).setOnClickListener(v -> save()); findViewById(R.id.backButton).setOnClickListener(v -> onBackPressed());
    }
    private String snapshot() { return title.getText() + "\u0000" + course.getText() + "\u0000" + room.getText() + "\u0000" + note.getText() + "|" + remind.getSelectedItemPosition() + "|" + when.getTimeInMillis(); }
    @Override protected void onSaveInstanceState(Bundle b) { if (when == null) { super.onSaveInstanceState(b); return; } b.putLong("when", when.getTimeInMillis()); b.putString("original", original); super.onSaveInstanceState(b); }
    @Override public void onBackPressed() {
        if (exam != null && !snapshot().equals(original)) new AlertDialog.Builder(this).setTitle("Bỏ thay đổi?").setMessage("Thông tin kiểm tra chưa được lưu.")
                .setNegativeButton("Nhập tiếp", null).setPositiveButton("Bỏ thay đổi", (d, w) -> finish()).show();
        else super.onBackPressed();
    }
    private void updateDateTime() {
        dateButton.setText(TimeUtils.date(when.getTimeInMillis())); timeButton.setText(TimeUtils.clock(when.get(Calendar.HOUR_OF_DAY) * 60 + when.get(Calendar.MINUTE)));
    }
    private void save() {
        if (title.getText().toString().trim().isEmpty()) { title.setError("Nhập tên bài kiểm tra"); title.requestFocus(); return; }
        exam.title = title.getText().toString().trim(); exam.course = course.getText().toString().trim();
        exam.room = room.getText().toString().trim(); exam.note = note.getText().toString().trim();
        exam.atMillis = when.getTimeInMillis(); exam.remindMinutes = reminderValues[remind.getSelectedItemPosition()];
        if (exam.atMillis <= System.currentTimeMillis()) {
            new AlertDialog.Builder(this).setTitle("Lịch đã qua").setMessage("Thời điểm kiểm tra ở trong quá khứ. Lưu để theo dõi lịch sử? Lịch này sẽ không gửi nhắc.")
                    .setNegativeButton("Sửa lại", null).setPositiveButton("Lưu lịch sử", (d, w) -> persist()).show();
        } else persist();
    }
    private void persist() {
        try {
            synchronized (ReminderScheduler.class) {
                exam.id = db.saveExam(exam);
                if (exam.atMillis != oldAt || exam.remindMinutes != oldRemind) {
                    ReminderScheduler.forgetDelivery(this, accountId, ReminderScheduler.EXAM, exam.id);
                }
                ReminderReceiver.dismiss(this, accountId, ReminderScheduler.EXAM, exam.id);
                ReminderScheduler.scheduleExam(this, accountId, exam);
            }
            Toast.makeText(this, exam.remindMinutes >= 0 && (!ReminderReceiver.canNotify(this) || !ReminderScheduler.enabled(this))
                    ? "Đã lưu. Bật nhắc lịch và quyền thông báo trong Cài đặt." : "Đã lưu lịch kiểm tra", Toast.LENGTH_LONG).show(); finish();
        } catch (android.database.SQLException | IllegalStateException | IllegalArgumentException e) {
            new AlertDialog.Builder(this).setTitle("Chưa lưu được").setMessage("Kiểm tra lại thông tin và dung lượng thiết bị, rồi thử lưu lại.").setPositiveButton("Đóng", null).show();
        }
    }
    @Override protected void onDestroy() { if (db != null) db.close(); super.onDestroy(); }
}
