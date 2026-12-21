package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.HotbarCooldown.Ability;
import com.shokiteufel.shokimod.handler.HotbarCooldown.Line;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Misc > Hotbar cooldowns: name of the ability from the action bar, cooldown from the description, the number and the counters.
 * The descriptions are built after the layout Hypixel writes ("Ability: Name  RIGHT CLICK" ... "Cooldown: 10s"); the numbers in them are chosen for the test.
 */
class HotbarCooldownTest {

    private static final List<String> GYROKINETIC = List.of(
            "Ability: Cells Alignment  RIGHT CLICK",
            "Align yourself and nearby players with the ground.",
            "Mana Cost: 90",
            "Cooldown: 10s",
            "",
            "Ability: Gravity Storm  LEFT CLICK",
            "Creates a storm that pulls enemies in.",
            "Mana Cost: 45",
            "Cooldown: 30s");

    @BeforeEach
    @AfterEach
    void clean() {
        HotbarCooldown.clear();
    }

    // ------------------------------------------------------------------ action bar

    @Test
    void theAbilityNameComesFromTheManaPartOfTheActionBar() {
        assertEquals("Instant Transmission",
                HotbarCooldown.abilityFromActionBar("3,848/3,473❤     -24 Mana (Instant Transmission)     2,507/2,507✎ Mana"));
        assertEquals("Cells Alignment", HotbarCooldown.abilityFromActionBar("-90 Mana (Cells Alignment)"));
    }

    @Test
    void anActionBarWithoutAnAbilityHasNoName() {
        assertNull(HotbarCooldown.abilityFromActionBar("3,848/3,473❤     2,507/2,507✎ Mana"));
        assertNull(HotbarCooldown.abilityFromActionBar("-90 Mana"), "without parentheses no name");
        assertNull(HotbarCooldown.abilityFromActionBar(""));
        assertNull(HotbarCooldown.abilityFromActionBar(null));
        assertNull(HotbarCooldown.abilityFromActionBar("-5 Mana ()"), "empty parentheses");
    }

    // ------------------------------------------------------------------ description

    @Test
    void aWandWithTwoAbilitiesGivesBothWithTheirOwnTime() {
        assertEquals(List.of(new Ability("Cells Alignment", 10_000L), new Ability("Gravity Storm", 30_000L)),
                HotbarCooldown.abilitiesOf(GYROKINETIC));
    }

    @Test
    void theClickWordsBehindTheNameAreNotPartOfIt() {
        assertEquals("Rapid Fire", HotbarCooldown.abilitiesOf(List.of("Ability: Rapid Fire  SNEAK RIGHT CLICK", "Cooldown: 5s")).get(0).name());
        assertEquals("Ember Rod", HotbarCooldown.abilitiesOf(List.of("Item Ability: Ember Rod  RIGHT CLICK", "Cooldown: 30s")).get(0).name(),
                "older descriptions write \"Item Ability\"");
        assertEquals("Passive Thing", HotbarCooldown.abilitiesOf(List.of("Ability: Passive Thing", "Cooldown: 3s")).get(0).name(),
                "without click indication");
    }

    @Test
    void aNameThatStartsWithAClickWordKeepsItself() {
        assertEquals("Left Hook", HotbarCooldown.abilitiesOf(List.of("Ability: Left Hook  RIGHT CLICK", "Cooldown: 4s")).get(0).name());
        assertEquals("Right Of Way", HotbarCooldown.abilitiesOf(List.of("Ability: Right Of Way  LEFT CLICK", "Cooldown: 4s")).get(0).name());
    }

    @Test
    void anAbilityWithoutACooldownLineIsLeftOut() {
        assertTrue(HotbarCooldown.abilitiesOf(List.of("Ability: Toggle  RIGHT CLICK", "Turns it on.", "Mana Cost: 10")).isEmpty());
        // The cooldown belongs to the ability before it, not to the next one
        List<Ability> abilities = HotbarCooldown.abilitiesOf(List.of(
                "Ability: First  RIGHT CLICK", "No cooldown here.",
                "Ability: Second  LEFT CLICK", "Cooldown: 8s"));
        assertEquals(List.of(new Ability("Second", 8_000L)), abilities);
    }

    @Test
    void aCooldownLineWithoutAnAbilityBeforeItCountsForNothing() {
        assertTrue(HotbarCooldown.abilitiesOf(List.of("Cooldown: 10s")).isEmpty());
        assertTrue(HotbarCooldown.abilitiesOf(List.of()).isEmpty());
    }

