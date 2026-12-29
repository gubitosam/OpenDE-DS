package com.opende.deusex.panel;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/** Damage by body part, with a medkit for each. */
final class HealthTab extends LinearLayout implements Tab {
    private static final String[] NAMES = {"Head", "Torso", "Right arm", "Left arm", "Right leg", "Left leg"};

    private final BodyView body;
    private final TextView kits;
    private final MeterView[] meters = new MeterView[NAMES.length];
    private final TextView[] heals = new TextView[NAMES.length];
    private final TextView healAll;

    HealthTab(Context context) {
        super(context);
        body = new BodyView(context);
        addView(body, new LayoutParams(0, LayoutParams.MATCH_PARENT, 2));
        LinearLayout side = new LinearLayout(context);
        side.setOrientation(VERTICAL);
        kits = Ui.text(context, 28, Ui.TEXT);
        side.addView(kits);
        for (int i = 0; i < NAMES.length; i++) {
            int part = i;
            LinearLayout row = new LinearLayout(context);
            row.setGravity(Gravity.CENTER_VERTICAL);
            meters[i] = new MeterView(context, NAMES[i], Ui.GOOD);
            row.addView(meters[i], new LayoutParams(0, Ui.px(72), 1));
            heals[i] = Ui.button(context, "Heal", () -> PanelBridge.send("heal " + part));
            LayoutParams healParams = new LayoutParams(Ui.px(140), Ui.px(80));
            healParams.leftMargin = Ui.px(24);
            row.addView(heals[i], healParams);
            side.addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        }
        healAll = Ui.button(context, "Heal all", () -> PanelBridge.send("heal -1"));
        side.addView(healAll, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.px(88)));
        LayoutParams sideParams = new LayoutParams(0, LayoutParams.MATCH_PARENT, 3);
        sideParams.leftMargin = Ui.px(28);
        addView(side, sideParams);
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
        kits.setText(count == 0 ? "No medkits" : "Medkits: " + count + ". Each heals " + data.optInt("points") + " points.");
        boolean anyHurt = false;
        for (int i = 0; i < NAMES.length; i++) {
            JSONObject part = parts == null ? null : parts.optJSONObject(i);
            int health = part == null ? 0 : part.optInt("health");
            int max = part == null ? 100 : part.optInt("max", 100);
            meters[i].setColor(Ui.healthColor(health, max));
            meters[i].show(health, max);
            boolean hurt = health < max;
            anyHurt |= hurt;
            Ui.enable(heals[i], hurt && count > 0);
        }
        Ui.enable(healAll, anyHurt && count > 0);
    }
}
