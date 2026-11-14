package com.studytime.app;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.PopupMenu;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class ExamAdapter extends RecyclerView.Adapter<ExamAdapter.Holder> {
    public interface Actions { void edit(Exam e); void delete(Exam e); }
    private final List<Exam> exams; private final Actions actions;
    public ExamAdapter(List<Exam> exams, Actions actions) { this.exams = exams; this.actions = actions; setHasStableIds(true); }
    static class Holder extends RecyclerView.ViewHolder {
        final TextView title, course, status, when, detail, note; final View more;
        Holder(View v) {
            super(v); title = v.findViewById(R.id.examTitle); course = v.findViewById(R.id.examCourse); status = v.findViewById(R.id.examStatus);
            when = v.findViewById(R.id.examWhen); detail = v.findViewById(R.id.examDetail); note = v.findViewById(R.id.examNote); more = v.findViewById(R.id.moreButton);
        }
    }
    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup p, int type) { return new Holder(LayoutInflater.from(p.getContext()).inflate(R.layout.item_exam, p, false)); }
    @Override public void onBindViewHolder(@NonNull Holder h, int p) {
        Exam e = exams.get(p); long delta = e.atMillis - System.currentTimeMillis();
        boolean past = delta < 0; long days = (long) Math.ceil(delta / (double) TimeUnit.DAYS.toMillis(1));
        String status = past ? "Đã qua" : TimeUtils.sameDay(e.atMillis, System.currentTimeMillis()) ? "Hôm nay" : "Còn " + days + " ngày";
        Ui.pill(h.status, status, past ? 0xFF62708A : 0xFF087C6F, past ? 0xFFEEF0F5 : 0xFFE5F4EF);
        h.title.setText(e.title); h.course.setText(e.course.isEmpty() ? "Kiểm tra / Thi" : e.course);
        h.when.setText(TimeUtils.datetime(e.atMillis));
        android.content.Context context = h.itemView.getContext();
        String room = context.getString(e.room.isEmpty() ? R.string.room_unset : R.string.room_label, e.room);
        h.detail.setText(context.getString(R.string.exam_detail, room, TimeUtils.reminder(e.remindMinutes)));
        h.note.setText(e.note); h.note.setVisibility(e.note.isEmpty() ? View.GONE : View.VISIBLE);
        h.more.setContentDescription("Tùy chọn cho " + e.title);
        h.more.setOnClickListener(v -> {
            PopupMenu menu = new PopupMenu(v.getContext(), v); menu.getMenu().add(0, 1, 0, "Chỉnh sửa"); menu.getMenu().add(0, 2, 1, "Xóa lịch kiểm tra");
            menu.setOnMenuItemClickListener(item -> { if (item.getItemId() == 1) actions.edit(e); else actions.delete(e); return true; }); menu.show();
        }); h.itemView.setOnClickListener(v -> actions.edit(e));
    }
    @Override public int getItemCount() { return exams.size(); }
    @Override public long getItemId(int position) { return exams.get(position).id; }
}
