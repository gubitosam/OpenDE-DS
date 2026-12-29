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

/** The original's list of skills. Points cannot be taken back, so upgrading asks for a second, separate tap. */
@SuppressLint("ViewConstructor")
final class SkillsTab extends LinearLayout implements Tab {
    private static final int LEVEL_WIDTH = 220;
    private static final int COST_WIDTH = 160;

    private final DetailSheet sheet;
    private final TextView points;
    private final LinearLayout list;
    private String shown;

    SkillsTab(Context context, DetailSheet sheet) {
        super(context);
        this.sheet = sheet;
        setOrientation(VERTICAL);
        setBackground(Ui.frame(Frame.Kind.PANEL));
        setPadding(Ui.px(32), Ui.px(26), Ui.px(32), Ui.px(26));
        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.px(8), 0, Ui.px(24), 0);
        points = Ui.heading(context, "");
        header.addView(points, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        header.addView(column("Skill Level"), new LayoutParams(Ui.px(LEVEL_WIDTH + 80), LayoutParams.WRAP_CONTENT));
        TextView needed = column("Points Needed");
        needed.setGravity(Gravity.RIGHT);
        header.addView(needed, new LayoutParams(Ui.px(COST_WIDTH), LayoutParams.WRAP_CONTENT));
        addView(header, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.px(44)));
        list = new LinearLayout(context);
        list.setOrientation(VERTICAL);
        ScrollView scroll = new ScrollView(context);
        scroll.addView(list);
        addView(scroll, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
    }

    private TextView column(String name) {
        TextView view = Ui.text(getContext(), 2, Ui.TEXT);
        view.setText(name);
        return view;
    }

    @Override
    public View view() {
        return this;
    }

    @Override
    public String section() {
        return "skills";
    }

    @Override
    public void show(JSONObject data) {
        points.setText("Skill Points  " + data.optInt("points"));
        JSONArray items = data.optJSONArray("items");
        String state = String.valueOf(items);
        if (state.equals(shown)) {
            return;
        }
        shown = state;
        list.removeAllViews();
        for (int i = 0; items != null && i < items.length(); i++) {
            LayoutParams params = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(69));
            params.bottomMargin = Ui.px(3);
            list.addView(makeRow(items.optJSONObject(i)), params);
        }
    }

    private View makeRow(JSONObject skill) {
        Context context = getContext();
        int level = skill.optInt("level");
        boolean canUpgrade = skill.optBoolean("canUpgrade");
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.px(8), 0, Ui.px(24), 0);
        row.setBackground(Ui.frame(Frame.Kind.BUTTON));
        IconView icon = new IconView(context);
        icon.show(skill.optString("icon"), 24, 24);
        row.addView(icon, new LayoutParams(Ui.px(60), Ui.px(60)));
        TextView name = Ui.heading(context, skill.optString("name"));
        name.setPadding(Ui.px(18), 0, 0, 0);
        name.setSingleLine();
        row.addView(name, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        TextView levelName = Ui.text(context, 3, Ui.TEXT);
        levelName.setText(skill.optString("levelName"));
        row.addView(levelName, new LayoutParams(Ui.px(LEVEL_WIDTH), LayoutParams.WRAP_CONTENT));
        row.addView(new LevelView(context, level + 1), new LayoutParams(Ui.px(80), Ui.px(15)));
        TextView cost = Ui.text(context, 3, canUpgrade ? Ui.GOOD : Ui.TEXT);
        cost.setText(level >= 3 ? "N/A" : String.valueOf(skill.optInt("cost")));
        cost.setGravity(Gravity.RIGHT);
        row.addView(cost, new LayoutParams(Ui.px(COST_WIDTH), LayoutParams.WRAP_CONTENT));
        row.setOnClickListener(v -> sheet.openSkill(skill));
        return row;
    }
}
