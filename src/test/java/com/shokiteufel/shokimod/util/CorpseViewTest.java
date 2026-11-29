package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.CorpseTrackerCategory;
import com.shokiteufel.shokimod.util.CorpseLedger.Corpse;
import com.shokiteufel.shokimod.util.CorpseLedger.Reward;
import com.shokiteufel.shokimod.util.CorpseView.Line;
import com.shokiteufel.shokimod.util.CorpseView.Tab;
import com.shokiteufel.shokimod.util.CorpseView.View;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Das Fenster des Corpse trackers mit vier Reitern (29.11.2026, Wunsch des Users: "bei /shoki corpsetracker soll sich ein extra Fenster oeffnen mit dem Loot mit 4 Tabs
 * All - Vanguard - Lapis - Tungsten / Umber"): welche Leichen in welchen Reiter gehoeren, die Summen je Reiter, die Zeilen und die Texte.
 */
class CorpseViewTest {

    private static final long T0 = 1_000_000_000_000L;

    private CorpseTrackerCategory c;

    @BeforeEach
    void freshState() {
        ModConfig.INSTANCE = new ModConfig();
        c = ModConfig.INSTANCE.mining.corpseTracker;
    }

    private static Reward onyx(int n) {
        return new Reward("Flawless Onyx Gemstone", "FLAWLESS_ONYX_GEM", n, 500_000.0);
    }

    private static Reward glacite(int n) {
        return new Reward("Enchanted Glacite", "ENCHANTED_GLACITE", n, 2_000.0);
    }

    private static Reward powder(int n) {
        return new Reward("Glacite Powder", "", n, 0.0);
    }

    private static Reward mystery(int n) {
        return new Reward("Mystery Thing", "", n, 0.0);
    }

    private static Corpse umber(Reward... rewards) {
        return new Corpse("UMBER", T0, List.of(rewards), "UMBER_KEY", 3_000_000.0, false);
    }

    private static Corpse tungsten(Reward... rewards) {
        return new Corpse("TUNGSTEN", T0 + 1, List.of(rewards), "TUNGSTEN_KEY", 1_000_000.0, false);
    }

    private static Corpse lapis(Reward... rewards) {
        return new Corpse("LAPIS", T0 + 2, List.of(rewards), null, 0.0, false);
    }

    private static Corpse vanguard(Reward... rewards) {
        return new Corpse("VANGUARD", T0 + 3, List.of(rewards), "SKELETON_KEY", 200_000.0, false);
    }

    /** Vier Leichen, eine je Sorte */
    private void fill() {
        CorpseLedger.add(c, umber(onyx(3), glacite(20)));
        CorpseLedger.add(c, tungsten(glacite(10)));
        CorpseLedger.add(c, lapis(glacite(5), powder(100)));
        CorpseLedger.add(c, vanguard(onyx(1)));
    }

    private static List<String> names(View v) {
        return v.lines().stream().map(Line::name).toList();
    }

    // ------------------------------------------------------------------ die Reiter

    @Test
    void thereAreFourTabsInTheOrderTheUserNamedThem() {
        assertArrayEquals(new Tab[] {Tab.ALL, Tab.VANGUARD, Tab.LAPIS, Tab.TUNGSTEN_UMBER}, Tab.values());
        assertEquals("All", Tab.ALL.label);
        assertEquals("Vanguard", Tab.VANGUARD.label);
        assertEquals("Lapis", Tab.LAPIS.label);
        assertEquals("Tungsten / Umber", Tab.TUNGSTEN_UMBER.label);
    }

    @Test
    void eachTabKnowsItsKindsOfCorpse() {
        assertTrue(Tab.ALL.showsAll());
        assertEquals(List.of("VANGUARD"), Tab.VANGUARD.types());
        assertEquals(List.of("LAPIS"), Tab.LAPIS.types());
        assertEquals(List.of("TUNGSTEN", "UMBER"), Tab.TUNGSTEN_UMBER.types(), "ein Reiter fuer beide Sorten");
        assertFalse(Tab.LAPIS.showsAll());
    }

    // ------------------------------------------------------------------ Summen je Reiter

    @Test
    void theAllTabShowsEverythingTheTrackerCounted() {
        fill();
        View v = CorpseView.build(c, Tab.ALL);
        assertEquals(4, v.corpses());
        assertEquals(3, v.keysUsed(), "Umber, Tungsten und Vanguard brauchen einen Schluessel, Lapis keinen");
        assertEquals(4_200_000.0, v.keysCost(), 1e-6);
        assertEquals(2_070_000.0, v.itemsValue(), 1e-6);
        assertEquals(-2_130_000.0, v.profit(), 1e-6, "Beute minus Schluessel");
        assertEquals(0, v.older());
    }

    @Test
    void theVanguardTabShowsOnlyVanguardCorpses() {
        fill();
        View v = CorpseView.build(c, Tab.VANGUARD);
        assertEquals(1, v.corpses());
        assertEquals(1, v.keysUsed());
        assertEquals(200_000.0, v.keysCost(), 1e-6);
        assertEquals(500_000.0, v.itemsValue(), 1e-6);
        assertEquals(300_000.0, v.profit(), 1e-6);
        assertEquals(List.of("Flawless Onyx Gemstone"), names(v));
        assertEquals(1, v.lines().get(0).amount(), "nur der Onyx dieser einen Leiche, nicht die drei der Umber-Leiche");
    }

    @Test
    void theLapisTabShowsOnlyLapisCorpsesAndNoKeys() {
        fill();
        View v = CorpseView.build(c, Tab.LAPIS);
        assertEquals(1, v.corpses());
        assertEquals(0, v.keysUsed(), "Lapis braucht keinen Schluessel");
        assertEquals(0.0, v.keysCost(), 1e-6);
        assertEquals(10_000.0, v.itemsValue(), 1e-6);
        assertEquals(10_000.0, v.profit(), 1e-6);
        assertEquals(List.of("Enchanted Glacite", "Glacite Powder"), names(v));
    }

    @Test
    void theTungstenUmberTabAddsBothKindsTogether() {
        fill();
        View v = CorpseView.build(c, Tab.TUNGSTEN_UMBER);
        assertEquals(2, v.corpses());
        assertEquals(2, v.keysUsed());
        assertEquals(4_000_000.0, v.keysCost(), 1e-6, "3 Mio Umber Key plus 1 Mio Tungsten Key");
        assertEquals(1_560_000.0, v.itemsValue(), 1e-6);
        assertEquals(-2_440_000.0, v.profit(), 1e-6);
    }

    @Test
    void wareFoundInBothKindsOfTheMergedTabIsOneLineWithBothAmounts() {
        fill();
        View v = CorpseView.build(c, Tab.TUNGSTEN_UMBER);
        assertEquals(List.of("Flawless Onyx Gemstone", "Enchanted Glacite"), names(v));
        Line glacite = v.lines().get(1);
        assertEquals(30, glacite.amount(), "20 aus der Umber-Leiche und 10 aus der Tungsten-Leiche");
        assertEquals(60_000.0, glacite.value(), 1e-6);
        assertEquals("x30", glacite.amountText());
    }

    @Test
    void theTabsTogetherAddUpToTheAllTab() {
        fill();
        int corpses = 0;
        int keys = 0;
        double items = 0;
        double cost = 0;
        for (Tab t : new Tab[] {Tab.VANGUARD, Tab.LAPIS, Tab.TUNGSTEN_UMBER}) {
            View v = CorpseView.build(c, t);
            corpses += v.corpses();
            keys += v.keysUsed();
            items += v.itemsValue();
            cost += v.keysCost();
        }
        View all = CorpseView.build(c, Tab.ALL);
        assertEquals(all.corpses(), corpses);
        assertEquals(all.keysUsed(), keys);
        assertEquals(all.itemsValue(), items, 1e-6);
        assertEquals(all.keysCost(), cost, 1e-6);
    }

    @Test
    void theNumberOnTheButtonIsTheCorpsesOfTheTab() {
        fill();
        CorpseLedger.add(c, umber(onyx(1)));
        assertEquals(5, CorpseView.corpseCount(c, Tab.ALL));
        assertEquals(1, CorpseView.corpseCount(c, Tab.VANGUARD));
        assertEquals(1, CorpseView.corpseCount(c, Tab.LAPIS));
        assertEquals(3, CorpseView.corpseCount(c, Tab.TUNGSTEN_UMBER));
    }

    // ------------------------------------------------------------------ Zeilen

    @Test
    void theMostValuableWareComesFirst() {
        fill();
        assertEquals(List.of("Flawless Onyx Gemstone", "Enchanted Glacite", "Glacite Powder"), names(CorpseView.build(c, Tab.ALL)));
        assertEquals(2_000_000.0, CorpseView.build(c, Tab.ALL).lines().get(0).value(), 1e-6);
    }

    @Test
    void equalValuesAreOrderedByName() {
        CorpseLedger.add(c, lapis(new Reward("Bravo", "B", 1, 10.0), new Reward("Alpha", "A", 1, 10.0)));
        assertEquals(List.of("Alpha", "Bravo"), names(CorpseView.build(c, Tab.LAPIS)));
    }

    @Test
    void powderAndCrystalsShowNoWorthAndNoWarning() {
        CorpseLedger.add(c, lapis(powder(100), new Reward("Opal Crystal", "", 2, 0.0)));
        for (Line line : CorpseView.build(c, Tab.LAPIS).lines()) {
            assertEquals("", line.valueText(), line.name() + ": nie ein Preis, also kein Text");
            assertFalse(line.noPrice(), line.name() + ": keine Luecke");
        }
    }

    @Test
    void aWareThatShouldHaveAPriceButHasNoneIsMarked() {
        CorpseLedger.add(c, lapis(mystery(1)));
        Line line = CorpseView.build(c, Tab.LAPIS).lines().get(0);
        assertTrue(line.noPrice());
        assertEquals("no price", line.valueText());
        assertEquals(1, CorpseView.build(c, Tab.LAPIS).unpriced());
    }

    @Test
    void theTextsOfALineAreReadyToDraw() {
        CorpseLedger.add(c, lapis(new Reward("Enchanted Glacite", "ENCHANTED_GLACITE", 1_500, 2_000.0)));
        Line line = CorpseView.build(c, Tab.LAPIS).lines().get(0);
        assertEquals("x1,500", line.amountText(), "Tausendertrenner, wie in der Liste im Chat");
        assertEquals("3m", line.valueText());
    }

    // ------------------------------------------------------------------ Leichen von vor den Reitern

    @Test
    void corpsesFromBeforeTheTabsAreOnlyInTheAllTabAndTheNoteSaysSo() {
        fill();
        // Eine Datei von vorher: die Summen stehen da, der Stand je Sorte fehlt
        c.byType.clear();
        assertEquals(4, CorpseView.build(c, Tab.ALL).corpses());
        assertEquals(0, CorpseView.build(c, Tab.ALL).older(), "im Reiter All ist nichts aelter");
        View lapis = CorpseView.build(c, Tab.LAPIS);
        assertEquals(0, lapis.corpses());
        assertEquals(4, lapis.older());
        assertTrue(lapis.lines().isEmpty());
        assertEquals(List.of("§84 corpses from before the tabs existed are only counted in All"), CorpseView.notes(lapis));
    }

    @Test
    void newCorpsesAfterAnOldFileLandInTheirTabAndTheOldOnesStayCounted() {
        fill();
        c.byType.clear();
        CorpseLedger.add(c, lapis(glacite(5)));
        assertEquals(5, CorpseView.build(c, Tab.ALL).corpses());
        View lapis = CorpseView.build(c, Tab.LAPIS);
        assertEquals(1, lapis.corpses());
        assertEquals(4, lapis.older());
    }

    // ------------------------------------------------------------------ Schluessel gerettet

    @Test
    void aSavedKeyCountsAsSavedInTheTab() {
        CorpseLedger.add(c, new Corpse("UMBER", T0, List.of(onyx(1)), "UMBER_KEY", 3_000_000.0, true));
        View v = CorpseView.build(c, Tab.TUNGSTEN_UMBER);
        assertEquals(0, v.keysUsed());
        assertEquals(1, v.keysSaved());
        assertEquals(0.0, v.keysCost(), 1e-6);
        assertEquals(500_000.0, v.profit(), 1e-6);
    }

    @Test
    void aKeySavedAfterTheLootTakesTheKeyOutOfTheTabToo() {
        Corpse corpse = umber(onyx(1));
        CorpseLedger.add(c, corpse);
        assertEquals(1, CorpseView.build(c, Tab.TUNGSTEN_UMBER).keysUsed());
        assertTrue(CorpseLedger.refundKey(c, corpse));
        View v = CorpseView.build(c, Tab.TUNGSTEN_UMBER);
        assertEquals(0, v.keysUsed());
        assertEquals(1, v.keysSaved());
        assertEquals(0.0, v.keysCost(), 1e-6);
        assertEquals(CorpseView.build(c, Tab.ALL).keysCost(), v.keysCost(), 1e-6, "der Reiter und die Summe sagen dasselbe");
        assertEquals(CorpseView.build(c, Tab.ALL).keysSaved(), v.keysSaved());
    }

    // ------------------------------------------------------------------ Texte

    @Test
    void theHeadlineNamesCorpsesKeysAndTheCostOfTheKeys() {
        fill();
        assertEquals("§f4 §7corpses  ·  §f3 §7keys used (§c-4.2m§7)", CorpseView.headline(CorpseView.build(c, Tab.ALL)));
    }

    @Test
    void theHeadlineSaysOneCorpseInTheSingular() {
        fill();
        assertEquals("§f1 §7corpse  ·  §f1 §7key used (§c-200k§7)", CorpseView.headline(CorpseView.build(c, Tab.VANGUARD)));
    }

    @Test
    void theHeadlineMentionsSavedKeysOnlyWhenThereAreSome() {
        CorpseLedger.add(c, new Corpse("UMBER", T0, List.of(onyx(1)), "UMBER_KEY", 3_000_000.0, true));
        String headline = CorpseView.headline(CorpseView.build(c, Tab.TUNGSTEN_UMBER));
        assertTrue(headline.contains("§a1 §7saved by Resourceful"), headline);
        fill();
        assertFalse(CorpseView.headline(CorpseView.build(c, Tab.LAPIS)).contains("saved"));
    }

    @Test
    void theTotalsAreRedForALossAndGreenForAGain() {
        fill();
        assertEquals("§7Loot §62.1m§7  ·  total §c-2.1m §7coins", CorpseView.totals(CorpseView.build(c, Tab.ALL)));
        assertEquals("§7Loot §6500k§7  ·  total §a+300k §7coins", CorpseView.totals(CorpseView.build(c, Tab.VANGUARD)));
    }

    @Test
    void theNoteAboutMissingPricesCountsTheWares() {
        CorpseLedger.add(c, lapis(mystery(1), new Reward("Other Thing", "", 1, 0.0)));
        assertEquals(List.of("§c2 items had no price and count as 0"), CorpseView.notes(CorpseView.build(c, Tab.LAPIS)));
    }

    @Test
    void thereIsNoNoteWhenThereIsNothingToSay() {
        fill();
        assertTrue(CorpseView.notes(CorpseView.build(c, Tab.ALL)).isEmpty());
    }

    // ------------------------------------------------------------------ leer

    @Test
    void anEmptyTrackerGivesEmptyTabs() {
        for (Tab t : Tab.values()) {
            View v = CorpseView.build(c, t);
            assertEquals(0, v.corpses(), t.label);
            assertTrue(v.lines().isEmpty(), t.label);
            assertEquals(0.0, v.profit(), 1e-6, t.label);
            assertEquals(0, CorpseView.corpseCount(c, t), t.label);
        }
    }

    @Test
    void buildingAViewDoesNotChangeTheTracker() {
        fill();
        double items = c.itemsValue;
        int corpses = CorpseLedger.totalCorpses(c);
        int stands = c.byType.size();
        for (Tab t : Tab.values()) CorpseView.build(c, t);
        assertEquals(items, c.itemsValue, 1e-9);
        assertEquals(corpses, CorpseLedger.totalCorpses(c));
        assertEquals(stands, c.byType.size());
    }
}
