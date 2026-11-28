package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.CorpseTrackerCategory;
import com.shokiteufel.shokimod.util.CorpseLedger.Corpse;
import com.shokiteufel.shokimod.util.CorpseLedger.Reward;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Der Corpse tracker (28.11.2026, Wunsch des Users nach Skyblockers Corpse-Tracker): Gewinn je Leiche mit dem Schluessel schon abgezogen, Zaehlstand, Zeilen.
 */
class CorpseLedgerTest {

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

    private static Corpse umber(long at, Reward... rewards) {
        return new Corpse("UMBER", at, List.of(rewards), "UMBER_KEY", 3_000_000.0, false);
    }

    // ------------------------------------------------------------------ Gewinn

    @Test
    void theKeyIsAlreadyTakenOffTheProfit() {
        // Wunsch des Users: "von der Menge soll der Key-Preis schon abgezogen sein"
        Corpse corpse = umber(T0, onyx(3), glacite(20));
        assertEquals(1_540_000.0, corpse.itemsValue(), 1e-6);
        assertEquals(3_000_000.0, corpse.keyCost(), 1e-6);
        assertEquals(-1_460_000.0, corpse.profit(), 1e-6, "Beute 1,54 Mio minus Schluessel 3 Mio");
    }

    @Test
    void aLapisCorpseNeedsNoKey() {
        Corpse lapis = new Corpse("LAPIS", T0, List.of(glacite(10)), null, 0.0, false);
        assertFalse(lapis.usedKey());
        assertEquals(20_000.0, lapis.profit(), 1e-6);
    }

    @Test
    void aKeySavedByResourcefulCostsNothing() {
        Corpse saved = new Corpse("UMBER", T0, List.of(onyx(1)), "UMBER_KEY", 3_000_000.0, true);
        assertFalse(saved.usedKey());
        assertEquals(500_000.0, saved.profit(), 1e-6);
    }

    @Test
    void anUnknownKeyPriceIsFlaggedBecauseTheProfitIsTooHigh() {
        Corpse unknown = new Corpse("TUNGSTEN", T0, List.of(onyx(1)), "TUNGSTEN_KEY", 0.0, false);
        assertTrue(unknown.keyUnknown());
        assertTrue(CorpseLedger.message(unknown).contains("key price unknown"));
        assertFalse(new Corpse("LAPIS", T0, List.of(onyx(1)), null, 0.0, false).keyUnknown());
    }

    @Test
    void powderAndCrystalsAreNeverMissingAPrice() {
        Reward crystal = new Reward("Opal Crystal", "", 1, 0.0);
        assertTrue(powder(100).priceless());
        assertTrue(crystal.priceless());
        assertFalse(powder(100).unpriced());
        assertFalse(crystal.unpriced());
        assertEquals(0, new Corpse("UMBER", T0, List.of(powder(100), crystal), "UMBER_KEY", 1.0, false).unpriced());
    }

    @Test
    void anyOtherItemWithoutAPriceIsCountedAsMissing() {
        Reward mystery = new Reward("Mystery Thing", "", 2, 0.0);
        assertTrue(mystery.unpriced());
        assertEquals(0.0, mystery.value());
        Corpse corpse = new Corpse("UMBER", T0, List.of(mystery, onyx(1)), "UMBER_KEY", 1.0, false);
        assertEquals(1, corpse.unpriced());
        assertTrue(CorpseLedger.message(corpse).contains("1 item without a price"));
    }

    // ------------------------------------------------------------------ Zaehlen

    @Test
    void addingCorpsesCountsByTypeKeysAndItems() {
        CorpseLedger.add(c, umber(T0, onyx(3), glacite(20), powder(1_000)));
        CorpseLedger.add(c, umber(T0 + 60_000L, onyx(1), glacite(10)));
        CorpseLedger.add(c, new Corpse("LAPIS", T0 + 120_000L, List.of(glacite(5)), null, 0.0, false));

        assertEquals(3, CorpseLedger.totalCorpses(c));
        assertEquals(2, c.corpses.get("UMBER"));
        assertEquals(1, c.corpses.get("LAPIS"));
        assertEquals(2, CorpseLedger.totalKeys(c));
        assertEquals(6_000_000.0, c.keysCost, 1e-6);
        assertEquals(4, c.items.get("Flawless Onyx Gemstone").amount);
        assertEquals(2_000_000.0, c.items.get("Flawless Onyx Gemstone").value, 1e-6);
        assertEquals(35, c.items.get("Enchanted Glacite").amount);
        assertEquals(1_000, c.items.get("Glacite Powder").amount, "Powder steht in der Liste, auch ohne Preis");
        assertEquals(0.0, c.items.get("Glacite Powder").value);
        assertEquals(T0, c.since);
        // Beute 2,0 Mio + 70.000 aus Glacite (20+10+5 Stueck mal 2.000) minus zwei Schluessel zu 3 Mio
        assertEquals(2_000_000.0 + 70_000.0 - 6_000_000.0, CorpseLedger.totalProfit(c), 1e-6);
    }

