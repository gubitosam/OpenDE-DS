package com.opende.deusex.panel;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

/** Everything on the second screen: the tab bar and the current tab, or a waiting message. */
final class PanelView extends FrameLayout implements PanelBridge.Listener {
    private static final String[] NAMES = {"HUD", "Inventory", "Augs", "Health", "Skills", "Data", "Setup"};

    private static final int SETTINGS_TAB = 6;

    private final Runnable newTheme;
    private final Settings settings;
    private final MenuBoard board;
    private final PickupBar pickups;
    private final TypingBoard typing;
    /** Black, over everything: see-through for the brightness, solid for the dark panel. */
    private final View shade;
    private boolean attached;
    private boolean dark;
    private final LinearLayout content;
    private final TextView status;
    private final TextView waiting;
    private final FrameLayout pages;
    private final DetailSheet sheet;
    /** In the order of panel::Tab in src/panel/host.h, then the settings. */
    private final Tab[] tabs;
    private final TextView[] buttons = new TextView[NAMES.length];

    /** newTheme runs when the colours changed and the panel has to be made again. */
    PanelView(Context context, Runnable newTheme) {
        super(context);
        this.newTheme = newTheme;
        settings = new Settings(context);
        Ui.measure(context);
        setBackgroundColor(Ui.BACKGROUND);
        int margin = Ui.px(20);
        setPadding(margin, margin, margin, margin);

        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(context);
        for (int i = 0; i < NAMES.length; i++) {
            int index = i;
            buttons[i] = Ui.button(context, NAMES[i], () -> select(index));
            buttons[i].setPadding(0, 0, Ui.px(6), 0);
            // Room by the length of the word, like the original's own row of tabs.
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, Ui.px(84), NAMES[i].length() + 1.6f);
            params.setMargins(Ui.px(2), 0, Ui.px(2), 0);
            bar.addView(buttons[i], params);
        }
        content.addView(bar);
        status = Ui.text(context, 2, Ui.WARN);
        status.setGravity(Gravity.CENTER);
        content.addView(status, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, Ui.px(28)));

        sheet = new DetailSheet(context);
        tabs = new Tab[] {
            new HudTab(context),
            new InventoryTab(context, sheet),
            new AugsTab(context, sheet),
            new HealthTab(context),
            new SkillsTab(context, sheet),
            new DataTab(context, sheet),
            new SettingsTab(context, settings, this::applySettings, () -> setDark(true)),
        };
        pages = new FrameLayout(context);
        for (Tab tab : tabs) {
            pages.addView(tab.view());
        }
        pages.addView(sheet);
        content.addView(pages, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        addView(content);

        board = new MenuBoard(context);
        addView(board, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        pickups = new PickupBar(context);
        LayoutParams pickupParams = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        pickupParams.bottomMargin = Ui.px(170);
        addView(pickups, pickupParams);

        waiting = Ui.heading(context, "");
        waiting.setGravity(Gravity.CENTER);
        addView(waiting);
        showWaiting("OpenDE-DS\n\nThe panel starts with the game.");

        // Over the waiting message too, because the launcher and the title menu ask for text.
        typing = new TypingBoard(context);
        addView(typing, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        shade = new View(context);
        shade.setBackgroundColor(0xff000000);
        LayoutParams all = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
        all.setMargins(-margin, -margin, -margin, -margin);
        addView(shade, all);
        applySettings();
    }

    private void applySettings() {
        PanelBridge.hideHud(settings.hiddenHud());
        PanelBridge.moveMenus(settings.movedMenus());
        if (settings.movedMenus() == 0) {
            // The game stops reporting on menus then, so nothing else would clear these.
            closeMenus();
        }
        shade.setAlpha(dark ? 1 : 1 - settings.brightness() / 100f);
        shade.setOnClickListener(dark ? v -> setDark(false) : null);
        shade.setClickable(dark);
    }

    private void setDark(boolean nowDark) {
        dark = nowDark;
        applySettings();
        requestTab();
    }

    /** The settings need no data of their own, but the panel still counts as visible. */
    private void requestTab() {
        if (attached) {
            int tab = settings.tab();
            PanelBridge.showTab(dark ? PanelBridge.TAB_HIDDEN : tab == SETTINGS_TAB ? 0 : tab);
        }
    }

    private void closeMenus() {
        board.close();
        pickups.show(null);
    }

    /** For the launcher, which runs before the game can report anything. False while the panel is dark. */
    boolean showKeyboard(boolean wanted) {
        typing.showForLauncher(wanted && !dark);
        return !dark;
    }

    void detachFromGame() {
        closeMenus();
        typing.close();
        attached = false;
        PanelBridge.setListener(null);
        PanelBridge.showTab(PanelBridge.TAB_HIDDEN);
    }

    void attachToGame() {
        attached = true;
        PanelBridge.setListener(this);
        applySettings();
        for (Tab tab : tabs) {
            JSONObject latest = PanelBridge.latest(tab.section());
            if (latest != null) {
                onSection(tab.section(), latest);
            }
        }
        JSONObject field = PanelBridge.latest("keyboard");
        if (field != null) {
            typing.show(field);
        }
        select(Math.max(0, Math.min(settings.tab(), tabs.length - 1)));
    }

    private void select(int index) {
        settings.setTab(index);
        sheet.close();
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].view().setVisibility(i == index ? VISIBLE : GONE);
            Ui.light(buttons[i], i == index);
        }
        requestTab();
    }

    @Override
    public void onLoading() {
        sheet.close();
        closeMenus();
        typing.close();
        showWaiting("Loading...");
    }

    @Override
    public void onSection(String section, JSONObject data) {
        if (section.equals("info")) {
            sheet.showInfo(data);
            return;
        }
        if (section.equals("keyboard")) {
            typing.show(data);
            return;
        }
        if (section.equals("menu")) {
            board.show(data);
            pickups.show(data.optJSONArray("received"));
            return;
        }
        if (section.equals("hud") && Ui.setTheme(data.optJSONArray("theme"))) {
            newTheme.run();
            return;
        }
        if (section.equals("hud") && !showState(data.optString("blocked"))) {
            return;
        }
        for (Tab tab : tabs) {
            if (tab.section().equals(section)) {
                tab.show(data);
            }
        }
        sheet.checkStillThere(section, data);
    }

    /** False when there is no player to show anything about. */
    private boolean showState(String blocked) {
        if (blocked.equals("none")) {
            closeMenus();
            showWaiting("OpenDE-DS\n\nWaiting for a game to start.");
            return false;
        }
        waiting.setVisibility(View.GONE);
        content.setVisibility(View.VISIBLE);
        pages.setAlpha(blocked.isEmpty() ? 1 : 0.55f);
        status.setText(blockedText(blocked));
        return true;
    }

    private void showWaiting(String message) {
        content.setVisibility(View.GONE);
        waiting.setText(message);
        waiting.setVisibility(View.VISIBLE);
    }

    private static String blockedText(String blocked) {
        switch (blocked) {
            case "dead":
                return "You are dead";
            case "talk":
                return "In conversation. You can look, but not change anything.";
            case "menu":
                return "A menu is open on the game screen. You can look, but not change anything.";
            case "locked":
                return "No control right now";
            default:
                return "";
        }
    }
}
