package com.opende.deusex.panel;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

/** The original's little squares, one for each level. */
@SuppressLint("ViewConstructor")
final class LevelView extends View {
    private static final Rect SOURCE = new Rect(0, 0, 5, 5);

    private final RectF target = new RectF();
    private final int level;

    LevelView(Context context, int level) {
        super(context);
        this.level = level;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        Bitmap square = Textures.icon(Art.UI + "PersonaSkillsChicklet", this);
        if (square == null) {
            return;
        }
        float scale = getHeight() / 5f;
        for (int i = 0; i < level; i++) {
            target.set(i * 6 * scale, 0, (i * 6 + 5) * scale, getHeight());
            canvas.drawBitmap(square, SOURCE, target, null);
        }
    }
}