    @Test
    void theCooldownIsLookedUpByTheAbilityName() {
        assertEquals(10_000L, HotbarCooldown.cooldownOf(GYROKINETIC, "Cells Alignment"));
        assertEquals(30_000L, HotbarCooldown.cooldownOf(GYROKINETIC, "Gravity Storm"));
        assertEquals(30_000L, HotbarCooldown.cooldownOf(GYROKINETIC, "gravity storm"), "upper/lower case does not matter");
        assertEquals(0L, HotbarCooldown.cooldownOf(GYROKINETIC, "Instant Transmission"), "an ability this item does not have");
        assertEquals(0L, HotbarCooldown.cooldownOf(List.of(), "Cells Alignment"));
    }

    @Test
    void durationsAreAddedUp() {
        assertEquals(10_000L, HotbarCooldown.parseDuration("10s"));
        assertEquals(90_000L, HotbarCooldown.parseDuration("1m 30s"));
        assertEquals(1_500L, HotbarCooldown.parseDuration("1.5s"));
        assertEquals(7_200_000L, HotbarCooldown.parseDuration("2h"));
        assertEquals(-1L, HotbarCooldown.parseDuration("none"));
        assertEquals(-1L, HotbarCooldown.parseDuration(null));
    }

    // ------------------------------------------------------------------ abilities without mana

    private static final List<String> SHADOW_FURY = List.of(
            "Ability: Shadow Fury  RIGHT CLICK",
            "Rapidly teleports you to up to 5 enemies.",
            "Cooldown: 15s");

    @Test
    void anAbilityWithoutManaStartsWithItsClick() {
        assertEquals(List.of(new HotbarCooldown.Use("Shadow Fury", 15_000L, false, true, false, false)),
                HotbarCooldown.clickedFree(SHADOW_FURY, true, false, false));
        assertTrue(HotbarCooldown.clickedFree(SHADOW_FURY, false, true, false).isEmpty(), "the other button");
        assertTrue(HotbarCooldown.clickedFree(SHADOW_FURY, false, false, false).isEmpty());
        assertEquals(1, HotbarCooldown.clickedFree(SHADOW_FURY, true, false, true).size(), "sneaking does not hinder a plain click");
    }

    @Test
    void anAbilityWithManaWaitsForTheActionBar() {
        assertTrue(HotbarCooldown.clickedFree(GYROKINETIC, true, true, false).isEmpty());
    }

    @Test
    void sneakAbilitiesNeedSneakingAndTakeTheButtonFromThePlainOne() {
        List<String> lore = List.of(
                "Ability: Plain  RIGHT CLICK", "Cooldown: 5s",
                "Ability: Hidden  SNEAK RIGHT CLICK", "Cooldown: 20s");
        assertEquals("Plain", HotbarCooldown.clickedFree(lore, true, false, false).get(0).name());
        assertEquals(1, HotbarCooldown.clickedFree(lore, true, false, false).size());
        assertEquals("Hidden", HotbarCooldown.clickedFree(lore, true, false, true).get(0).name());
        assertEquals(1, HotbarCooldown.clickedFree(lore, true, false, true).size());
    }

    @Test
    void anAbilityWithoutAClickNeverStartsByClick() {
        assertTrue(HotbarCooldown.clickedFree(List.of("Ability: Passive Thing", "Cooldown: 3s"), true, true, true).isEmpty());
    }

    @Test
    void aRunningCounterIsKnown() {
        assertFalse(HotbarCooldown.running("u:fury", "Shadow Fury", 0L));
        HotbarCooldown.startTimer("u:fury", "Shadow Fury", 15_000L, 0L);
        assertTrue(HotbarCooldown.running("u:fury", "Shadow Fury", 14_999L));
        assertFalse(HotbarCooldown.running("u:fury", "Shadow Fury", 15_000L));
        assertFalse(HotbarCooldown.running("u:other", "Shadow Fury", 1_000L));
    }

    @Test
    void theChatLineGivesTheRemainingTime() {
        assertEquals(3_000L, HotbarCooldown.cooldownFromChat("This ability is on cooldown for 3s."));
        assertEquals(1_500L, HotbarCooldown.cooldownFromChat("This ability is on cooldown for 1.5s."));
        assertEquals(-1L, HotbarCooldown.cooldownFromChat("This ability is ready."));
        assertEquals(-1L, HotbarCooldown.cooldownFromChat(null));
    }

