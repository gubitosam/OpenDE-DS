package com.opende.deusex.panel;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;
import org.libsdl.app.PanelKeys;

import java.util.ArrayList;
import java.util.List;

/**
 * The keyboard for text fields on the game screen. In the game it shows the text as well, and its keys
 * become commands. In the launcher they become SDL's own key events, and the text is on the game screen.
 */
final class TypingBoard extends LinearLayout {
    /** In the order of the gamepad's keyboard, OnScreenKeyboardWindow, which marks its key here. */
    private static final String[] LETTERS = {"1234567890", "QWERTYUIOP", "ASDFGHJKL-", "ZXCVBNM._#"};
    private static final String[] SYMBOLS = {"1234567890", "!\"#$%&'()*", "+,-./:;<=>", "?@[\\]^_`{|}~"};
    private static final int SPECIAL_ROW = 4;
    private static final long REPEAT_AFTER_MS = 400;
    private static final long REPEAT_EVERY_MS = 70;

    private enum Shift { OFF, ONCE, LOCKED }

    private final LinearLayout top;
    private final TextView title;
    private final TextView text;
    private final TextView hide;
    private final LinearLayout keys;
    private final List<TextView[]> letterKeys = new ArrayList<>();
    private TextView spaceKey;
    private TextView eraseKey;
    private TextView marked;
    private boolean symbols;
    private Shift shift = Shift.OFF;
    /** The game's text field, or -1. */
    private long field = -1;
    private boolean launcher;
    /** The field for which the player closed the keyboard. */
    private long hiddenField = -1;
    private int requests;
    private JSONObject latest = new JSONObject();
    private final Runnable repeatErase = new Runnable() {
        @Override
        public void run() {
            erase();
            postDelayed(this, REPEAT_EVERY_MS);
        }
    };

