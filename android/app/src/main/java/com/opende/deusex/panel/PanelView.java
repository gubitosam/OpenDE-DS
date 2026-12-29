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
    private static final String[] NAMES = {"HUD", "Inventory", "Augs", "Health", "Skills", "Data"};

    /** Kept across sleep and reconnects of the display. */
    private static int current;

    private final LinearLayout content;
    private final TextView status;
    private final TextView waiting;
    private final FrameLayout pages;
    private final DetailSheet sheet;
    /** In the order of panel::Tab in src/panel/host.h. */
    private final Tab[] tabs;
    private final TextView[] buttons = new TextView[NAMES.length];

    PanelView(Context context) {
        super(context);
        Ui.measure(context);
        setBackgroundColor(Ui.BACKGROUND);
        int margin = Ui.px(24);
        setPadding(margin, margin, margin, margin);

        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(context);
        for (int i = 0; i < NAMES.length; i++) {
            int index = i;
            buttons[i] = Ui.button(context, NAMES[i], () -> select(index));
            buttons[i].setPadding(0, 0, 0, 0);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, Ui.px(84), 1);
            params.setMargins(Ui.px(4), 0, Ui.px(4), 0);
            bar.addView(buttons[i], params);
        }
        content.addView(bar);
        status = Ui.text(context, 22, Ui.WARN);
        status.setGravity(Gravity.CENTER);
        content.addView(status, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, Ui.px(36)));

        sheet = new DetailSheet(context);
        tabs = new Tab[] {
            new HudTab(context),
            new InventoryTab(context, sheet),
            new AugsTab(context, sheet),
            new HealthTab(context),
            new SkillsTab(context, sheet),
            new DataTab(context, sheet),
        };
        pages = new FrameLayout(context);
        for (Tab tab : tabs) {
            pages.addView(tab.view());
        }
        pages.addView(sheet);
        content.addView(pages, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        addView(content);

        waiting = Ui.text(context, 34, Ui.TEXT_DIM);
        waiting.setGravity(Gravity.CENTER);
        addView(waiting);
        showWaiting("OpenDE-DS\n\nThe panel starts with the game.");
    }

    void attachToGame() {
        PanelBridge.setListener(this);
        for (Tab tab : tabs) {
            JSONObject latest = PanelBridge.latest(tab.section());
            if (latest != null) {
                onSection(tab.section(), latest);
            }
        }
        select(current);
    }

    private void select(int index) {
        current = index;
        sheet.close();
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].view().setVisibility(i == index ? VISIBLE : GONE);
            buttons[i].setBackground(Ui.pressable(i == index ? Ui.SURFACE_HIGH : Ui.SURFACE, i == index ? Ui.ACCENT : Ui.LINE, 10));
            buttons[i].setTextColor(i == index ? Ui.ACCENT : Ui.TEXT);
        }
        PanelBridge.showTab(index);
    }

    @Override
    public void onLoading() {
        sheet.close();
        showWaiting("Loading…");
    }

    @Override
    public void onSection(String section, JSONObject data) {
        if (section.equals("info")) {
            sheet.showInfo(data);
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
