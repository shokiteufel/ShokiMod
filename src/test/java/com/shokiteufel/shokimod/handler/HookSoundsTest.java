package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Fishing > Hook display > Quiet other sounds (28.11.2026): Solange der eigene Haken draussen ist, werden alle Toene leiser - nie der Biss-Ton, nie ein Ton der Mod
 * selbst ("die Sounds, die von ShokiMod kommen, sollen weiterhin abgespielt werden"), nie einer, den die Stummschaltung ohnehin verschluckt.
 */
class HookSoundsTest {

    @BeforeEach
    void freshConfig() {
        ModConfig.INSTANCE = new ModConfig();
    }

    @Test
    void anOrdinarySoundWhileFishingIsQuieted() {
        assertTrue(HookSounds.shouldQuiet(true, false, true, false, false));
    }

    @Test
    void theModsOwnSoundsAreNeverQuieted() {
        assertFalse(HookSounds.shouldQuiet(true, true, true, false, false), "ein eigenes Pling, ein Alarm, ein Klick der Mod");
    }

    @Test
    void theBiteSoundIsNeverQuieted() {
        assertFalse(HookSounds.shouldQuiet(true, false, true, true, false));
    }

    @Test
    void nothingIsQuietedWithoutAHookOrWithTheSwitchOff() {
        assertFalse(HookSounds.shouldQuiet(true, false, false, false, false), "kein eigener Haken draussen");
        assertFalse(HookSounds.shouldQuiet(false, false, true, false, false), "Einstellung aus");
    }

    @Test
    void aSoundTheMuteSwallowsAnywayIsLeftAlone() {
        // Die Stummschaltung erkennt das Reindrake-Geschenk an der unveraenderten Lautstaerke 0,5
        assertFalse(HookSounds.shouldQuiet(true, false, true, false, true));
    }

    @Test
    void theHookAloneQuietsWithItsOwnAmount() {
        assertEquals(50f, HookSounds.percentFor(true, 50f, false, 100f), 1e-6f, "Haken draussen, Aura gerade nicht aktiv: nur der Anteil der Hook display");
        assertEquals(70f, HookSounds.percentFor(true, 70f, false, 100f), 1e-6f);
    }

    @Test
    void theAuraAloneQuietsWithItsOwnAmountAndWithoutAHook() {
        // Wunsch des Users (28.11.): in der Frozen-Blaze-Kategorie, unabhaengig von der anderen - zwischen den Wuerfen gibt es keinen Haken
        assertEquals(100f, HookSounds.percentFor(false, 50f, true, 100f), 1e-6f, "kein Haken, die Aura wirkt: nur der Anteil von Frozen Blaze");
        assertEquals(60f, HookSounds.percentFor(false, 50f, true, 60f), 1e-6f);
    }

    @Test
    void whenBothApplyTheStrongerAmountCounts() {
        assertEquals(100f, HookSounds.percentFor(true, 50f, true, 100f), 1e-6f);
        assertEquals(80f, HookSounds.percentFor(true, 80f, true, 60f), 1e-6f);
    }

    @Test
    void withNeitherTheSoundStaysAsItIs() {
        assertTrue(HookSounds.percentFor(false, 50f, false, 100f) < 0f, "weder Haken noch Aura");
        assertFalse(HookSounds.shouldQuiet(true, false, HookSounds.percentFor(false, 50f, false, 100f) >= 0f, false, false));
    }

    @Test
    void anAmountThatIsNonsenseIsLeftOutOrTrimmed() {
        assertTrue(HookSounds.percentFor(true, Float.NaN, false, 100f) < 0f, "Unsinn: nichts");
        assertEquals(60f, HookSounds.percentFor(true, Float.NaN, true, 60f), 1e-6f, "der andere gilt trotzdem");
        assertEquals(100f, HookSounds.percentFor(true, 250f, false, 0f), 1e-6f, "ueber 100: auf 100");
        assertEquals(0f, HookSounds.percentFor(true, -5f, false, 0f), 1e-6f, "unter 0: auf 0 (aendert nichts)");
    }

    @Test
    void theAuraActsOnlyWithTheFullSetAndTimeOnTheClock() {
        assertTrue(FrozenBlaze.auraActive(true, 12_000L));
        assertTrue(FrozenBlaze.auraActive(true, 1L), "bis zur letzten Millisekunde");
        assertFalse(FrozenBlaze.auraActive(true, 0L), "Zeit abgelaufen");
        assertFalse(FrozenBlaze.auraActive(false, 12_000L), "ohne das ganze Set gibt es keine Aura");
    }

