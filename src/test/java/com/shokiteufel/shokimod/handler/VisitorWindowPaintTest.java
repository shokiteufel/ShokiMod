package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.garden.VisitorDecision;
import com.shokiteufel.shokimod.garden.VisitorOffer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * What is drawn in a visitor's window, and the name of the bypass key. Since 2.5.16 the grey square of the locked button no longer lies over the description
 * (it is drawn with the slot, after the item and before the description), and the bypass key is called "Left Control" instead of "key.keyboard.341".
 */
class VisitorWindowPaintTest {

    private static final int ACCEPT = VisitorOffer.ACCEPT_SLOT;
    private static final int REFUSE = VisitorOffer.REFUSE_SLOT;

    // ---- what is drawn ----

    @Test
    void whenRefusingIsBlockedRefuseIsDimmedAndAcceptGetsTheOutline() {
        VisitorDecision.BlockReason reason = VisitorDecision.BlockReason.RARE_REWARD;
        assertEquals(VisitorWindow.Paint.DIM, VisitorWindow.paintFor(reason, REFUSE, false, true));
        assertEquals(VisitorWindow.Paint.OUTLINE, VisitorWindow.paintFor(reason, ACCEPT, false, true));
    }

    @Test
    void whenAcceptingIsBlockedAcceptIsDimmedAndRefuseGetsTheOutline() {
        VisitorDecision.BlockReason reason = VisitorDecision.BlockReason.EXPENSIVE_COPPER;
        assertEquals(VisitorWindow.Paint.DIM, VisitorWindow.paintFor(reason, ACCEPT, false, true));
        assertEquals(VisitorWindow.Paint.OUTLINE, VisitorWindow.paintFor(reason, REFUSE, false, true));
    }

    @Test
    void theBypassKeyTakesTheDimmingAwayButNotTheOutline() {
        VisitorDecision.BlockReason reason = VisitorDecision.BlockReason.RARE_REWARD;
        assertEquals(VisitorWindow.Paint.NONE, VisitorWindow.paintFor(reason, REFUSE, true, true), "with the bypass key held the button looks ordinary");
        assertEquals(VisitorWindow.Paint.OUTLINE, VisitorWindow.paintFor(reason, ACCEPT, true, true));
    }

    @Test
    void theOutlineOptionSwitchesTheOutlineOff() {
        VisitorDecision.BlockReason reason = VisitorDecision.BlockReason.RARE_REWARD;
        assertEquals(VisitorWindow.Paint.NONE, VisitorWindow.paintFor(reason, ACCEPT, false, false));
        assertEquals(VisitorWindow.Paint.DIM, VisitorWindow.paintFor(reason, REFUSE, false, false), "the dimming stays");
    }

    @Test
    void noReasonAndOtherSlotsPaintNothing() {
        assertEquals(VisitorWindow.Paint.NONE, VisitorWindow.paintFor(null, REFUSE, false, true));
        assertEquals(VisitorWindow.Paint.NONE, VisitorWindow.paintFor(null, ACCEPT, false, true));
        for (VisitorDecision.BlockReason reason : VisitorDecision.BlockReason.values()) {
            assertEquals(VisitorWindow.Paint.NONE, VisitorWindow.paintFor(reason, 0, false, true), "a different slot: " + reason);
            assertEquals(VisitorWindow.Paint.NONE, VisitorWindow.paintFor(reason, VisitorOffer.INFO_SLOT, false, true), "the sign: " + reason);
            assertEquals(VisitorWindow.Paint.NONE, VisitorWindow.paintFor(reason, -1, false, true));
        }
    }

    // ---- the name of the key ----

    @Test
    void theRawKeyOfTheScreenshotBecomesLeftControl() {
        assertEquals("Left Control", ShortcutHandler.readableKeyName(341, "key.keyboard.341"));
        assertEquals("Left Control", ShortcutHandler.readableKeyName(341, null));
        assertEquals("Left Control", ShortcutHandler.readableKeyName(341, ""));
        assertEquals("Right Control", ShortcutHandler.readableKeyName(345, "key.keyboard.right.control"));
    }

    @Test
    void aNameTheGameKnowsIsKept() {
        assertEquals("Left Control", ShortcutHandler.readableKeyName(341, "Left Control"));
        assertEquals("Strg links", ShortcutHandler.readableKeyName(341, "Strg links"), "the game's language applies if it knows the name");
        assertEquals("G", ShortcutHandler.readableKeyName(71, "G"));
    }

    @Test
    void ownNamesForTheCommonKeys() {
        assertEquals("G", ShortcutHandler.fallbackKeyName(71));
        assertEquals("A", ShortcutHandler.fallbackKeyName(65));
        assertEquals("Z", ShortcutHandler.fallbackKeyName(90));
        assertEquals("0", ShortcutHandler.fallbackKeyName(48));
        assertEquals("9", ShortcutHandler.fallbackKeyName(57));
        assertEquals("F1", ShortcutHandler.fallbackKeyName(290));
        assertEquals("F12", ShortcutHandler.fallbackKeyName(301));
        assertEquals("Keypad 0", ShortcutHandler.fallbackKeyName(320));
        assertEquals("Keypad 9", ShortcutHandler.fallbackKeyName(329));
        assertEquals("Space", ShortcutHandler.fallbackKeyName(32));
        assertEquals("Left Shift", ShortcutHandler.fallbackKeyName(340));
        assertEquals("Left Alt", ShortcutHandler.fallbackKeyName(342));
        assertEquals("Right Shift", ShortcutHandler.fallbackKeyName(344));
        assertEquals("Tab", ShortcutHandler.fallbackKeyName(258));
        assertEquals("Up Arrow", ShortcutHandler.fallbackKeyName(265));
    }

    @Test
    void anUnknownKeyGetsItsNumberAndNeverAnEmptyName() {
        assertEquals("Key 999", ShortcutHandler.fallbackKeyName(999));
        assertEquals("Key 999", ShortcutHandler.readableKeyName(999, "key.keyboard.999"));
        assertEquals("Key 1", ShortcutHandler.fallbackKeyName(1));
    }

    @Test
    void noOwnNameStartsWithKeyDotSoItIsNeverTakenForARawKey() {
        for (int key = 1; key < 400; key++) {
            String name = ShortcutHandler.fallbackKeyName(key);
            assertEquals(false, name.isBlank(), "Taste " + key);
            assertEquals(false, name.startsWith("key."), "Taste " + key + ": " + name);
        }
    }
}
