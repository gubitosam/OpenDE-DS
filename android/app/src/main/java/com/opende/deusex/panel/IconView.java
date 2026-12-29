package com.opende.deusex.panel;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LightingColorFilter;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

import java.util.Objects;

/** One game picture, as large as fits without distortion. Icons occupy a texture's top left corner. */
final class IconView extends View {
    private final Paint paint = new Paint();
    private final Rect source = new Rect();
    private final RectF target = new RectF();
    private String path;
    private int cropWidth;
    private int cropHeight;
    private boolean glows;

    IconView(Context context) {
        super(context);
    }

    /** cropWidth and cropHeight are the used part of the texture, or 0 for all of it. */
    void show(String newPath, int newCropWidth, int newCropHeight) {
        if (!Objects.equals(path, newPath) || cropWidth != newCropWidth || cropHeight != newCropHeight) {
            path = newPath;
            cropWidth = newCropWidth;
            cropHeight = newCropHeight;
            invalidate();
        }
    }

    /** For white pictures of light, which the original colours by their state. */
    void tint(int color) {
        paint.setColorFilter(new LightingColorFilter(color & 0xffffff, 0));
        glows = true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        Bitmap bitmap = glows ? Textures.glow(path, this) : Textures.icon(path, this);
        if (bitmap != null) {
            target.set(0, 0, getWidth(), getHeight());
            draw(canvas, bitmap, cropWidth, cropHeight, source, target, paint);
        }
    }

    static void draw(Canvas canvas, Bitmap bitmap, int cropWidth, int cropHeight, Rect source, RectF target, Paint paint) {
        int width = cropWidth > 0 ? Math.min(cropWidth, bitmap.getWidth()) : bitmap.getWidth();
        int height = cropHeight > 0 ? Math.min(cropHeight, bitmap.getHeight()) : bitmap.getHeight();
        float scale = Math.min(target.width() / width, target.height() / height);
        float x = target.centerX() - width * scale / 2;
        float y = target.centerY() - height * scale / 2;
        source.set(0, 0, width, height);
        target.set(x, y, x + width * scale, y + height * scale);
        canvas.drawBitmap(bitmap, source, target, paint);
    }
}
