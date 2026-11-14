package com.studytime.app;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.PopupMenu;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;

final class InboxAdapter extends RecyclerView.Adapter<InboxAdapter.Holder> {
    static final class Row {
        final long id;
        final String title;
        final String body;
        final String time;
        final String status;
        final Runnable open;
        final Runnable markRead;
        final Runnable delete;
        final boolean editable;

        Row(long id, String title, String body, String time, String status,
            Runnable open, Runnable markRead, Runnable delete, boolean editable) {
            this.id = id;
            this.title = title;
            this.body = body;
            this.time = time;
            this.status = status;
            this.open = open;
            this.markRead = markRead;
            this.delete = delete;
            this.editable = editable;
        }
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView body;
        final TextView time;
        final TextView status;
        final View menu;

        Holder(View view) {
            super(view);
            title = view.findViewById(R.id.inboxRowTitle);
            body = view.findViewById(R.id.inboxRowBody);
            time = view.findViewById(R.id.inboxRowTime);
            status = view.findViewById(R.id.inboxRowStatus);
            menu = view.findViewById(R.id.inboxRowMenu);
        }
    }

    private final List<Row> rows;

    InboxAdapter(List<Row> rows) {
        this.rows = rows;
        setHasStableIds(true);
    }

    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_inbox, parent, false));
    }

    @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
        Row row = rows.get(position);
        holder.title.setText(row.title);
        holder.body.setText(row.body);
        holder.body.setVisibility(row.body.isEmpty() ? View.GONE : View.VISIBLE);
        holder.time.setText(row.time);
        holder.status.setText(row.status);
        holder.status.setVisibility(row.status.isEmpty() ? View.GONE : View.VISIBLE);
        holder.itemView.setOnClickListener(view -> row.open.run());
        holder.menu.setContentDescription(holder.menu.getContext().getString(R.string.inbox_row_menu, row.title));
        holder.menu.setOnClickListener(view -> {
            PopupMenu menu = new PopupMenu(view.getContext(), view);
            if (row.editable) menu.getMenu().add(0, 1, 0, R.string.action_edit);
            if (row.markRead != null) menu.getMenu().add(0, 2, 1, R.string.inbox_mark_read);
            menu.getMenu().add(0, 3, 2, R.string.action_delete);
            menu.setOnMenuItemClickListener(item -> {
                if (item.getItemId() == 1) row.open.run();
                else if (item.getItemId() == 2) row.markRead.run();
                else row.delete.run();
                return true;
            });
            menu.show();
        });
    }

    @Override public int getItemCount() {
        return rows.size();
    }

    @Override public long getItemId(int position) {
        return rows.get(position).id;
    }
}
