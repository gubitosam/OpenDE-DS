package com.opende.deusex.panel;

import android.content.Context;
import android.content.SharedPreferences;

/** What the player chose for the panel. Kept apart from the game's own settings. */
final class Settings {
    /** The same numbers as panel::HudPart in src/panel/game_hud.h. */
    static final int HUD_BELT = 1;
    static final int HUD_HEALTH = 2;
    static final int HUD_AMMO = 4;
    static final int HUD_ACTIVE_ITEMS = 8;

    /** The same numbers as panel::MovedMenu in src/panel/menus.h. */
    static final int MENU_CHOICES = 1;
    static final int MENU_PICKUPS = 2;
    static final int MENU_KEYPADS = 4;
    static final int MENU_COMPUTERS = 8;
    static final int MENU_HACKING = 16;
    static final int MENU_ALL = 31;

    private static final String MOVED_MENUS = "moved_menus";
    private static final String HIDDEN_HUD = "hidden_hud";
    private static final String BRIGHTNESS = "brightness";
    private static final String TAB = "tab";

    private final SharedPreferences store;

    Settings(Context context) {
        store = context.getSharedPreferences("panel", Context.MODE_PRIVATE);
    }

    int hiddenHud() {
        return store.getInt(HIDDEN_HUD, 0);
    }

    void setHiddenHud(int parts) {
        store.edit().putInt(HIDDEN_HUD, parts).apply();
    }

    int movedMenus() {
        return store.getInt(MOVED_MENUS, 0);
    }

    void setMovedMenus(int menus) {
        store.edit().putInt(MOVED_MENUS, menus).apply();
    }

    /** Percent. */
    int brightness() {
        return store.getInt(BRIGHTNESS, 100);
    }

    void setBrightness(int percent) {
        store.edit().putInt(BRIGHTNESS, percent).apply();
    }

    /** The tab to open first: the one that was open last. */
    int tab() {
        return store.getInt(TAB, 0);
    }

    void setTab(int tab) {
        store.edit().putInt(TAB, tab).apply();
    }
}
