package com.opende.deusex.panel;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/** What the original keeps in the corners of the screen, and the current goals. */
final class HudTab extends LinearLayout implements Tab {
    private final BodyView body;
    private final MeterView energy;
    private final MeterView air;
    private final TextView held;
    private final TextView ammo;
    private final TextView ammoType;
    private final LinearLayout augs;
    private final LinearLayout goals;
    private final BeltView belt;
    private String shownAugs;
    private String shownGoals;

    HudTab(Context context) {
        super(context);
        setOrientation(VERTICAL);
        LinearLayout upper = new LinearLayout(context);
        body = new BodyView(context);
        upper.addView(body, new LayoutParams(0, LayoutParams.MATCH_PARENT, 2));

        LinearLayout side = new LinearLayout(context);
        side.setOrientation(VERTICAL);
        air = new MeterView(context, "AIR", Ui.ENERGY);
        LayoutParams airParams = new LayoutParams(LayoutParams.MATCH_PARENT, Ui.px(76));
        airParams.bottomMargin = Ui.px(20);
        side.addView(air, airParams);
        energy = new MeterView(context, "BIOELECTRIC ENERGY", Ui.ENERGY);
        side.addView(energy, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.px(76)));

        LinearLayout weapon = new LinearLayout(context);
        weapon.setOrientation(VERTICAL);
        weapon.setBackground(Ui.box(Ui.SURFACE, Ui.LINE, 10));
        weapon.setPadding(Ui.px(20), Ui.px(14), Ui.px(20), Ui.px(14));
        held = Ui.text(context, 28, Ui.TEXT);
        held.setSingleLine();
        ammo = Ui.text(context, 40, Ui.TEXT);
        ammoType = Ui.text(context, 22, Ui.TEXT_DIM);
        weapon.addView(held);
        weapon.addView(ammo);
        weapon.addView(ammoType);
        side.addView(weapon, below(24));

        augs = new LinearLayout(context);
        augs.setOrientation(VERTICAL);
        side.addView(augs, below(20));

        side.addView(Ui.heading(context, "GOALS"), below(20));
        goals = new LinearLayout(context);
        goals.setOrientation(VERTICAL);
        ScrollView scroll = new ScrollView(context);
        scroll.addView(goals);
        LayoutParams goalParams = new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1);
        goalParams.topMargin = Ui.px(8);
        side.addView(scroll, goalParams);

        LayoutParams sideParams = new LayoutParams(0, LayoutParams.MATCH_PARENT, 3);
        sideParams.leftMargin = Ui.px(28);
        upper.addView(side, sideParams);
        addView(upper, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));

        belt = new BeltView(context);
        LayoutParams beltParams = new LayoutParams(LayoutParams.MATCH_PARENT, Ui.px(150));
        beltParams.topMargin = Ui.px(20);
        addView(belt, beltParams);
    }

    private static LayoutParams below(float margin) {
        LayoutParams params = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = Ui.px(margin);
        return params;
    }

    @Override
    public View view() {
        return this;
    }

    @Override
    public String section() {
        return "hud";
    }

    @Override
    public void show(JSONObject hud) {
        body.show(hud.optJSONArray("body"));
        energy.show((float) hud.optDouble("energy", 0), (float) hud.optDouble("energyMax", 100));
        air.setVisibility(hud.has("air") ? VISIBLE : GONE);
        float airLeft = (float) hud.optDouble("air", 100);
        air.show(airLeft, 100);
        air.setColor(airLeft < 25 ? Ui.BAD : Ui.ENERGY);
        belt.show(hud.optJSONArray("belt"));
        String name = hud.optString("held");
        held.setText(name.isEmpty() ? "Empty hands" : name);
        showAmmo(hud.optJSONObject("ammo"));
        showActive(hud.optJSONArray("augs"), hud.optJSONArray("worn"));
        showGoals(hud.optJSONArray("goals"));
    }

    private void showAmmo(JSONObject data) {
        boolean uses = data != null && data.optBoolean("uses");
        ammo.setVisibility(uses ? VISIBLE : GONE);
        ammoType.setVisibility(uses ? VISIBLE : GONE);
        if (!uses) {
            return;
        }
        if (data.optBoolean("reloading")) {
            ammo.setText("Reloading");
        } else if (data.has("loaded")) {
            ammo.setText(data.optInt("loaded") + "  ·  " + data.optInt("clips") + " clips");
        } else {
            ammo.setText(String.valueOf(data.optInt("total")));
        }
        ammo.setTextColor(data.optBoolean("low") || data.optBoolean("clipsLow") ? Ui.BAD : Ui.TEXT);
        ammoType.setText(data.optString("type") + ", " + data.optInt("total") + " in all");
    }

    private void showActive(JSONArray list, JSONArray worn) {
        String state = String.valueOf(list) + worn;
        if (state.equals(shownAugs)) {
            return;
        }
        shownAugs = state;
        augs.removeAllViews();
        for (int i = 0; worn != null && i < worn.length(); i++) {
            JSONObject item = worn.optJSONObject(i);
            TextView row = Ui.text(getContext(), 24, Ui.TEXT);
            row.setText(item.optString("name") + ": " + item.optInt("charge") + "% charge");
            row.setPadding(Ui.px(20), Ui.px(8), Ui.px(20), Ui.px(8));
            augs.addView(row, below(6));
        }
        for (int i = 0; list != null && i < list.length(); i++) {
            JSONObject aug = list.optJSONObject(i);
            // Infolink and IFF are always on and cost nothing.
            if (aug.optBoolean("always")) {
                continue;
            }
            TextView row = Ui.button(getContext(), aug.optString("name") + " is on. Tap to switch off.",
                    () -> PanelBridge.send("aug " + aug.optLong("id")));
            row.setTextColor(Ui.ENERGY);
            augs.addView(row, below(6));
        }
    }

    private void showGoals(JSONArray list) {
        String state = String.valueOf(list);
        if (state.equals(shownGoals)) {
            return;
        }
        shownGoals = state;
        goals.removeAllViews();
        for (int i = 0; list != null && i < list.length(); i++) {
            JSONObject goal = list.optJSONObject(i);
            TextView row = Ui.text(getContext(), 24, goal.optBoolean("primary") ? Ui.TEXT : Ui.TEXT_DIM);
            row.setText("•  " + goal.optString("text"));
            row.setPadding(0, 0, 0, Ui.px(12));
            goals.addView(row);
        }
        if (goals.getChildCount() == 0) {
            TextView none = Ui.text(getContext(), 24, Ui.TEXT_DIM);
            none.setText("None right now");
            goals.addView(none);
        }
    }
}
