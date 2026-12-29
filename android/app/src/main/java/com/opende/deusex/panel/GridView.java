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
import android.view.ViewConfiguration;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The inventory grid. Items cover as many cells as they do in the original. A tap acts, holding
 * opens the details, and a finger that moves takes the item with it, even after holding.
 */
@SuppressLint("ViewConstructor")
final class GridView extends View {
    /** What a dragged item hears about, and draws over, outside the grid. */
    interface DragListener {
        /** Called for every step of a drag, with null when it ended. */
        void onDrag(ItemDrag drag);

        /** The belt slot under a point of the grid's own coordinates, or -1. */
        int beltSlotAt(float x, float y);
    }

    /** Under an item where it can and cannot be dropped, like the original's green and red. */
    static final int DROP_YES = 0x8000a000;
    static final int DROP_NO = 0x80b00000;
    /** How long a dropped item waits at its new place for the game to agree. */
    private static final long SETTLE_MS = 700;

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
    private final DragListener listener;
    private final float slop;
    private float downX;
    private float downY;
    private boolean longPressed;
    private ItemDrag drag;
    /** The last drop, until the game has answered. */
    private ItemDrag settling;
    private final Runnable settled = () -> {
        settling = null;
        invalidate();
    };

    GridView(Context context, DetailSheet sheet, DragListener listener) {
        super(context);
        this.sheet = sheet;
        this.listener = listener;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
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
                    longPressed = true;
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    sheet.openItem(item);
                }
            }
        });
    }

    void show(JSONObject newData) {
        data = newData;
        if (settling != null) {
            JSONObject item = find(settling.id);
            if (item == null || item.optInt("x") == settling.column && item.optInt("y") == settling.row) {
                removeCallbacks(settled);
                settling = null;
            }
        }
        if (drag != null) {
            drag.item = find(drag.id);
            if (drag.item == null) {
                endDrag();
            }
        }
        invalidate();
    }

    private JSONObject find(long id) {
        JSONArray items = data.optJSONArray("items");
        for (int i = 0; items != null && i < items.length(); i++) {
            if (items.optJSONObject(i).optLong("id") == id) {
                return items.optJSONObject(i);
            }
        }
        return null;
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
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            endDrag();
            downX = event.getX();
            downY = event.getY();
            longPressed = false;
        }
        if (drag == null) {
            if (action == MotionEvent.ACTION_MOVE && pressed != null && startsDrag(event)) {
                startDrag();
            } else {
                boolean handled = gestures.onTouchEvent(event);
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    pressed = null;
                    invalidate();
                }
                return handled;
            }
        }
        // Only the first finger carries the item. If it lifts before the others, nothing moves.
        if (action == MotionEvent.ACTION_MOVE) {
            dragTo(event.getX(0), event.getY(0));
        } else if (action == MotionEvent.ACTION_UP) {
            dragTo(event.getX(), event.getY());
            drop(event.getX(), event.getY());
        } else if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_POINTER_UP && event.getActionIndex() == 0) {
            endDrag();
        }
        return true;
    }

    /** After the details have opened it takes a clear pull, so that a resting finger does not close them. */
    private boolean startsDrag(MotionEvent event) {
        double distance = Math.hypot(event.getX() - downX, event.getY() - downY);
        return event.getPointerCount() == 1 && distance > (longPressed ? cell() / 2 : slop);
    }

    private void startDrag() {
        MotionEvent cancel = MotionEvent.obtain(0, 0, MotionEvent.ACTION_CANCEL, 0, 0, 0);
        gestures.onTouchEvent(cancel);
        cancel.recycle();
        if (longPressed) {
            sheet.close();
        }
        removeCallbacks(settled);
        settling = null;
        // The list may have been replaced since the finger came down.
        JSONObject item = find(pressed.optLong("id"));
        pressed = null;
        if (item != null) {
            drag = new ItemDrag(item, downX / cell(), downY / cell());
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        }
    }

    private void dragTo(float x, float y) {
        if (drag != null) {
            drag.moveTo(x / cell(), y / cell(), data);
            invalidate();
            listener.onDrag(drag);
            drag.overBelt = drag.item.optBoolean("canDrop") && listener.beltSlotAt(x, y) > 0;
        }
    }

    private void drop(float x, float y) {
        if (drag == null) {
            return;
        }
        ItemDrag dropped = drag;
        int slot = dropped.item.optBoolean("canDrop") ? listener.beltSlotAt(x, y) : -1;
        if (slot > 0) {
            PanelBridge.send("assign " + dropped.id + " " + slot);
        } else if (dropped.fits && dropped.moved()) {
            PanelBridge.send("move " + dropped.id + " " + dropped.column + " " + dropped.row);
            settling = dropped;
            postDelayed(settled, SETTLE_MS);
        }
        endDrag();
    }

    private void endDrag() {
        pressed = null;
        if (drag != null) {
            drag = null;
            listener.onDrag(null);
        }
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(settled);
        settling = null;
        endDrag();
    }

    /** The item under the finger. It leaves the grid, so whoever holds the grid draws it. */
    void drawDragged(Canvas canvas) {
        if (drag != null) {
            float cell = cell();
            canvas.save();
            canvas.translate(Math.round(drag.left * cell), Math.round(drag.top * cell));
            int fill = drag.overBelt || drag.fits ? DROP_YES : drag.overGrid ? DROP_NO : 0;
            drawItem(canvas, drag.item, 0, 0, cell, Ui.pixels(2), fill);
            canvas.restore();
        }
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
            JSONObject item = items.optJSONObject(i);
            if (drag != null && drag.id == item.optLong("id")) {
                continue;
            }
            boolean moved = settling != null && settling.id == item.optLong("id");
            drawItem(canvas, item, moved ? settling.column : item.optInt("x"), moved ? settling.row : item.optInt("y"), cell, line, isLit(item) ? fillHeld : fillItem);
        }
        if (drag != null && drag.overGrid) {
            paint.setColor(drag.fits ? DROP_YES : DROP_NO);
            canvas.drawRect(Math.round(drag.column * cell) + line, Math.round(drag.row * cell) + line,
                Math.round((drag.column + ItemDrag.width(drag.item)) * cell), Math.round((drag.row + ItemDrag.height(drag.item)) * cell), paint);
        }
    }

    private static boolean isHeld(JSONObject item) {
        return item.optBoolean("held") || item.optBoolean("pending");
    }

    private boolean isLit(JSONObject item) {
        return isHeld(item) || pressed != null && pressed.optLong("id") == item.optLong("id");
    }

    private void drawItem(Canvas canvas, JSONObject item, int x, int y, float cell, float line, int fill) {
        float left = Math.round(x * cell) + line;
        float top = Math.round(y * cell) + line;
        float right = Math.round((x + ItemDrag.width(item)) * cell);
        float bottom = Math.round((y + ItemDrag.height(item)) * cell);
        boolean held = isHeld(item);
        paint.setColor(fill);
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
