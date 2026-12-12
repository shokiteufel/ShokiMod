package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig.EffectEntry;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which effects in the list are under "God Potion": name and level as in the wiki, with two exceptions */
class EffectsTrackerGodPotionTest {

    @Test
    void theWikiEffectsWithTheirLevelAreGodPotionEffects() {
        assertTrue(EffectsTracker.isGodPotion("Critical IV"));
        assertTrue(EffectsTracker.isGodPotion("Regeneration IX"));
        assertTrue(EffectsTracker.isGodPotion("Alchemy XP Boost III"));
        assertTrue(EffectsTracker.isGodPotion("  speed   VIII "), "spelling and spaces do not count");
    }

    @Test
    void theSameNameWithAnotherLevelIsAnOrdinaryPotion() {
        assertFalse(EffectsTracker.isGodPotion("Speed VI"));
        assertFalse(EffectsTracker.isGodPotion("Strength VII"));
    }

    @Test
    void jerryCandyCountsWithAnyLevelBecauseTheWikiWritesItWithoutOne() {
        assertTrue(EffectsTracker.isGodPotion("Jerry Candy I"), "that is how it appears in the game");
        assertTrue(EffectsTracker.isGodPotion("Jerry Candy"));
        assertTrue(EffectsTracker.isGodPotion("jerry candy ii"));
    }

    @Test
    void healingNineIsAGodPotionEffectLikeRegenerationNine() {
        assertTrue(EffectsTracker.isGodPotion("Healing IX"));
        assertFalse(EffectsTracker.isGodPotion("Healing V"), "only with the level of the God Potion");
    }

    @Test
    void petGrowthIsAGodPotionEffectAndPetLuckIsNoLonger() {
        assertTrue(EffectsTracker.isGodPotion("Pet Growth IV"));
        assertFalse(EffectsTracker.isGodPotion("Pet Luck IV"));
    }

    @Test
    void oldPetLuckEntriesLeaveTheListUnlessOneIsStillRunning() {
        long now = 1_000_000L;
        Map<String, EffectEntry> list = new LinkedHashMap<>();
        put(list, "Pet Luck IV", 0L);
        put(list, "Pet Luck III", now - 1);
        put(list, "Pet Luck II", now + 60_000L);
        put(list, "Pet Growth IV", 0L);
        put(list, "Magic Find IV", 0L);
        assertEquals(List.of("pet luck iv", "pet luck iii"), EffectsTracker.removeGone(list, now));
        assertEquals(List.of("pet luck ii", "pet growth iv", "magic find iv"), List.copyOf(list.keySet()));
    }

    private static void put(Map<String, EffectEntry> list, String name, long expiry) {
        EffectEntry e = new EffectEntry();
        e.name = name;
        e.expiry = expiry;
        list.put(name.toLowerCase(Locale.ROOT), e);
    }

    @Test
    void aNameThatOnlyStartsLikeJerryCandyIsNotOne() {
        assertFalse(EffectsTracker.isGodPotion("Jerry Candy Jar I"));
        assertFalse(EffectsTracker.isGodPotion("Candy I"));
        assertFalse(EffectsTracker.isGodPotion(null));
    }
}
