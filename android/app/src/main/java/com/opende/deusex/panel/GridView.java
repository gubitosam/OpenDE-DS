package com.opende.deusex.panel;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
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
    private final DetailSheet sheet;
    private final GestureDetector gestures;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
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
        float gap = Ui.f(3);
        float radius = Ui.f(8);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Ui.SURFACE);
        for (int y = 0; y < rows(); y++) {
            for (int x = 0; x < columns(); x++) {
                canvas.drawRoundRect(x * cell + gap, y * cell + gap, (x + 1) * cell - gap, (y + 1) * cell - gap, radius, radius, paint);
            }
        }
        JSONArray items = data.optJSONArray("items");
        for (int i = 0; items != null && i < items.length(); i++) {
            drawItem(canvas, items.optJSONObject(i), cell, gap, radius);
        }
    }

    private void drawItem(Canvas canvas, JSONObject item, float cell, float gap, float radius) {
        float left = item.optInt("x") * cell + gap;
        float top = item.optInt("y") * cell + gap;
        float right = left + item.optInt("width", 1) * cell - 2 * gap;
        float bottom = top + item.optInt("height", 1) * cell - 2 * gap;
        boolean held = item.optBoolean("held") || item.optBoolean("pending");
        boolean down = pressed != null && pressed.optLong("id") == item.optLong("id");
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(down ? Ui.LINE : Ui.SURFACE_HIGH);
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Ui.f(held ? 4 : 2));
        paint.setColor(held ? Ui.ACCENT : Ui.LINE);
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, paint);

        float labelHeight = Ui.f(26);
        float pad = Ui.f(8);
        Bitmap icon = Textures.icon(item.optString("icon"), this);
        if (icon != null) {
            target.set(left + pad, top + labelHeight, right - pad, bottom - labelHeight);
            IconView.draw(canvas, icon, item.optInt("iconWidth"), item.optInt("iconHeight"), source, target, iconPaint);
        }
        text.setTextSize(Ui.f(17));
        text.setColor(Ui.TEXT);
        text.setTextAlign(Paint.Align.CENTER);
        float room = right - left - 2 * pad;
        String label = item.optString("name");
        if (text.measureText(label) > room && !item.optString("shortName").isEmpty()) {
            label = item.optString("shortName");
        }
        CharSequence name = TextUtils.ellipsize(label, text, room, TextUtils.TruncateAt.END);
        canvas.drawText(name.toString(), (left + right) / 2, bottom - pad, text);
        text.setTextSize(Ui.f(20));
        text.setColor(Ui.ACCENT);
        text.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(item.optString("text"), right - pad, top + Ui.f(23), text);
        int belt = item.optInt("belt", -1);
        if (belt >= 0) {
            text.setColor(Ui.TEXT_DIM);
            text.setTextAlign(Paint.Align.LEFT);
            canvas.drawText("[" + belt + "]", left + pad, top + Ui.f(23), text);
        }
    }
}