    // ------------------------------------------------------------------ the number

    @Test
    void fromTwoSecondsOnItIsWholeSecondsRoundedUp() {
        assertEquals("30", HotbarCooldown.format(30_000L));
        assertEquals("10", HotbarCooldown.format(9_001L));
        assertEquals("3", HotbarCooldown.format(2_500L));
        assertEquals("3", HotbarCooldown.format(2_001L));
        assertEquals("2", HotbarCooldown.format(2_000L));
    }

    @Test
    void underTwoSecondsItHasOneDecimal() {
        assertEquals("2.0", HotbarCooldown.format(1_999L));
        assertEquals("1.9", HotbarCooldown.format(1_900L));
        assertEquals("1.3", HotbarCooldown.format(1_300L));
        assertEquals("1.3", HotbarCooldown.format(1_290L), "rounded up: at most 1.3 s");
        assertEquals("1.0", HotbarCooldown.format(1_000L));
        assertEquals("0.5", HotbarCooldown.format(450L));
    }

    @Test
    void theLastMomentNeverReadsZero() {
        assertEquals("0.1", HotbarCooldown.format(1L));
        assertEquals("0.1", HotbarCooldown.format(0L));
    }

    // ------------------------------------------------------------------ counters

    @Test
    void aTimerCountsDownAndEnds() {
        HotbarCooldown.startTimer("u:wand", "Cells Alignment", 10_000L, 1_000L);
        assertTrue(HotbarCooldown.anyRunning());
        assertEquals(List.of(new Line("10", false)), HotbarCooldown.linesFor("u:wand", 1_000L));
        assertEquals(List.of(new Line("7", false)), HotbarCooldown.linesFor("u:wand", 4_000L));
        assertEquals(List.of(new Line("1.5", false)), HotbarCooldown.linesFor("u:wand", 9_500L));
        assertEquals(List.of(new Line("0.5", true)), HotbarCooldown.linesFor("u:wand", 10_500L), "below 0.6 s red");
        assertEquals(List.of(), HotbarCooldown.linesFor("u:wand", 11_000L), "abgelaufen");
        assertFalse(HotbarCooldown.anyRunning(), "and cleaned up");
    }

    @Test
    void twoAbilitiesOfOneItemStandBelowEachOtherInTheOrderTheyStarted() {
        HotbarCooldown.startTimer("u:wand", "Gravity Storm", 30_000L, 0L);
        HotbarCooldown.startTimer("u:wand", "Cells Alignment", 10_000L, 5_000L);
        assertEquals(List.of(new Line("25", false), new Line("10", false)), HotbarCooldown.linesFor("u:wand", 5_000L));
    }

    @Test
    void anotherItemHasItsOwnTimers() {
        HotbarCooldown.startTimer("u:one", "Cells Alignment", 10_000L, 0L);
        assertEquals(List.of(), HotbarCooldown.linesFor("u:two", 1_000L), "two identical wands are two items");
        assertEquals(List.of(), HotbarCooldown.linesFor(null, 1_000L));
    }

    @Test
    void usingTheAbilityAgainRestartsItsTimer() {
        HotbarCooldown.startTimer("u:wand", "Cells Alignment", 10_000L, 0L);
        HotbarCooldown.startTimer("u:wand", "Cells Alignment", 10_000L, 12_000L);
        assertEquals(List.of(new Line("10", false)), HotbarCooldown.linesFor("u:wand", 12_000L));
        assertEquals(1, HotbarCooldown.linesFor("u:wand", 12_000L).size(), "one counter, not two");
    }

    @Test
    void nothingStartsWithoutItemAbilityOrTime() {
        HotbarCooldown.startTimer(null, "Cells Alignment", 10_000L, 0L);
        HotbarCooldown.startTimer("u:wand", null, 10_000L, 0L);
        HotbarCooldown.startTimer("u:wand", "Cells Alignment", 0L, 0L);
        HotbarCooldown.startTimer("u:wand", "Cells Alignment", -5L, 0L);
        assertFalse(HotbarCooldown.anyRunning());
    }

    @Test
    void clearingStopsEverything() {
        HotbarCooldown.startTimer("u:wand", "Cells Alignment", 10_000L, 0L);
        HotbarCooldown.clear();
        assertFalse(HotbarCooldown.anyRunning());
        assertTrue(HotbarCooldown.shown().isEmpty());
    }
}
