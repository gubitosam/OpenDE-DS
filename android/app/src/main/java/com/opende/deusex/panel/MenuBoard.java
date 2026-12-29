package com.opende.deusex.panel;

import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A menu of the original that moved to the panel: conversation choices, a keypad or a computer.
 * The original menu is still open in the game and does the work. This shows what is in it, in
 * the same order but with room for fingers, and sends each tap to the button it stands for.
 */
final class MenuBoard extends LinearLayout {
    /** Shows new contents in a view that is already there, so that a finger on it stays on it. */
    private interface Update {
        void with(JSONObject item);
    }

    private final Map<Long, Update> updates = new HashMap<>();
    private String shape = "";
    private long focusedEdit = -1;

    MenuBoard(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setBackground(new LayerDrawable(new Drawable[] {new ColorDrawable(Ui.BACKGROUND), Ui.frame(Frame.Kind.PANEL)}));
        setPadding(Ui.px(28), Ui.px(26), Ui.px(28), Ui.px(26));
        // Nothing below may be tapped through the gaps.
        setClickable(true);
        setVisibility(GONE);
    }

    void show(JSONObject menu) {
        String kind = menu.optString("kind");
        JSONArray items = menu.optJSONArray("items");
        if (kind.isEmpty() || items == null || items.length() == 0) {
            close();
            return;
        }
        noteFocus(items);
        String newShape = shapeOf(kind, items);
        if (!newShape.equals(shape)) {
            shape = newShape;
            build(kind, items);
        }
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            Update update = updates.get(item.optLong("id"));
            if (update != null) {
                update.with(item);
            }
        }
        setVisibility(VISIBLE);
    }

    void close() {
        shape = "";
        updates.clear();
        removeAllViews();
        setVisibility(GONE);
    }

    private void noteFocus(JSONArray items) {
        long first = -1;
        focusedEdit = -1;
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item.optString("type").equals("edit") && item.optBoolean("editable")) {
                first = first < 0 ? item.optLong("id") : first;
                if (item.optBoolean("focused")) {
                    focusedEdit = item.optLong("id");
                }
            }
        }
        focusedEdit = focusedEdit < 0 ? first : focusedEdit;
    }

    private static String shapeOf(String kind, JSONArray items) {
        StringBuilder shape = new StringBuilder(kind);
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            shape.append(' ').append(item.optLong("id")).append('@').append(item.optInt("x")).append(',').append(item.optInt("y"));
        }
        return shape.toString();
    }

    private void build(String kind, JSONArray items) {
        removeAllViews();
        updates.clear();
        boolean choices = kind.equals("choices");
        LinearLayout top = new LinearLayout(getContext());
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.heading(getContext(), title(kind));
        top.addView(title, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        if (!choices) {
            top.addView(Ui.button(getContext(), "Close", () -> PanelBridge.send("close")));
        }
        addView(top, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.px(84)));

        List<JSONObject> main = new ArrayList<>();
        List<JSONObject> side = new ArrayList<>();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            (item.optBoolean("side") ? side : main).add(item);
        }
        LinearLayout columns = new LinearLayout(getContext());
        if (!main.isEmpty()) {
            addColumn(columns, main, kind, 2);
        }
        if (!side.isEmpty()) {
            addColumn(columns, side, kind, 1);
        }
        LayoutParams columnParams = new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1);
        columnParams.topMargin = Ui.px(12);
        addView(columns, columnParams);

        if (focusedEdit >= 0) {
            addView(new KeyboardView(getContext(), new KeyboardView.Keys() {
                @Override
                public void type(char character) {
                    PanelBridge.send("type " + focusedEdit + " " + (int) character);
                }

                @Override
                public void erase() {
                    PanelBridge.send("erase " + focusedEdit);
                }

                @Override
                public void enter() {
                    PanelBridge.send("enter " + focusedEdit);
                }
            }));
        }
    }

    private static String title(String kind) {
        switch (kind) {
            case "choices":
                return "Your answer";
            case "keypad":
                return "Keypad";
            case "security":
                return "Security. Cameras are on the game screen.";
            default:
                return "Computer";
        }
    }

    private void addColumn(LinearLayout columns, List<JSONObject> items, String kind, float weight) {
        LinearLayout column = new LinearLayout(getContext());
        column.setOrientation(VERTICAL);
        boolean fills = kind.equals("keypad");
        for (List<JSONObject> line : lines(items)) {
            LinearLayout row = new LinearLayout(getContext());
            row.setGravity(Gravity.CENTER_VERTICAL);
            int height = ViewGroup.LayoutParams.WRAP_CONTENT;
            float grow = 0;
            for (JSONObject item : line) {
                String type = item.optString("type");
                boolean tall = type.equals("list") || type.equals("page") || (fills && type.equals("button"));
                LayoutParams params = new LayoutParams(0, type.equals("bar") ? Ui.px(70) : tall ? LayoutParams.MATCH_PARENT : LayoutParams.WRAP_CONTENT, Math.max(20, item.optInt("w")));
                params.setMargins(Ui.px(4), Ui.px(4), Ui.px(4), Ui.px(4));
                row.addView(make(item, kind), params);
                if (tall) {
                    height = 0;
                    grow = Math.max(grow, fills ? 1 : Math.max(20, item.optInt("h")));
                }
            }
            column.addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, height, grow));
        }
        View content = column;
        if (!hasTall(column)) {
            // Only short things: let them scroll if there are too many.
            ScrollView scroll = new ScrollView(getContext());
            scroll.addView(column);
            content = scroll;
        }
        LayoutParams params = new LayoutParams(0, LayoutParams.MATCH_PARENT, weight);
        params.setMargins(Ui.px(6), 0, Ui.px(6), 0);
        columns.addView(content, params);
    }

    private static boolean hasTall(LinearLayout column) {
        for (int i = 0; i < column.getChildCount(); i++) {
            if (((LayoutParams) column.getChildAt(i).getLayoutParams()).weight > 0) {
                return true;
            }
        }
        return false;
    }

    /** Things at about the same height in the original go on one line, from left to right. */
    private static List<List<JSONObject>> lines(List<JSONObject> items) {
        List<JSONObject> sorted = new ArrayList<>(items);
        sorted.sort((a, b) -> Integer.compare(a.optInt("y"), b.optInt("y")));
        List<List<JSONObject>> lines = new ArrayList<>();
        int end = Integer.MIN_VALUE;
        for (JSONObject item : sorted) {
            int middle = item.optInt("y") + item.optInt("h") / 2;
            if (lines.isEmpty() || middle >= end) {
                lines.add(new ArrayList<>());
                end = item.optInt("y") + item.optInt("h");
            }
            lines.get(lines.size() - 1).add(item);
        }
        for (List<JSONObject> line : lines) {
            line.sort((a, b) -> Integer.compare(a.optInt("x"), b.optInt("x")));
        }
        return lines;
    }

    private View make(JSONObject item, String kind) {
        long id = item.optLong("id");
        switch (item.optString("type")) {
            case "button":
                return button(id, kind);
            case "edit":
                return edit(id);
            case "list":
                return list(id, item.optLong("list"));
            case "page":
                return page(id);
            case "bar": {
                MeterView bar = new MeterView(getContext(), "");
                updates.put(id, now -> bar.show(Math.round(now.optDouble("value") * 100), 100));
                return bar;
            }
            default: {
                GameText text = Ui.text(getContext(), 3, Ui.TEXT);
                updates.put(id, now -> text.setText(kind.equals("keypad") ? now.optString("text").replace('*', '\u25cf').replace('~', '\u25cb') : now.optString("text")));
                if (kind.equals("keypad")) {
                    text.setFont(Fonts.TITLE, 5);
                    text.setBackground(Ui.frame(Frame.Kind.BOX));
                    text.setPadding(0, Ui.px(12), 0, Ui.px(12));
                    text.setGravity(Gravity.CENTER);
                }
                return text;
            }
        }
    }

    private View button(long id, String kind) {
        GameText button = Ui.button(getContext(), "", () -> PanelBridge.send("press " + id));
        boolean choice = kind.equals("choices");
        Frame.Kind frame = kind.equals("keypad") ? Frame.Kind.KEY : Frame.Kind.BUTTON;
        if (choice) {
            button.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
            button.setMinHeight(Ui.px(120));
        }
        if (kind.equals("keypad")) {
            button.setFont(Fonts.HUGE, 3);
            button.setPadding(0, 0, 0, 0);
        }
        button.setBackground(Ui.frame(frame));
        updates.put(id, now -> {
            String text = now.optString("text");
            // The original marks every choice with a tilde.
            button.setText(choice && text.startsWith("~ ") ? text.substring(2) : text);
            boolean focused = now.optBoolean("focused");
            if (focused != (button.getTag() != null)) {
                button.setTag(focused ? "focused" : null);
                button.setBackground(new Frame(frame, focused));
            }
            button.setTextColor(now.optBoolean("on") ? Ui.GOOD : Ui.BUTTON_TEXT);
            Ui.enable(button, now.optBoolean("enabled"));
        });
        return button;
    }

    private View edit(long id) {
        TextView edit = Ui.text(getContext(), 3, Ui.HEADER);
        edit.setSingleLine();
        edit.setGravity(Gravity.CENTER_VERTICAL);
        edit.setMinHeight(Ui.px(72));
        edit.setPadding(Ui.px(16), 0, Ui.px(16), 0);
        updates.put(id, now -> {
            boolean editable = now.optBoolean("editable");
            boolean focused = editable && id == focusedEdit;
            edit.setText(now.optString("text") + (focused ? "_" : ""));
            edit.setBackground(Ui.outline(focused ? Ui.HEADER : editable ? Ui.LINE : Ui.mix(0.3f)));
            edit.setOnClickListener(editable ? v -> PanelBridge.send("focus " + id) : null);
        });
        return edit;
    }

    private View page(long id) {
        TextView text = Ui.text(getContext(), 3, Ui.TEXT);
        text.setPadding(Ui.px(16), Ui.px(12), Ui.px(16), Ui.px(12));
        ScrollView scroll = new ScrollView(getContext());
        scroll.setBackground(Ui.frame(Frame.Kind.BOX));
        scroll.addView(text);
        updates.put(id, now -> {
            String words = now.optString("text");
            if (!words.contentEquals(text.getText())) {
                text.setText(words);
                scroll.scrollTo(0, 0);
            }
        });
        return scroll;
    }

    private View list(long id, long listId) {
        LinearLayout rows = new LinearLayout(getContext());
        rows.setOrientation(VERTICAL);
        ScrollView scroll = new ScrollView(getContext());
        scroll.setBackground(Ui.frame(Frame.Kind.BOX));
        scroll.addView(rows);
        String[] shown = new String[1];
        updates.put(id, now -> {
            JSONArray list = now.optJSONArray("rows");
            String state = String.valueOf(list);
            if (state.equals(shown[0])) {
                return;
            }
            shown[0] = state;
            rows.removeAllViews();
            for (int i = 0; list != null && i < list.length(); i++) {
                JSONObject row = list.optJSONObject(i);
                boolean selected = row.optBoolean("selected");
                GameText line = Ui.button(getContext(), row.optString("text"), () -> PanelBridge.send("row " + listId + " " + row.optInt("row")));
                line.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
                line.setFont(Fonts.SMALL, 3);
                Ui.light(line, selected);
                rows.addView(line, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
            }
        });
        return scroll;
    }
}
