package com.opende.deusex.panel;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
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
    private final IconView heldIcon;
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
        FrameLayout figure = new FrameLayout(context);
        figure.setBackground(Ui.frame(Frame.Kind.PANEL));
        figure.setPadding(Ui.px(28), Ui.px(24), Ui.px(28), Ui.px(24));
        body = new BodyView(context, true);
        figure.addView(body);
        upper.addView(figure, new LayoutParams(Ui.px(456), LayoutParams.MATCH_PARENT));

        LinearLayout side = new LinearLayout(context);
        side.setOrientation(VERTICAL);
        LinearLayout state = panel(context);
        air = new MeterView(context, "Air");
        LayoutParams airParams = new LayoutParams(LayoutParams.MATCH_PARENT, Ui.px(80));
        airParams.bottomMargin = Ui.px(12);
        state.addView(air, airParams);
        energy = new MeterView(context, "Bio Energy");
        state.addView(energy, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.px(80)));

        LinearLayout weapon = new LinearLayout(context);
        weapon.setGravity(Gravity.CENTER_VERTICAL);
        weapon.setBackground(Ui.frame(Frame.Kind.BOX));
        weapon.setPadding(Ui.px(16), Ui.px(8), Ui.px(16), Ui.px(8));
        heldIcon = new IconView(context);
        weapon.addView(heldIcon, new LayoutParams(Ui.px(126), Ui.px(111)));
        LinearLayout about = new LinearLayout(context);
        about.setOrientation(VERTICAL);
        about.setPadding(Ui.px(16), 0, 0, 0);
        held = Ui.heading(context, "");
        held.setSingleLine();
        ammo = new GameText(context, Fonts.TITLE, 3);
        ammoType = Ui.text(context, 2, Ui.TEXT);
        about.addView(held);
        about.addView(ammo);
        about.addView(ammoType);
        weapon.addView(about);
        weapon.setMinimumHeight(Ui.px(127));
        state.addView(weapon, below(14));
        side.addView(state);

        LinearLayout tasks = panel(context);
        augs = new LinearLayout(context);
        augs.setOrientation(VERTICAL);
        tasks.addView(augs);
        tasks.addView(Ui.heading(context, "Goals"));
        goals = new LinearLayout(context);
        goals.setOrientation(VERTICAL);
        ScrollView scroll = new ScrollView(context);
        scroll.addView(goals);
        LayoutParams goalParams = new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1);
        goalParams.topMargin = Ui.px(10);
        tasks.addView(scroll, goalParams);
        LayoutParams taskParams = new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1);
        taskParams.topMargin = Ui.px(4);
        side.addView(tasks, taskParams);

        LayoutParams sideParams = new LayoutParams(0, LayoutParams.MATCH_PARENT, 1);
        sideParams.leftMargin = Ui.px(4);
        upper.addView(side, sideParams);
        addView(upper, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));

        belt = new BeltView(context);
        LayoutParams beltParams = new LayoutParams(LayoutParams.MATCH_PARENT, Ui.px(154));
        beltParams.topMargin = Ui.px(6);
        addView(belt, beltParams);
    }

    private static LinearLayout panel(Context context) {
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(VERTICAL);
        panel.setBackground(Ui.frame(Frame.Kind.PANEL));
        panel.setPadding(Ui.px(32), Ui.px(26), Ui.px(32), Ui.px(28));
        return panel;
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
        belt.show(hud.optJSONArray("belt"));
        String name = hud.optString("held");
        held.setText(name.isEmpty() ? "Empty hands" : name);
        showHeldIcon(hud.optJSONArray("belt"));
        showAmmo(hud.optJSONObject("ammo"));
        showActive(hud.optJSONArray("augs"), hud.optJSONArray("worn"));
        showGoals(hud.optJSONArray("goals"));
    }

    /** Only what is on the belt has a picture here. */
    private void showHeldIcon(JSONArray slots) {
        String icon = null;
        for (int i = 0; slots != null && i < slots.length(); i++) {
            JSONObject slot = slots.optJSONObject(i);
            if (slot != null && slot.optBoolean("held")) {
                icon = slot.optString("icon");
            }
        }
        heldIcon.setVisibility(icon == null ? GONE : VISIBLE);
        heldIcon.show(icon, 42, 37);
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
            ammo.setText(data.optInt("loaded") + "  /  " + data.optInt("clips") + " clips");
        } else {
            ammo.setText(String.valueOf(data.optInt("total")));
        }
        ammo.setTextColor(data.optBoolean("low") || data.optBoolean("clipsLow") ? Ui.BAD : Ui.HEADER);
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
            TextView row = Ui.text(getContext(), 3, Ui.TEXT);
            row.setText(item.optString("name") + ": " + item.optInt("charge") + "% charge");
            row.setPadding(0, 0, 0, Ui.px(12));
            augs.addView(row);
        }
        for (int i = 0; list != null && i < list.length(); i++) {
            JSONObject aug = list.optJSONObject(i);
            // Infolink and IFF are always on and cost nothing.
            if (aug.optBoolean("always")) {
                continue;
            }
            LinearLayout row = new LinearLayout(getContext());
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(new Frame(Frame.Kind.BUTTON, true));
            row.setPadding(Ui.px(12), Ui.px(6), Ui.px(24), Ui.px(6));
            IconView icon = new IconView(getContext());
            icon.tint(Ui.AUG_ON);
            icon.show(aug.optString("icon"), 32, 32);
            row.addView(icon, new LayoutParams(Ui.px(64), Ui.px(64)));
            TextView words = Ui.text(getContext(), 3, Ui.AUG_ON);
            words.setText(aug.optString("name") + ". Tap to switch off.");
            words.setPadding(Ui.px(14), 0, 0, 0);
            row.addView(words);
            row.setOnClickListener(v -> PanelBridge.send("aug " + aug.optLong("id")));
            LayoutParams params = below(0);
            params.bottomMargin = Ui.px(10);
            augs.addView(row, params);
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
            TextView row = Ui.text(getContext(), 3, goal.optBoolean("primary") ? Ui.HEADER : Ui.TEXT);
            row.setText("- " + goal.optString("text"));
            row.setPadding(0, 0, 0, Ui.px(12));
            goals.addView(row);
        }
        if (goals.getChildCount() == 0) {
            TextView none = Ui.text(getContext(), 3, Ui.TEXT_DIM);
            none.setText("None right now");
            goals.addView(none);
        }
    }
}
