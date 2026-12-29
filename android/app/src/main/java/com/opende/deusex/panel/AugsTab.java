package com.opende.deusex.panel;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

/** Installed augmentations. Tap switches one on or off, holding it opens its details. */
@SuppressLint("ViewConstructor")
final class AugsTab extends ListTab {
    private final DetailSheet sheet;
    private final MeterView energy;
    private final TextView cell;
    private final TextView cannisters;

    AugsTab(Context context, DetailSheet sheet) {
        super(context);
        this.sheet = sheet;
        energy = new MeterView(context, "BIOELECTRIC ENERGY", Ui.ENERGY);
        header.addView(energy, new LayoutParams(0, Ui.px(76), 1));
        cell = Ui.button(context, "", () -> PanelBridge.send("cell"));
        LayoutParams params = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        params.leftMargin = Ui.px(24);
        header.addView(cell, params);
        cannisters = Ui.text(context, 22, Ui.TEXT_DIM);
        LayoutParams cannisterParams = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        cannisterParams.leftMargin = Ui.px(24);
        header.addView(cannisters, cannisterParams);
    }

    @Override
    public String section() {
        return "augs";
    }

    @Override
    void showHeader(JSONObject data) {
        double now = data.optDouble("energy", 0);
        double max = data.optDouble("energyMax", 100);
        energy.show((float) now, (float) max);
        int cells = data.optInt("cells");
        cell.setText("Use cell (" + cells + ")");
        Ui.enable(cell, cells > 0 && now < max);
        cannisters.setText("Upgrade\ncanisters: " + data.optInt("cannisters"));
    }

    @Override
    View makeRow(JSONObject aug) {
        boolean active = aug.optBoolean("active");
        boolean always = aug.optBoolean("always");
        String cost = always ? "Always on" : Math.round(aug.optDouble("rate")) + " energy a minute";
        LinearLayout row = row(aug.optString("icon"), 52, aug.optString("name"),
                "Level " + aug.optInt("level") + " of " + aug.optInt("maxLevel") + "  ·  " + cost
                        + (aug.optBoolean("canUpgrade") ? "  ·  Can be upgraded" : ""), active && !always);
        TextView state = Ui.text(getContext(), 26, active ? Ui.ENERGY : Ui.TEXT_DIM);
        state.setText(active ? "ON" : "OFF");
        row.addView(state);
        row.setOnClickListener(v -> {
            if (always) {
                sheet.openAugmentation(aug);
            } else {
                PanelBridge.send("aug " + aug.optLong("id"));
            }
        });
        row.setOnLongClickListener(v -> {
            sheet.openAugmentation(aug);
            return true;
        });
        return row;
    }
}
