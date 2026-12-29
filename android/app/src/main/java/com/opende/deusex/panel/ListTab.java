package com.opende.deusex.panel;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/** A header and a scrolling list that is rebuilt only when its data changes. */
abstract class ListTab extends LinearLayout implements Tab {
    final LinearLayout header;
    final LinearLayout list;
    private String shown;

    ListTab(Context context) {
        super(context);
        setOrientation(VERTICAL);
        header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, Ui.px(16));
        addView(header);
        list = new LinearLayout(context);
        list.setOrientation(VERTICAL);
        ScrollView scroll = new ScrollView(context);
        scroll.addView(list);
        addView(scroll, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
    }

    @Override
    public View view() {
        return this;
    }

    @Override
    public void show(JSONObject data) {
        showHeader(data);
        JSONArray items = data.optJSONArray("items");
        String state = String.valueOf(items);
        if (state.equals(shown)) {
            return;
        }
        shown = state;
        list.removeAllViews();
        for (int i = 0; items != null && i < items.length(); i++) {
            LayoutParams params = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.bottomMargin = Ui.px(8);
            list.addView(makeRow(items.optJSONObject(i)), params);
        }
    }

    abstract void showHeader(JSONObject data);

    abstract View makeRow(JSONObject item);

    /** An icon (iconSize is the used part of its texture), a title over a smaller line, and room for one more view at the right. */
    LinearLayout row(String icon, int iconSize, String title, String subtitle, boolean lit) {
        Context context = getContext();
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.px(92));
        row.setPadding(Ui.px(16), Ui.px(8), Ui.px(16), Ui.px(8));
        row.setBackground(Ui.pressable(lit ? Ui.SURFACE_HIGH : Ui.SURFACE, lit ? Ui.ENERGY : Ui.LINE, 10));
        IconView picture = new IconView(context);
        picture.show(icon, iconSize, iconSize);
        row.addView(picture, new LayoutParams(Ui.px(68), Ui.px(68)));
        LinearLayout words = new LinearLayout(context);
        words.setOrientation(VERTICAL);
        words.setPadding(Ui.px(20), 0, Ui.px(20), 0);
        TextView name = Ui.text(context, 28, Ui.TEXT);
        name.setText(title);
        words.addView(name);
        TextView small = Ui.text(context, 21, Ui.TEXT_DIM);
        small.setText(subtitle);
        small.setPadding(0, Ui.px(6), 0, 0);
        words.addView(small);
        row.addView(words, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        return row;
    }
}
