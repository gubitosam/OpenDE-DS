package com.opende.deusex.panel;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

/** Colours, sizes and small view helpers shared by every tab. */
final class Ui {
    static final int BACKGROUND = 0xff0a0d10;
    static final int SURFACE = 0xff151b21;
    static final int SURFACE_HIGH = 0xff222b34;
    static final int LINE = 0xff3a4753;
    static final int TEXT = 0xffe6e9ec;
    static final int TEXT_DIM = 0xff98a4ae;
    static final int ACCENT = 0xffe0b354;
    static final int ENERGY = 0xff4fb3e8;
    static final int GOOD = 0xff58b868;
    static final int WARN = 0xffe0b354;
    static final int BAD = 0xffe0564b;
    static final int GONE = 0xff4a3030;

    /** Sizes are written for the Thor's 1240 x 1080 lower screen and scaled to fit any other. */
    private static float unit = 1;

    private Ui() {
    }

    static void measure(Context context) {
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        int longSide = Math.max(metrics.widthPixels, metrics.heightPixels);
        int shortSide = Math.min(metrics.widthPixels, metrics.heightPixels);
        unit = Math.min(longSide / 1240f, shortSide / 1080f);
    }

    static float f(float size) {
        return size * unit;
    }

    static int px(float size) {
        return Math.round(size * unit);
    }

    static TextView text(Context context, float size, int color) {
        TextView view = new TextView(context);
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, f(size));
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        return view;
    }

    static TextView heading(Context context, String title) {
        TextView view = text(context, 28, ACCENT);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setText(title);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    static TextView button(Context context, String label, Runnable action) {
        TextView view = text(context, 26, TEXT);
        view.setText(label);
        view.setGravity(Gravity.CENTER);
        view.setMinHeight(px(76));
        view.setPadding(px(24), px(8), px(24), px(8));
        view.setBackground(pressable(SURFACE_HIGH, LINE, 10));
        view.setOnClickListener(v -> action.run());
        return view;
    }

    static void enable(View view, boolean enabled) {
        view.setEnabled(enabled);
        view.setAlpha(enabled ? 1 : 0.4f);
    }

    /** A box that lights up under the finger. */
    static Drawable pressable(int fill, int line, float radius) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[] {android.R.attr.state_pressed}, box(LINE, ACCENT, radius));
        states.addState(new int[0], box(fill, line, radius));
        return states;
    }

    static GradientDrawable box(int fill, int line, float radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(f(radius));
        if (line != 0) {
            drawable.setStroke(Math.max(1, px(2)), line);
        }
        return drawable;
    }

    /** Same thresholds everywhere: gone, badly hurt, hurt, fine. */
    static int healthColor(int health, int max) {
        if (health <= 0) {
            return GONE;
        }
        float share = max > 0 ? (float) health / max : 1;
        return share < 0.34f ? BAD : share < 0.67f ? WARN : GOOD;
    }
}
