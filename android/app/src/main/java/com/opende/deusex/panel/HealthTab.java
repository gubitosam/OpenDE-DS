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
    private static final int EDGE = 28;
    private static final int GAP = 20;
    private static final int LINES = 28;
    private static final int LEAST_BOX_WIDTH = 300;
    /** Where the picture's right shin ends, and the middle of the body, in the picture's pixels. */
    private static final int SHIN = 300;
    private static final float MIDDLE = 83.5f;
    /** Row of each part's box. The head, left arm and left leg are on the right. */
    private static final int[] ROWS = {0, 0, 1, 1, 2, 2};
    private static final boolean[] ON_LEFT = {false, true, true, false, true, false};
    /** The part of the body each box points at, in the picture's pixels. */
    private static final int[][] TARGETS = {
        {69, 15, 108, 61}, {60, 74, 118, 150}, {6, 116, 46, 206}, {130, 116, 170, 206}, {50, 206, 84, 290}, {97, 206, 128, 345}
    };

    private final BodyView body;
    private final TextView kits;
    private final MeterView[] meters = new MeterView[NAMES.length];
    private final TextView[] heals = new TextView[NAMES.length];
    private final TextView healAll;

    private final View[] boxes = new View[NAMES.length];
    private final View supplies;

    HealthTab(Context context) {
        super(context);
        body = new BodyView(context, false);
        for (int i = 0; i < NAMES.length; i++) {
            int part = i;
            LinearLayout box = new LinearLayout(context);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setBackground(Ui.frame(Frame.Kind.SLOT));
            // The frame has its title bar at the top and its tail at the bottom.
            box.setPadding(Ui.px(12), Ui.px(5), Ui.px(12), Ui.px(30));
            TextView name = Ui.text(context, 3, Ui.HEADER);
            name.setText(NAMES[i]);
            box.addView(name, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, Ui.px(34)));
            meters[i] = new MeterView(context, "");
            LinearLayout.LayoutParams meterParams = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 2);
            meterParams.topMargin = Ui.px(9);
            box.addView(meters[i], meterParams);
            heals[i] = Ui.button(context, "Heal", () -> PanelBridge.send("heal " + part));
            LinearLayout.LayoutParams healParams = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 3);
            healParams.topMargin = Ui.px(8);
            box.addView(heals[i], healParams);
            boxes[i] = box;
        }

        // Covers the corner where the picture has no shin, as the original's own box does.
        LinearLayout medkits = new LinearLayout(context);
        medkits.setGravity(Gravity.CENTER_VERTICAL);
        medkits.setBackground(Ui.frame(Frame.Kind.BOX));
        medkits.setPadding(Ui.px(16), 0, Ui.px(16), 0);
        IconView icon = new IconView(context);
        icon.show("DeusExUI.Icons.LargeIconMedKit", 39, 46);
        medkits.addView(icon, new LinearLayout.LayoutParams(Ui.px(100), Ui.px(110)));
        kits = Ui.text(context, 3, Ui.TEXT);
        kits.setPadding(Ui.px(20), 0, 0, 0);
        medkits.addView(kits);
        supplies = medkits;

        healAll = Ui.button(context, "Heal All", () -> PanelBridge.send("heal -1"));

        Stage stage = new Stage(context);
        stage.setBackground(Ui.frame(Frame.Kind.PANEL));
        addView(stage, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    /**
     * Fills whatever room there is: the body as tall as fits, and the boxes in what is left beside it.
     * Draws the lines between them over both, as the original does.
     */
    @SuppressLint("ViewConstructor")
    private final class Stage extends FrameLayout {
        private final Paint paint = new Paint();
        private float scale;
        private int bodyLeft;
        private int bodyTop;

        Stage(Context context) {
            super(context);
            paint.setColor(Ui.LINE);
            paint.setStyle(Paint.Style.STROKE);
            addView(body);
            for (View box : boxes) {
                addView(box);
            }
            addView(supplies);
            addView(healAll);
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            arrange(MeasureSpec.getSize(widthSpec), MeasureSpec.getSize(heightSpec));
            super.onMeasure(widthSpec, heightSpec);
        }

        private void arrange(int width, int height) {
            int edge = Ui.px(EDGE);
            int gap = Ui.px(GAP);
            int beside = edge + Ui.px(LINES);
            float widest = (float) (width - 2 * (beside + Ui.px(LEAST_BOX_WIDTH))) / BodyView.WIDTH;
            scale = Math.max(0, Math.min(widest, (float) (height - Ui.px(32)) / BodyView.HEIGHT));
            int bodyWidth = Math.round(BodyView.WIDTH * scale);
            int bodyHeight = Math.round(BodyView.HEIGHT * scale);
            bodyLeft = (width - bodyWidth) / 2;
            bodyTop = height - Ui.px(16) - bodyHeight;
            place(body, bodyLeft, bodyTop, bodyWidth, bodyHeight);

            int boxWidth = bodyLeft - beside;
            int right = width - edge - boxWidth;
            int below = bodyTop + Math.round(SHIN * scale);
            int boxHeight = (below - edge) / 3 - gap;
            for (int i = 0; i < boxes.length; i++) {
                place(boxes[i], ON_LEFT[i] ? edge : right, edge + ROWS[i] * (boxHeight + gap), boxWidth, boxHeight);
            }
            int lastHeight = height - edge - below;
            place(supplies, edge, below, bodyLeft + Math.round(MIDDLE * scale) - edge, lastHeight);
            place(healAll, right, below, boxWidth, lastHeight);
        }

        private void place(View view, int left, int top, int width, int height) {
            LayoutParams params = (LayoutParams) view.getLayoutParams();
            params.width = Math.max(0, width);
            params.height = Math.max(0, height);
            params.leftMargin = left;
            params.topMargin = top;
            params.gravity = Gravity.TOP | Gravity.LEFT;
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            super.dispatchDraw(canvas);
            paint.setStrokeWidth(Ui.pixels(2));
            for (int i = 0; i < boxes.length; i++) {
                float left = bodyLeft + TARGETS[i][0] * scale;
                float top = bodyTop + TARGETS[i][1] * scale;
                float right = bodyLeft + TARGETS[i][2] * scale;
                float bottom = bodyTop + TARGETS[i][3] * scale;
                canvas.drawRect(left, top, right, bottom, paint);
                int side = ON_LEFT[i] ? 1 : -1;
                float from = ON_LEFT[i] ? boxes[i].getRight() : boxes[i].getLeft();
                float fromY = boxes[i].getTop() + Ui.f(20);
                float to = ON_LEFT[i] ? left : right;
                float toY = Math.max(top + Ui.f(14), Math.min(bottom - Ui.f(14), fromY));
                float bend = from + side * Ui.f(24);
                float plugEnd = from + side * Ui.f(14);
                float plug = Ui.f(6);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawRect(Math.min(from, plugEnd), fromY - plug, Math.max(from, plugEnd), fromY + plug, paint);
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
        kits.setText("Medkits: " + count + "\nHeal: " + data.optInt("points"));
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
