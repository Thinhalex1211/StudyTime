package com.studytime.app;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.PopupMenu;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.Calendar;
import java.util.List;

public class CourseAdapter extends RecyclerView.Adapter<CourseAdapter.Holder> {
    public interface Actions { void edit(Course c); void duplicate(Course c); void delete(Course c); }
    private final List<Course> courses;
    private final Actions actions;
    private final Calendar weekStart;
    private final boolean showDates;

    public CourseAdapter(List<Course> courses, Calendar weekStart, boolean showDates, Actions actions) {
        this.courses = courses;
        this.actions = actions;
        this.weekStart = weekStart == null ? null : (Calendar) weekStart.clone();
        this.showDates = showDates;
        setHasStableIds(true);
    }
    static class Holder extends RecyclerView.ViewHolder {
        final TextView title, meta, start, end, detail, badge, note; final View color, more;
        Holder(View v) {
            super(v); title = v.findViewById(R.id.courseTitle); meta = v.findViewById(R.id.courseMeta);
            start = v.findViewById(R.id.courseStart); end = v.findViewById(R.id.courseEnd); detail = v.findViewById(R.id.courseDetail);
            badge = v.findViewById(R.id.courseBadge); color = v.findViewById(R.id.colorBar); more = v.findViewById(R.id.moreButton); note = v.findViewById(R.id.courseNote);
        }
    }
    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup p, int type) { return new Holder(LayoutInflater.from(p.getContext()).inflate(R.layout.item_course, p, false)); }
    @Override public void onBindViewHolder(@NonNull Holder h, int p) {
        Course c = courses.get(p); int color = Math.floorMod(c.color, Ui.COLORS.length);
        h.title.setText(c.title); h.start.setText(TimeUtils.clock(c.startMinutes)); h.end.setText(TimeUtils.clock(c.endMinutes));
        h.start.setTextColor(Ui.COLORS[color]); h.color.setBackgroundColor(Ui.COLORS[color]);
        String badge = c.code.isEmpty() ? TimeUtils.dayName(c.day) : c.code;
        if (weekStart == null) {
            badge = TimeUtils.SHORT_DAYS[c.day - 1] + (c.code.isEmpty() ? "" : " · " + c.code);
        } else {
            long date = ScheduleMath.atDay(weekStart, c.day, 0);
            if (showDates) {
                badge = TimeUtils.dayName(c.day) + " · " + TimeUtils.smallDate(date);
            } else if (TimeUtils.sameDay(date, System.currentTimeMillis())) {
                Calendar n = Calendar.getInstance();
                int minute = n.get(Calendar.HOUR_OF_DAY) * 60 + n.get(Calendar.MINUTE);
                badge = minute >= c.endMinutes ? "Đã kết thúc" : minute >= c.startMinutes ? "Đang học" : "Sắp diễn ra";
            }
        }
        Ui.pill(h.badge, badge, Ui.COLORS[color], Ui.SOFT[color]);
        android.content.Context context = h.itemView.getContext();
        String room = context.getString(c.room.isEmpty() ? R.string.room_unset : R.string.room_label, c.room);
        String teacher = c.teacher.isEmpty() ? "" : context.getString(R.string.teacher_label, c.teacher);
        h.meta.setText(context.getString(R.string.course_meta, room, teacher));
        h.detail.setText(TimeUtils.reminder(c.remindMinutes)); h.note.setText(c.note); h.note.setVisibility(c.note.isEmpty() ? View.GONE : View.VISIBLE);
        h.more.setContentDescription("Tùy chọn cho " + c.title);
        h.more.setOnClickListener(v -> {
            PopupMenu menu = new PopupMenu(v.getContext(), v);
            menu.getMenu().add(0, 1, 0, "Chỉnh sửa"); menu.getMenu().add(0, 2, 1, "Thêm buổi tương tự"); menu.getMenu().add(0, 3, 2, "Xóa buổi học");
            menu.setOnMenuItemClickListener(item -> {
                if (item.getItemId() == 1) actions.edit(c); else if (item.getItemId() == 2) actions.duplicate(c); else actions.delete(c); return true;
            }); menu.show();
        }); h.itemView.setOnClickListener(v -> actions.edit(c));
    }
    @Override public int getItemCount() { return courses.size(); }
    @Override public long getItemId(int position) { return courses.get(position).id; }
}
