package com.opende.deusex.panel;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.GestureDetector;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** The left half of the original's augmentation screen: the body and a place for every augmentation. */
@SuppressLint("ViewConstructor")
final class AugBoard extends View {
    interface Actions {
        void tap(JSONObject aug);

        void hold(JSONObject aug);
    }

    /** The part of the screen's pictures that is used, with room for the line of light around it. */
    private static final int WIDTH = 332;
    private static final int HEIGHT = 432;
    private static final float MOST_WIDTH = 0.61f;
    private static final int LIGHT_X = 25;
    private static final int LIGHT_Y = 5;
    private static final int BODY_X = 72;
    private static final int BODY_Y = 28;
    private static final int ICON = 52;
    /** Places by location, as in PersonaScreenAugmentations: cranial, eyes, torso, arms, legs, subdermal, default. */
    private static final int[][] PLACES = {{56, 38}, {211, 38}, {246, 120}, {18, 114}, {246, 322}, {18, 198}, {18, 341}};
    private static final int[] STEP_X = {0, 0, 0, 0, 0, 0, 53};
    private static final int[] STEP_Y = {0, 0, 59, 0, 0, 59, 0};
    private static final String[] ORGANS = {"Cerebral", "Eyes", "Torso", "Arms", "Legs", "Subdermal"};
    private static final int[][] ORGAN_PLACES = {
        {142, 45, 16, 19}, {161, 63, 19, 12}, {157, 108, 34, 48}, {105, 110, 24, 43}, {165, 222, 32, 94}, {84, 160, 14, 36}
    };
    private static final String[] LABELS = {"Cranial", "Eyes", "Torso", "Arms", "Legs", "Subdermal", "Default"};
    private static final int[][] LABEL_PLACES = {{57, 27}, {212, 27}, {247, 109}, {19, 103}, {247, 311}, {19, 187}, {19, 330}};

    private final Paint plain = new Paint();
    private final Paint window = Art.tint(Ui.WINDOW);
    private final Paint light = Art.tint(Ui.BORDER);
    private final Paint on = Art.tint(Ui.AUG_ON);
    private final Paint off = Art.tint(Ui.AUG_OFF);
    private final Paint words = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect source = new Rect();
    private final RectF target = new RectF();
    private final List<JSONObject> augs = new ArrayList<>();
    private final List<int[]> places = new ArrayList<>();
    private final GestureDetector gestures;
    private JSONObject pressed;

    AugBoard(Context context, Actions actions) {
        super(context);
        gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent event) {
                pressed = at(event.getX(), event.getY());
                invalidate();
                return pressed != null;
            }

            @Override
            public boolean onSingleTapUp(MotionEvent event) {
                JSONObject aug = at(event.getX(), event.getY());
                if (aug != null) {
                    actions.tap(aug);
                }
                return true;
            }

