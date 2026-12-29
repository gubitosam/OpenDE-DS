package com.opende.deusex.panel;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

/** The original's item belt, large enough for fingers: slots 1 to 9, then 0. */
final class BeltView extends View {
    /** Sizes and places from HUDObjectBelt and HUDObjectSlot. */
    private static final int WIDTH = 541;
    private static final int HEIGHT = 69;
    private static final int SLOTS_X = 10;
    private static final int SLOTS_Y = 6;
    private static final int SLOT_WIDTH = 51;
    private static final int SLOT_HEIGHT = 54;
    private static final int SLOTS = 10;

    private final Paint window = Art.tint(Ui.WINDOW);
    private final Paint light = Art.tint(Ui.BORDER);
    private final Paint paint = new Paint();
    private final Paint words = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect source = new Rect();
    private final RectF target = new RectF();
    private JSONArray belt = new JSONArray();
    private String shown = "";
    private int pressed = -1;

    BeltView(Context context) {
        super(context);
    }

    void show(JSONArray newBelt) {
        String state = String.valueOf(newBelt);
        if (!state.equals(shown)) {
            shown = state;
            belt = newBelt == null ? new JSONArray() : newBelt;
            invalidate();
        }
    }

    private float scale() {
        return Math.min((float) getWidth() / WIDTH, (float) getHeight() / HEIGHT);
    }

    private float left() {
        return (getWidth() - WIDTH * scale()) / 2;
    }

    /** The position under the finger, counted from the left, or -1. */
    private int slotAt(MotionEvent event) {
        float x = (event.getX() - left()) / scale() - SLOTS_X;
        int slot = (int) Math.floor(x / SLOT_WIDTH);
        return x >= 0 && slot < SLOTS && belt.optJSONObject((slot + 1) % SLOTS) != null ? slot : -1;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pressed = slotAt(event);
                break;
            case MotionEvent.ACTION_MOVE:
                if (pressed != slotAt(event)) {
                    pressed = -1;
                }
                break;
            case MotionEvent.ACTION_UP:
                if (pressed >= 0) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    PanelBridge.send("belt " + (pressed + 1) % SLOTS);
                }
                pressed = -1;
                break;
            default:
                pressed = -1;
                break;
        }
        invalidate();
        return true;
    }

    private void picture(Canvas canvas, Bitmap bitmap, int width, int height, float x, float y, Paint with) {
        if (bitmap != null) {
            source.set(0, 0, width, height);
            target.set(x, y, x + width, y + height);
            canvas.drawBitmap(bitmap, source, target, with);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float scale = scale();
        canvas.save();
        canvas.translate(left(), (getHeight() - HEIGHT * scale) / 2);
        canvas.scale(scale, scale);
        picture(canvas, Textures.image(Art.UI + "HUDObjectBeltBackground_Left", this), 9, 54, 2, 6, window);
        for (int i = 0; i < SLOTS; i++) {
            drawSlot(canvas, i);
        }
        // Starts under the last slot's own edge, which is one pixel longer.
        picture(canvas, Textures.image(Art.UI + "HUDObjectBeltBackground_Right", this), 8, 54, SLOTS_X + SLOTS * SLOT_WIDTH - 1, 6, window);
        picture(canvas, Textures.glow(Art.UI + "HUDObjectBeltBorder_1", this), 256, HEIGHT, 0, 0, light);
        picture(canvas, Textures.glow(Art.UI + "HUDObjectBeltBorder_2", this), 256, HEIGHT, 256, 0, light);
        picture(canvas, Textures.glow(Art.UI + "HUDObjectBeltBorder_3", this), 29, HEIGHT, 512, 0, light);
        canvas.restore();

        Typeface typeface = Fonts.get(Fonts.TINY, this::invalidate);
        words.setTypeface(typeface != null ? typeface : Typeface.DEFAULT);
        words.setTextSize(Fonts.height(Fonts.TINY) * Ui.pixels(2));
        words.setColor(Ui.BELT_TEXT);
        for (int i = 0; i < SLOTS; i++) {
            int number = (i + 1) % SLOTS;
            JSONObject item = belt.optJSONObject(number);
            float x = SLOTS_X + i * SLOT_WIDTH;
            words.setTextAlign(Paint.Align.RIGHT);
            word(canvas, String.valueOf(number), x + 42, SLOTS_Y + 7, scale);
            if (item != null) {
                words.setTextAlign(Paint.Align.CENTER);
                word(canvas, item.optString("name"), x + 22, SLOTS_Y + 45.5f, scale);
                word(canvas, item.optString("text"), x + 22, SLOTS_Y + 36, scale);
            }
        }
    }

    private void drawSlot(Canvas canvas, int index) {
        JSONObject item = belt.optJSONObject((index + 1) % SLOTS);
        float x = SLOTS_X + index * SLOT_WIDTH;
        picture(canvas, Textures.image(Art.UI + "HUDObjectBeltBackground_Cell", this), SLOT_WIDTH, SLOT_HEIGHT, x, SLOTS_Y, window);
        if (item == null) {
            return;
        }
        boolean held = item.optBoolean("held");
        if (held || index == pressed) {
            paint.setColor(0x50ffffff);
            canvas.drawRect(x + 1, SLOTS_Y + 3, x + 43, SLOTS_Y + 40, paint);
        }
        picture(canvas, Textures.icon(item.optString("icon"), this), 42, 37, x + 1, SLOTS_Y + 3, null);
        if (held || item.optBoolean("pending")) {
            paint.setColor(0xffffffff);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1);
            canvas.drawRect(x + 0.5f, SLOTS_Y + 2.5f, x + 43.5f, SLOTS_Y + 51.5f, paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    /** y is the middle of the line. */
    private void word(Canvas canvas, String text, float x, float y, float scale) {
        float baseline = (getHeight() - HEIGHT * scale) / 2 + y * scale - (words.ascent() + words.descent()) / 2;
        canvas.drawText(text, Math.round(left() + x * scale), Math.round(baseline), words);
    }
}