    @Test
    void aSavedKeyIsCountedAsSavedNotAsUsed() {
        CorpseLedger.add(c, new Corpse("UMBER", T0, List.of(onyx(1)), "UMBER_KEY", 3_000_000.0, true));
        assertEquals(0, CorpseLedger.totalKeys(c));
        assertEquals(1, c.keysSaved);
        assertEquals(0.0, c.keysCost);
    }

    @Test
    void theLastTenCorpsesAreKeptNewestFirst() {
        for (int i = 0; i < 12; i++) CorpseLedger.add(c, umber(T0 + i, glacite(i + 1)));
        assertEquals(CorpseTrackerCategory.MAX_RECENT, c.recent.size());
        assertEquals(T0 + 11, c.recent.get(0).at, "die neueste vorn");
        assertEquals(T0 + 2, c.recent.get(9).at);
    }

    @Test
    void aLateSaveTakesTheKeyOutOfTheCount() {
        Corpse corpse = umber(T0, onyx(1));
        CorpseLedger.add(c, corpse);
        assertEquals(1, CorpseLedger.totalKeys(c));

        assertTrue(CorpseLedger.refundKey(c, corpse));
        assertEquals(0, CorpseLedger.totalKeys(c));
        assertTrue(c.keysUsed.isEmpty(), "bei null fliegt der Eintrag raus");
        assertEquals(0.0, c.keysCost, 1e-6);
        assertEquals(1, c.keysSaved);
        assertEquals(500_000.0, c.recent.get(0).profit, 1e-6, "die letzte Leiche steht mit dem Gewinn ohne Schluessel");
        assertEquals(500_000.0, CorpseLedger.totalProfit(c), 1e-6);
    }

    @Test
    void aLateSaveForACorpseWithoutAKeyChangesNothing() {
        Corpse lapis = new Corpse("LAPIS", T0, List.of(glacite(1)), null, 0.0, false);
        CorpseLedger.add(c, lapis);
        assertFalse(CorpseLedger.refundKey(c, lapis));
        assertEquals(0, c.keysSaved);
    }

    @Test
    void aLateSaveForAKeyNotInTheCountChangesNothing() {
        // Nach einem Reset: der Schluessel steht nicht mehr im Stand
        assertFalse(CorpseLedger.refundKey(c, umber(T0, onyx(1))));
        assertEquals(0, c.keysSaved);
    }

    @Test
    void clearingSetsEverythingBackToZero() {
        CorpseLedger.add(c, umber(T0, onyx(3)));
        c.clear();
        assertEquals(0, CorpseLedger.totalCorpses(c));
        assertTrue(c.items.isEmpty() && c.recent.isEmpty() && c.keysUsed.isEmpty());
        assertEquals(0.0, CorpseLedger.totalProfit(c));
        assertEquals(0L, c.since);
    }

    @Test
    void repairFillsInWhatAnOldFileLacks() {
        c.corpses = null;
        c.items = null;
        c.recent = null;
        c.keysUsed = null;
        c.source = null;
        c.repair();
        assertTrue(c.corpses.isEmpty() && c.items.isEmpty() && c.recent.isEmpty() && c.keysUsed.isEmpty());
        assertEquals(ModConfig.CorpsePriceSource.SELL_ORDER, c.source);
    }

    // ------------------------------------------------------------------ Zeilen

    @Test
    void numbersAreWrittenShortWithASign() {
        assertEquals("1.2m", CorpseLedger.format(1_234_567));
        assertEquals("-3.2m", CorpseLedger.format(-3_200_000));
        assertEquals("950", CorpseLedger.format(950));
        assertEquals("1.5k", CorpseLedger.format(1_500));
        assertEquals("2b", CorpseLedger.format(2_000_000_000));
        assertEquals("0", CorpseLedger.format(0));
        assertEquals("+1.2m", CorpseLedger.signed(1_234_567));
        assertEquals("-460k", CorpseLedger.signed(-460_000));
        assertEquals("+0", CorpseLedger.signed(0));
    }

    @Test
    void labelsAreReadable() {
        assertEquals("Umber", CorpseLedger.typeLabel("UMBER"));
        assertEquals("Vanguard", CorpseLedger.typeLabel("vanguard"));
        assertEquals("Umber Key", CorpseLedger.keyLabel("UMBER_KEY"));
        assertEquals("Skeleton Key", CorpseLedger.keyLabel("SKELETON_KEY"));
    }

