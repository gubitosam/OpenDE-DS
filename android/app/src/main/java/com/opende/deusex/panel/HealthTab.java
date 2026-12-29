package com.opende.deusex.panel;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/** Damage by body part, with a medkit for each, laid out like the original's augmentation screen. */
final class HealthTab extends FrameLayout implements Tab {
    private static final String[] NAMES = {"Head", "Torso", "Right Arm", "Left Arm", "Right Leg", "Left Leg"};
    /** The page is laid out for the Thor's lower screen, and scaled as a whole. */
    private static final int WIDTH = 1186;
    private static final int HEIGHT = 900;
    private static final int BOX_WIDTH = 330;
    private static final int BOX_HEIGHT = 214;
    private static final int BODY_LEFT = 386;
    private static final int BODY_TOP = 16;
    private static final float BODY_SCALE = 2.4f;
    /** Left and top of the box of each part. */
    private static final int[][] BOXES = {{828, 28}, {28, 28}, {28, 262}, {828, 262}, {28, 496}, {828, 496}};
    /** The part of the body each box points at, in the picture's pixels. */
    private static final int[][] TARGETS = {
        {69, 15, 108, 61}, {60, 74, 118, 150}, {6, 116, 46, 206}, {130, 116, 170, 206}, {50, 206, 84, 290}, {97, 206, 128, 345}
    };

    private final BodyView body;
    private final TextView kits;
    private final MeterView[] meters = new MeterView[NAMES.length];
    private final TextView[] heals = new TextView[NAMES.length];
    private final TextView healAll;

    HealthTab(Context context) {
        super(context);
        Stage stage = new Stage(context);
        stage.setBackground(Ui.frame(Frame.Kind.PANEL));
        addView(stage, new LayoutParams(Ui.px(WIDTH), Ui.px(HEIGHT), Gravity.CENTER));

        body = new BodyView(context, false);
        stage.addView(body, at(BODY_LEFT, BODY_TOP, Math.round(BodyView.WIDTH * BODY_SCALE), Math.round(BodyView.HEIGHT * BODY_SCALE)));
        for (int i = 0; i < NAMES.length; i++) {
            int part = i;
            FrameLayout box = new FrameLayout(context);
            box.setBackground(Ui.frame(Frame.Kind.SLOT));
            TextView name = Ui.text(context, 3, Ui.HEADER);
            name.setText(NAMES[i]);
            box.addView(name, at(14, 5, BOX_WIDTH - 28, 34));
            meters[i] = new MeterView(context, "");
            box.addView(meters[i], at(12, 48, BOX_WIDTH - 24, 50));
            heals[i] = Ui.button(context, "Heal", () -> PanelBridge.send("heal " + part));
            box.addView(heals[i], at(12, 106, BOX_WIDTH - 24, 78));
            stage.addView(box, at(BOXES[i][0], BOXES[i][1], BOX_WIDTH, BOX_HEIGHT));
        }

        // Covers the corner where the picture has no shin, as the original's own box does.
        LinearLayout supplies = new LinearLayout(context);
        supplies.setGravity(Gravity.CENTER_VERTICAL);
        supplies.setBackground(Ui.frame(Frame.Kind.BOX));
        supplies.setPadding(Ui.px(16), 0, Ui.px(16), 0);
        IconView icon = new IconView(context);
        icon.show("DeusExUI.Icons.LargeIconMedKit", 39, 46);
        supplies.addView(icon, new LinearLayout.LayoutParams(Ui.px(100), Ui.px(110)));
        kits = Ui.text(context, 3, Ui.TEXT);
        kits.setPadding(Ui.px(20), 0, 0, 0);
        supplies.addView(kits);
        stage.addView(supplies, at(28, 736, 558, 136));

        healAll = Ui.button(context, "Heal All", () -> PanelBridge.send("heal -1"));
        stage.addView(healAll, at(828, 762, BOX_WIDTH, 96));
    }

    private static LayoutParams at(int x, int y, int width, int height) {
        LayoutParams params = new LayoutParams(Ui.px(width), Ui.px(height));
        params.leftMargin = Ui.px(x);
        params.topMargin = Ui.px(y);
        return params;
    }

    /** Draws the lines between the boxes and the body over both, as the original does. */
    @SuppressLint("ViewConstructor")
    private static final class Stage extends FrameLayout {
        private final Paint paint = new Paint();

        Stage(Context context) {
            super(context);
            paint.setColor(Ui.LINE);
            paint.setStyle(Paint.Style.STROKE);
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            super.dispatchDraw(canvas);
            float width = Ui.pixels(2);
            paint.setStrokeWidth(width);
            for (int i = 0; i < BOXES.length; i++) {
                boolean onLeft = BOXES[i][0] < BODY_LEFT;
                float left = Ui.f(BODY_LEFT + TARGETS[i][0] * BODY_SCALE);
                float top = Ui.f(BODY_TOP + TARGETS[i][1] * BODY_SCALE);
                float right = Ui.f(BODY_LEFT + TARGETS[i][2] * BODY_SCALE);
                float bottom = Ui.f(BODY_TOP + TARGETS[i][3] * BODY_SCALE);
                canvas.drawRect(left, top, right, bottom, paint);
                float from = Ui.f(BOXES[i][0] + (onLeft ? BOX_WIDTH : 0));
                float fromY = Ui.f(BOXES[i][1] + 20);
                float to = onLeft ? left : right;
                float toY = Math.max(top + Ui.f(14), Math.min(bottom - Ui.f(14), fromY));
                float bend = from + (onLeft ? 1 : -1) * Ui.f(24);
                paint.setStyle(Paint.Style.FILL);
                float plug = Ui.f(6);
                canvas.drawRect(Math.min(from, from + (onLeft ? 1 : -1) * Ui.f(14)), fromY - plug, Math.max(from, from + (onLeft ? 1 : -1) * Ui.f(14)), fromY + plug, paint);
                paint.setStyle(Paint.Style.STROKE);
                canvas.drawLine(from, fromY, bend, fromY, paint);
                canvas.drawLine(bend, fromY, bend, toY, paint);
                canvas.drawLine(bend, toY, to, toY, paint);
            }
        }
    }

    @Override
    public View view() {
        return this;
    }

    @Override
    public String section() {
        return "health";
    }

    @Override
    public void show(JSONObject data) {
        JSONArray parts = data.optJSONArray("body");
        body.show(parts);
        int count = data.optInt("medkits");
        kits.setText(count == 0 ? "No medkits" : "Medkits: " + count + "\nEach heals " + data.optInt("points") + " points");
        boolean anyHurt = false;
        for (int i = 0; i < NAMES.length; i++) {
            JSONObject part = parts == null ? null : parts.optJSONObject(i);
            int health = part == null ? 0 : part.optInt("health");
            int max = part == null ? 100 : part.optInt("max", 100);
            meters[i].show(health, max);
            boolean hurt = health < max;
            anyHurt |= hurt;
            Ui.enable(heals[i], hurt && count > 0);
        }
        Ui.enable(healAll, anyHurt && count > 0);
    }
}
