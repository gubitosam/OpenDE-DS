package com.opende.deusex.panel;

import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Pictures from the game's own packages, asked for once and kept. UI thread, except receive(). */
final class Textures {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<String, Bitmap> READY = new HashMap<>();
    private static final Map<String, Bitmap> GLOWING = new HashMap<>();
    private static final Set<String> MISSING = new HashSet<>();
    private static final Map<String, List<View>> WAITING = new HashMap<>();

    private Textures() {
    }

    /** The picture, or null if it is on its way, in which case the view is redrawn when it comes. */
    static Bitmap icon(String path, View view) {
        return get("icon", path, view);
    }

    /** The same, for a picture without see-through parts. */
    static Bitmap image(String path, View view) {
        return get("image", path, view);
    }

    /** For lines of light on black, which the original adds to what is behind them: the darker, the more see-through. */
    static Bitmap glow(String path, View view) {
        Bitmap ready = GLOWING.get(path);
        Bitmap plain = ready == null ? icon(path, view) : null;
        if (plain != null) {
            int width = plain.getWidth();
            int height = plain.getHeight();
            int[] pixels = new int[width * height];
            plain.getPixels(pixels, 0, width, 0, 0, width, height);
            for (int i = 0; i < pixels.length; i++) {
                int color = pixels[i];
                int red = (color >> 16) & 255;
                int green = (color >> 8) & 255;
                int blue = color & 255;
                int most = Math.max(red, Math.max(green, blue));
                pixels[i] = most == 0 || color >>> 24 == 0 ? 0
                        : most << 24 | red * 255 / most << 16 | green * 255 / most << 8 | blue * 255 / most;
            }
            ready = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
            GLOWING.put(path, ready);
        }
        return ready;
    }

    private static Bitmap get(String verb, String path, View view) {
        if (path == null || path.isEmpty() || path.equals("null") || MISSING.contains(path)) {
            return null;
        }
        Bitmap ready = READY.get(path);
        if (ready != null) {
            return ready;
        }
        List<View> views = WAITING.get(path);
        if (views == null) {
            if (!PanelBridge.send(verb + " " + path)) {
                if (view != null) {
                    view.postInvalidateDelayed(200);
                }
                return null;
            }
            views = new ArrayList<>();
            WAITING.put(path, views);
        }
        if (view != null && !views.contains(view)) {
            views.add(view);
        }
        return null;
    }

    /** Requests still open when a map loads are lost, so they have to be made again. */
    static void forgetRequests() {
        List<View> views = new ArrayList<>();
        for (List<View> waiting : WAITING.values()) {
            views.addAll(waiting);
        }
        WAITING.clear();
        for (View view : views) {
            view.postInvalidate();
        }
    }

    static void receive(String path, int width, int height, byte[] rgba) {
        Bitmap bitmap = null;
        if (width > 0 && height > 0 && rgba.length >= width * height * 4) {
            // Bitmaps want colours already multiplied by alpha. The game's alpha is on or off.
            for (int i = 0; i < rgba.length; i += 4) {
                if (rgba[i + 3] == 0) {
                    rgba[i] = 0;
                    rgba[i + 1] = 0;
                    rgba[i + 2] = 0;
                }
            }
            bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            bitmap.copyPixelsFromBuffer(ByteBuffer.wrap(rgba));
        }
        final Bitmap result = bitmap;
        MAIN.post(() -> {
            if (result != null) {
                READY.put(path, result);
            } else {
                MISSING.add(path);
            }
            List<View> views = WAITING.remove(path);
            if (views != null) {
                for (View view : views) {
                    view.invalidate();
                }
            }
        });
    }
}