    TypingBoard(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setBackground(new LayerDrawable(new Drawable[] {new ColorDrawable(Ui.BACKGROUND), Ui.frame(Frame.Kind.PANEL)}));
        setPadding(Ui.px(28), Ui.px(26), Ui.px(28), Ui.px(26));
        // Nothing below may be tapped through the gaps.
        setClickable(true);
        setGravity(Gravity.CENTER_VERTICAL);
        top = new LinearLayout(context);
        top.setGravity(Gravity.CENTER_VERTICAL);
        title = Ui.heading(context, "");
        top.addView(title, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        hide = Ui.button(context, "Hide", this::hide);
        top.addView(hide);
        addView(top, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.px(84)));
        text = Ui.text(context, 3, Ui.HEADER);
        text.setGravity(Gravity.CENTER_VERTICAL);
        text.setMaxLines(4);
        text.setEllipsize(TextUtils.TruncateAt.START);
        text.setPadding(Ui.px(16), Ui.px(8), Ui.px(16), Ui.px(8));
        text.setBackground(Ui.outline(Ui.HEADER));
        LayoutParams textParams = new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1);
        textParams.setMargins(Ui.px(3), Ui.px(12), Ui.px(3), Ui.px(12));
        addView(text, textParams);
        keys = new LinearLayout(context);
        keys.setOrientation(VERTICAL);
        addView(keys);
        makeKeys();
        setVisibility(GONE);
    }

    /** The game's own report of the field that is open. */
    void show(JSONObject data) {
        latest = data;
        long id = data.optLong("id", -1);
        if (id != field) {
            field = id;
            hiddenField = -1;
            symbols = false;
            // Like a phone: a new text starts with a capital.
            shift = id >= 0 && data.optString("text").isEmpty() ? Shift.ONCE : Shift.OFF;
            makeKeys();
        }
        int asked = data.optInt("requests");
        if (asked != requests) {
            requests = asked;
            hiddenField = -1;
        }
        refresh();
    }

    void showForLauncher(boolean wanted) {
        launcher = wanted;
        if (wanted) {
            symbols = false;
            shift = Shift.OFF;
            makeKeys();
        }
        refresh();
    }

    void close() {
        field = -1;
        launcher = false;
        latest = new JSONObject();
        refresh();
    }

    private void hide() {
        hiddenField = field;
        PanelBridge.send("kbclose " + field);
        refresh();
    }

    private void refresh() {
        boolean inGame = field >= 0;
        boolean open = inGame ? field != hiddenField || latest.has("row") : launcher;
        if (!open) {
            removeCallbacks(repeatErase);
            setVisibility(GONE);
            return;
        }
        // The launcher's field is not known here, so there is nothing to show above the keys.
        top.setVisibility(inGame ? VISIBLE : GONE);
        text.setVisibility(inGame ? VISIBLE : GONE);
        title.setText(latest.optString("label"));
        text.setText(latest.optString("text") + "_");
        if (inGame && latest.has("row") && symbols) {
            // The gamepad's keyboard has only the letters.
            symbols = false;
            makeKeys();
        }
        mark(inGame && latest.has("row") ? keyAt(latest.optInt("row"), latest.optInt("column")) : null);
        setVisibility(VISIBLE);
    }

    private TextView keyAt(int row, int column) {
        if (row == SPECIAL_ROW) {
            return column == 0 ? spaceKey : eraseKey;
        }
        TextView[] line = row >= 0 && row < letterKeys.size() ? letterKeys.get(row) : null;
        return line != null && column >= 0 && column < line.length ? line[column] : null;
    }

    private void mark(TextView key) {
        if (key == marked) {
            return;
        }
        if (marked != null) {
            face(marked, false);
        }
        marked = key;
        if (key != null) {
            face(key, true);
        }
    }

    private static void face(TextView key, boolean lit) {
        key.setBackground(new Frame(Frame.Kind.KEY, lit));
        key.setTextColor(lit ? Ui.BUTTON_TEXT_LIT : Ui.BUTTON_TEXT);
    }

    private void type(char character) {
        if (field >= 0) {
            PanelBridge.send("kbtype " + field + " " + (int) character);
        } else {
            PanelKeys.type(character);
        }
        if (shift == Shift.ONCE) {
            shift = Shift.OFF;
            post(this::makeKeys);
        }
    }

    private void erase() {
        if (field >= 0) {
            PanelBridge.send("kberase " + field);
        } else {
            PanelKeys.erase();
        }
    }

    private void enter() {
        if (field >= 0) {
            PanelBridge.send("kbenter " + field);
        } else {
            PanelKeys.enter();
        }
    }

    private void makeKeys() {
        removeCallbacks(repeatErase);
        keys.removeAllViews();
        letterKeys.clear();
        marked = null;
        for (String characters : symbols ? SYMBOLS : LETTERS) {
            LinearLayout row = row();
            TextView[] line = new TextView[characters.length()];
            for (int i = 0; i < line.length; i++) {
                char shown = shift == Shift.OFF ? Character.toLowerCase(characters.charAt(i)) : characters.charAt(i);
                line[i] = add(row, String.valueOf(shown), 1, () -> type(shown));
            }
            letterKeys.add(line);
        }
        LinearLayout last = row();
        TextView shiftKey = add(last, shift == Shift.LOCKED ? "CAPS" : "Shift", 1.6f, () -> {
            shift = shift == Shift.OFF ? Shift.ONCE : shift == Shift.ONCE ? Shift.LOCKED : Shift.OFF;
            makeKeys();
            refresh();
        });
        face(shiftKey, shift != Shift.OFF);
        Ui.enable(shiftKey, !symbols);
        add(last, symbols ? "ABC" : "?!&", 1.4f, () -> {
            symbols = !symbols;
            makeKeys();
            refresh();
        });
        spaceKey = add(last, "Space", 3.4f, () -> type(' '));
        eraseKey = add(last, "Erase", 1.8f, null);
        repeatWhileHeld(eraseKey);
        add(last, "Enter", 1.8f, this::enter);
    }

    @SuppressLint("ClickableViewAccessibility")
    private void repeatWhileHeld(TextView key) {
        key.setOnTouchListener((view, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                key.setPressed(true);
                erase();
                postDelayed(repeatErase, REPEAT_AFTER_MS);
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                key.setPressed(false);
                removeCallbacks(repeatErase);
            }
            return true;
        });
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(getContext());
        LayoutParams params = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(122));
        params.topMargin = Ui.px(6);
        keys.addView(row, params);
        return row;
    }

    private TextView add(LinearLayout row, String label, float weight, Runnable action) {
        TextView key = Ui.button(getContext(), label, action);
        key.setPadding(0, 0, 0, 0);
        face(key, false);
        LayoutParams params = new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
        params.setMargins(Ui.px(3), 0, Ui.px(3), 0);
        row.addView(key, params);
        return key;
    }
}
