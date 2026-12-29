package com.opende.deusex.panel;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

/** Belt slots 1 to 9 as places to drop an item on. Slot 0 belongs to the key ring. */
@SuppressLint("ViewConstructor")
final class BeltTargets extends View {
    private static final int COLUMNS = 3;
    private static final int SLOTS = 9;

    private final Paint paint = new Paint();
    private final Paint iconPaint = new Paint();
    private final Paint words = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect source = new Rect();
    private final RectF target = new RectF();
    private JSONArray items;
    private int over = -1;

    BeltTargets(Context context) {
        super(context);
    }

    void show(JSONArray newItems) {
        items = newItems;
        invalidate();
    }

    /** Marks the slot under a point of this view, and returns its number or -1. */
    int hover(float x, float y) {
        int slot = -1;
        if (x >= 0 && y >= 0 && x < COLUMNS * cell() && y < SLOTS / COLUMNS * cell()) {
            slot = (int) (y / cell()) * COLUMNS + (int) (x / cell()) + 1;
        }
        if (slot != over) {
            over = slot;
            invalidate();
        }
        return slot;
    }

    private float cell() {
        return Math.max(1, Math.min((float) getWidth() / COLUMNS, (float) getHeight() * COLUMNS / SLOTS));
    }

    private JSONObject itemIn(int slot) {
        for (int i = 0; items != null && i < items.length(); i++) {
            if (items.optJSONObject(i).optInt("belt", -1) == slot) {
                return items.optJSONObject(i);
            }
        }
        return null;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cell = cell();
        float line = Ui.pixels(2);
        Typeface typeface = Fonts.get(Fonts.SMALL, this::invalidate);
        words.setTypeface(typeface != null ? typeface : Typeface.DEFAULT);
        words.setTextSize(Fonts.height(Fonts.SMALL) * Ui.pixels(2));
        words.setColor(Ui.HEADER);
        for (int slot = 1; slot <= SLOTS; slot++) {
            float left = Math.round((slot - 1) % COLUMNS * cell);
            float top = Math.round((slot - 1) / COLUMNS * cell);
            float right = left + cell - line * 2;
            float bottom = top + cell - line * 2;
            paint.setColor(Ui.mix(0.4f));
            canvas.drawRect(left, top, right, bottom, paint);
            paint.setColor(Ui.mix(0.2f));
            canvas.drawRect(left + line, top + line, right - line, bottom - line, paint);
            if (slot == over) {
                paint.setColor(GridView.DROP_YES);
                canvas.drawRect(left + line, top + line, right - line, bottom - line, paint);
            }
            JSONObject item = itemIn(slot);
            Bitmap icon = item == null ? null : Textures.icon(item.optString("icon"), this);
            if (icon != null) {
                target.set(left + line * 3, top + line * 3, right - line * 3, bottom - line * 3);
                IconView.draw(canvas, icon, item.optInt("iconWidth"), item.optInt("iconHeight"), source, target, iconPaint);
            }
            canvas.drawText(String.valueOf(slot), left + line * 4, top + line * 3 - words.ascent(), words);
        }
    }
}
