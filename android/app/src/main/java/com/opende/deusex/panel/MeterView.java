package com.opende.deusex.panel;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;

import java.util.Locale;

/** A bar like the original's: black behind, its colour going from green to red, the numbers on it. */
@SuppressLint("ViewConstructor")
final class MeterView extends View {
    private final Paint paint = new Paint();
    private final Paint words = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String title;
    private float value;
    private float max = 100;

    /** Without a title the bar fills the whole view. */
    MeterView(Context context, String title) {
        super(context);
        this.title = title;
    }

    void show(float newValue, float newMax) {
        if (newValue != value || newMax != max) {
            value = newValue;
            max = newMax;
            invalidate();
        }
    }

    private void font(String font, int scale) {
        Typeface typeface = Fonts.get(font, this::invalidate);
        words.setTypeface(typeface != null ? typeface : Typeface.DEFAULT);
        words.setTextSize(Fonts.height(font) * Ui.pixels(scale));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float top = 0;
        if (!title.isEmpty()) {
            font(Fonts.HEADERS, 3);
            words.setColor(Ui.HEADER);
            words.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(title, 0, -words.ascent(), words);
            top = words.descent() - words.ascent() + Ui.f(4);
        }
        float line = Ui.pixels(2);
        paint.setColor(Ui.LINE);
        canvas.drawRect(0, top, getWidth(), getHeight(), paint);
        paint.setColor(0xff000000);
        canvas.drawRect(line, top + line, getWidth() - line, getHeight() - line, paint);
        float share = max > 0 ? Math.max(0, Math.min(1, value / max)) : 0;
        paint.setColor(Ui.bar(share));
        canvas.drawRect(line, top + line, line + (getWidth() - 2 * line) * share, getHeight() - line, paint);
        font(Fonts.SMALL, 3);
        words.setColor(0xffffffff);
        words.setTextAlign(Paint.Align.CENTER);
        float baseline = (top + getHeight()) / 2 - (words.ascent() + words.descent()) / 2;
        canvas.drawText(String.format(Locale.US, "%d / %d", Math.round(value), Math.round(max)), getWidth() / 2f, Math.round(baseline), words);
    }
}
