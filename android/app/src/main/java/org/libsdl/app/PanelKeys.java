package org.libsdl.app;

import android.view.KeyEvent;

/** OpenDE-DS: hands SDL the same input as Android's keyboard would. */
public final class PanelKeys {
    private PanelKeys() {
    }

    public static void type(char character) {
        SDLInputConnection.nativeCommitText(String.valueOf(character), 1);
    }

    public static void erase() {
        press(KeyEvent.KEYCODE_DEL);
    }

    public static void enter() {
        press(KeyEvent.KEYCODE_ENTER);
    }

    private static void press(int key) {
        SDLActivity.onNativeKeyDown(key);
        SDLActivity.onNativeKeyUp(key);
    }
}
