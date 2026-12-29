package com.opende.deusex.panel;

import android.annotation.SuppressLint;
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

/** Goals, notes, past conversations and the collected images. */
@SuppressLint("ViewConstructor")
final class DataTab extends LinearLayout implements Tab {
    private static final String[] PAGES = {"Goals", "Notes", "Conversations", "Images"};
    private static final String[] KEYS = {"goals", "notes", "conversations", "images"};

    private final DetailSheet sheet;
    private final TextView[] buttons = new TextView[PAGES.length];
    private final LinearLayout list;
    private final ScrollView scroll;
    private final ImageBoard board;
    private JSONObject data = new JSONObject();
    private int page;
    private String shown;

    DataTab(Context context, DetailSheet sheet) {
        super(context);
        this.sheet = sheet;
        setOrientation(VERTICAL);
        LinearLayout pages = new LinearLayout(context);
        for (int i = 0; i < PAGES.length; i++) {
            int index = i;
            buttons[i] = Ui.button(context, PAGES[i], () -> open(index));
            LayoutParams params = new LayoutParams(0, Ui.px(78), PAGES[i].length() + 2);
            params.setMargins(Ui.px(3), 0, Ui.px(3), Ui.px(6));
            buttons[i].setPadding(0, 0, Ui.px(6), 0);
            pages.addView(buttons[i], params);
        }
        addView(pages);
        FrameLayout body = new FrameLayout(context);
        body.setBackground(Ui.frame(Frame.Kind.PANEL));
        body.setPadding(Ui.px(30), Ui.px(26), Ui.px(30), Ui.px(26));
        list = new LinearLayout(context);
        list.setOrientation(VERTICAL);
        scroll = new ScrollView(context);
        scroll.addView(list);
        body.addView(scroll);
        board = new ImageBoard(context);
        body.addView(board);
        addView(body, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        open(0);
    }

    @Override
    public View view() {
        return this;
    }

    @Override
    public String section() {
        return "data";
    }

    @Override
    public void show(JSONObject newData) {
        data = newData;
        refresh();
    }

    private void open(int index) {
        page = index;
        shown = null;
        for (int i = 0; i < buttons.length; i++) {
            Ui.light(buttons[i], i == index);
        }
        scroll.scrollTo(0, 0);
        refresh();
    }

    private void refresh() {
        JSONArray items = data.optJSONArray(KEYS[page]);
        String state = String.valueOf(items);
        if (state.equals(shown)) {
            return;
        }
        shown = state;
        boolean images = page == 3 && items != null && items.length() > 0;
        board.setVisibility(images ? VISIBLE : GONE);
        scroll.setVisibility(images ? GONE : VISIBLE);
        if (images) {
            board.show(items);
            return;
        }
        list.removeAllViews();
        if (page == 0) {
            goals(items, true, "Primary Goals");
            goals(items, false, "Secondary Goals");
            return;
        }
        for (int i = 0; items != null && i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (page == 1) {
                add(item.optString("text"), Ui.TEXT);
            } else {
                TextView row = add(item.optString("who") + "\n" + item.optString("where")
                        + (item.optBoolean("infolink") ? ", Infolink" : ""), Ui.TEXT);
                row.setBackground(Ui.frame(Frame.Kind.BUTTON));
                row.setOnClickListener(v -> sheet.openConversation(item));
            }
        }
        if (list.getChildCount() == 0) {
            add("Nothing here yet", Ui.TEXT_DIM);
        }
    }

    private void goals(JSONArray items, boolean primary, String title) {
        TextView heading = Ui.heading(getContext(), title);
        heading.setPadding(0, Ui.px(8), 0, Ui.px(12));
        list.addView(heading);
        int before = list.getChildCount();
        // Open goals first.
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; items != null && i < items.length(); i++) {
                JSONObject goal = items.optJSONObject(i);
                if (goal.optBoolean("primary") == primary && goal.optBoolean("completed") == (pass == 1)) {
                    add(goal.optString("text") + (pass == 1 ? "  [Completed]" : ""), pass == 1 ? Ui.TEXT_DIM : Ui.TEXT);
                }
            }
        }
        if (list.getChildCount() == before) {
            add("None", Ui.TEXT_DIM);
        }
    }

    private TextView add(String text, int color) {
        TextView row = Ui.text(getContext(), 3, color);
        row.setText(text);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.px(18), Ui.px(14), Ui.px(18), Ui.px(14));
        row.setBackground(Ui.frame(Frame.Kind.BOX));
        LayoutParams params = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = Ui.px(8);
        list.addView(row, params);
        return row;
    }
}
