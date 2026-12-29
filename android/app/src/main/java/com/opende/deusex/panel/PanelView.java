package com.opende.deusex.panel;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

/** Everything on the second screen: a status line and the current tab, or a waiting message. */
final class PanelView extends FrameLayout implements PanelBridge.Listener {
    private static final int TAB_HUD = 0;

    private final LinearLayout content;
    private final TextView status;
    private final TextView waiting;
    private final HudTab hud;

    PanelView(Context context) {
        super(context);
        Ui.measure(context);
        setBackgroundColor(Ui.BACKGROUND);
        int margin = Ui.px(28);
        setPadding(margin, margin, margin, margin);

        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        status = Ui.text(context, 26, Ui.TEXT_DIM);
        content.addView(status, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, Ui.px(44)));
        hud = new HudTab(context);
        content.addView(hud, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        addView(content);

        waiting = Ui.text(context, 34, Ui.TEXT_DIM);
        waiting.setGravity(Gravity.CENTER);
        addView(waiting);
        showWaiting("OpenDE-DS\n\nThe panel starts with the game.");
    }

    void attachToGame() {
        PanelBridge.setListener(this);
        JSONObject latest = PanelBridge.latest("hud");
        if (latest != null) {
            onSection("hud", latest);
        }
        PanelBridge.showTab(TAB_HUD);
    }

    @Override
    public void onLoading() {
        showWaiting("Loading…");
    }

    @Override
    public void onSection(String section, JSONObject data) {
        if (!section.equals("hud")) {
            return;
        }
        String blocked = data.optString("blocked");
        if (blocked.equals("none")) {
            showWaiting("OpenDE-DS\n\nWaiting for a game to start.");
            return;
        }
        waiting.setVisibility(View.GONE);
        content.setVisibility(View.VISIBLE);
        content.setAlpha(blocked.isEmpty() ? 1 : 0.55f);
        status.setText(blockedText(blocked));
        hud.show(data);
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
                return "In conversation";
            case "menu":
                return "A menu is open on the game screen";
            case "locked":
                return "No control right now";
            default:
                return "";
        }
    }
}
