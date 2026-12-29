package com.opende.deusex.panel;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** The panel's own settings. */
final class SettingsTab extends ScrollView implements Tab {
    private static final int[] LEVELS = {100, 75, 50, 25};

    private final Settings settings;
    private final LinearLayout list;
    private final Runnable changed;
    private final List<Runnable> menuMarks = new ArrayList<>();

    /** changed runs after every change, and blank turns the panel dark. */
    SettingsTab(Context context, Settings settings, Runnable changed, Runnable blank) {
        super(context);
        this.settings = settings;
        this.changed = changed;
        list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setBackground(Ui.frame(Frame.Kind.PANEL));
        list.setPadding(Ui.px(32), Ui.px(24), Ui.px(32), Ui.px(24));
        setFillViewport(true);
        addView(list);

        heading("Hide on the game screen");
        note("Only while this panel is on. The game's own HUD options stay as they are.");
        LinearLayout first = line();
        hudToggle(first, "Item belt", Settings.HUD_BELT);
        hudToggle(first, "Health and air", Settings.HUD_HEALTH);
        LinearLayout second = line();
        hudToggle(second, "Ammunition", Settings.HUD_AMMO);
        hudToggle(second, "Active augs and gear", Settings.HUD_ACTIVE_ITEMS);

        heading("Move to this panel");
        note("Off means the original menu on the game screen. Deus Ex has no loot menu, so items picked up are only announced.");
        LinearLayout talk = line();
        menuToggle(talk, "Conversation choices", Settings.MENU_CHOICES);
        menuToggle(talk, "Items picked up", Settings.MENU_PICKUPS);
        LinearLayout devices = line();
        menuToggle(devices, "Keypads", Settings.MENU_KEYPADS);
        menuToggle(devices, "Computers, ATMs", Settings.MENU_COMPUTERS);
        menuToggle(devices, "Hacking", Settings.MENU_HACKING);
        LinearLayout presets = line();
        add(presets, Ui.button(context, "All on", () -> setMenus(Settings.MENU_ALL)));
        add(presets, Ui.button(context, "All off", () -> setMenus(0)));

        heading("Panel brightness");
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

        heading("Dark panel");
        note("Turns the panel black until you touch it. Hidden parts of the HUD come back meanwhile.");
        add(line(), Ui.button(context, "Go dark", blank));
    }

    private void markLevel(TextView[] buttons) {
        for (int i = 0; i < buttons.length; i++) {
            mark(buttons[i], settings.brightness() == LEVELS[i]);
        }
    }

    private static void mark(TextView button, boolean on) {
        Ui.light(button, on);
    }

    /** The original's check box in front of the words. */
    private static void check(TextView button, boolean on) {
        Ui.light(button, on);
        button.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        button.setCompoundDrawables(new CheckBox(on), null, null, null);
        button.setCompoundDrawablePadding(Ui.px(14));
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
        button.setText(name);
        check(button, (settings.hiddenHud() & part) != 0);
    }

    private void menuToggle(LinearLayout line, String name, int menu) {
        TextView button = Ui.button(getContext(), "", () -> setMenus(settings.movedMenus() ^ menu));
        add(line, button);
        menuMarks.add(() -> {
            button.setText(name);
            check(button, (settings.movedMenus() & menu) != 0);
        });
        menuMarks.get(menuMarks.size() - 1).run();
    }

    private void setMenus(int menus) {
        settings.setMovedMenus(menus);
        for (Runnable mark : menuMarks) {
            mark.run();
        }
        changed.run();
    }

    private void heading(String title) {
        TextView view = Ui.heading(getContext(), title);
        view.setPadding(0, Ui.px(12), 0, Ui.px(6));
        list.addView(view);
    }

    private void note(String text) {
        TextView view = Ui.text(getContext(), 2, Ui.TEXT);
        view.setText(text);
        view.setPadding(0, 0, 0, Ui.px(8));
        list.addView(view);
    }

    private LinearLayout line() {
        LinearLayout line = new LinearLayout(getContext());
        line.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(80));
        params.bottomMargin = Ui.px(6);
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
