package com.studytime.app;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MainActivity extends SignedInActivity {
    private DatabaseHelper db;
    private RecyclerView list;
    private EditText search;
    private LinearLayout empty, daysRow;
    private int tab, filter, day = TimeUtils.dowToIndex(Calendar.getInstance().get(Calendar.DAY_OF_WEEK)) + 1;
    private boolean wholeWeek;
    private String lastListKey = "";
    private Calendar monday = ScheduleMath.monday(Calendar.getInstance());
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override public void run() { render(); handler.postDelayed(this, 60_000); }
    };

    @Override protected void onSignedInCreate(Bundle state) {
        setContentView(R.layout.activity_main);
        db = new DatabaseHelper(this, accountId);
        if (state != null) {
            tab = state.getInt("tab"); day = state.getInt("day", day); filter = state.getInt("filter");
            wholeWeek = state.getBoolean("wholeWeek");
            monday.setTimeInMillis(state.getLong("monday", monday.getTimeInMillis()));
        }
        list = findViewById(R.id.mainList); list.setLayoutManager(new LinearLayoutManager(this)); list.setItemAnimator(null);
        empty = findViewById(R.id.emptyState); daysRow = findViewById(R.id.daysRow); search = findViewById(R.id.searchInput);
        findViewById(R.id.tabWeek).setOnClickListener(v -> showTab(0));
        findViewById(R.id.tabSubjects).setOnClickListener(v -> showTab(1));
        findViewById(R.id.tabExams).setOnClickListener(v -> showTab(2));
        Ui.click(findViewById(R.id.homeProfile), () -> startActivity(new Intent(this, ProfileActivity.class)));
        findViewById(R.id.inboxButton).setOnClickListener(v -> startActivity(new Intent(this, InboxActivity.class)));
        findViewById(R.id.settingsButton).setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        findViewById(R.id.prevWeek).setOnClickListener(v -> { monday.add(Calendar.DAY_OF_YEAR, -7); render(); });
        findViewById(R.id.nextWeek).setOnClickListener(v -> { monday.add(Calendar.DAY_OF_YEAR, 7); render(); });
        findViewById(R.id.todayButton).setOnClickListener(v -> {
            Calendar today = Calendar.getInstance();
            monday = ScheduleMath.monday(today);
            day = TimeUtils.dowToIndex(today.get(Calendar.DAY_OF_WEEK)) + 1;
            wholeWeek = false;
            render();
        });
        findViewById(R.id.weekModeButton).setOnClickListener(v -> {
            wholeWeek = !wholeWeek;
            render();
        });
        findViewById(R.id.addButton).setOnClickListener(v -> {
            Intent intent = new Intent(this, tab == 2 ? ExamFormActivity.class : CourseFormActivity.class);
            if (tab == 0 && !wholeWeek) intent.putExtra("day", day);
            startActivity(intent);
        });
        findViewById(R.id.demoButton).setOnClickListener(v -> offerDemo());
        RadioGroup filters = findViewById(R.id.examFilters);
        filters.check(filter == 1 ? R.id.filterPast : filter == 2 ? R.id.filterAll : R.id.filterUpcoming);
        filters.setOnCheckedChangeListener((group, id) -> { filter = id == R.id.filterPast ? 1 : id == R.id.filterAll ? 2 : 0; render(); });
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { render(); }
            @Override public void afterTextChanged(Editable e) { }
        });
        ReminderReceiver.createChannel(this);
    }
    @Override protected void onSignedInResume() {
        try (AccountStore accounts = new AccountStore(this)) {
            Account account = accounts.find(accountId);
            if (account == null) {
                ReminderScheduler.endSession(this, accountId);
                startActivity(AccountSession.login(this));
                finish();
                return;
            }
            text(R.id.homeName, getString(R.string.home_greeting, account.name));
            findViewById(R.id.homeProfile).setContentDescription(getString(R.string.profile_header, account.name));
            AvatarImage.show(findViewById(R.id.homeAvatarImage), findViewById(R.id.homeInitials),
                    account.avatar, account.initials());
        }
        ReminderScheduler.scheduleAll(this);
        render();
        handler.postDelayed(ticker, 60_000);
    }
    @Override protected void onPause() { handler.removeCallbacks(ticker); super.onPause(); }
    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt("tab", tab); state.putInt("day", day); state.putInt("filter", filter); state.putLong("monday", monday.getTimeInMillis());
        state.putBoolean("wholeWeek", wholeWeek);
        super.onSaveInstanceState(state);
    }
    @Override protected void onDestroy() { handler.removeCallbacks(ticker); if (db != null) db.close(); super.onDestroy(); }
    private void showTab(int value) {
        tab = value; search.setText(""); search.clearFocus();
        InputMethodManager keyboard = getSystemService(InputMethodManager.class);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(search.getWindowToken(), 0);
        render(); findViewById(R.id.mainRoot).requestFocus();
    }
    private void text(int id, String value) { ((TextView) findViewById(id)).setText(value); }
    private void visible(int id, boolean value) { findViewById(id).setVisibility(value ? View.VISIBLE : View.GONE); }
    private boolean matches(String content) { return TimeUtils.normalize(content).contains(TimeUtils.normalize(search.getText().toString())); }
    private void render() {
        if (db == null || isFinishing()) return;
        renderUnread();
        String listKey = tab + "|" + filter + "|" + day + "|" + wholeWeek + "|" + monday.getTimeInMillis() + "|" + search.getText();
        android.os.Parcelable scrollState = listKey.equals(lastListKey) && list.getLayoutManager() != null ? list.getLayoutManager().onSaveInstanceState() : null;
        lastListKey = listKey;
        List<Course> all = db.getCourses(); List<Exam> exams = db.getExams();
        long now = System.currentTimeMillis(); int upcoming = 0;
        Set<String> subjects = new HashSet<>();
        for (Course c : all) subjects.add(TimeUtils.normalize(c.title) + ":" + TimeUtils.normalize(c.code));
        for (Exam e : exams) if (e.atMillis >= now) upcoming++;
        text(R.id.statCourses, subjects.size() + " môn · " + all.size() + " buổi / tuần");
        text(R.id.statExams, upcoming + " kiểm tra sắp tới");
        renderHero(all, now);
        int[] tabs = {R.id.tabWeek, R.id.tabSubjects, R.id.tabExams};
        for (int i = 0; i < tabs.length; i++) {
            TextView t = findViewById(tabs[i]); int color = getColor(i == tab ? R.color.primary : R.color.muted);
            t.setTextColor(color); t.setCompoundDrawableTintList(ColorStateList.valueOf(color));
            t.setTypeface(null, i == tab ? Typeface.BOLD : Typeface.NORMAL); t.setSelected(i == tab);
        }
        visible(R.id.weekControls, tab == 0); visible(R.id.daysRow, tab == 0);
        visible(R.id.weekModeButton, tab == 0);
        visible(R.id.searchInput, tab != 0); visible(R.id.examFilters, tab == 2);
        search.setHint(tab == 2 ? "Tìm bài kiểm tra, môn học, phòng…" : "Tìm môn, mã môn, giảng viên…");
        ((Button) findViewById(R.id.addButton)).setText(tab == 2 ? "＋  Thêm lịch kiểm tra" : "＋  Thêm buổi học");
        boolean compact = getResources().getConfiguration().screenHeightDp < 560;
        visible(R.id.heroCard, !compact); visible(R.id.statsRow, !compact);
        visible(R.id.demoButton, all.isEmpty() && exams.isEmpty());
        if (tab == 0) {
            renderWeek(all, now);
        } else if (tab == 1) {
            List<Course> courses = new ArrayList<>();
            for (Course c : all) if (matches(c.title + " " + c.code + " " + c.teacher + " " + c.room)) courses.add(c);
            text(R.id.sectionTitle, "Môn học của bạn"); text(R.id.listCount, courses.size() + " buổi");
            showCourses(courses, null, false, "Chưa tìm thấy buổi học", search.length() > 0 ? "Thử tên môn, mã môn hoặc tên giảng viên khác." : "Thêm môn đầu tiên để bắt đầu tuần học.");
        } else {
            List<Exam> selected = new ArrayList<>();
            for (Exam e : exams) if ((filter == 2 || (filter == 0 ? e.atMillis >= now : e.atMillis < now))
                    && matches(e.title + " " + e.course + " " + e.room)) selected.add(e);
            if (filter == 1) Collections.reverse(selected);
            text(R.id.sectionTitle, filter == 0 ? "Kiểm tra sắp tới" : filter == 1 ? "Kiểm tra đã qua" : "Tất cả kiểm tra");
            text(R.id.listCount, selected.size() + " lịch"); showExams(selected);
        }
        if (scrollState != null && list.getLayoutManager() != null) list.getLayoutManager().onRestoreInstanceState(scrollState);
    }

    private void renderUnread() {
        long unread = db.unreadCount();
        text(R.id.inboxBadge, unread > 99 ? "99+" : Long.toString(unread));
        visible(R.id.inboxBadge, unread > 0);
        findViewById(R.id.inboxButton).setContentDescription(unread > 0
                ? getString(R.string.inbox_unread_label, unread) : getString(R.string.inbox_title));
    }

    private void renderWeek(List<Course> all, long now) {
        text(R.id.weekLabel, TimeUtils.range(monday));
        makeDays(all);
        TextView mode = findViewById(R.id.weekModeButton);
        mode.setText(wholeWeek ? R.string.show_day_schedule : R.string.show_week_schedule);

        List<Course> courses = wholeWeek ? all : db.getCoursesByDay(day);
        long date = ScheduleMath.atDay(monday, day, 0);
        String dayLabel = TimeUtils.sameDay(date, now) ? "Hôm nay" : TimeUtils.dayName(day);
        text(R.id.sectionTitle, wholeWeek ? getString(R.string.whole_week_title) : dayLabel + " · " + TimeUtils.smallDate(date));
        text(R.id.listCount, courses.size() + " buổi");
        String emptyTitle = getString(wholeWeek ? R.string.empty_week : R.string.empty_day);
        showCourses(courses, monday, wholeWeek, emptyTitle, getString(R.string.empty_schedule_detail));
    }
    private void renderHero(List<Course> courses, long now) {
        Course next = null; long at = Long.MAX_VALUE; boolean ongoing = false;
        Calendar todayWeek = ScheduleMath.monday(Calendar.getInstance());
        for (Course c : courses) {
            long start = ScheduleMath.atDay(todayWeek, c.day, c.startMinutes);
            long end = ScheduleMath.atDay(todayWeek, c.day, c.endMinutes);
            boolean active = now >= start && now < end;
            long candidate = active ? now : ScheduleMath.nextStart(Calendar.getInstance(), c.day, c.startMinutes);
            if (candidate < at) { at = candidate; next = c; ongoing = active; }
        }
        text(R.id.heroLabel, ongoing ? "BUỔI HỌC ĐANG DIỄN RA" : "BUỔI HỌC TIẾP THEO");
        text(R.id.heroTitle, next == null ? "Sẵn sàng cho tuần mới?" : next.title);
        text(R.id.heroDetail, next == null ? "Thêm buổi học đầu tiên để bắt đầu." : (ongoing ? "Đến " + TimeUtils.clock(next.endMinutes)
                : TimeUtils.dayName(next.day) + ", " + TimeUtils.smallDate(at) + " · " + TimeUtils.clock(next.startMinutes))
                + (next.room.isEmpty() ? "" : " · Phòng " + next.room));
        final Course chosen = next;
        findViewById(R.id.heroCard).setOnClickListener(v -> {
            Intent i = new Intent(this, CourseFormActivity.class); if (chosen != null) i.putExtra("id", chosen.id); startActivity(i);
        });
    }
    private void makeDays(List<Course> courses) {
        daysRow.removeAllViews(); int[] counts = new int[7];
        for (Course c : courses) counts[c.day - 1]++;
        for (int i = 0; i < 7; i++) {
            final int selectedDay = i + 1; boolean selected = !wholeWeek && day == selectedDay;
            Calendar date = (Calendar) monday.clone(); date.add(Calendar.DAY_OF_YEAR, i);
            LinearLayout card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL); card.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, 76), 1); lp.setMargins(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0); card.setLayoutParams(lp);
            card.setBackgroundResource(selected ? R.drawable.bg_day_selected : R.drawable.bg_day_unselected);
            int ink = selected ? Color.WHITE : getColor(R.color.ink);
            TextView label = new TextView(this); label.setText(TimeUtils.SHORT_DAYS[i]); label.setTextSize(11); label.setGravity(Gravity.CENTER); label.setTextColor(selected ? 0xFFE9E5FF : getColor(R.color.muted));
            TextView number = new TextView(this); number.setText(String.valueOf(date.get(Calendar.DAY_OF_MONTH))); number.setTextSize(19); number.setGravity(Gravity.CENTER); number.setTypeface(null, Typeface.BOLD); number.setTextColor(ink);
            TextView dot = new TextView(this); dot.setText(counts[i] > 0 ? "•" : " "); dot.setTextSize(13); dot.setGravity(Gravity.CENTER); dot.setTextColor(selected ? Color.WHITE : getColor(R.color.primary));
            card.addView(label); card.addView(number); card.addView(dot);
            card.setContentDescription(TimeUtils.dayName(selectedDay) + " " + TimeUtils.date(date.getTimeInMillis()) + ", " + counts[i] + " buổi" + (selected ? ", đã chọn" : ""));
            card.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES); label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            number.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); dot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            card.setSelected(selected);
            Ui.click(card, () -> { day = selectedDay; wholeWeek = false; render(); });
            daysRow.addView(card);
        }
    }
    private void showCourses(List<Course> courses, Calendar weekStart, boolean showDates, String title, String detail) {
        list.setAdapter(new CourseAdapter(courses, weekStart, showDates, new CourseAdapter.Actions() {
            @Override public void edit(Course c) { startActivity(new Intent(MainActivity.this, CourseFormActivity.class).putExtra("id", c.id)); }
            @Override public void duplicate(Course c) { startActivity(new Intent(MainActivity.this, CourseFormActivity.class).putExtra("copyId", c.id)); }
            @Override public void delete(Course c) {
                new AlertDialog.Builder(MainActivity.this).setTitle("Xóa buổi học?")
                        .setMessage(c.title + " · " + TimeUtils.dayName(c.day) + "\nBuổi học và nhắc lịch hằng tuần sẽ được xóa.")
                        .setNegativeButton("Giữ lại", null).setPositiveButton("Xóa", (d, w) -> {
                            synchronized (ReminderScheduler.class) {
                                db.deleteCourse(c.id);
                                ReminderScheduler.remove(MainActivity.this, accountId, ReminderScheduler.COURSE, c.id);
                            }
                            render();
                        }).show();
            }
        })); updateEmpty(courses.isEmpty(), title, detail);
    }
    private void showExams(List<Exam> exams) {
        list.setAdapter(new ExamAdapter(exams, new ExamAdapter.Actions() {
            @Override public void edit(Exam e) { startActivity(new Intent(MainActivity.this, ExamFormActivity.class).putExtra("id", e.id)); }
            @Override public void delete(Exam e) {
                new AlertDialog.Builder(MainActivity.this).setTitle("Xóa lịch kiểm tra?").setMessage("Xóa “" + e.title + "” và nhắc lịch tương ứng?")
                        .setNegativeButton("Giữ lại", null).setPositiveButton("Xóa", (d, w) -> {
                            synchronized (ReminderScheduler.class) {
                                db.deleteExam(e.id);
                                ReminderScheduler.remove(MainActivity.this, accountId, ReminderScheduler.EXAM, e.id);
                            }
                            render();
                        }).show();
            }
        })); updateEmpty(exams.isEmpty(), "Chưa có lịch phù hợp", "Thêm lịch kiểm tra hoặc thử bộ lọc và từ khóa khác.");
    }
    private void updateEmpty(boolean value, String title, String detail) {
        list.setVisibility(value ? View.GONE : View.VISIBLE); empty.setVisibility(value ? View.VISIBLE : View.GONE);
        text(R.id.emptyTitle, title); text(R.id.emptyDetail, detail);
    }
    private void offerDemo() {
        new AlertDialog.Builder(this).setTitle("Khám phá StudyTime").setMessage("Thêm 6 buổi học và 2 lịch kiểm tra minh họa? Bạn có thể sửa hoặc xóa từng mục.")
                .setNegativeButton("Để sau", null).setPositiveButton("Thêm dữ liệu mẫu", (d, w) -> {
                    if (db.insertDemo()) { ReminderScheduler.scheduleAll(this); render(); }
                    else Toast.makeText(this, "Chỉ thêm mẫu khi chưa có dữ liệu", Toast.LENGTH_LONG).show();
                }).show();
    }
}
