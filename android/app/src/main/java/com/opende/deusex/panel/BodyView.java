package com.opende.deusex.panel;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

/** A front view of the player: one shape per body part, coloured and labelled with its health. */
final class BodyView extends View {
    private static final int PARTS = 6;
    /** left, top, right, bottom on a 100 x 170 figure, in the order the game sends the parts. */
    private static final float[][] SHAPES = {
        {37, 0, 63, 30},
        {29, 33, 71, 92},
        {8, 35, 26, 95},
        {74, 35, 92, 95},
        {29, 95, 49, 168},
        {51, 95, 71, 168},
    };

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final int[] health = new int[PARTS];
    private final int[] max = new int[PARTS];

    BodyView(Context context) {
        super(context);
        label.setTextAlign(Paint.Align.CENTER);
        label.setTypeface(Typeface.DEFAULT_BOLD);
    }

    void show(JSONArray body) {
        boolean changed = false;
        for (int i = 0; i < PARTS; i++) {
            JSONObject part = body == null ? null : body.optJSONObject(i);
            int newHealth = part == null ? 0 : part.optInt("health");
            int newMax = part == null ? 100 : part.optInt("max", 100);
            changed |= newHealth != health[i] || newMax != max[i];
            health[i] = newHealth;
            max[i] = newMax;
        }
        if (changed) {
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float scale = Math.min(getWidth() / 100f, getHeight() / 170f);
        float left = (getWidth() - 100 * scale) / 2;
        float top = (getHeight() - 170 * scale) / 2;
        label.setTextSize(9.5f * scale);
        for (int i = 0; i < PARTS; i++) {
            float[] shape = SHAPES[i];
            rect.set(left + shape[0] * scale, top + shape[1] * scale, left + shape[2] * scale, top + shape[3] * scale);
            fill.setColor(Ui.healthColor(health[i], max[i]));
            float radius = (i == 0 ? 13 : 6) * scale;
            canvas.drawRoundRect(rect, radius, radius, fill);
            label.setColor(health[i] <= 0 ? Ui.TEXT : 0xff0a0d10);
            float baseline = rect.centerY() - (label.ascent() + label.descent()) / 2;
            canvas.drawText(Integer.toString(health[i]), rect.centerX(), baseline, label);
        }
    }
}
