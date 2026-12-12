package com.shokiteufel.shokimod.handler;

import com.mojang.blaze3d.platform.InputConstants;
import com.shokiteufel.shokimod.data.Shortcut;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Shortcuts on a mouse button (2.9.4, request of a player: "in Shoki's shortcuts I can't bind my mouse as a key"): a key code from 1001, its name, the
 * query and the way to sending - calculated with the real query {@link ShortcutHandler#isDown}.
 */
class ShortcutMouseTest {

    @BeforeEach
    void forget() {
        ShortcutHandler.reset();
        MouseButtonState.clear();
    }

    private static Shortcut mouseShortcut(int button, String command) {
        Shortcut s = new Shortcut();
        s.key = ShortcutHandler.mouseCode(button);
        s.command = command;
        return s;
    }

    // ------------------------------------------------------------------ the code

    @Test
    void aMouseButtonIsTheBaseNumberPlusTheButtonOfTheGame() {
        assertEquals(1000, ShortcutHandler.MOUSE_BASE);
        assertEquals(1002, ShortcutHandler.mouseCode(InputConstants.MOUSE_BUTTON_MIDDLE));
        assertEquals(1003, ShortcutHandler.mouseCode(InputConstants.MOUSE_BUTTON_RIGHT));
        assertEquals(1004, ShortcutHandler.mouseCode(InputConstants.MOUSE_BUTTON_4));
        assertEquals(1008, ShortcutHandler.mouseCode(InputConstants.MOUSE_BUTTON_8));
    }

    @Test
    void theMouseCodesAreRecognisedAndNoKeyboardCodeIs() {
        for (int button = InputConstants.MOUSE_BUTTON_LEFT; button <= InputConstants.MOUSE_BUTTON_8; button++) {
            assertTrue(ShortcutHandler.isMouseCode(ShortcutHandler.mouseCode(button)), "Taste " + button);
        }
        // Keyboard codes (GLFW) go up to 348 (Menu): no collision
        for (int key = 0; key <= 400; key++) {
            assertFalse(ShortcutHandler.isMouseCode(key), "Tastaturcode " + key);
        }
        assertFalse(ShortcutHandler.isMouseCode(ShortcutHandler.MOUSE_BASE), "1000 itself is not a button");
        assertFalse(ShortcutHandler.isMouseCode(ShortcutHandler.mouseCode(InputConstants.MOUSE_BUTTON_8) + 1));
        assertFalse(ShortcutHandler.isMouseCode(-1));
        assertFalse(ShortcutHandler.isMouseCode(Integer.MAX_VALUE));
    }

    // ------------------------------------------------------------------ the name

    @Test
    void theNameOfAMouseButtonIsReadable() {
        assertEquals("Mouse Left", ShortcutHandler.keyName(ShortcutHandler.mouseCode(InputConstants.MOUSE_BUTTON_LEFT)));
        assertEquals("Mouse Middle", ShortcutHandler.keyName(ShortcutHandler.mouseCode(InputConstants.MOUSE_BUTTON_MIDDLE)));
        assertEquals("Mouse Right", ShortcutHandler.keyName(ShortcutHandler.mouseCode(InputConstants.MOUSE_BUTTON_RIGHT)));
        assertEquals("Mouse 4", ShortcutHandler.keyName(ShortcutHandler.mouseCode(InputConstants.MOUSE_BUTTON_4)));
        assertEquals("Mouse 5", ShortcutHandler.keyName(ShortcutHandler.mouseCode(InputConstants.MOUSE_BUTTON_5)));
        assertEquals("Mouse 8", ShortcutHandler.keyName(ShortcutHandler.mouseCode(InputConstants.MOUSE_BUTTON_8)));
    }

    @Test
    void theNamesOfKeyboardKeysAreUnchanged() {
        assertEquals("None", ShortcutHandler.keyName(0));
        assertEquals("Left Control", ShortcutHandler.readableKeyName(341, null));
        assertEquals("A", ShortcutHandler.readableKeyName(65, null));
    }

    @Test
    void aNameFitsIntoTheKeyButton() {
        // The key in the window is 84 points wide, "Mouse Middle" is the longest name: twelve characters
        for (int button = InputConstants.MOUSE_BUTTON_LEFT; button <= InputConstants.MOUSE_BUTTON_8; button++) {
            assertTrue(ShortcutHandler.keyName(ShortcutHandler.mouseCode(button)).length() <= 12, "Taste " + button);
        }
    }

    // ------------------------------------------------------------------ the query

    @Test
    void isDownAsksTheMouseStateForAMouseCode() {
        int code = ShortcutHandler.mouseCode(InputConstants.MOUSE_BUTTON_4);
        assertFalse(ShortcutHandler.isDown(code));
        MouseButtonState.onButton(InputConstants.MOUSE_BUTTON_4, InputConstants.PRESS);
        assertTrue(ShortcutHandler.isDown(code));
        assertFalse(ShortcutHandler.isDown(ShortcutHandler.mouseCode(InputConstants.MOUSE_BUTTON_5)), "a different button is not down");
        MouseButtonState.onButton(InputConstants.MOUSE_BUTTON_4, InputConstants.RELEASE);
        assertFalse(ShortcutHandler.isDown(code));
    }

    // ------------------------------------------------------------------ the way to sending

    @Test
    void aMouseShortcutFiresOncePerPress() {
        Shortcut shortcut = mouseShortcut(InputConstants.MOUSE_BUTTON_4, "/warp garden");
        List<Shortcut> list = List.of(shortcut);

        assertTrue(ShortcutHandler.step(list, ShortcutHandler::isDown, true, 1_000L).isEmpty(), "nothing pressed");

        MouseButtonState.onButton(InputConstants.MOUSE_BUTTON_4, InputConstants.PRESS);
        List<Shortcut> fired = ShortcutHandler.step(list, ShortcutHandler::isDown, true, 2_000L);
        assertEquals(List.of(shortcut), fired, "the press sends");

        assertTrue(ShortcutHandler.step(list, ShortcutHandler::isDown, true, 3_000L).isEmpty(), "nothing is repeated while held");
        assertTrue(ShortcutHandler.step(list, ShortcutHandler::isDown, true, 4_000L).isEmpty());

        MouseButtonState.onButton(InputConstants.MOUSE_BUTTON_4, InputConstants.RELEASE);
        assertTrue(ShortcutHandler.step(list, ShortcutHandler::isDown, true, 5_000L).isEmpty());
        MouseButtonState.onButton(InputConstants.MOUSE_BUTTON_4, InputConstants.PRESS);
        assertEquals(List.of(shortcut), ShortcutHandler.step(list, ShortcutHandler::isDown, true, 6_000L), "the next press sends again");
    }

    @Test
    void aMouseButtonHeldWhileAWindowIsOpenDoesNotFireWhenItCloses() {
        Shortcut shortcut = mouseShortcut(InputConstants.MOUSE_BUTTON_5, "/hub");
        List<Shortcut> list = List.of(shortcut);

        MouseButtonState.onButton(InputConstants.MOUSE_BUTTON_5, InputConstants.PRESS);
        assertTrue(ShortcutHandler.step(list, ShortcutHandler::isDown, false, 1_000L).isEmpty(), "a window is open: nothing is sent");
        assertTrue(ShortcutHandler.step(list, ShortcutHandler::isDown, true, 2_000L).isEmpty(), "the key still held is not a new press after closing");
    }

    @Test
    void aMouseShortcutAndAKeyboardShortcutDoNotGetInEachOthersWay() {
        Shortcut mouse = mouseShortcut(InputConstants.MOUSE_BUTTON_4, "/a");
        Shortcut keyboard = new Shortcut();
        keyboard.key = 71;
        keyboard.command = "/b";
        List<Shortcut> list = List.of(mouse, keyboard);

        // Both keys are pressed at the same time (the key G is given as pressed): one is sent per pass, the other waits out the pause
        MouseButtonState.onButton(InputConstants.MOUSE_BUTTON_4, InputConstants.PRESS);
        java.util.function.IntPredicate bothDown = key -> key == 71 || ShortcutHandler.isDown(key);
        assertEquals(List.of(mouse), ShortcutHandler.step(list, bothDown, true, 1_000L), "the first of the list first");
        assertEquals(List.of(keyboard), ShortcutHandler.step(list, bothDown, true, 1_000L + ShortcutHandler.GAP_MILLIS), "the second one after the pause");
        assertTrue(ShortcutHandler.step(list, bothDown, true, 5_000L).isEmpty(), "and nothing more after that, as long as they are held");
    }

    // ------------------------------------------------------------------ which buttons the window lets you bind

    @Test
    void theWindowBindsMiddleRightAndTheSideButtonsButNotTheLeftOne() {
        assertFalse(MouseButtons.isBindable(InputConstants.MOUSE_BUTTON_LEFT), "left remains the click in the window");
        assertTrue(MouseButtons.isBindable(InputConstants.MOUSE_BUTTON_MIDDLE));
        assertTrue(MouseButtons.isBindable(InputConstants.MOUSE_BUTTON_RIGHT));
        assertTrue(MouseButtons.isBindable(InputConstants.MOUSE_BUTTON_4));
        assertTrue(MouseButtons.isBindable(InputConstants.MOUSE_BUTTON_5));
        assertTrue(MouseButtons.isBindable(InputConstants.MOUSE_BUTTON_8));
    }

    @Test
    void noNonsenseButtonIsBindable() {
        for (int button : new int[] {0, -1, InputConstants.MOUSE_BUTTON_8 + 1, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            assertFalse(MouseButtons.isBindable(button), "Taste " + button);
        }
    }
}
