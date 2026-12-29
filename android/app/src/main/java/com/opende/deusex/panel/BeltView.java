package com.opende.deusex.panel;

import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/** The item belt: slots 1 to 9, then 0, in the order of the original's belt. */
final class BeltView extends LinearLayout {
    private final Slot[] slots = new Slot[10];

    BeltView(Context context) {
        super(context);
        setOrientation(HORIZONTAL);
        for (int i = 0; i < slots.length; i++) {
            int number = (i + 1) % 10;
            Slot slot = new Slot(context, number);
            slots[number] = slot;
            LayoutParams params = new LayoutParams(0, LayoutParams.MATCH_PARENT, 1);
            params.setMargins(Ui.px(4), 0, Ui.px(4), 0);
            addView(slot, params);
        }
    }

    void show(JSONArray belt) {
        for (int i = 0; i < slots.length; i++) {
            slots[i].show(belt == null ? null : belt.optJSONObject(i));
        }
    }

    private static final class Slot extends FrameLayout {
        private final TextView name;
        private final TextView count;
        private final IconView icon;
        private String shown;

        Slot(Context context, int number) {
            super(context);
            icon = new IconView(context);
            LayoutParams iconParams = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
            iconParams.setMargins(Ui.px(8), Ui.px(34), Ui.px(8), Ui.px(48));
            addView(icon, iconParams);
            TextView key = Ui.text(context, 24, Ui.TEXT_DIM);
            key.setText(String.valueOf(number));
            addView(key, at(Gravity.TOP | Gravity.LEFT));
            count = Ui.text(context, 15, Ui.ACCENT);
            count.setMaxLines(1);
            LayoutParams countParams = at(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            countParams.bottomMargin = Ui.px(28);
            addView(count, countParams);
            name = Ui.text(context, 17, Ui.TEXT);
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(1);
            name.setEllipsize(TextUtils.TruncateAt.END);
            LayoutParams params = at(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            addView(name, params);
            setOnClickListener(v -> PanelBridge.send("belt " + number));
            show(null);
        }

        private static LayoutParams at(int gravity) {
            LayoutParams params = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, gravity);
            int margin = Ui.px(8);
            params.setMargins(margin, margin, margin, margin);
            return params;
        }

        void show(JSONObject item) {
            String state = item == null ? "" : item.toString();
            if (state.equals(shown)) {
                return;
            }
            shown = state;
            boolean held = item != null && item.optBoolean("held");
            boolean pending = item != null && item.optBoolean("pending");
            name.setText(item == null ? "" : item.optString("name"));
            count.setText(item == null ? "" : item.optString("text"));
            icon.show(item == null ? null : item.optString("icon"), 42, 37);
            setBackground(Ui.pressable(held ? Ui.SURFACE_HIGH : Ui.SURFACE, held || pending ? Ui.ACCENT : Ui.LINE, 10));
            setEnabled(item != null);
            setAlpha(item == null ? 0.5f : 1);
        }
    }
}
