package com.opende.deusex.panel;

import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/** What the player just picked up, for as long as the original announces it. */
final class PickupBar extends LinearLayout {
    private String shown = "";

    PickupBar(Context context) {
        super(context);
        setGravity(Gravity.CENTER_VERTICAL);
        setBackground(new LayerDrawable(new Drawable[] {new ColorDrawable(Ui.BACKGROUND), Ui.frame(Frame.Kind.PANEL)}));
        setPadding(Ui.px(36), Ui.px(28), Ui.px(36), Ui.px(28));
        setVisibility(GONE);
    }

    void show(JSONArray items) {
        int count = items == null ? 0 : items.length();
        setVisibility(count > 0 ? VISIBLE : GONE);
        String state = String.valueOf(items);
        if (state.equals(shown)) {
            return;
        }
        shown = state;
        removeAllViews();
        if (count > 0) {
            addView(Ui.heading(getContext(), "Received"));
        }
        for (int i = 0; i < count; i++) {
            JSONObject item = items.optJSONObject(i);
            IconView icon = new IconView(getContext());
            icon.show(item.optString("icon"), 42, 37);
            LayoutParams params = new LayoutParams(Ui.px(84), Ui.px(74));
            params.leftMargin = Ui.px(24);
            addView(icon, params);
            TextView name = Ui.text(getContext(), 3, Ui.TEXT);
            name.setText(item.optString("text"));
            name.setPadding(Ui.px(8), 0, 0, 0);
            addView(name);
        }
    }
}
