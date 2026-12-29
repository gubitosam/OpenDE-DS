package com.opende.deusex.panel;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/** The data vault's images, one at a time. Pinch to zoom, drag to move. */
final class ImageBoard extends LinearLayout {
    private final TextView title;
    private final Picture picture;
    private JSONArray images = new JSONArray();
    private int index;

    ImageBoard(Context context) {
        super(context);
        setOrientation(VERTICAL);
        picture = new Picture(context);
        addView(picture, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        LinearLayout bar = new LinearLayout(context);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(0, Ui.px(12), 0, 0);
        bar.addView(Ui.button(context, "◀", () -> move(-1)));
        title = Ui.text(context, 26, Ui.TEXT);
        title.setGravity(Gravity.CENTER);
        bar.addView(title, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        bar.addView(Ui.button(context, "▶", () -> move(1)));
        addView(bar);
    }

    void show(JSONArray newImages) {
        images = newImages;
        index = Math.min(index, images.length() - 1);
        move(0);
    }

    private void move(int step) {
        index = Math.floorMod(index + step, images.length());
        JSONObject image = images.optJSONObject(index);
        title.setText(image.optString("name") + "  (" + (index + 1) + " of " + images.length() + ")");
        picture.show(image);
    }

    private static final class Picture extends View {
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final RectF target = new RectF();
        private final ScaleGestureDetector pinch;
        private JSONObject image;
        private float zoom = 1;
        private float moveX;
        private float moveY;
        private float lastX;
        private float lastY;
        private int lastPointers;

        Picture(Context context) {
            super(context);
            pinch = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override
                public boolean onScale(ScaleGestureDetector detector) {
                    zoom = Math.max(1, Math.min(5, zoom * detector.getScaleFactor()));
                    invalidate();
                    return true;
                }
            });
        }

        void show(JSONObject newImage) {
            if (image == null || image.optLong("id") != newImage.optLong("id")) {
                zoom = 1;
                moveX = 0;
                moveY = 0;
            }
            image = newImage;
            invalidate();
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            pinch.onTouchEvent(event);
            float x = 0;
            float y = 0;
            int pointers = event.getPointerCount();
            for (int i = 0; i < pointers; i++) {
                x += event.getX(i) / pointers;
                y += event.getY(i) / pointers;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_MOVE && pointers == lastPointers) {
                moveX += x - lastX;
                moveY += y - lastY;
                invalidate();
            }
            lastX = x;
            lastY = y;
            lastPointers = pointers;
            return true;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (image == null) {
                return;
            }
            JSONArray tiles = image.optJSONArray("tiles");
            int width = Math.max(1, image.optInt("width", 400));
            int height = Math.max(1, image.optInt("height", 400));
            float scale = Math.min((float) getWidth() / width, (float) getHeight() / height) * zoom;
            float limitX = Math.max(0, (width * scale - getWidth()) / 2);
            float limitY = Math.max(0, (height * scale - getHeight()) / 2);
            moveX = Math.max(-limitX, Math.min(limitX, moveX));
            moveY = Math.max(-limitY, Math.min(limitY, moveY));
            canvas.save();
            canvas.clipRect(0, 0, getWidth(), getHeight());
            canvas.translate((getWidth() - width * scale) / 2 + moveX, (getHeight() - height * scale) / 2 + moveY);
            canvas.scale(scale, scale);
            canvas.clipRect(0, 0, width, height);
            // Four tiles, two by two. The original places them 256 apart.
            for (int i = 0; tiles != null && i < tiles.length(); i++) {
                Bitmap tile = Textures.image(tiles.isNull(i) ? null : tiles.optString(i), this);
                if (tile != null) {
                    float x = (i % 2) * 256;
                    float y = (i / 2) * 256;
                    target.set(x, y, x + tile.getWidth(), y + tile.getHeight());
                    canvas.drawBitmap(tile, null, target, paint);
                }
            }
            canvas.restore();
        }
    }
}
