package com.shokiteufel.shokimod.handler;

import com.mojang.blaze3d.platform.InputConstants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Shortcuts on a mouse button (2.9.4): the state of the buttons comes from the mixin ({@code MouseButtonStateMixin}), which the game calls on every press and release.
 */
class MouseButtonStateTest {

    @BeforeEach
    void forget() {
        MouseButtonState.clear();
    }

    @Test
    void nothingIsDownAtTheStart() {
        for (int button = InputConstants.MOUSE_BUTTON_LEFT; button <= InputConstants.MOUSE_BUTTON_8; button++) {
            assertFalse(MouseButtonState.isDown(button), "Taste " + button);
        }
    }

    @Test
    void aPressMakesItDownAndAReleaseMakesItUpAgain() {
        MouseButtonState.onButton(InputConstants.MOUSE_BUTTON_4, InputConstants.PRESS);
        assertTrue(MouseButtonState.isDown(InputConstants.MOUSE_BUTTON_4));
        MouseButtonState.onButton(InputConstants.MOUSE_BUTTON_4, InputConstants.RELEASE);
        assertFalse(MouseButtonState.isDown(InputConstants.MOUSE_BUTTON_4));
    }

    @Test
    void theButtonsAreIndependent() {
        MouseButtonState.onButton(InputConstants.MOUSE_BUTTON_4, InputConstants.PRESS);
        MouseButtonState.onButton(InputConstants.MOUSE_BUTTON_5, InputConstants.PRESS);
        MouseButtonState.onButton(InputConstants.MOUSE_BUTTON_4, InputConstants.RELEASE);
        assertFalse(MouseButtonState.isDown(InputConstants.MOUSE_BUTTON_4));
        assertTrue(MouseButtonState.isDown(InputConstants.MOUSE_BUTTON_5), "releasing one does not affect the other");
        assertFalse(MouseButtonState.isDown(InputConstants.MOUSE_BUTTON_MIDDLE));
    }

    @Test
    void everyButtonFromLeftToEightCanBeDown() {
        for (int button = InputConstants.MOUSE_BUTTON_LEFT; button <= InputConstants.MOUSE_BUTTON_8; button++) {
            MouseButtonState.onButton(button, InputConstants.PRESS);
            assertTrue(MouseButtonState.isDown(button), "Taste " + button);
        }
        for (int button = InputConstants.MOUSE_BUTTON_LEFT; button <= InputConstants.MOUSE_BUTTON_8; button++) {
            MouseButtonState.onButton(button, InputConstants.RELEASE);
            assertFalse(MouseButtonState.isDown(button), "Taste " + button);
        }
    }

    @Test
    void aRepeatChangesNothing() {
        MouseButtonState.onButton(InputConstants.MOUSE_BUTTON_MIDDLE, InputConstants.REPEAT);
        assertFalse(MouseButtonState.isDown(InputConstants.MOUSE_BUTTON_MIDDLE), "a repeat without a press does not put any button down");
        MouseButtonState.onButton(InputConstants.MOUSE_BUTTON_MIDDLE, InputConstants.PRESS);
        MouseButtonState.onButton(InputConstants.MOUSE_BUTTON_MIDDLE, InputConstants.REPEAT);
        assertTrue(MouseButtonState.isDown(InputConstants.MOUSE_BUTTON_MIDDLE), "and does not bring a pressed one up");
    }

    @Test
    void anUnknownButtonIsNeverDownAndChangesNothing() {
        for (int button : new int[] {0, InputConstants.MOUSE_BUTTON_8 + 1, -1, 31, 32, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            MouseButtonState.onButton(button, InputConstants.PRESS);
            assertFalse(MouseButtonState.isDown(button), "Taste " + button);
        }
        for (int button = InputConstants.MOUSE_BUTTON_LEFT; button <= InputConstants.MOUSE_BUTTON_8; button++) {
            assertFalse(MouseButtonState.isDown(button), "no press on an unknown button hits button " + button);
        }
    }

    @Test
    void clearForgetsEverything() {
        MouseButtonState.onButton(InputConstants.MOUSE_BUTTON_RIGHT, InputConstants.PRESS);
        MouseButtonState.onButton(InputConstants.MOUSE_BUTTON_5, InputConstants.PRESS);
        MouseButtonState.clear();
        assertFalse(MouseButtonState.isDown(InputConstants.MOUSE_BUTTON_RIGHT));
        assertFalse(MouseButtonState.isDown(InputConstants.MOUSE_BUTTON_5));
    }
}
