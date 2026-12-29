package com.opende.deusex.panel;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/** The page a long press opens: the game's own description, and what can be done. */
@SuppressLint("ViewConstructor")
final class DetailSheet extends FrameLayout {
    private final TextView title;
    private final LinearLayout lines;
    private final LinearLayout actions;
    private final ScrollView scroll;
    private long id = -1;
    private String section = "";

    DetailSheet(Context context) {
        super(context);
        setBackground(new LayerDrawable(new Drawable[] {new ColorDrawable(Ui.BACKGROUND), Ui.frame(Frame.Kind.PANEL)}));
        setPadding(Ui.px(34), Ui.px(30), Ui.px(34), Ui.px(30));
        // Touches must not fall through to the tab underneath.
        setClickable(true);
        setVisibility(GONE);
        LinearLayout page = new LinearLayout(context);
        page.setOrientation(LinearLayout.VERTICAL);
        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        title = new GameText(context, Fonts.TITLE, 3);
        title.setTextColor(Ui.HEADER);
        header.addView(title, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        header.addView(Ui.button(context, "Close", this::close));
        page.addView(header);
        lines = new LinearLayout(context);
        lines.setOrientation(LinearLayout.VERTICAL);
        lines.setPadding(0, Ui.px(20), 0, Ui.px(20));
        scroll = new ScrollView(context);
        scroll.addView(lines);
        page.addView(scroll, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        actions = new LinearLayout(context);
        actions.setOrientation(LinearLayout.VERTICAL);
        page.addView(actions);
        addView(page);
    }

    void close() {
        id = -1;
        section = "";
        setVisibility(GONE);
    }

    boolean isOpen() {
        return id >= 0;
    }

    private void open(JSONObject subject, String fromSection, String name) {
        id = subject.optLong("id");
        section = fromSection;
        title.setText(name);
        lines.removeAllViews();
        actions.removeAllViews();
        scroll.scrollTo(0, 0);
        setVisibility(VISIBLE);
        PanelBridge.send("info " + id);
    }

    void openItem(JSONObject item) {
        open(item, "inventory", item.optString("name"));
        long itemId = id;
        LinearLayout row = row();
        if (item.optBoolean("canEquip")) {
            boolean held = item.optBoolean("held") || item.optBoolean("pending");
            add(row, held ? "Put away" : "Equip", "equip " + itemId);
        }
        if (item.optBoolean("canUse")) {
            add(row, "Use", "use " + itemId);
        }
        if (item.optBoolean("canChangeAmmo")) {
            add(row, "Change ammo", "ammo " + itemId);
        }
        if (item.optBoolean("canDrop")) {
            add(row, "Drop", "drop " + itemId);
            TextView label = Ui.text(getContext(), 3, Ui.TEXT_DIM);
            label.setText("Belt slot");
            label.setPadding(0, Ui.px(12), 0, Ui.px(8));
            actions.addView(label);
            LinearLayout slots = row();
            int current = item.optInt("belt", -1);
            for (int slot = 1; slot <= 9; slot++) {
                boolean here = slot == current;
                TextView button = add(slots, String.valueOf(slot), here ? "unassign " + itemId : "assign " + itemId + " " + slot);
                if (here) {
                    Ui.light(button, true);
                }
            }
        }
    }

    void openAugmentation(JSONObject aug) {
        open(aug, "augs", aug.optString("name"));
        LinearLayout row = row();
        if (!aug.optBoolean("always")) {
            add(row, aug.optBoolean("active") ? "Switch off" : "Switch on", "aug " + id);
        }
        if (aug.optBoolean("canUpgrade")) {
            add(row, "Upgrade with canister", "augup " + id);
        }
    }

    void openSkill(JSONObject skill) {
        open(skill, "skills", skill.optString("name"));
        if (skill.optBoolean("canUpgrade")) {
            add(row(), "Upgrade for " + skill.optInt("cost") + " points", "skillup " + id);
        }
    }

    void openConversation(JSONObject conversation) {
        open(conversation, "data", conversation.optString("who") + ", " + conversation.optString("where"));
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(getContext());
        row.setPadding(0, Ui.px(6), 0, Ui.px(6));
        actions.addView(row);
        return row;
    }

    private TextView add(LinearLayout row, String label, String command) {
        TextView button = Ui.button(getContext(), label, () -> {
            PanelBridge.send(command);
            close();
        });
        button.setPadding(Ui.px(6), Ui.px(8), Ui.px(6), Ui.px(8));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        params.setMargins(Ui.px(4), 0, Ui.px(4), 0);
        row.addView(button, params);
        return button;
    }

    /** The game's answer to the request that open() made. */
    void showInfo(JSONObject info) {
        if (info.optLong("id") != id) {
            return;
        }
        lines.removeAllViews();
        JSONArray list = info.optJSONArray("lines");
        for (int i = 0; list != null && i < list.length(); i++) {
            JSONObject line = list.optJSONObject(i);
            String label = line.optString("label");
            String text = line.optString("text");
            // The first line repeats the title.
            if (label.isEmpty() && text.contentEquals(title.getText())) {
                continue;
            }
            LinearLayout row = new LinearLayout(getContext());
            row.setPadding(0, 0, 0, Ui.px(10));
            if (!label.isEmpty()) {
                TextView name = Ui.text(getContext(), 3, Ui.HEADER);
                name.setText(label);
                row.addView(name, new LinearLayout.LayoutParams(Ui.px(330), LayoutParams.WRAP_CONTENT));
            }
            TextView body = Ui.text(getContext(), 3, line.optBoolean("strong") ? Ui.GOOD : Ui.TEXT);
            body.setText(text.trim());
            row.addView(body, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
            lines.addView(row);
        }
        JSONArray fits = info.optJSONArray("fits");
        if (fits != null) {
            for (int i = 0; i < fits.length(); i++) {
                JSONObject weapon = fits.optJSONObject(i);
                add(row(), "Fit to " + weapon.optString("name"), "mod " + id + " " + weapon.optLong("id"));
            }
            if (fits.length() == 0) {
                TextView none = Ui.text(getContext(), 3, Ui.TEXT_DIM);
                none.setText("You carry no weapon that can take this.");
                lines.addView(none);
            }
        }
    }

    /** Closes the page when its subject is no longer in the list it came from. */
    void checkStillThere(String fromSection, JSONObject data) {
        if (!isOpen() || !fromSection.equals(section)) {
            return;
        }
        JSONArray list = data.optJSONArray(section.equals("data") ? "conversations" : "items");
        for (int i = 0; list != null && i < list.length(); i++) {
            if (list.optJSONObject(i).optLong("id") == id) {
                return;
            }
        }
        close();
    }
}
