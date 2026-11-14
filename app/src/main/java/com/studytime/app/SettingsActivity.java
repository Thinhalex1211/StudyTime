package com.studytime.app;

import android.Manifest;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public class SettingsActivity extends SignedInActivity {
    private static final int EXPORT = 101, IMPORT = 102;
    private TextView notificationState, exactState; private Button notificationButton, exactButton;
    private Uri pendingImport;
    private final java.util.concurrent.ExecutorService io = java.util.concurrent.Executors.newSingleThreadExecutor();
    private void ui(Runnable action) { runOnUiThread(() -> { if (!isFinishing() && !isDestroyed()) action.run(); }); }
    @Override protected void onDestroy() { io.shutdown(); super.onDestroy(); }
    @Override protected void onSignedInCreate(Bundle state) {
        setContentView(R.layout.activity_settings);
        notificationState = findViewById(R.id.notificationState); exactState = findViewById(R.id.exactState);
        notificationButton = findViewById(R.id.notificationButton); exactButton = findViewById(R.id.exactButton);
        findViewById(R.id.backButton).setOnClickListener(v -> finish()); ReminderReceiver.createChannel(this);
        Switch enabled = findViewById(R.id.reminderSwitch); enabled.setChecked(ReminderScheduler.enabled(this));
        enabled.setOnCheckedChangeListener((button, checked) -> {
            ReminderScheduler.setEnabled(this, accountId, checked);
            ReminderScheduler.scheduleAll(this); updateStatus();
        });
        notificationButton.setOnClickListener(v -> {
            boolean asked = getSharedPreferences("studytime", MODE_PRIVATE).getBoolean("asked_notification", false);
            if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    && (!asked || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))) {
                getSharedPreferences("studytime", MODE_PRIVATE).edit().putBoolean("asked_notification", true).apply();
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 65);
                return;
            }
            openNotificationSettings();
        });
        exactButton.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT < 31) { toast("Thiết bị đã hỗ trợ nhắc đúng giờ"); return; }
            safeStart(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName())));
        });
        findViewById(R.id.testNow).setOnClickListener(v -> {
            if (!ready()) return;
            boolean sent = ReminderReceiver.sendTest(this, accountId, "Thông báo nhắc lịch đã hoạt động.");
            toast(sent ? "Đã gửi. Vuốt thanh thông báo xuống để xem." : "Đã lưu trong Hộp thông báo.");
        });
        findViewById(R.id.testLater).setOnClickListener(v -> {
            if (!ready()) return; ReminderScheduler.scheduleTest(this, accountId); toast("Đã hẹn sau 1 phút. Bạn có thể đưa ứng dụng về nền.");
        });
        findViewById(R.id.sampleButton).setOnClickListener(v -> {
            new AlertDialog.Builder(this).setTitle("Thêm dữ liệu mẫu?").setMessage("Chỉ thực hiện khi lịch học và kiểm tra đều đang trống.")
                    .setNegativeButton("Hủy", null).setPositiveButton("Thêm mẫu", (d, w) -> {
                        try (DatabaseHelper db = new DatabaseHelper(this, accountId)) { toast(db.insertDemo() ? "Đã thêm 6 buổi học và 2 kiểm tra mẫu" : "Bạn đã có dữ liệu. Không thêm mẫu."); }
                        ReminderScheduler.scheduleAll(this);
                    }).show();
        });
        findViewById(R.id.exportButton).setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE)
                    .putExtra(Intent.EXTRA_TITLE, "StudyTime-backup.json"); openDocument(i, EXPORT);
        });
        findViewById(R.id.importButton).setOnClickListener(v -> openDocument(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .setType("*/*").addCategory(Intent.CATEGORY_OPENABLE), IMPORT));
        if (state != null && state.getString("pendingImport") != null) {
            pendingImport = Uri.parse(state.getString("pendingImport")); confirmImport(pendingImport);
        }
    }
    private void openDocument(Intent i, int code) {
        try { startActivityForResult(i, code); } catch (android.content.ActivityNotFoundException e) { toast("Thiết bị chưa có trình chọn tệp"); }
    }
    private void openNotificationSettings() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        Intent intent = manager != null && manager.areNotificationsEnabled()
                ? new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_CHANNEL_ID, ReminderReceiver.CHANNEL)
                : new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
        intent.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        safeStart(intent);
    }
    private boolean ready() {
        if (!ReminderScheduler.enabled(this)) { toast("Bật nhắc lịch ở đầu trang trước"); return false; }

        return true;
    }
    @Override protected void onSignedInResume() { updateStatus(); ReminderScheduler.scheduleAll(this); }
    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] result) {
        super.onRequestPermissionsResult(code, permissions, result); updateStatus(); ReminderScheduler.scheduleAll(this);
    }
    private void updateStatus() {
        boolean ok = ReminderReceiver.canNotify(this);
        notificationState.setText(ok ? "Đã bật · StudyTime có thể gửi nhắc lịch." : "Chưa được phép gửi. Bật thông báo của ứng dụng và kênh Lịch học & kiểm tra.");
        notificationButton.setText(ok ? "Cài đặt thông báo" : "Cho phép thông báo");
        AlarmManager mgr = getSystemService(AlarmManager.class); boolean exact = Build.VERSION.SDK_INT < 31 || (mgr != null && mgr.canScheduleExactAlarms());
        exactState.setText(exact ? "Đã có quyền nhắc đúng giờ." : "Chưa cấp quyền. Lịch vẫn được hẹn nhưng Android có thể trì hoãn thông báo.");
        exactButton.setText(exact ? "Kiểm tra quyền báo thức" : "Cho phép nhắc đúng giờ");
    }
    private void safeStart(Intent i) {
        try { startActivity(i); } catch (android.content.ActivityNotFoundException e) {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        }
    }
    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (code == EXPORT) {
            toast("Đang xuất bản sao lưu…");
            io.execute(() -> {
                try (DatabaseHelper db = new DatabaseHelper(getApplicationContext(), accountId); OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                    if (out == null) throw new java.io.IOException();
                    out.write(BackupManager.exportJson(db).getBytes(StandardCharsets.UTF_8)); ui(() -> toast("Đã xuất bản sao lưu"));
                } catch (Exception e) { ui(() -> showError("Chưa xuất được tệp. Kiểm tra vị trí lưu và dung lượng còn trống.")); }
            });
        } else if (code == IMPORT) { pendingImport = uri; confirmImport(uri); }
    }
    private void confirmImport(Uri uri) {
        io.execute(() -> {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                BackupManager.Data data = BackupManager.parse(BackupManager.readBounded(in));
                ui(() -> {
                    if (!uri.equals(pendingImport)) return;
                    new AlertDialog.Builder(this).setTitle("Thay thế lịch hiện tại?")
                            .setMessage("Bản sao lưu có " + data.courses.size() + " buổi học và " + data.exams.size() + " lịch kiểm tra và " + data.reminders.size() + " lời nhắc.\nDữ liệu hiện tại sẽ được thay thế. Hãy xuất bản sao lưu trước nếu cần giữ lại.")
                            .setNegativeButton("Hủy", (d, w) -> pendingImport = null).setPositiveButton("Khôi phục", (d, w) -> {
                                pendingImport = null; toast("Đang khôi phục dữ liệu…");
                                io.execute(() -> {
                                    try (DatabaseHelper db = new DatabaseHelper(getApplicationContext(), accountId)) {
                                        BackupManager.replace(getApplicationContext(), db, data); ui(() -> toast("Đã khôi phục lịch và nhắc học"));
                                    } catch (Exception e) { ui(() -> showError("Chưa khôi phục được. Kiểm tra dung lượng và thử lại.")); }
                                });
                            }).setOnCancelListener(d -> pendingImport = null).show();
                });
            } catch (Exception e) {
                ui(() -> { pendingImport = null; showError("Tệp không phải bản sao lưu StudyTime hợp lệ, bị hỏng hoặc vượt giới hạn 2 MB / 3.000 mục."); });
            }
        });
    }
    @Override protected void onSaveInstanceState(Bundle out) { if (pendingImport != null) out.putString("pendingImport", pendingImport.toString()); super.onSaveInstanceState(out); }
    private void showError(String message) { new AlertDialog.Builder(this).setTitle("Chưa hoàn tất").setMessage(message).setPositiveButton("Đóng", null).show(); }
    private void toast(String text) { Toast.makeText(this, text, Toast.LENGTH_LONG).show(); }
}
