package com.opende.deusex.panel;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;

import java.util.Locale;

/** A labelled horizontal bar. */
final class MeterView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String title;
    private int color;
    private float value;
    private float max = 100;

    MeterView(Context context, String title, int color) {
        super(context);
        this.title = title;
        this.color = color;
        paint.setTypeface(Typeface.DEFAULT_BOLD);
    }

    void setColor(int newColor) {
        if (color != newColor) {
            color = newColor;
            invalidate();
        }
    }

    void show(float newValue, float newMax) {
        if (newValue != value || newMax != max) {
            value = newValue;
            max = newMax;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float textSize = Ui.f(28);
        paint.setTextSize(textSize);
        paint.setColor(Ui.ACCENT);
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(title, 0, textSize, paint);
        paint.setColor(Ui.TEXT);
        paint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(String.format(Locale.US, "%d / %d", Math.round(value), Math.round(max)), getWidth(), textSize, paint);
        float top = textSize + Ui.f(14);
        float radius = Ui.f(8);
        paint.setColor(Ui.SURFACE_HIGH);
        canvas.drawRoundRect(0, top, getWidth(), getHeight(), radius, radius, paint);
        float share = max > 0 ? Math.max(0, Math.min(1, value / max)) : 0;
        if (share > 0) {
            paint.setColor(color);
            canvas.drawRoundRect(0, top, Math.max(2 * radius, getWidth() * share), getHeight(), radius, radius, paint);
        }
    }
}
