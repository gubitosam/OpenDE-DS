package com.opende.deusex.panel;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.GestureDetector;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

/** The inventory grid. Items cover as many cells as they do in the original. */
@SuppressLint("ViewConstructor")
final class GridView extends View {
    /** The original's window colour, its lines, and the same under an item and under the one in hand. */
    private final int fill = Ui.mix(0.2f);
    private final int lines = Ui.mix(0.4f);
    private final int fillItem = Ui.mix(0.26f);
    private final int fillHeld = Ui.mix(0.42f);

    private final DetailSheet sheet;
    private final GestureDetector gestures;
    private final Paint paint = new Paint();
    private final Paint iconPaint = new Paint();
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Rect source = new Rect();
    private final RectF target = new RectF();
    private JSONObject data = new JSONObject();
    private JSONObject pressed;

    GridView(Context context, DetailSheet sheet) {
        super(context);
        this.sheet = sheet;
        gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent event) {
                pressed = itemAt(event.getX(), event.getY());
                invalidate();
                return pressed != null;
            }

            @Override
            public boolean onSingleTapUp(MotionEvent event) {
                JSONObject item = itemAt(event.getX(), event.getY());
                if (item != null) {
                    tap(item);
                }
                return true;
            }

            @Override
            public void onLongPress(MotionEvent event) {
                JSONObject item = itemAt(event.getX(), event.getY());
                if (item != null) {
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    sheet.openItem(item);
                }
            }
        });
    }

    void show(JSONObject newData) {
        data = newData;
        invalidate();
    }

    private void tap(JSONObject item) {
        if (item.optBoolean("canEquip")) {
            PanelBridge.send("equip " + item.optLong("id"));
        } else if (item.optBoolean("canUse")) {
            PanelBridge.send("use " + item.optLong("id"));
        } else {
            sheet.openItem(item);
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        boolean handled = gestures.onTouchEvent(event);
        if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
            pressed = null;
            invalidate();
        }
        return handled;
    }

    private int columns() {
        return Math.max(1, data.optInt("columns", 5));
    }

    private int rows() {
        return Math.max(1, data.optInt("rows", 6));
    }

    private float cell() {
        return Math.min((float) getWidth() / columns(), (float) getHeight() / rows());
    }

    private JSONObject itemAt(float touchX, float touchY) {
        JSONArray items = data.optJSONArray("items");
        float cell = cell();
        for (int i = 0; items != null && i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            float x = touchX / cell - item.optInt("x");
            float y = touchY / cell - item.optInt("y");
            if (x >= 0 && y >= 0 && x < item.optInt("width", 1) && y < item.optInt("height", 1)) {
                return item;
            }
        }
        return null;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cell = cell();
        float width = columns() * cell;
        float height = rows() * cell;
        paint.setColor(fill);
        canvas.drawRect(0, 0, width, height, paint);
        paint.setColor(lines);
        float line = Ui.pixels(2);
        for (int x = 0; x <= columns(); x++) {
            float at = Math.min(Math.round(x * cell), width - line);
            canvas.drawRect(at, 0, at + line, height, paint);
        }
        for (int y = 0; y <= rows(); y++) {
            float at = Math.min(Math.round(y * cell), height - line);
            canvas.drawRect(0, at, width, at + line, paint);
        }
        JSONArray items = data.optJSONArray("items");
        for (int i = 0; items != null && i < items.length(); i++) {
            drawItem(canvas, items.optJSONObject(i), cell, line);
        }
    }

    private void drawItem(Canvas canvas, JSONObject item, float cell, float line) {
        float left = Math.round(item.optInt("x") * cell) + line;
        float top = Math.round(item.optInt("y") * cell) + line;
        float right = Math.round((item.optInt("x") + item.optInt("width", 1)) * cell);
        float bottom = Math.round((item.optInt("y") + item.optInt("height", 1)) * cell);
        boolean held = item.optBoolean("held") || item.optBoolean("pending");
        boolean down = pressed != null && pressed.optLong("id") == item.optLong("id");
        paint.setColor(down || held ? fillHeld : fillItem);
        canvas.drawRect(left, top, right, bottom, paint);
        if (held) {
            paint.setColor(0xffffffff);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(line);
            canvas.drawRect(left + line / 2, top + line / 2, right - line / 2, bottom - line / 2, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        float pad = Ui.f(7);
        float labelHeight = Ui.f(24);
        Bitmap icon = Textures.icon(item.optString("icon"), this);
        if (icon != null) {
            target.set(left + pad, top + pad, right - pad, bottom - labelHeight);
            IconView.draw(canvas, icon, item.optInt("iconWidth"), item.optInt("iconHeight"), source, target, iconPaint);
        }
        Typeface typeface = Fonts.get(Fonts.SMALL, this::invalidate);
        text.setTypeface(typeface != null ? typeface : Typeface.DEFAULT);
        text.setTextSize(Fonts.height(Fonts.SMALL) * Ui.pixels(2));
        text.setTextAlign(Paint.Align.CENTER);
        float room = right - left - pad;
        String label = item.optString("name");
        if (text.measureText(label) > room && !item.optString("shortName").isEmpty()) {
            label = item.optString("shortName");
        }
        CharSequence name = TextUtils.ellipsize(label, text, room, TextUtils.TruncateAt.END);
        float middle = Math.round((left + right) / 2);
        word(canvas, name.toString(), middle, bottom - pad, Ui.TEXT);
        text.setTextAlign(Paint.Align.LEFT);
        word(canvas, item.optString("text"), left + pad, top + pad - text.ascent(), Ui.HEADER);
        int belt = item.optInt("belt", -1);
        if (belt >= 0) {
            text.setTextAlign(Paint.Align.RIGHT);
            word(canvas, String.valueOf(belt), right - pad, top + pad - text.ascent(), Ui.HEADER);
        }
    }

    /** With a shadow, as in the original, because the words lie on the pictures. */
    private void word(Canvas canvas, String words, float x, float baseline, int color) {
        float shadow = Ui.pixels(2);
        text.setColor(0xff000000);
        canvas.drawText(words, x + shadow, Math.round(baseline) + shadow, text);
        text.setColor(color);
        canvas.drawText(words, x, Math.round(baseline), text);
    }
}