    @Test
    void theMessageNamesTheProfitWithTheKeyTakenOff() {
        Corpse good = new Corpse("UMBER", T0, List.of(onyx(10)), "UMBER_KEY", 3_000_000.0, false);
        String text = CorpseLedger.message(good);
        assertTrue(text.contains("Umber Corpse"), text);
        assertTrue(text.contains("§a+2m coins"), "5 Mio Beute minus 3 Mio Schluessel, gruen: " + text);
        assertTrue(text.contains("key -3m taken off"), text);
    }

    @Test
    void aLossIsRedAndSaidSo() {
        // 2.000 Beute minus 3 Mio Schluessel = -2.998.000, auf eine Stelle gerundet "-3m"
        String text = CorpseLedger.message(umber(T0, glacite(1)));
        assertTrue(text.contains("§c-3m coins"), text);
    }

    @Test
    void theMessageSaysWhenTheKeyWasSaved() {
        String text = CorpseLedger.message(new Corpse("UMBER", T0, List.of(onyx(1)), "UMBER_KEY", 3_000_000.0, true));
        assertTrue(text.contains("key saved by Resourceful"), text);
        assertFalse(text.contains("taken off"), text);
    }

    @Test
    void aLapisMessageHasNoWordAboutAKey() {
        String text = CorpseLedger.message(new Corpse("LAPIS", T0, List.of(glacite(10)), null, 0.0, false));
        assertFalse(text.contains("key"), text);
    }

    @Test
    void theHoverListsTheLootByValueThenTheKeyAndTheTotal() {
        List<String> lines = CorpseLedger.hover(umber(T0, glacite(20), onyx(3), powder(500)));
        assertEquals("§bUmber Corpse", lines.get(0));
        assertTrue(lines.get(1).contains("Flawless Onyx Gemstone") && lines.get(1).contains("1.5m"), "das Wertvollste zuerst: " + lines.get(1));
        assertTrue(lines.get(2).contains("Enchanted Glacite"), lines.get(2));
        assertTrue(lines.get(3).contains("Glacite Powder") && !lines.get(3).contains("no price"), "Powder braucht keinen Preis: " + lines.get(3));
        assertTrue(lines.stream().anyMatch(l -> l.contains("Umber Key") && l.contains("-3m")), lines.toString());
        assertTrue(lines.stream().anyMatch(l -> l.contains("total") && l.contains("-1.5m")), lines.toString());
    }

    @Test
    void theSummaryOfAnEmptyTrackerSaysSo() {
        List<String> lines = CorpseLedger.summary(c, 10);
        assertEquals(1, lines.size());
        assertTrue(lines.get(0).contains("nothing counted yet"));
    }

    @Test
    void theSummaryShowsCorpsesKeysLootAndTheTotal() {
        CorpseLedger.add(c, umber(T0, onyx(3), glacite(20), powder(1_000)));
        CorpseLedger.add(c, new Corpse("TUNGSTEN", T0 + 1, List.of(onyx(1)), "TUNGSTEN_KEY", 2_000_000.0, false));
        CorpseLedger.add(c, new Corpse("LAPIS", T0 + 2, List.of(glacite(5)), null, 0.0, false));

        String all = String.join("\n", CorpseLedger.summary(c, 10));
        assertTrue(all.contains("§f3 §7corpses"), all);
        assertTrue(all.contains("§f2 §7keys used"), all);
        assertTrue(all.contains("Lapis 1") && all.contains("Umber 1") && all.contains("Tungsten 1"), all);
        assertTrue(all.contains("Umber Key 1") && all.contains("Tungsten Key 1"), all);
        assertTrue(all.contains("Flawless Onyx Gemstone §7x4"), all);
        assertTrue(all.contains("Glacite Powder §7x1,000"), "Tausendertrenner, kein Preis, kein 'no price': " + all);
        assertFalse(all.contains("no price"), all);
        assertTrue(all.contains("Last:"), all);
    }

    @Test
    void theSummaryCutsTheLootListAndSaysHowManyMoreThereAre() {
        List<Reward> many = new ArrayList<>();
        for (int i = 0; i < 6; i++) many.add(new Reward("Item " + i, "ID_" + i, 1, 1_000.0 * (i + 1)));
        CorpseLedger.add(c, new Corpse("LAPIS", T0, many, null, 0.0, false));
        List<String> lines = CorpseLedger.summary(c, 4);
        String all = String.join("\n", lines);
        assertTrue(all.contains("Item 5") && all.contains("Item 2"), "die vier wertvollsten stehen da: " + all);
        assertFalse(all.contains("Item 0"), all);
        assertTrue(all.contains("... and 2 more"), all);
    }

    @Test
    void theSummaryWarnsAboutItemsWithoutAPrice() {
        CorpseLedger.add(c, new Corpse("LAPIS", T0, List.of(new Reward("Mystery Thing", "", 2, 0.0)), null, 0.0, false));
        String all = String.join("\n", CorpseLedger.summary(c, 10));
        assertTrue(all.contains("1 item had no price"), all);
        assertTrue(all.contains("no price"), all);
    }
}
