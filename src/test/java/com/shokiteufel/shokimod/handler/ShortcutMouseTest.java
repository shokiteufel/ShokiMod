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
 * Shortcuts auf einer Maustaste (2.9.4, Wunsch eines Nutzers: "bei den Shortcuts von Shoki kann ich meine Maus nicht als Key belegen"): ein Tastencode ab 1001, sein Name, die
 * Abfrage und der Weg bis zum Senden - gerechnet mit der echten Abfrage {@link ShortcutHandler#isDown}.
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

    // ------------------------------------------------------------------ der Code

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
        // Tastaturcodes (GLFW) gehen bis 348 (Menu): kein Zusammenstoss
        for (int key = 0; key <= 400; key++) {
            assertFalse(ShortcutHandler.isMouseCode(key), "Tastaturcode " + key);
        }
        assertFalse(ShortcutHandler.isMouseCode(ShortcutHandler.MOUSE_BASE), "1000 selbst ist keine Taste");
        assertFalse(ShortcutHandler.isMouseCode(ShortcutHandler.mouseCode(InputConstants.MOUSE_BUTTON_8) + 1));
        assertFalse(ShortcutHandler.isMouseCode(-1));
        assertFalse(ShortcutHandler.isMouseCode(Integer.MAX_VALUE));
    }

    // ------------------------------------------------------------------ der Name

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
        // Die Taste im Fenster ist 84 Punkte breit, "Mouse Middle" ist der laengste Name: zwoelf Zeichen
        for (int button = InputConstants.MOUSE_BUTTON_LEFT; button <= InputConstants.MOUSE_BUTTON_8; button++) {
            assertTrue(ShortcutHandler.keyName(ShortcutHandler.mouseCode(button)).length() <= 12, "Taste " + button);
        }
    }

    // ------------------------------------------------------------------ die Abfrage

    @Test
    void isDownAsksTheMouseStateForAMouseCode() {
        int code = ShortcutHandler.mouseCode(InputConstants.MOUSE_BUTTON_4);
        assertFalse(ShortcutHandler.isDown(code));
        MouseButtonState.onButton(InputConstants.MOUSE_BUTTON_4, InputConstants.PRESS);
        assertTrue(ShortcutHandler.isDown(code));
        assertFalse(ShortcutHandler.isDown(ShortcutHandler.mouseCode(InputConstants.MOUSE_BUTTON_5)), "eine andere Taste ist nicht unten");
        MouseButtonState.onButton(InputConstants.MOUSE_BUTTON_4, InputConstants.RELEASE);
        assertFalse(ShortcutHandler.isDown(code));
    }

    // ------------------------------------------------------------------ der Weg bis zum Senden

    @Test
    void aMouseShortcutFiresOncePerPress() {
        Shortcut shortcut = mouseShortcut(InputConstants.MOUSE_BUTTON_4, "/warp garden");
        List<Shortcut> list = List.of(shortcut);

        assertTrue(ShortcutHandler.step(list, ShortcutHandler::isDown, true, 1_000L).isEmpty(), "nichts gedrueckt");

        MouseButtonState.onButton(InputConstants.MOUSE_BUTTON_4, InputConstants.PRESS);
        List<Shortcut> fired = ShortcutHandler.step(list, ShortcutHandler::isDown, true, 2_000L);
        assertEquals(List.of(shortcut), fired, "der Druck sendet");

        assertTrue(ShortcutHandler.step(list, ShortcutHandler::isDown, true, 3_000L).isEmpty(), "gehalten wird nichts wiederholt");
        assertTrue(ShortcutHandler.step(list, ShortcutHandler::isDown, true, 4_000L).isEmpty());

        MouseButtonState.onButton(InputConstants.MOUSE_BUTTON_4, InputConstants.RELEASE);
        assertTrue(ShortcutHandler.step(list, ShortcutHandler::isDown, true, 5_000L).isEmpty());
        MouseButtonState.onButton(InputConstants.MOUSE_BUTTON_4, InputConstants.PRESS);
        assertEquals(List.of(shortcut), ShortcutHandler.step(list, ShortcutHandler::isDown, true, 6_000L), "der naechste Druck sendet wieder");
    }

    @Test
    void aMouseButtonHeldWhileAWindowIsOpenDoesNotFireWhenItCloses() {
        Shortcut shortcut = mouseShortcut(InputConstants.MOUSE_BUTTON_5, "/hub");
        List<Shortcut> list = List.of(shortcut);

        MouseButtonState.onButton(InputConstants.MOUSE_BUTTON_5, InputConstants.PRESS);
        assertTrue(ShortcutHandler.step(list, ShortcutHandler::isDown, false, 1_000L).isEmpty(), "ein Fenster ist offen: nichts wird gesendet");
        assertTrue(ShortcutHandler.step(list, ShortcutHandler::isDown, true, 2_000L).isEmpty(), "die noch gehaltene Taste ist nach dem Schliessen kein neuer Druck");
    }

    @Test
    void aMouseShortcutAndAKeyboardShortcutDoNotGetInEachOthersWay() {
        Shortcut mouse = mouseShortcut(InputConstants.MOUSE_BUTTON_4, "/a");
        Shortcut keyboard = new Shortcut();
        keyboard.key = 71;
        keyboard.command = "/b";
        List<Shortcut> list = List.of(mouse, keyboard);

        // Beide Tasten werden gleichzeitig gedrueckt (die Taste G ist als gedrueckt vorgegeben): Gesendet wird einer je Durchgang, der andere wartet die Pause ab
        MouseButtonState.onButton(InputConstants.MOUSE_BUTTON_4, InputConstants.PRESS);
        java.util.function.IntPredicate bothDown = key -> key == 71 || ShortcutHandler.isDown(key);
        assertEquals(List.of(mouse), ShortcutHandler.step(list, bothDown, true, 1_000L), "der erste der Liste zuerst");
        assertEquals(List.of(keyboard), ShortcutHandler.step(list, bothDown, true, 1_000L + ShortcutHandler.GAP_MILLIS), "der zweite nach der Pause");
        assertTrue(ShortcutHandler.step(list, bothDown, true, 5_000L).isEmpty(), "und danach nichts mehr, solange sie gehalten werden");
    }

    // ------------------------------------------------------------------ welche Tasten das Fenster belegen laesst

    @Test
    void theWindowBindsMiddleRightAndTheSideButtonsButNotTheLeftOne() {
        assertFalse(MouseButtons.isBindable(InputConstants.MOUSE_BUTTON_LEFT), "links bleibt der Klick im Fenster");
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
