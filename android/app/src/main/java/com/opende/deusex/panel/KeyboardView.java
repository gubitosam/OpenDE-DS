package com.opende.deusex.panel;

import android.content.Context;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Keys for the original's text fields. The panel never has focus, so Android's keyboard cannot open. */
final class KeyboardView extends LinearLayout {
    interface Keys {
        void type(char character);

        void erase();

        void enter();
    }

    private static final String[] ROWS = {"1234567890", "QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM"};

    KeyboardView(Context context, Keys keys) {
        super(context);
        setOrientation(VERTICAL);
        for (int i = 0; i < ROWS.length; i++) {
            LinearLayout row = new LinearLayout(context);
            for (char character : ROWS[i].toCharArray()) {
                add(row, String.valueOf(character), 1, () -> keys.type(character));
            }
            if (i == 2) {
                add(row, "Erase", 1.6f, keys::erase);
            } else if (i == 3) {
                add(row, "Space", 1.6f, () -> keys.type(' '));
                add(row, "Enter", 1.6f, keys::enter);
            }
            LayoutParams params = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(92));
            params.topMargin = Ui.px(6);
            addView(row, params);
        }
    }

    private void add(LinearLayout row, String label, float weight, Runnable action) {
        TextView key = Ui.button(getContext(), label, action);
        key.setPadding(0, 0, 0, 0);
        key.setBackground(Ui.frame(Frame.Kind.KEY));
        LayoutParams params = new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
        params.setMargins(Ui.px(3), 0, Ui.px(3), 0);
        row.addView(key, params);
    }
}
