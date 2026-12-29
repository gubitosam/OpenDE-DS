package com.opende.deusex.panel;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.widget.TextView;

/** Text in one of the game's fonts, with each font pixel drawn as a whole number of screen pixels. */
@SuppressLint({"ViewConstructor", "AppCompatCustomView"})
class GameText extends TextView {
    private String font;

    GameText(Context context, String font, int scale) {
        super(context);
        setIncludeFontPadding(false);
        setLineSpacing(0, 1.12f);
        setFont(font, scale);
    }

    final void setFont(String newFont, int scale) {
        font = newFont;
        setTextSize(TypedValue.COMPLEX_UNIT_PX, Fonts.height(font) * Ui.pixels(scale));
        applyFont();
    }

    private void applyFont() {
        Typeface typeface = Fonts.get(font, this::applyFont);
        setTypeface(typeface != null ? typeface : Typeface.DEFAULT);
    }
}
