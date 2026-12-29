package com.opende.deusex.panel;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

import org.json.JSONArray;

import java.util.Arrays;

/** Colours, sizes and small view helpers shared by every tab. */
final class Ui {
    static final int BACKGROUND = 0xff000000;
    static final int GOOD = 0xff00ff00;
    static final int WARN = 0xffffff00;
    static final int BAD = 0xffff3030;
    /** The original's colours for belt text and for augmentations that are on or off. */
    static final int BELT_TEXT = 0xff00aaff;
    static final int AUG_ON = 0xff00ff00;
    static final int AUG_OFF = 0xffffff00;

    // From the colour theme the player chose in the game. These are its default, until a game runs.
    static int WINDOW = 0xfffefefe;
    static int BORDER = 0xffffffff;
    static int BUTTON_FACE = 0xfffefefe;
    static int BUTTON_TEXT = 0xffc8c8c8;
    static int BUTTON_TEXT_LIT = 0xffffffff;
    static int HEADER = 0xffffffff;
    static int TEXT = 0xffc8c8c8;
    static int TEXT_DIM = 0xff8c8c8c;
    static int LINE = 0xff969696;
    private static String theme = "";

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

    /** Screen pixels for one pixel of the original's art, given for the Thor's lower screen. */
    static int pixels(int scale) {
        return Math.max(1, Math.round(scale * unit));
    }

    /**
     * Takes over the colours of the game's HUD theme, in the order of its ColorThemeHUD classes. True if they
     * are new. Views keep the colours they were made with, so all of them have to be made again.
     */
    static boolean setTheme(JSONArray colors) {
        if (colors == null || colors.length() < 9 || colors.toString().equals(theme)) {
            return false;
        }
        boolean first = theme.isEmpty();
        theme = colors.toString();
        int[] before = {WINDOW, BORDER, BUTTON_FACE, BUTTON_TEXT, BUTTON_TEXT_LIT, HEADER, TEXT};
        WINDOW = brighter(colors.optInt(0));
        BORDER = 0xff000000 | colors.optInt(1);
        BUTTON_FACE = brighter(colors.optInt(3));
        BUTTON_TEXT = 0xff000000 | colors.optInt(4);
        BUTTON_TEXT_LIT = 0xff000000 | colors.optInt(5);
        HEADER = 0xff000000 | colors.optInt(7);
        TEXT = 0xff000000 | colors.optInt(8);
        TEXT_DIM = times(TEXT, 0.7f);
        LINE = times(WINDOW, 0.59f);
        int[] after = {WINDOW, BORDER, BUTTON_FACE, BUTTON_TEXT, BUTTON_TEXT_LIT, HEADER, TEXT};
        return !first || !Arrays.equals(before, after);
    }

    /** The original draws its windows at half strength over the lit game. Here black is behind them. */
    private static int brighter(int color) {
        return times(color, 2);
    }

    /** A shade of the window colour of the theme. */
    static int mix(float strength) {
        return times(WINDOW, strength);
    }

    private static int times(int color, float factor) {
        int red = Math.min(255, Math.round((color >> 16 & 255) * factor));
        int green = Math.min(255, Math.round((color >> 8 & 255) * factor));
        int blue = Math.min(255, Math.round((color & 255) * factor));
        return 0xff000000 | red << 16 | green << 8 | blue;
    }

    /** Running text at size 3. Size 2 is for labels. */
    static GameText text(Context context, int scale, int color) {
        GameText view = new GameText(context, Fonts.SMALL, scale);
        view.setTextColor(color);
        return view;
    }

    static GameText heading(Context context, String title) {
        GameText view = new GameText(context, Fonts.HEADERS, 3);
        view.setTextColor(HEADER);
        view.setText(title);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    static GameText button(Context context, String label, Runnable action) {
        GameText view = new GameText(context, Fonts.HEADERS, 3);
        view.setText(label);
        view.setGravity(Gravity.CENTER);
        view.setMinHeight(px(81));
        view.setPadding(px(18), px(8), px(24), px(8));
        light(view, false);
        view.setOnClickListener(v -> action.run());
        return view;
    }

    /** Marks a button as the selected one, or not. */
    static void light(TextView button, boolean lit) {
        button.setBackground(new Frame(Frame.Kind.BUTTON, lit));
        button.setTextColor(lit ? BUTTON_TEXT_LIT : BUTTON_TEXT);
    }

    static void enable(View view, boolean enabled) {
        view.setEnabled(enabled);
        view.setAlpha(enabled ? 1 : 0.4f);
    }

    static Drawable frame(Frame.Kind kind) {
        return new Frame(kind, false);
    }

    /** A plain outline, for what the original has no picture for. */
    static GradientDrawable outline(int line) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(0xff000000);
        drawable.setStroke(pixels(2), line);
        return drawable;
    }

    /** GetColorScaled() of the original: green above 80%, yellow at 40%, red below 10%. */
    static int scaled(float share) {
        int red = Math.round(255 * Math.max(0, Math.min(1, (0.8f - share) / 0.4f)));
        int green = Math.round(255 * Math.max(0, Math.min(1, (share - 0.1f) / 0.3f)));
        return 0xff000000 | red << 16 | green << 8;
    }

    /** The same at the strength of the original's bars, so that white text stays readable on it. */
    static int bar(float share) {
        return times(scaled(share), 0.6f);
    }
}
