package com.opende.deusex.panel;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

/** The panel's own settings. */
final class SettingsTab extends ScrollView implements Tab {
    private static final int[] LEVELS = {100, 75, 50, 25};

    private final Settings settings;
    private final LinearLayout list;
    private final Runnable changed;

    /** changed runs after every change, and blank turns the panel dark. */
    SettingsTab(Context context, Settings settings, Runnable changed, Runnable blank) {
        super(context);
        this.settings = settings;
        this.changed = changed;
        list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        addView(list);

        heading("HIDE ON THE GAME SCREEN");
        note("Only while this panel is on. The game's own HUD options stay as they are.");
        LinearLayout first = line();
        hudToggle(first, "Item belt", Settings.HUD_BELT);
        hudToggle(first, "Health and air", Settings.HUD_HEALTH);
        LinearLayout second = line();
        hudToggle(second, "Ammunition", Settings.HUD_AMMO);
        hudToggle(second, "Active augs and gear", Settings.HUD_ACTIVE_ITEMS);

        heading("PANEL BRIGHTNESS");
        LinearLayout levels = line();
        TextView[] buttons = new TextView[LEVELS.length];
        for (int i = 0; i < LEVELS.length; i++) {
            int level = LEVELS[i];
            buttons[i] = Ui.button(context, level + "%", () -> {
                settings.setBrightness(level);
                markLevel(buttons);
                changed.run();
            });
            add(levels, buttons[i]);
        }
        markLevel(buttons);

        heading("DARK PANEL");
        note("Turns the panel black until you touch it. Hidden parts of the HUD come back meanwhile.");
        add(line(), Ui.button(context, "Go dark", blank));
    }

    private void markLevel(TextView[] buttons) {
        for (int i = 0; i < buttons.length; i++) {
            mark(buttons[i], settings.brightness() == LEVELS[i]);
        }
    }

    private static void mark(TextView button, boolean on) {
        button.setBackground(Ui.pressable(on ? Ui.SURFACE_HIGH : Ui.SURFACE, on ? Ui.ACCENT : Ui.LINE, 10));
        button.setTextColor(on ? Ui.ACCENT : Ui.TEXT);
    }

    private void hudToggle(LinearLayout line, String name, int part) {
        TextView[] button = new TextView[1];
        button[0] = Ui.button(getContext(), "", () -> {
            settings.setHiddenHud(settings.hiddenHud() ^ part);
            markToggle(button[0], name, part);
            changed.run();
        });
        markToggle(button[0], name, part);
        add(line, button[0]);
    }

    private void markToggle(TextView button, String name, int part) {
        boolean hidden = (settings.hiddenHud() & part) != 0;
        button.setText(name + (hidden ? ": hidden" : ": shown"));
        mark(button, hidden);
    }

    private void heading(String title) {
        TextView view = Ui.heading(getContext(), title);
        view.setPadding(0, Ui.px(16), 0, Ui.px(10));
        list.addView(view);
    }

    private void note(String text) {
        TextView view = Ui.text(getContext(), 22, Ui.TEXT_DIM);
        view.setText(text);
        view.setPadding(0, 0, 0, Ui.px(12));
        list.addView(view);
    }

    private LinearLayout line() {
        LinearLayout line = new LinearLayout(getContext());
        line.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(88));
        params.bottomMargin = Ui.px(12);
        list.addView(line, params);
        return line;
    }

    private static void add(LinearLayout line, View view) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
        params.setMargins(Ui.px(4), 0, Ui.px(4), 0);
        line.addView(view, params);
    }

    @Override
    public View view() {
        return this;
    }

    @Override
    public String section() {
        return "";
    }

    @Override
    public void show(JSONObject data) {
        // Nothing here comes from the game.
    }
}
