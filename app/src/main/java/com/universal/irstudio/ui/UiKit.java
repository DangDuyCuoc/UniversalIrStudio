package com.universal.irstudio.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Tiện ích tạo giao diện tối hiện đại, gọn nhẹ, không phụ thuộc thư viện ngoài.
 */
public final class UiKit {
    private UiKit() {}

    public static int dp(Context ctx, int dp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, ctx.getResources().getDisplayMetrics()));
    }

    public static GradientDrawable roundedRect(int fillColor, int strokeColor, int strokePx, int radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fillColor);
        d.setCornerRadius(radiusPx);
        if (strokePx > 0) d.setStroke(strokePx, strokeColor);
        return d;
    }

    public static StateListDrawable pressableRect(int normal, int pressed, int stroke, int strokePx, int radiusPx) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, roundedRect(pressed, stroke, strokePx, radiusPx));
        s.addState(new int[]{}, roundedRect(normal, stroke, strokePx, radiusPx));
        return s;
    }

    public static GradientDrawable ovalShape(int fillColor, int strokeColor, int strokePx) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(fillColor);
        if (strokePx > 0) d.setStroke(strokePx, strokeColor);
        return d;
    }

    public static StateListDrawable pressableOval(int normal, int pressed, int stroke, int strokePx) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, ovalShape(pressed, stroke, strokePx));
        s.addState(new int[]{}, ovalShape(normal, stroke, strokePx));
        return s;
    }

    public static LinearLayout createCard(Context ctx) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10));
        card.setBackground(roundedRect(Color.parseColor("#161B24"), Color.parseColor("#2A3342"), dp(ctx, 1), dp(ctx, 12)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, 10);
        card.setLayoutParams(lp);
        return card;
    }

    public static TextView cardTitle(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(Color.parseColor("#60A5FA"));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(0, 0, 0, dp(ctx, 8));
        return tv;
    }

    public static Button actionButton(Context ctx, String text, String bgHex, View.OnClickListener listener) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setMinHeight(0);
        b.setMinimumHeight(dp(ctx, 38));
        b.setPadding(dp(ctx, 8), dp(ctx, 4), dp(ctx, 8), dp(ctx, 4));
        b.setBackground(pressableRect(Color.parseColor(bgHex), Color.parseColor("#334155"),
                Color.parseColor("#64748B"), dp(ctx, 1), dp(ctx, 8)));
        if (listener != null) b.setOnClickListener(listener);
        return b;
    }

    public static EditText textInput(Context ctx, String hint, String initial) {
        EditText et = new EditText(ctx);
        et.setHint(hint);
        if (initial != null) et.setText(initial);
        et.setInputType(InputType.TYPE_CLASS_TEXT);
        et.setTextColor(Color.WHITE);
        et.setHintTextColor(Color.parseColor("#64748B"));
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        et.setPadding(dp(ctx, 8), dp(ctx, 6), dp(ctx, 8), dp(ctx, 6));
        et.setBackground(roundedRect(Color.parseColor("#0E1218"), Color.parseColor("#334155"), dp(ctx, 1), dp(ctx, 6)));
        return et;
    }

    public static LinearLayout labeledField(Context ctx, String label, View field) {
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextColor(Color.parseColor("#94A3B8"));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        tv.setPadding(0, 0, 0, dp(ctx, 2));
        col.addView(tv);
        col.addView(field);
        return col;
    }

    public static LinearLayout newRow(Context ctx) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, 6);
        row.setLayoutParams(lp);
        return row;
    }

    public static LinearLayout.LayoutParams weightLp(Context ctx, float w, int marginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, w);
        int m = dp(ctx, marginDp);
        lp.setMargins(m, 0, m, 0);
        return lp;
    }

    public static TextView monoText(Context ctx) {
        TextView tv = new TextView(ctx);
        tv.setTextColor(Color.parseColor("#E2E8F0"));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextIsSelectable(true);
        return tv;
    }

    public static ArrayAdapter<String> spinnerAdapter(Context ctx, String[] items) {
        ArrayAdapter<String> ad = new ArrayAdapter<>(ctx, android.R.layout.simple_spinner_item, items);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return ad;
    }
}