    @Test
    void theFrozenBlazeOptionIsOffFromTheStartAndFullAtOneHundred() {
        ModConfig.FrozenBlazeCategory c = ModConfig.INSTANCE.fishing.frozenBlaze;
        assertFalse(c.quietSounds);
        assertEquals(100f, c.quietSoundsBy, 1e-6f, "Vorgabe: ganz aus ('dass sie aus sind')");
        assertFalse(FeatureGate.auraSounds());
        assertFalse(FeatureGate.frozenBlaze(), "ohne Einstellung wird das Set nicht gesucht");
    }

    @Test
    void theFrozenBlazeOptionIsIndependentOfTheHookDisplayOne() {
        ModConfig.INSTANCE.fishing.frozenBlaze.quietSounds = true;
        // Die Hook display bleibt aus: die Aura-Einstellung wirkt trotzdem, und sie schaltet die andere nicht ein
        assertTrue(FeatureGate.auraSounds());
        assertFalse(FeatureGate.hookSounds(), "Quiet other sounds bei der Hook display bleibt aus");
        assertTrue(FeatureGate.frozenBlaze(), "die Set-Erkennung und die Aura-Uhr laufen jetzt");
        assertFalse(ModConfig.INSTANCE.fishing.hookDisplay.quietOthers);
    }

    @Test
    void theHookDisplayOptionNeedsNothingFromFrozenBlaze() {
        ModConfig.INSTANCE.fishing.hookDisplay.quietOthers = true;
        assertFalse(FeatureGate.auraSounds());
        assertFalse(ModConfig.INSTANCE.fishing.frozenBlaze.quietSounds);
    }

    @Test
    void quieterTakesThePercentOff() {
        assertEquals(0.5f, HookSounds.quieter(1.0f, 50f), 1e-6f);
        assertEquals(0.25f, HookSounds.quieter(0.5f, 50f), 1e-6f);
        assertEquals(0.3f, HookSounds.quieter(1.0f, 70f), 1e-6f);
        assertEquals(0.0f, HookSounds.quieter(0.8f, 100f), 1e-6f, "100 macht stumm");
        assertEquals(1.0f, HookSounds.quieter(1.0f, 0f), 1e-6f, "0 aendert nichts");
    }

    @Test
    void quieterTakesNonsenseInStride() {
        assertEquals(0.0f, HookSounds.quieter(1.0f, 150f), 1e-6f, "ueber 100: stumm");
        assertEquals(1.0f, HookSounds.quieter(1.0f, -20f), 1e-6f, "unter 0: unveraendert");
        assertEquals(0.7f, HookSounds.quieter(0.7f, Float.NaN), 1e-6f, "Unsinn: unveraendert");
    }

    @Test
    void itIsOffFromTheStartAndTheDefaultIsHalf() {
        ModConfig.HookDisplayCategory c = ModConfig.INSTANCE.fishing.hookDisplay;
        assertFalse(c.quietOthers);
        assertEquals(50f, c.quietOthersBy, 1e-6f);
        assertFalse(FeatureGate.hookSounds(), "ohne die Einstellung fragt kein Ton nach");
    }

    // ---- Pling louder by (2.7.10) ----

    @Test
    void plingLouderIsOffFromTheStartInBothCategories() {
        assertEquals(0f, ModConfig.INSTANCE.fishing.hookDisplay.plingLouderBy, 1e-6f, "Hook display: Vorgabe 0 = unveraendert");
        assertEquals(0f, ModConfig.INSTANCE.fishing.frozenBlaze.plingLouderBy, 1e-6f, "Frozen Blaze: Vorgabe 0 = unveraendert");
        assertEquals(0, HookSounds.extraCopies(ModConfig.INSTANCE.fishing.hookDisplay.plingLouderBy).length, "keine Kopie, solange nichts eingestellt ist");
    }

    @Test
    void louderCountsOnlyWhereTheCategoryApplies() {
        assertEquals(200f, HookSounds.louderFor(true, 200f, false, 400f), 1e-6f, "nur die Hook display: Haken draussen, Aura nicht aktiv");
        assertEquals(300f, HookSounds.louderFor(false, 100f, true, 300f), 1e-6f, "nur Frozen Blaze: die Aura wirkt, kein Haken");
        assertEquals(0f, HookSounds.louderFor(false, 400f, false, 400f), 1e-6f, "weder Haken noch Aura");
    }

