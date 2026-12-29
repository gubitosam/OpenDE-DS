package com.opende.deusex.panel;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

/** Skill levels. Points cannot be taken back, so upgrading asks for a second, separate tap. */
@SuppressLint("ViewConstructor")
final class SkillsTab extends ListTab {
    private final DetailSheet sheet;
    private final TextView points;

    SkillsTab(Context context, DetailSheet sheet) {
        super(context);
        this.sheet = sheet;
        points = Ui.text(context, 32, Ui.ACCENT);
        header.addView(points);
    }

    @Override
    public String section() {
        return "skills";
    }

    @Override
    void showHeader(JSONObject data) {
        points.setText("Skill points available: " + data.optInt("points"));
    }

    @Override
    View makeRow(JSONObject skill) {
        int level = skill.optInt("level");
        String cost = level >= 3 ? "Highest level" : "Next level costs " + skill.optInt("cost");
        LinearLayout row = row(skill.optString("icon"), 24, skill.optString("name"), cost, false);
        TextView state = Ui.text(getContext(), 24, level > 0 ? Ui.GOOD : Ui.TEXT_DIM);
        state.setText(skill.optString("levelName"));
        row.addView(state);
        if (skill.optBoolean("canUpgrade")) {
            TextView more = Ui.text(getContext(), 34, Ui.ACCENT);
            more.setText("  ▲");
            row.addView(more);
        }
        row.setOnClickListener(v -> sheet.openSkill(skill));
        return row;
    }
}