            @Override
            public void onLongPress(MotionEvent event) {
                JSONObject aug = at(event.getX(), event.getY());
                if (aug != null) {
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    actions.hold(aug);
                }
            }
        });
    }

    void show(JSONArray items) {
        augs.clear();
        places.clear();
        int[] used = new int[PLACES.length];
        for (int i = 0; items != null && i < items.length(); i++) {
            JSONObject aug = items.optJSONObject(i);
            int location = Math.max(0, Math.min(PLACES.length - 1, aug.optInt("location")));
            int slot = used[location]++;
            augs.add(aug);
            places.add(new int[] {PLACES[location][0] + slot * STEP_X[location], PLACES[location][1] + slot * STEP_Y[location], location});
        }
        invalidate();
    }

    /** As wide as its full height asks for, but the names beside it need room too. */
    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int height = MeasureSpec.getSize(heightSpec);
        int width = Math.min(Math.round((float) height * WIDTH / HEIGHT), Math.round(MeasureSpec.getSize(widthSpec) * MOST_WIDTH));
        setMeasuredDimension(width, height);
    }

    private float scale() {
        return Math.min((float) getWidth() / WIDTH, (float) getHeight() / HEIGHT);
    }

    private JSONObject at(float touchX, float touchY) {
        float scale = scale();
        float x = touchX / scale - 3;
        float y = touchY / scale - 3;
        for (int i = 0; i < augs.size(); i++) {
            int[] place = places.get(i);
            if (x >= place[0] - 1 && y >= place[1] - 12 && x < place[0] + ICON + 2 && y < place[1] + ICON + 6) {
                return augs.get(i);
            }
        }
        return null;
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

    private void picture(Canvas canvas, Bitmap bitmap, int fromX, int fromY, int width, int height, float x, float y, Paint paint) {
        if (bitmap != null) {
            source.set(fromX, fromY, fromX + width, fromY + height);
            target.set(x, y, x + width, y + height);
            canvas.drawBitmap(bitmap, source, target, paint);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float scale = scale();
        canvas.save();
        canvas.clipRect(0, 0, WIDTH * scale, HEIGHT * scale);
        canvas.scale(scale, scale);
        canvas.translate(3, 3);
        picture(canvas, Art.screen("AugmentationsBackground", false, this), 0, 0, 326, 427, 0, 0, window);
        picture(canvas, Art.body(this), 0, 0, BodyView.WIDTH, BodyView.HEIGHT, BODY_X, BODY_Y, plain);
        for (int[] place : places) {
            int location = place[2];
            if (location < ORGANS.length) {
                int[] organ = ORGAN_PLACES[location];
                picture(canvas, Textures.icon(Art.UI + "AugmentationsLocation" + ORGANS[location], this), 0, 0, organ[2], organ[3], organ[0], organ[1], plain);
            }
        }
        picture(canvas, Art.sheet("AugmentationsOverlays", 1, 2, 256, 384, 2, this), 0, 0, 174, 359, BODY_X, BODY_Y, window);
        // The box for the default ones covers the end of the leg.
        picture(canvas, Art.screen("AugmentationsBackground", false, this), 17, 329, 162, 72, 17, 329, window);
        picture(canvas, Art.screen("AugmentationsBorder", true, this), LIGHT_X - 3, LIGHT_Y - 3, WIDTH, HEIGHT, -3, -3, light);
        Bitmap level = Textures.icon(Art.UI + "PersonaSkillsChicklet", this);
        for (int i = 0; i < augs.size(); i++) {
            JSONObject aug = augs.get(i);
            int[] place = places.get(i);
            if (aug == pressed) {
                plain.setColor(0x50ffffff);
                canvas.drawRect(place[0], place[1], place[0] + ICON + 1, place[1] + ICON, plain);
                plain.setColor(0xffffffff);
            }
            picture(canvas, Textures.glow(aug.optString("icon"), this), 0, 0, ICON, ICON, place[0] + 1, place[1] + 1, aug.optBoolean("active") ? on : off);
            for (int l = 0; l < aug.optInt("level"); l++) {
                picture(canvas, level, 0, 0, 5, 5, place[0] + 30 + l * 6, place[1] + 54, plain);
            }
        }
        canvas.restore();
        drawWords(canvas, scale);
    }

    private void drawWords(Canvas canvas, float scale) {
        Typeface typeface = Fonts.get(Fonts.SMALL, this::invalidate);
        words.setTypeface(typeface != null ? typeface : Typeface.DEFAULT);
        words.setTextSize(Fonts.height(Fonts.SMALL) * Ui.pixels(3));
        words.setColor(Ui.HEADER);
        word(canvas, "Augmentations", 12, 3, scale);
        words.setTextSize(Fonts.height(Fonts.SMALL) * Ui.pixels(2));
        words.setColor(Ui.TEXT);
        for (int i = 0; i < LABELS.length; i++) {
            word(canvas, LABELS[i], LABEL_PLACES[i][0] + 2, LABEL_PLACES[i][1], scale);
        }
        words.setColor(Ui.HEADER);
        for (int i = 0; i < augs.size(); i++) {
            int key = augs.get(i).optInt("key");
            if (key >= 3 && !augs.get(i).optBoolean("always")) {
                word(canvas, "F" + key, places.get(i)[0] + 2, places.get(i)[1] + ICON - 10, scale);
            }
        }
    }

    private void word(Canvas canvas, String text, float x, float y, float scale) {
        canvas.drawText(text, Math.round((x + 3) * scale), Math.round((y + 3) * scale - words.ascent()), words);
    }
}
