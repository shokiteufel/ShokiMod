package com.shokiteufel.shokimod.handler;

import com.mojang.blaze3d.platform.InputConstants;

/**
 * Which mouse buttons are down right now - for shortcuts that are bound to a mouse button (since 2.9.4).
 *
 * <p>Request of a user (Discord): "in Shoki's shortcuts I cannot bind my mouse as a key". The game only remembers left, middle and right
 * ({@code MouseHandler.isLeftPressed} ...) and does not query the side buttons anywhere; there is no query like {@code InputConstants.isKeyDown} for the mouse. Therefore
 * {@code MouseButtonStateMixin} calls {@link #onButton} on every press and every release - here there is one bit per button, and {@link ShortcutHandler#isDown} queries it.
 *
 * <p>On 26.3 the game counts the buttons according to SDL (1 = left ... 8); the limits come from the game's constants, not from memory (see {@link MouseButtons}).
 * Everything runs in the main thread of the game: the mixin and the query of the shortcuts.
 */
public final class MouseButtonState {

    /** One bit per button (button 1 = bit 1 ...): the buttons that are down right now */
    private static int down = 0;

    private MouseButtonState() {
    }

    /** Is this a mouse button that the game knows (left up to button 8)? */
    static boolean isKnown(int button) {
        return button >= InputConstants.MOUSE_BUTTON_LEFT && button <= InputConstants.MOUSE_BUTTON_8;
    }

    /** Called by the mixin: a button was pressed or released. Repeating ({@code REPEAT}) and any unknown button change nothing. */
    public static void onButton(int button, int action) {
        if (!isKnown(button)) return;
        if (action == InputConstants.PRESS) down |= 1 << button;
        else if (action == InputConstants.RELEASE) down &= ~(1 << button);
    }

    /** Is the button down now? An unknown button is never down. */
    public static boolean isDown(int button) {
        return isKnown(button) && (down & (1 << button)) != 0;
    }

    /** Forget everything: if the window loses focus, the release does not arrive there - otherwise a button would stay "down" */
    public static void clear() {
        down = 0;
    }
}
