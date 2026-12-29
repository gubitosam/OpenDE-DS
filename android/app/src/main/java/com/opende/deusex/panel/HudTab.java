package com.opende.deusex.panel;

import android.content.Context;
import android.widget.LinearLayout;

import org.json.JSONObject;

/** Health, energy and the item belt at a glance. */
final class HudTab extends LinearLayout {
    private final BodyView body;
    private final MeterView energy;
    private final BeltView belt;

    HudTab(Context context) {
        super(context);
        setOrientation(VERTICAL);
        LinearLayout upper = new LinearLayout(context);
        body = new BodyView(context);
        upper.addView(body, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1));
        LinearLayout side = new LinearLayout(context);
        side.setOrientation(VERTICAL);
        energy = new MeterView(context, "BIOELECTRIC ENERGY", Ui.ENERGY);
        side.addView(energy, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.px(84)));
        LayoutParams sideParams = new LayoutParams(0, LayoutParams.MATCH_PARENT, 1);
        sideParams.leftMargin = Ui.px(32);
        upper.addView(side, sideParams);
        addView(upper, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        belt = new BeltView(context);
        LayoutParams beltParams = new LayoutParams(LayoutParams.MATCH_PARENT, Ui.px(150));
        beltParams.topMargin = Ui.px(24);
        addView(belt, beltParams);
    }

    void show(JSONObject hud) {
        body.show(hud.optJSONArray("body"));
        energy.show((float) hud.optDouble("energy", 0), (float) hud.optDouble("energyMax", 100));
        belt.show(hud.optJSONArray("belt"));
    }
}
