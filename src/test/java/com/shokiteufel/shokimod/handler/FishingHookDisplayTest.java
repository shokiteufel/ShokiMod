package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Requested by the user (26.11.): the time above the fishing hook large on the screen, as in SkyHanni ("Fishing Hook Display").
 *
 * The rule from there: the name of the armor stand at the hook is either a number in yellow and bold ("3.0") or a "!!!" in any
 * colour. Everything else (damage numbers, mob names) is not it.
 */
class FishingHookDisplayTest {

    @Test
    void aYellowBoldNumberIsTheCountdown() {
        FishingHookDisplay.Reading r = FishingHookDisplay.read("§e§l3.0");
        assertNotNull(r);
        assertFalse(r.alert());
        assertEquals(3.0, r.seconds(), 1e-9);
        assertEquals(1.2, FishingHookDisplay.read("§e§l1.2").seconds(), 1e-9);
        assertEquals(12.0, FishingHookDisplay.read("§e§l12").seconds(), 1e-9, "whole numbers too");
    }

    @Test
    void theBangsAreTheAlertInAnyColour() {
        assertTrue(FishingHookDisplay.read("§c§l!!!").alert());
        assertTrue(FishingHookDisplay.read("!!!").alert());
        assertTrue(FishingHookDisplay.read("§a!!!").alert());
    }

    @Test
    void otherNamesNextToTheHookAreNotTheTimer() {
        assertNull(FishingHookDisplay.read("§736"), "a damage number in grey");
        assertNull(FishingHookDisplay.read("§772"));
        assertNull(FishingHookDisplay.read("3.0"), "without yellow and bold");
        assertNull(FishingHookDisplay.read("§e3.0"), "yellow, but not bold");
        assertNull(FishingHookDisplay.read("§c§lYeti"));
        assertNull(FishingHookDisplay.read("§e§l3.0 s"));
        assertNull(FishingHookDisplay.read(""));
        assertNull(FishingHookDisplay.read(null));
    }

    @Test
    void aResetSignInFrontIsAllowed() {
        assertEquals(2.5, FishingHookDisplay.read("§r§e§l2.5").seconds(), 1e-9);
    }

    @Test
    void theAlertIsReplacedByTheCustomTextWithAmpersandColours() {
        FishingHookDisplay.Reading alert = FishingHookDisplay.read("§c§l!!!");
        assertEquals("§a§lNOW", FishingHookDisplay.textFor(alert, 0f, "&a&lNOW"));
    }

    @Test
    void theNumberStaysHypixelsOwnUntilTheCustomTime() {
        FishingHookDisplay.Reading three = FishingHookDisplay.read("§e§l3.0");
        FishingHookDisplay.Reading half = FishingHookDisplay.read("§e§l0.4");
        FishingHookDisplay.Reading zero = FishingHookDisplay.read("§e§l0.0");
        assertEquals("§e§l3.0", FishingHookDisplay.textFor(three, 0.5f, "&c&l!!!"));
        assertEquals("§e§l0.4", FishingHookDisplay.textFor(half, 0.3f, "&c&l!!!"), "still too early");
        assertEquals("§c§l!!!", FishingHookDisplay.textFor(half, 0.4f, "&c&l!!!"), "exactly the configured time already counts");
        assertEquals("§c§l!!!", FishingHookDisplay.textFor(half, 1.0f, "&c&l!!!"));
        assertEquals("§c§l!!!", FishingHookDisplay.textFor(zero, 0f, "&c&l!!!"), "at zero, even without lead time");
    }

    @Test
    void anEmptyCustomAlertFallsBackToHypixelsText() {
        FishingHookDisplay.Reading alert = FishingHookDisplay.read("§c§l!!!");
        assertEquals("§c§l!!!", FishingHookDisplay.textFor(alert, 0f, ""));
        assertEquals("§c§l!!!", FishingHookDisplay.textFor(alert, 0f, null));
    }

    @Test
    void noReadingNoText() {
        assertNull(FishingHookDisplay.textFor(null, 0f, "&c&l!!!"));
    }

    // ------------------------------------------------------------------ alert from the bite sound (Fishing log from 28.11.)

    @Test
    void theBiteSoundIsTheNoteBlockPlingAtNormalPitchAndFullVolume() {
        // Four out of four bites in the log: minecraft:block.note_block.pling, pitch 1.00, vol 1.00
        assertTrue(FishingHookDisplay.isBiteSound("minecraft", "block.note_block.pling", 1.00f, 1.00f));
        assertTrue(FishingHookDisplay.isBiteSound("minecraft", "block.note_block.pling", 1.004f, 0.996f), "Rundung");
    }

    @Test
    void otherPlingsAreNotTheBite() {
        // The sound sequence after reeling in, in the log: the same pling, but pitch 0.59 to 1.17 and vol 0.4 / 0.8
        assertFalse(FishingHookDisplay.isBiteSound("minecraft", "block.note_block.pling", 0.59f, 0.80f));
        assertFalse(FishingHookDisplay.isBiteSound("minecraft", "block.note_block.pling", 1.17f, 0.40f));
        assertFalse(FishingHookDisplay.isBiteSound("minecraft", "block.note_block.pling", 1.00f, 0.80f), "right pitch, wrong volume");
        assertFalse(FishingHookDisplay.isBiteSound("minecraft", "block.note_block.bell", 1.00f, 1.00f));
        assertFalse(FishingHookDisplay.isBiteSound("rfu", "block.note_block.pling", 1.00f, 1.00f), "a different namespace");
        assertFalse(FishingHookDisplay.isBiteSound("minecraft", "entity.fishing_bobber.splash", 1.00f, 1.00f));
        assertFalse(FishingHookDisplay.isBiteSound(null, null, 1.00f, 1.00f));
    }

    @Test
    void theHeardBiteMakesTheAlertEvenIfTheStandShowsNothingOrStillTheTime() {
        FishingHookDisplay.Reading time = FishingHookDisplay.read("§e§l0.1");
        FishingHookDisplay.Reading alert = FishingHookDisplay.withSoundAlert(null, true);
        assertNotNull(alert);
        assertTrue(alert.alert(), "no readable armor stand: the alert anyway");
        assertTrue(FishingHookDisplay.withSoundAlert(time, true).alert(), "the armor stand still shows the time: the alert wins");
        assertEquals("§c§l!!!", FishingHookDisplay.textFor(alert, 0f, ""), "without own text the red !!!");
        assertEquals("§a§lNOW", FishingHookDisplay.textFor(alert, 0f, "&a&lNOW"), "the custom alert text of the setting");
    }

    @Test
    void withoutTheBiteNothingChanges() {
        FishingHookDisplay.Reading time = FishingHookDisplay.read("§e§l1.4");
        assertEquals(time, FishingHookDisplay.withSoundAlert(time, false));
        assertNull(FishingHookDisplay.withSoundAlert(null, false), "no armor stand, no sound: the overlay stays empty");
        FishingHookDisplay.Reading alert = FishingHookDisplay.read("§c§l!!!");
        assertEquals(alert, FishingHookDisplay.withSoundAlert(alert, true), "the armor stand already shows the alert: unchanged");
    }

    @Test
    void theSoundAlertIsOffFromTheStart() {
        com.shokiteufel.shokimod.data.ModConfig.INSTANCE = new com.shokiteufel.shokimod.data.ModConfig();
        assertFalse(com.shokiteufel.shokimod.data.ModConfig.INSTANCE.fishing.hookDisplay.soundAlert);
    }
}
