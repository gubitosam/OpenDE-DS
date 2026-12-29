package com.opende.deusex.panel;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;

/** The original's check box. */
final class CheckBox extends Drawable {
    private static final Rect SOURCE = new Rect(0, 0, 12, 12);

    private final boolean on;

    CheckBox(boolean on) {
        this.on = on;
        int size = 12 * Ui.pixels(3);
        setBounds(0, 0, size, size);
    }

    @Override
    public void draw(Canvas canvas) {
        View view = getCallback() instanceof View ? (View) getCallback() : null;
        Bitmap picture = Textures.image(Art.UI + (on ? "PersonaCheckBox_On" : "PersonaCheckBox_Off"), view);
        if (picture != null) {
            canvas.drawBitmap(picture, SOURCE, getBounds(), null);
        }
    }

    @Override
    public void setAlpha(int alpha) {
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.OPAQUE;
    }
}
