package com.opende.deusex.panel;

import android.app.Presentation;
import android.content.Context;
import android.os.Bundle;
import android.view.Display;
import android.view.Window;
import android.view.WindowManager;

/** The window on the second display. */
final class PanelPresentation extends Presentation {
    private PanelView panel;
    private boolean awake;

    PanelPresentation(Context context, Display display) {
        super(context, display, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setCancelable(false);
        Window window = getWindow();
        if (window != null) {
            // Android sends gamepad input to the focused window. This one never takes focus, so
            // the game keeps the gamepad while the player touches the panel.
            window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        panel = new PanelView(getContext());
        setContentView(panel);
    }

    /** A sleeping display shows nothing, so the game need not produce anything for it. */
    void setAwake(boolean nowAwake) {
        if (nowAwake == awake || panel == null) {
            return;
        }
        awake = nowAwake;
        if (awake) {
            panel.attachToGame();
        } else {
            PanelBridge.setListener(null);
            PanelBridge.showTab(PanelBridge.TAB_HIDDEN);
        }
    }
}
