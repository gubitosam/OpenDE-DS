package com.opende.deusex.panel;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;

/** Backgrounds cut from the original's windows and buttons, stretched to any size. */
final class Frame extends Drawable {
    enum Kind { BUTTON, KEY, PANEL, BOX, SLOT }

    private static final Rect BUTTON = new Rect(0, 0, 16, 27);
    private static final Rect BUTTON_EDGES = new Rect(4, 4, 8, 10);
    private static final Rect KEY = new Rect(0, 0, 25, 27);
    private static final Rect KEY_EDGES = new Rect(4, 4, 4, 4);
    /** The rounded window at the lower right of the health screen, and the line of light around it. */
    private static final Rect PANEL = new Rect(339, 301, 596, 368);
    private static final Rect PANEL_EDGES = new Rect(10, 10, 10, 10);
    private static final Rect LIGHT = new Rect(361, 303, 623, 377);
    private static final Rect LIGHT_EDGES = new Rect(13, 13, 13, 13);
    /** The same window without its rim. */
    private static final Rect BOX = new Rect(346, 307, 588, 362);
    private static final Rect BOX_EDGES = new Rect(3, 3, 3, 3);
    /** The box for one augmentation, with its title strip. */
    private static final Rect SLOT = new Rect(56, 26, 110, 98);
    static final Rect SLOT_EDGES = new Rect(3, 13, 31, 8);

    private final Kind kind;
    private final boolean lit;
    private final Paint face;
    private final Paint light;
    private boolean pressed;

    /** lit draws a button the way the original marks the selected one. */
    Frame(Kind kind, boolean lit) {
        this.kind = kind;
        this.lit = lit;
        face = Art.tint(kind == Kind.BUTTON || kind == Kind.KEY ? Ui.BUTTON_FACE : Ui.WINDOW);
        light = Art.tint(Ui.BORDER);
    }

    @Override
    public boolean isStateful() {
        return true;
    }

    @Override
    protected boolean onStateChange(int[] state) {
        boolean now = false;
        for (int one : state) {
            now |= one == android.R.attr.state_pressed;
        }
        boolean changed = now != pressed;
        pressed = now;
        if (changed) {
            invalidateSelf();
        }
        return changed;
    }

    @Override
    public void draw(Canvas canvas) {
        View view = getCallback() instanceof View ? (View) getCallback() : null;
        Rect box = getBounds();
        boolean bright = lit || pressed;
        int large = Ui.pixels(3);
        int small = Ui.pixels(2);
        switch (kind) {
            case BUTTON: {
                Bitmap art = Art.strips(bright ? "PersonaSkillsButtonFocus" : "PersonaSkillsButtonNormal", 4, 8, 27, view);
                draw(canvas, art, BUTTON, BUTTON_EDGES, 5, 10, box, 0, large, face);
                break;
            }
            case KEY: {
                Bitmap art = Textures.image(Art.UI + (bright ? "HUDKeypadButton_Pressed" : "HUDKeypadButton_Normal"), view);
                draw(canvas, art, KEY, KEY_EDGES, 12, 13, box, 0, large, face);
                break;
            }
            case PANEL:
                draw(canvas, Art.screen("HealthBackground", false, view), PANEL, PANEL_EDGES, 480, 340, box, 3 * small, small, face);
                draw(canvas, Art.screen("HealthBorder", true, view), LIGHT, LIGHT_EDGES, 480, 340, box, 0, small, light);
                break;
            case BOX:
                draw(canvas, Art.screen("HealthBackground", false, view), BOX, BOX_EDGES, 480, 340, box, 0, small, face);
                break;
            case SLOT:
                draw(canvas, Art.screen("AugmentationsBackground", false, view), SLOT, SLOT_EDGES, 70, 60, box, 0, large, face);
                break;
        }
    }

    private static void draw(Canvas canvas, Bitmap art, Rect source, Rect edges, int middleX, int middleY, Rect box, int inset, float scale, Paint paint) {
        if (art != null) {
            Art.stretch(canvas, art, source, edges, middleX, middleY, box.left + inset, box.top + inset, box.right - inset, box.bottom - inset, scale, paint);
        }
    }

    @Override
    public void setAlpha(int alpha) {
        face.setAlpha(alpha);
        light.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
        // The colours come from the game's theme.
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
