package com.opende.deusex.panel;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The body from the original's augmentation screen, with hurt parts coloured by how badly. The picture
 * faces the player, so the right arm is on the left. Its right shin is missing, because the original
 * covers that corner. Here the box with the right leg's health does.
 */
@SuppressLint("ViewConstructor")
final class BodyView extends View {
    static final int PARTS = 6;
    static final int WIDTH = 174;
    static final int HEIGHT = 359;
    /** Outlines in the picture's pixels, in the order the game sends the parts. */
    private static final float[][] REGIONS = {
        {66, 12, 110, 12, 110, 60, 66, 60},
        {66, 60, 110, 60, 118, 72, 120, 116, 113, 140, 118, 165, 123, 184, 88, 190, 53, 184, 60, 160, 64, 140, 58, 116, 58, 72},
        {66, 60, 58, 72, 58, 116, 40, 152, 25, 175, 25, 212, 0, 212, 0, 150, 34, 96, 44, 72},
        {110, 60, 118, 72, 120, 116, 136, 152, 151, 175, 151, 212, 174, 212, 174, 150, 142, 96, 132, 72},
        {53, 184, 88, 190, 88, 359, 40, 359, 40, 184},
        {123, 184, 88, 190, 88, 359, 145, 359, 145, 184},
    };
    /** Middles of the numbers. The one for the right leg hides where the picture ends. */
    private static final float[][] LABELS = {{134, 36}, {89, 134}, {27, 152}, {149, 152}, {66, 296}, {113, 296}};

    private final Paint paint = new Paint();
    private final Paint tint = new Paint();
    private final Paint words = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path[] regions = new Path[PARTS];
    private final Rect source = new Rect(0, 0, WIDTH, HEIGHT);
    private final RectF target = new RectF(0, 0, WIDTH, HEIGHT);
    private final int[] health = new int[PARTS];
    private final int[] max = new int[PARTS];
    private final boolean numbers;

    BodyView(Context context, boolean numbers) {
        super(context);
        this.numbers = numbers;
        words.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < PARTS; i++) {
            max[i] = 100;
            health[i] = 100;
            Path path = new Path();
            path.moveTo(REGIONS[i][0], REGIONS[i][1]);
            for (int p = 2; p < REGIONS[i].length; p += 2) {
                path.lineTo(REGIONS[i][p], REGIONS[i][p + 1]);
            }
            path.close();
            regions[i] = path;
        }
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

    private float share(int part) {
        return max[part] > 0 ? (float) health[part] / max[part] : 1;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float scale = Math.min((float) getWidth() / WIDTH, (float) getHeight() / HEIGHT);
        float left = (getWidth() - WIDTH * scale) / 2;
        float top = (getHeight() - HEIGHT * scale) / 2;
        Bitmap picture = Art.body(this);
        canvas.save();
        canvas.translate(left, top);
        canvas.scale(scale, scale);
        if (picture != null) {
            canvas.drawBitmap(picture, source, target, paint);
            for (int i = 0; i < PARTS; i++) {
                float share = share(i);
                if (share >= 1) {
                    continue;
                }
                // Stronger the worse it is. A lost limb goes nearly dark.
                // From yellow on, because green over a wound would look like good news.
                int strength = share <= 0 ? 210 : Math.round(50 + 130 * (1 - share));
                int color = share <= 0 ? 0x600000 : Ui.scaled(share / 2) & 0xffffff;
                tint.setColorFilter(new PorterDuffColorFilter(strength << 24 | color, PorterDuff.Mode.SRC_ATOP));
                canvas.save();
                canvas.clipPath(regions[i]);
                canvas.drawBitmap(picture, source, target, tint);
                canvas.restore();
            }
        }
        canvas.restore();
        if (numbers) {
            drawNumbers(canvas, left, top, scale);
        }
    }

    private void drawNumbers(Canvas canvas, float left, float top, float scale) {
        Typeface typeface = Fonts.get(Fonts.HEADERS, this::invalidate);
        words.setTypeface(typeface != null ? typeface : Typeface.DEFAULT);
        words.setTextSize(Fonts.height(Fonts.HEADERS) * Ui.pixels(3));
        float line = Ui.pixels(2);
        for (int i = 0; i < PARTS; i++) {
            float x = Math.round(left + LABELS[i][0] * scale);
            float y = Math.round(top + LABELS[i][1] * scale);
            float halfWidth = Ui.f(44);
            float halfHeight = Ui.f(21);
            paint.setColor(Ui.LINE);
            canvas.drawRect(x - halfWidth, y - halfHeight, x + halfWidth, y + halfHeight, paint);
            paint.setColor(0xff000000);
            canvas.drawRect(x - halfWidth + line, y - halfHeight + line, x + halfWidth - line, y + halfHeight - line, paint);
            words.setColor(health[i] <= 0 ? Ui.BAD : Ui.scaled(share(i)));
            canvas.drawText(Integer.toString(health[i]), x, Math.round(y - (words.ascent() + words.descent()) / 2), words);
        }
    }
}
