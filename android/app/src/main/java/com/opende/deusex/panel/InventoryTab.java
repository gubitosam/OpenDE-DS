package com.opende.deusex.panel;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/** The original's inventory grid, with ammunition and credits beside it. */
final class InventoryTab extends LinearLayout implements Tab {
    private final GridView grid;
    private final TextView credits;
    private final LinearLayout ammo;
    private String shownAmmo;

    InventoryTab(Context context, DetailSheet sheet) {
        super(context);
        FrameLayout window = new FrameLayout(context);
        window.setBackground(Ui.frame(Frame.Kind.PANEL));
        window.setPadding(Ui.px(28), Ui.px(26), Ui.px(28), Ui.px(26));
        grid = new GridView(context, sheet);
        window.addView(grid);
        addView(window, new LayoutParams(Ui.px(762), LayoutParams.MATCH_PARENT));

        LinearLayout side = new LinearLayout(context);
        side.setOrientation(VERTICAL);
        side.setBackground(Ui.frame(Frame.Kind.PANEL));
        side.setPadding(Ui.px(30), Ui.px(30), Ui.px(30), Ui.px(30));
        credits = Ui.heading(context, "");
        side.addView(credits);
        TextView title = Ui.heading(context, "Ammunition");
        title.setPadding(0, Ui.px(24), 0, Ui.px(12));
        side.addView(title);
        ammo = new LinearLayout(context);
        ammo.setOrientation(VERTICAL);
        ScrollView scroll = new ScrollView(context);
        scroll.addView(ammo);
        side.addView(scroll, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        TextView hint = Ui.text(context, 2, Ui.TEXT_DIM);
        hint.setText("Tap to equip or use.\nHold for details, belt and drop.");
        side.addView(hint);
        LayoutParams params = new LayoutParams(0, LayoutParams.MATCH_PARENT, 1);
        params.leftMargin = Ui.px(8);
        addView(side, params);
    }

    @Override
    public View view() {
        return this;
    }

    @Override
    public String section() {
        return "inventory";
    }

    @Override
    public void show(JSONObject data) {
        grid.show(data);
        credits.setText("Credits  " + data.optInt("credits"));
        JSONArray list = data.optJSONArray("ammo");
        String state = String.valueOf(list);
        if (state.equals(shownAmmo)) {
            return;
        }
        shownAmmo = state;
        ammo.removeAllViews();
        for (int i = 0; list != null && i < list.length(); i++) {
            JSONObject type = list.optJSONObject(i);
            LinearLayout row = new LinearLayout(getContext());
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            IconView icon = new IconView(getContext());
            icon.show(type.optString("icon"), 42, 37);
            row.addView(icon, new LayoutParams(Ui.px(84), Ui.px(74)));
            TextView text = Ui.text(getContext(), 2, Ui.TEXT);
            text.setText(type.optString("name") + "\n" + type.optInt("count") + " / " + type.optInt("max"));
            text.setPadding(Ui.px(16), 0, 0, 0);
            row.addView(text);
            ammo.addView(row);
        }
    }
}
