package com.studytime.app;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;
import java.util.Arrays;

public final class Ui {
    public static final int[] COLORS = {0xFF6254D9, 0xFF148579, 0xFFCF7330, 0xFF3971BE, 0xFFAD5085};
    public static final int[] SOFT = {0xFFEEEBFF, 0xFFE5F4EF, 0xFFFFF1E3, 0xFFEAF2FF, 0xFFFBEAF3};
    private Ui() { }
    public static int dp(Context c, int value) { return Math.round(c.getResources().getDisplayMetrics().density * value); }
    public static GradientDrawable rounded(Context c, int color, int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(c, radius)); return d;
    }
    public static void pill(TextView v, String text, int color, int background) {
        v.setText(text); v.setTextColor(color); v.setBackground(rounded(v.getContext(), background, 8));
    }
    public static void click(View view, Runnable action) {
        view.setOnClickListener(v -> action.run()); view.setFocusable(true);
    }

    static int[] bindReminderOptions(Spinner spinner, int[] values, String[] labels, int savedMinutes) {
        int selection = 0;
        while (selection < values.length && values[selection] != savedMinutes) {
            selection++;
        }
        if (selection == values.length) {
            values = Arrays.copyOf(values, selection + 1);
            labels = Arrays.copyOf(labels, selection + 1);
            values[selection] = savedMinutes;
            labels[selection] = TimeUtils.reminder(savedMinutes);
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(spinner.getContext(), android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(selection);
        return values;
    }
}
