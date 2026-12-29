package com.opende.deusex.panel;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The Java end of src/panel/bridge.cc. Snapshots arrive on the game thread and are handed to the
 * UI thread, commands go the other way. Neither side ever waits for the other.
 */
public final class PanelBridge {
    public static final int TAB_HIDDEN = -1;

    interface Listener {
        /** UI thread. The section's data, already parsed. */
        void onSection(String section, JSONObject data);

        /** UI thread. The game is loading a map; everything shown so far is out of date. */
        void onLoading();
    }

    private static final String TAG = "OpenDE_Panel";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** Newest undelivered payload of each section, so that a slow UI skips old ones. */
    private static final Map<String, byte[]> PENDING = new LinkedHashMap<>();
    private static boolean posted;

    // UI thread only.
    private static final Map<String, JSONObject> LATEST = new HashMap<>();
    private static Listener listener;
    private static long epoch;

    private PanelBridge() {
    }

    /** Called from native code on the game thread. */
    @SuppressWarnings("unused")
    public static void onSection(String section, byte[] payload) {
        synchronized (PENDING) {
            if (section.equals("loading")) {
                PENDING.clear();
            }
            PENDING.remove(section);
            PENDING.put(section, payload);
            if (posted) {
                return;
            }
            posted = true;
        }
        MAIN.post(PanelBridge::deliver);
    }

    /** Called from native code on the game thread. */
    @SuppressWarnings("unused")
    public static void onTexture(byte[] path, int width, int height, byte[] rgba) {
        Textures.receive(new String(path, StandardCharsets.UTF_8), width, height, rgba);
    }

    /** Called from native code on the game thread. No bytes means there is no such font. */
    @SuppressWarnings("unused")
    public static void onFont(byte[] path, byte[] file) {
        Fonts.receive(new String(path, StandardCharsets.UTF_8), file);
    }

    private static void deliver() {
        Map<String, byte[]> batch;
        synchronized (PENDING) {
            batch = new LinkedHashMap<>(PENDING);
            PENDING.clear();
            posted = false;
        }
        for (Map.Entry<String, byte[]> entry : batch.entrySet()) {
            String text = new String(entry.getValue(), StandardCharsets.UTF_8);
            int space = text.indexOf(' ');
            try {
                long newEpoch = Long.parseLong(text.substring(0, space));
                if (newEpoch != epoch) {
                    epoch = newEpoch;
                    // Requests made for the last map are lost, also if the panel slept while it changed.
                    Textures.forgetRequests();
                    Fonts.forgetRequests();
                }
                JSONObject data = new JSONObject(text.substring(space + 1));
                if (entry.getKey().equals("loading")) {
                    LATEST.clear();
                    if (listener != null) {
                        listener.onLoading();
                    }
                } else {
                    LATEST.put(entry.getKey(), data);
                    Fonts.askAgain();
                    if (listener != null) {
                        listener.onSection(entry.getKey(), data);
                    }
                }
            } catch (JSONException | RuntimeException e) {
                Log.e(TAG, "cannot show section " + entry.getKey(), e);
            }
        }
    }

    /** False until the game has sent something. Commands before that would be dropped. */
    static boolean connected() {
        return epoch != 0;
    }

    static void setListener(Listener newListener) {
        listener = newListener;
    }

    static JSONObject latest(String section) {
        return LATEST.get(section);
    }

    /** Tells the game which snapshots are wanted. TAB_HIDDEN makes it stop producing any. */
    static void showTab(int tab) {
        try {
            nativeShowTab(tab);
        } catch (UnsatisfiedLinkError e) {
            Log.w(TAG, "native library not loaded yet");
        }
    }

    /** Queues a command such as "belt 3". The game drops it if the map has changed since. */
    static boolean send(String command) {
        try {
            return nativeCommand((epoch + " " + command).getBytes(StandardCharsets.UTF_8));
        } catch (UnsatisfiedLinkError e) {
            Log.w(TAG, "native library not loaded yet");
            return false;
        }
    }

    /** Parts of the game's own HUD to hide while the panel is visible. */
    static void hideHud(int parts) {
        try {
            nativeHideHud(parts);
        } catch (UnsatisfiedLinkError e) {
            Log.w(TAG, "native library not loaded yet");
        }
    }

    /** Menus of the original to show on the panel instead of the game screen. */
    static void moveMenus(int menus) {
        try {
            nativeMoveMenus(menus);
        } catch (UnsatisfiedLinkError e) {
            Log.w(TAG, "native library not loaded yet");
        }
    }

    private static native void nativeHideHud(int parts);

    private static native void nativeMoveMenus(int menus);

    private static native void nativeShowTab(int tab);

    private static native boolean nativeCommand(byte[] line);
}
