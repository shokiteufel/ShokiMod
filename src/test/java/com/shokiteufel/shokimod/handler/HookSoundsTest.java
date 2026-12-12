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
 * Fishing > Hook display > Quiet other sounds (28.11.2026): while the own hook is out, all sounds get quieter - never the bite sound, never a sound of the mod
 * itself ("the sounds that come from ShokiMod should still be played"), never one that the muting swallows anyway.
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
        assertFalse(HookSounds.shouldQuiet(true, true, true, false, false), "an own pling, an alert, a click of the mod");
    }

    @Test
    void theBiteSoundIsNeverQuieted() {
        assertFalse(HookSounds.shouldQuiet(true, false, true, true, false));
    }

    @Test
    void nothingIsQuietedWithoutAHookOrWithTheSwitchOff() {
        assertFalse(HookSounds.shouldQuiet(true, false, false, false, false), "no own hook out");
        assertFalse(HookSounds.shouldQuiet(false, false, true, false, false), "setting off");
    }

    @Test
    void aSoundTheMuteSwallowsAnywayIsLeftAlone() {
        // The muting recognises the Reindrake gift by the unchanged volume 0.5
        assertFalse(HookSounds.shouldQuiet(true, false, true, false, true));
    }

    @Test
    void theHookAloneQuietsWithItsOwnAmount() {
        assertEquals(50f, HookSounds.percentFor(true, 50f, false, 100f), 1e-6f, "hook out, aura not active right now: only the share of the Hook display");
        assertEquals(70f, HookSounds.percentFor(true, 70f, false, 100f), 1e-6f);
    }

    @Test
    void theAuraAloneQuietsWithItsOwnAmountAndWithoutAHook() {
        // Requested by the user (28.11.): in the Frozen Blaze category, independent of the other one - between casts there is no hook
        assertEquals(100f, HookSounds.percentFor(false, 50f, true, 100f), 1e-6f, "no hook, the aura is active: only the share of Frozen Blaze");
        assertEquals(60f, HookSounds.percentFor(false, 50f, true, 60f), 1e-6f);
    }

    @Test
    void whenBothApplyTheStrongerAmountCounts() {
        assertEquals(100f, HookSounds.percentFor(true, 50f, true, 100f), 1e-6f);
        assertEquals(80f, HookSounds.percentFor(true, 80f, true, 60f), 1e-6f);
    }

    @Test
    void withNeitherTheSoundStaysAsItIs() {
        assertTrue(HookSounds.percentFor(false, 50f, false, 100f) < 0f, "neither hook nor aura");
        assertFalse(HookSounds.shouldQuiet(true, false, HookSounds.percentFor(false, 50f, false, 100f) >= 0f, false, false));
    }

    @Test
    void anAmountThatIsNonsenseIsLeftOutOrTrimmed() {
        assertTrue(HookSounds.percentFor(true, Float.NaN, false, 100f) < 0f, "nonsense: nothing");
        assertEquals(60f, HookSounds.percentFor(true, Float.NaN, true, 60f), 1e-6f, "the other one still applies");
        assertEquals(100f, HookSounds.percentFor(true, 250f, false, 0f), 1e-6f, "above 100: to 100");
        assertEquals(0f, HookSounds.percentFor(true, -5f, false, 0f), 1e-6f, "below 0: to 0 (changes nothing)");
    }

    @Test
    void theAuraActsOnlyWithTheFullSetAndTimeOnTheClock() {
        assertTrue(FrozenBlaze.auraActive(true, 12_000L));
        assertTrue(FrozenBlaze.auraActive(true, 1L), "up to the last millisecond");
        assertFalse(FrozenBlaze.auraActive(true, 0L), "time expired");
        assertFalse(FrozenBlaze.auraActive(false, 12_000L), "without the whole set there is no aura");
    }

    @Test
    void theFrozenBlazeOptionIsOffFromTheStartAndFullAtOneHundred() {
        ModConfig.FrozenBlazeCategory c = ModConfig.INSTANCE.fishing.frozenBlaze;
        assertFalse(c.quietSounds);
        assertEquals(100f, c.quietSoundsBy, 1e-6f, "default: completely off ('that they are off')");
        assertFalse(FeatureGate.auraSounds());
        assertFalse(FeatureGate.frozenBlaze(), "without a setting the set is not looked for");
    }

    @Test
    void theFrozenBlazeOptionIsIndependentOfTheHookDisplayOne() {
        ModConfig.INSTANCE.fishing.frozenBlaze.quietSounds = true;
        // The Hook display stays off: the aura setting works anyway, and it does not switch the other one on
        assertTrue(FeatureGate.auraSounds());
        assertFalse(FeatureGate.hookSounds(), "Quiet other sounds of the Hook display stays off");
        assertTrue(FeatureGate.frozenBlaze(), "the set recognition and the aura clock are running now");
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
        assertEquals(0.0f, HookSounds.quieter(0.8f, 100f), 1e-6f, "100 mutes");
        assertEquals(1.0f, HookSounds.quieter(1.0f, 0f), 1e-6f, "0 changes nothing");
    }

    @Test
    void quieterTakesNonsenseInStride() {
        assertEquals(0.0f, HookSounds.quieter(1.0f, 150f), 1e-6f, "above 100: mute");
        assertEquals(1.0f, HookSounds.quieter(1.0f, -20f), 1e-6f, "below 0: unchanged");
        assertEquals(0.7f, HookSounds.quieter(0.7f, Float.NaN), 1e-6f, "nonsense: unchanged");
    }

    @Test
    void itIsOffFromTheStartAndTheDefaultIsHalf() {
        ModConfig.HookDisplayCategory c = ModConfig.INSTANCE.fishing.hookDisplay;
        assertFalse(c.quietOthers);
        assertEquals(50f, c.quietOthersBy, 1e-6f);
        assertFalse(FeatureGate.hookSounds(), "without the setting no sound asks");
    }

    // ---- Pling louder by (2.7.10) ----

    @Test
    void plingLouderIsOffFromTheStartInBothCategories() {
        assertEquals(0f, ModConfig.INSTANCE.fishing.hookDisplay.plingLouderBy, 1e-6f, "Hook display: default 0 = unchanged");
        assertEquals(0f, ModConfig.INSTANCE.fishing.frozenBlaze.plingLouderBy, 1e-6f, "Frozen Blaze: default 0 = unchanged");
        assertEquals(0, HookSounds.extraCopies(ModConfig.INSTANCE.fishing.hookDisplay.plingLouderBy).length, "no copy as long as nothing is set");
    }

    @Test
    void louderCountsOnlyWhereTheCategoryApplies() {
        assertEquals(200f, HookSounds.louderFor(true, 200f, false, 400f), 1e-6f, "only the Hook display: hook out, aura not active");
        assertEquals(300f, HookSounds.louderFor(false, 100f, true, 300f), 1e-6f, "only Frozen Blaze: the aura is active, no hook");
        assertEquals(0f, HookSounds.louderFor(false, 400f, false, 400f), 1e-6f, "neither hook nor aura");
    }

    @Test
    void whenBothApplyTheLargerLouderCounts() {
        assertEquals(300f, HookSounds.louderFor(true, 300f, true, 100f), 1e-6f);
        assertEquals(400f, HookSounds.louderFor(true, 100f, true, 400f), 1e-6f);
    }

    @Test
    void louderTakesNonsenseInStride() {
        assertEquals(0f, HookSounds.louderFor(true, Float.NaN, false, 0f), 1e-6f, "nonsense: nothing");
        assertEquals(150f, HookSounds.louderFor(true, Float.NaN, true, 150f), 1e-6f, "the other one still applies");
        assertEquals(400f, HookSounds.louderFor(true, 900f, false, 0f), 1e-6f, "above 400: to 400");
        assertEquals(0f, HookSounds.louderFor(true, -50f, false, 0f), 1e-6f, "below 0: nothing");
    }

    @Test
    void theCopiesAddUpToTheWantedLoudness() {
        // original + copies = 1 + percent / 100
        assertArrayEquals(new float[] {1.0f}, HookSounds.extraCopies(100f), 1e-6f, "+100 %: twice as loud = one full copy");
        assertArrayEquals(new float[] {1.0f, 1.0f, 0.5f}, HookSounds.extraCopies(250f), 1e-6f, "+250 %: two full and one half");
        assertArrayEquals(new float[] {1.0f, 1.0f, 1.0f, 1.0f}, HookSounds.extraCopies(400f), 1e-6f, "+400 %: fivefold = four full copies");
        assertArrayEquals(new float[] {0.25f}, HookSounds.extraCopies(25f), 1e-6f, "+25 %: a quarter copy");
        assertArrayEquals(new float[] {1.0f, 0.75f}, HookSounds.extraCopies(175f), 1e-6f);
    }

    @Test
    void everyStepOfTheSliderGivesTheRightTotal() {
        for (int percent = 0; percent <= 400; percent += 25) {
            float[] copies = HookSounds.extraCopies(percent);
            float sum = 0f;
            for (float c : copies) {
                assertTrue(c > 0f && c <= 1.0f, "each copy at most as loud as the original: " + percent);
                sum += c;
            }
            assertEquals(percent / 100f, sum, 1e-4f, "sum of the copies at " + percent);
            assertTrue(copies.length <= 4, "at most four copies: " + percent);
        }
    }

    @Test
    void theCopiesAreTrimmedAndNonsenseGivesNone() {
        assertEquals(4, HookSounds.extraCopies(1000f).length, "above 400: to four copies");
        assertEquals(0, HookSounds.extraCopies(0f).length);
        assertEquals(0, HookSounds.extraCopies(-10f).length);
        assertEquals(0, HookSounds.extraCopies(Float.NaN).length);
    }

    @Test
    void onlyTheBiteSoundIsBoostedAndOnlyWhenNotMuted() {
        assertTrue(HookSounds.shouldBoost(100f, true, false));
        assertFalse(HookSounds.shouldBoost(100f, false, false), "an ordinary sound never gets louder");
        assertFalse(HookSounds.shouldBoost(0f, true, false), "setting 0: nothing");
        assertFalse(HookSounds.shouldBoost(100f, true, true), "the muting takes precedence");
    }

    @Test
    void theBiteSoundIsStillNeverQuietedWhileItIsBoosted() {
        assertFalse(HookSounds.shouldQuiet(true, false, true, true, false), "the bite sound never gets quieter, even when it is made louder");
    }

    @Test
    void theMuteCanBeAskedWithoutCounting() {
        ModConfig.INSTANCE.fishing.mute.jadeDragon = true;
        SoundMute.setInDragonCaveForTest(true);
        try {
            Identifier dragon = Identifier.withDefaultNamespace("entity.ender_dragon.growl");
            int before = SoundMute.mutedCount();
            assertTrue(SoundMute.wouldCancel(dragon, 1.0f));
            assertEquals(before, SoundMute.mutedCount(), "only asked, not swallowed");
            assertTrue(SoundMute.shouldCancel(dragon, 1.0f));
            assertEquals(before + 1, SoundMute.mutedCount(), "swallowed counts");
            assertFalse(SoundMute.wouldCancel(Identifier.withDefaultNamespace("block.note_block.pling"), 1.0f));
        } finally {
            SoundMute.setInDragonCaveForTest(false);
        }
    }
}
