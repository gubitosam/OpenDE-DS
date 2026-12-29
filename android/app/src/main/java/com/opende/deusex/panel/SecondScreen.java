package com.opende.deusex.panel;

import android.app.Activity;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Display;
import android.view.WindowManager;

/**
 * Keeps the panel on the second display for as long as there is one and the game is in front.
 * With a single display this only holds a display listener.
 */
public final class SecondScreen implements DisplayManager.DisplayListener {
    private static final String TAG = "OpenDE_Panel";

    private final Activity activity;
    private final DisplayManager displays;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable refresh = this::refresh;
    private PanelPresentation presentation;
    private boolean started;

    public SecondScreen(Activity activity) {
        this.activity = activity;
        displays = (DisplayManager) activity.getSystemService(Context.DISPLAY_SERVICE);
    }

    public void onStart() {
        if (started || displays == null) {
            return;
        }
        started = true;
        displays.registerDisplayListener(this, main);
        refresh();
    }

    /** The launcher wants a keyboard, or no longer. True if the panel had one to open or close. */
    public boolean onTextInput(boolean wanted) {
        return presentation != null && presentation.showKeyboard(wanted);
    }

    public void onStop() {
        if (!started) {
            return;
        }
        started = false;
        displays.unregisterDisplayListener(this);
        main.removeCallbacks(refresh);
        close();
    }

    @Override
    public void onDisplayAdded(int displayId) {
        refresh();
    }

    @Override
    public void onDisplayRemoved(int displayId) {
        refresh();
    }

    @Override
    public void onDisplayChanged(int displayId) {
        refresh();
    }

    private void refresh() {
        if (!started || activity.isFinishing()) {
            return;
        }
        Display target = findDisplay();
        if (presentation != null) {
            boolean same = target != null && presentation.isShowing()
                    && presentation.getDisplay().getDisplayId() == target.getDisplayId();
            if (same) {
                presentation.setAwake(isAwake(target));
                return;
            }
            close();
        }
        if (target == null) {
            return;
        }
        PanelPresentation next = new PanelPresentation(activity, target);
        // Android closes a presentation whose display changed size or went away.
        next.setOnDismissListener(dialog -> {
            if (presentation == next) {
                presentation = null;
                PanelBridge.setListener(null);
                PanelBridge.showTab(PanelBridge.TAB_HIDDEN);
                main.removeCallbacks(refresh);
                main.postDelayed(refresh, 200);
            }
        });
        try {
            next.show();
        } catch (WindowManager.InvalidDisplayException | WindowManager.BadTokenException e) {
            // The display went away between the query and the call. The listener reports its return.
            Log.w(TAG, "cannot show the panel on display " + target.getDisplayId(), e);
            return;
        }
        presentation = next;
        next.setAwake(isAwake(target));
        Log.i(TAG, "panel on display " + target.getDisplayId() + " (" + target.getName() + ")");
    }

    private void close() {
        PanelPresentation old = presentation;
        presentation = null;
        if (old != null) {
            PanelBridge.setListener(null);
            PanelBridge.showTab(PanelBridge.TAB_HIDDEN);
            old.dismiss();
        }
    }

    private Display findDisplay() {
        int own = activity.getWindowManager().getDefaultDisplay().getDisplayId();
        for (Display display : displays.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)) {
            if (display.getDisplayId() != own && display.isValid()) {
                return display;
            }
        }
        return null;
    }

    private static boolean isAwake(Display display) {
        return display.getState() != Display.STATE_OFF;
    }
}
