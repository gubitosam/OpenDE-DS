package com.opende.deusex.panel;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LightingColorFilter;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;

import java.util.HashMap;
import java.util.Map;

/**
 * The interface pictures of the original, read from the player's copy of the game while it runs.
 * The game cuts large pictures into tiles, which sheet() puts together again.
 */
final class Art {
    static final String UI = "DeusExUI.UserInterface.";

    private static final Map<String, Bitmap> SHEETS = new HashMap<>();

    private Art() {
    }

    /** One of the original's screens, 640 x 512: name_1 to name_6 in two rows. */
    static Bitmap screen(String name, boolean glow, View view) {
        return sheet(name, 3, 6, 640, 512, glow ? 2 : 0, view);
    }

    /** The body on the augmentation screen. */
    static Bitmap body(View view) {
        return sheet("AugmentationsBody", 1, 2, 256, 384, 1, view);
    }

    /** kind: 0 solid, 1 with see-through parts, 2 for lines of light on black. */
    static Bitmap sheet(String name, int columns, int tiles, int width, int height, int kind, View view) {
        String key = name + kind;
        Bitmap ready = SHEETS.get(key);
        if (ready != null) {
            return ready;
        }
        Bitmap[] parts = new Bitmap[tiles];
        boolean complete = true;
        for (int i = 0; i < tiles; i++) {
            String path = UI + name + "_" + (i + 1);
            parts[i] = kind == 0 ? Textures.image(path, view) : kind == 1 ? Textures.icon(path, view) : Textures.glow(path, view);
            complete &= parts[i] != null;
        }
        if (!complete) {
            return null;
        }
        ready = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(ready);
        for (int i = 0; i < tiles; i++) {
            canvas.drawBitmap(parts[i], (i % columns) * 256, (i / columns) * 256, null);
        }
        SHEETS.put(key, ready);
        return ready;
    }

    /** A button or key made of left, centre and right strips, side by side. */
    static Bitmap strips(String name, int leftWidth, int rightWidth, int height, View view) {
        Bitmap ready = SHEETS.get(name);
        if (ready != null) {
            return ready;
        }
        Bitmap left = Textures.image(UI + name + "_Left", view);
        Bitmap center = Textures.image(UI + name + "_Center", view);
        Bitmap right = Textures.image(UI + name + "_Right", view);
        if (left == null || center == null || right == null) {
            return null;
        }
        int middle = center.getWidth();
        ready = Bitmap.createBitmap(leftWidth + middle + rightWidth, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(ready);
        canvas.drawBitmap(left, 0, 0, null);
        canvas.drawBitmap(center, leftWidth, 0, null);
        canvas.drawBitmap(right, leftWidth + middle, 0, null);
        SHEETS.put(name, ready);
        return ready;
    }

    /** The view a drawable is on, also when it is a layer of another one. That view is redrawn when art arrives. */
    static View viewOf(Drawable drawable) {
        Drawable.Callback owner = drawable.getCallback();
        while (owner instanceof Drawable) {
            owner = ((Drawable) owner).getCallback();
        }
        return owner instanceof View ? (View) owner : null;
    }

    /** Colours a picture the way the original does: its colour multiplied by this one. */
    static Paint tint(int color) {
        Paint paint = new Paint();
        paint.setColorFilter(new LightingColorFilter(color & 0xffffff, 0));
        return paint;
    }

    /**
     * Stretches the middle of a picture and keeps its edges. source is the part of the bitmap to use, the
     * edges are in its pixels, and one of its pixels becomes scale screen pixels at the edges.
     */
    static void stretch(Canvas canvas, Bitmap bitmap, Rect source, Rect edges, int middleX, int middleY,
            float left, float top, float right, float bottom, float scale, Paint paint) {
        int[] sourceX = {source.left, source.left + edges.left, middleX, middleX + 1, source.right - edges.right, source.right};
        int[] sourceY = {source.top, source.top + edges.top, middleY, middleY + 1, source.bottom - edges.bottom, source.bottom};
        // Too small for both edges: both give way.
        float fitX = Math.min(scale, (right - left) / (edges.left + edges.right));
        float fitY = Math.min(scale, (bottom - top) / (edges.top + edges.bottom));
        float[] targetX = {left, left + Math.round(edges.left * fitX), right - Math.round(edges.right * fitX), right};
        float[] targetY = {top, top + Math.round(edges.top * fitY), bottom - Math.round(edges.bottom * fitY), bottom};
        Rect from = new Rect();
        RectF to = new RectF();
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 3; x++) {
                from.set(sourceX[x * 2], sourceY[y * 2], sourceX[x * 2 + 1], sourceY[y * 2 + 1]);
                to.set(targetX[x], targetY[y], targetX[x + 1], targetY[y + 1]);
                if (to.width() > 0 && to.height() > 0) {
                    canvas.drawBitmap(bitmap, from, to, paint);
                }
            }
        }
    }
}