    @Test
    void whenBothApplyTheLargerLouderCounts() {
        assertEquals(300f, HookSounds.louderFor(true, 300f, true, 100f), 1e-6f);
        assertEquals(400f, HookSounds.louderFor(true, 100f, true, 400f), 1e-6f);
    }

    @Test
    void louderTakesNonsenseInStride() {
        assertEquals(0f, HookSounds.louderFor(true, Float.NaN, false, 0f), 1e-6f, "Unsinn: nichts");
        assertEquals(150f, HookSounds.louderFor(true, Float.NaN, true, 150f), 1e-6f, "der andere gilt trotzdem");
        assertEquals(400f, HookSounds.louderFor(true, 900f, false, 0f), 1e-6f, "ueber 400: auf 400");
        assertEquals(0f, HookSounds.louderFor(true, -50f, false, 0f), 1e-6f, "unter 0: nichts");
    }

    @Test
    void theCopiesAddUpToTheWantedLoudness() {
        // Original + Kopien = 1 + Prozent / 100
        assertArrayEquals(new float[] {1.0f}, HookSounds.extraCopies(100f), 1e-6f, "+100 %: doppelt so laut = eine volle Kopie");
        assertArrayEquals(new float[] {1.0f, 1.0f, 0.5f}, HookSounds.extraCopies(250f), 1e-6f, "+250 %: zwei volle und eine halbe");
        assertArrayEquals(new float[] {1.0f, 1.0f, 1.0f, 1.0f}, HookSounds.extraCopies(400f), 1e-6f, "+400 %: fuenffach = vier volle Kopien");
        assertArrayEquals(new float[] {0.25f}, HookSounds.extraCopies(25f), 1e-6f, "+25 %: eine Viertelkopie");
        assertArrayEquals(new float[] {1.0f, 0.75f}, HookSounds.extraCopies(175f), 1e-6f);
    }

    @Test
    void everyStepOfTheSliderGivesTheRightTotal() {
        for (int percent = 0; percent <= 400; percent += 25) {
            float[] copies = HookSounds.extraCopies(percent);
            float sum = 0f;
            for (float c : copies) {
                assertTrue(c > 0f && c <= 1.0f, "jede Kopie hoechstens ganz so laut wie das Original: " + percent);
                sum += c;
            }
            assertEquals(percent / 100f, sum, 1e-4f, "Summe der Kopien bei " + percent);
            assertTrue(copies.length <= 4, "hoechstens vier Kopien: " + percent);
        }
    }

    @Test
    void theCopiesAreTrimmedAndNonsenseGivesNone() {
        assertEquals(4, HookSounds.extraCopies(1000f).length, "ueber 400: auf vier Kopien");
        assertEquals(0, HookSounds.extraCopies(0f).length);
        assertEquals(0, HookSounds.extraCopies(-10f).length);
        assertEquals(0, HookSounds.extraCopies(Float.NaN).length);
    }

    @Test
    void onlyTheBiteSoundIsBoostedAndOnlyWhenNotMuted() {
        assertTrue(HookSounds.shouldBoost(100f, true, false));
        assertFalse(HookSounds.shouldBoost(100f, false, false), "ein gewoehnlicher Ton wird nie lauter");
        assertFalse(HookSounds.shouldBoost(0f, true, false), "Einstellung 0: nichts");
        assertFalse(HookSounds.shouldBoost(100f, true, true), "die Stummschaltung hat Vorrang");
    }

    @Test
    void theBiteSoundIsStillNeverQuietedWhileItIsBoosted() {
        assertFalse(HookSounds.shouldQuiet(true, false, true, true, false), "der Biss-Ton wird nie leiser, auch wenn er lauter gemacht wird");
    }

    @Test
    void theMuteCanBeAskedWithoutCounting() {
        ModConfig.INSTANCE.fishing.mute.jadeDragon = true;
        SoundMute.setInDragonCaveForTest(true);
        try {
            Identifier dragon = Identifier.withDefaultNamespace("entity.ender_dragon.growl");
            int before = SoundMute.mutedCount();
            assertTrue(SoundMute.wouldCancel(dragon, 1.0f));
            assertEquals(before, SoundMute.mutedCount(), "nur gefragt, nicht verschluckt");
            assertTrue(SoundMute.shouldCancel(dragon, 1.0f));
            assertEquals(before + 1, SoundMute.mutedCount(), "verschluckt zaehlt");
            assertFalse(SoundMute.wouldCancel(Identifier.withDefaultNamespace("block.note_block.pling"), 1.0f));
        } finally {
            SoundMute.setInDragonCaveForTest(false);
        }
    }
}
