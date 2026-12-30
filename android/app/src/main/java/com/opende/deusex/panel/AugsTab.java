package com.opende.deusex.panel;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/** Installed augmentations on the original's screen. Tap switches one on or off, holding it opens its details. */
@SuppressLint("ViewConstructor")
final class AugsTab extends LinearLayout implements Tab, AugBoard.Actions {
    private final DetailSheet sheet;
    private final AugBoard board;
    private final MeterView energy;
    private final TextView cells;
    private final TextView useCell;
    private final TextView cannisters;
    private final LinearLayout list;
    private String shown;

    AugsTab(Context context, DetailSheet sheet) {
        super(context);
        this.sheet = sheet;
        board = new AugBoard(context, this);
        addView(board, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));

        LinearLayout side = new LinearLayout(context);
        side.setOrientation(VERTICAL);
        LinearLayout supplies = panel(context);
        energy = new MeterView(context, "Bio Energy");
        supplies.addView(energy, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.px(84)));
        cells = Ui.text(context, 3, Ui.TEXT);
        supplies.addView(supply(context, "DeusExUI.Icons.BeltIconBioCell", cells));
        useCell = Ui.button(context, "Use Cell", () -> PanelBridge.send("cell"));
        supplies.addView(useCell, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.px(81)));
        cannisters = Ui.text(context, 3, Ui.TEXT);
        supplies.addView(supply(context, "DeusExUI.Icons.BeltIconAugmentationUpgrade", cannisters));
        side.addView(supplies);

        LinearLayout names = panel(context);
        list = new LinearLayout(context);
        list.setOrientation(VERTICAL);
        ScrollView scroll = new ScrollView(context);
        scroll.addView(list);
        names.addView(scroll, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        LayoutParams namesParams = new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1);
        namesParams.topMargin = Ui.px(8);
        side.addView(names, namesParams);
        LayoutParams sideParams = new LayoutParams(0, LayoutParams.MATCH_PARENT, 1);
        sideParams.leftMargin = Ui.px(12);
        addView(side, sideParams);
    }

    private static LinearLayout panel(Context context) {
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(VERTICAL);
        panel.setBackground(Ui.frame(Frame.Kind.PANEL));
        panel.setPadding(Ui.px(32), Ui.px(28), Ui.px(32), Ui.px(28));
        return panel;
    }

    private static LinearLayout supply(Context context, String picture, TextView text) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.px(8), 0, Ui.px(4));
        IconView icon = new IconView(context);
        icon.show(picture, 42, 37);
        row.addView(icon, new LayoutParams(Ui.px(84), Ui.px(74)));
        text.setPadding(Ui.px(16), 0, 0, 0);
        row.addView(text);
        return row;
    }

    @Override
    public View view() {
        return this;
    }

    @Override
    public String section() {
        return "augs";
    }

    @Override
    public void tap(JSONObject aug) {
        if (aug.optBoolean("always")) {
            sheet.openAugmentation(aug);
        } else {
            PanelBridge.send("aug " + aug.optLong("id"));
        }
    }

    @Override
    public void hold(JSONObject aug) {
        sheet.openAugmentation(aug);
    }

    @Override
    public void show(JSONObject data) {
        double now = data.optDouble("energy", 0);
        double max = data.optDouble("energyMax", 100);
        energy.show((float) now, (float) max);
        int count = data.optInt("cells");
        cells.setText("Bio cells: " + count);
        Ui.enable(useCell, count > 0 && now < max);
        cannisters.setText("Upgrades: " + data.optInt("cannisters"));
        JSONArray items = data.optJSONArray("items");
        String state = String.valueOf(items);
        if (state.equals(shown)) {
            return;
        }
        shown = state;
        board.show(items);
        list.removeAllViews();
        for (int i = 0; items != null && i < items.length(); i++) {
            LayoutParams params = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.bottomMargin = Ui.px(8);
            list.addView(makeRow(items.optJSONObject(i)), params);
        }
    }

    private View makeRow(JSONObject aug) {
        boolean active = aug.optBoolean("active");
        boolean always = aug.optBoolean("always");
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(VERTICAL);
        row.setBackground(new Frame(Frame.Kind.BUTTON, active && !always));
        row.setPadding(Ui.px(16), Ui.px(12), Ui.px(16), Ui.px(12));
        TextView name = Ui.text(getContext(), 3, active ? Ui.AUG_ON : Ui.AUG_OFF);
        name.setText(aug.optString("name"));
        row.addView(name);
        TextView small = Ui.text(getContext(), 2, Ui.TEXT);
        small.setText("Level " + aug.optInt("level") + " of " + aug.optInt("maxLevel") + ".  "
                + (always ? "Always on" : Math.round(aug.optDouble("rate")) + " energy a minute")
                + (aug.optBoolean("canUpgrade") ? "\nCan be upgraded" : ""));
        small.setPadding(0, Ui.px(4), 0, 0);
        row.addView(small);
        row.setOnClickListener(v -> tap(aug));
        row.setOnLongClickListener(v -> {
            hold(aug);
            return true;
        });
        return row;
    }
}
