package com.opende.deusex.panel;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The game's own fonts. They are bitmap fonts, which the game hands over as TrueType files made
 * from the player's copy (src/panel/font_file.cc), so nothing of them is in this app. UI thread,
 * except receive().
 */
final class Fonts {
    static final String SMALL = "DeusExUI.FontMenuSmall";
    static final String HEADERS = "DeusExUI.FontMenuHeaders";
    static final String TITLE = "DeusExUI.FontMenuTitle";
    static final String HUGE = "DeusExUI.FontMenuExtraLarge";
    static final String TINY = "DeusExUI.FontTiny";

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<String, Typeface> READY = new HashMap<>();
    private static final Map<String, List<Runnable>> WAITING = new HashMap<>();
    private static final Set<String> ASKED = new HashSet<>();
    private static final Set<String> MISSING = new HashSet<>();
    private static volatile File folder;

    private Fonts() {
    }

    static void prepare(Context context) {
        folder = new File(context.getCacheDir(), "panel-fonts");
    }

    /** Height of a line in font pixels. These are the game's own fonts, so their sizes are fixed. */
    static int height(String font) {
        switch (font) {
            case TINY:
                return 9;
            case TITLE:
                return 12;
            case HUGE:
                return 29;
            default:
                return 10;
        }
    }

    /** The font, or null if it is on its way, in which case then runs when it comes. */
    static Typeface get(String font, Runnable then) {
        Typeface ready = READY.get(font);
        if (ready == null && then != null && !MISSING.contains(font)) {
            List<Runnable> waiting = WAITING.get(font);
            if (waiting == null) {
                waiting = new ArrayList<>();
                WAITING.put(font, waiting);
            }
            waiting.add(then);
            ask(font);
        }
        return ready;
    }

    private static void ask(String font) {
        if (PanelBridge.connected() && !ASKED.contains(font) && PanelBridge.send("font " + font)) {
            ASKED.add(font);
        }
    }

    /** Called when a game is there to answer. Requests made earlier, or lost in a map change, are made again. */
    static void askAgain() {
        for (String font : WAITING.keySet()) {
            ask(font);
        }
    }

    static void forgetRequests() {
        ASKED.clear();
    }

    static void receive(String font, byte[] file) {
        // Writing a file must not hold up the game.
        new Thread(() -> {
            Typeface typeface = file.length == 0 ? null : load(font, file);
            MAIN.post(() -> ready(font, typeface));
        }, "panel-font").start();
    }

    private static void ready(String font, Typeface typeface) {
        List<Runnable> waiting = WAITING.remove(font);
        if (typeface == null) {
            MISSING.add(font);
            return;
        }
        READY.put(font, typeface);
        if (waiting != null) {
            for (Runnable then : waiting) {
                then.run();
            }
        }
    }

    private static Typeface load(String font, byte[] file) {
        File target = new File(folder, font + ".ttf");
        try {
            // Fonts are loaded side by side, so another one may have made the folder in between.
            if (!folder.isDirectory() && !folder.mkdirs() && !folder.isDirectory()) {
                return null;
            }
            try (FileOutputStream out = new FileOutputStream(target)) {
                out.write(file);
            }
            return new Typeface.Builder(target).build();
        } catch (IOException | RuntimeException e) {
            // Android's own font does then.
            Log.w("OpenDE_Panel", "cannot use the game's font " + font, e);
            return null;
        }
    }
}
