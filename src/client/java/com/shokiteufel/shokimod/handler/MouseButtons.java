package com.shokiteufel.shokimod.handler;

import com.mojang.blaze3d.platform.InputConstants;

/**
 * Which mouse button is a click? On 26.3 the game counts the buttons according to SDL: left = 1, middle = 2, right = 3 (before, with GLFW: left = 0, right = 1).
 * A fixed number in the code - "button() == 1" for right - hits the LEFT button there and leaves out the right one. Therefore every place in the mod asks here,
 * and the numbers come from the game's constants ({@link InputConstants}), not from memory.
 */
public final class MouseButtons {

    private MouseButtons() {
    }

    /** The left button */
    public static boolean isLeft(int button) {
        return button == InputConstants.MOUSE_BUTTON_LEFT;
    }

    /** The right button */
    public static boolean isRight(int button) {
        return button == InputConstants.MOUSE_BUTTON_RIGHT;
    }

    /**
     * A mouse button that can be bound as the key for a shortcut (since 2.9.4): middle, right and the side buttons up to button 8. Not the left one - in
     * the windows of the mod it is the click; whoever left-clicks once more in "press a key" cancels as before.
     */
    public static boolean isBindable(int button) {
        return button > InputConstants.MOUSE_BUTTON_LEFT && button <= InputConstants.MOUSE_BUTTON_8;
    }
}
