package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.CorpseTrackerCategory;
import com.shokiteufel.shokimod.util.CorpseLedger;
import com.shokiteufel.shokimod.util.CorpseLedger.Corpse;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Der Corpse tracker mit eigener Uhr, eigenen Preisen und ohne Spiel (28.11.2026): Gewinn mit dem Schluessel schon abgezogen, die Chatzeile erst nach der Wartezeit,
 * die Rettung des Schluessels vor und nach der Strichzeile.
 */
class CorpseTrackerTest {

    private static final String BAR = "▬".repeat(64);
    private static final String SAVED = "LUCKY! Your Resourceful perk saved your key from being consumed!";
    private static final long T0 = 1_000_000_000_000L;

    private int gespeichert;
    private List<Corpse> gezeigt;
    private Map<String, Double> preis;

    @BeforeEach
    void fresh() {
        ModConfig.INSTANCE = new ModConfig();
        cfg().enabled = true;
        gespeichert = 0;
        gezeigt = new ArrayList<>();
        preis = new HashMap<>(Map.of(
                "FLAWLESS_ONYX_GEM", 500_000.0,
                "ENCHANTED_GLACITE", 2_000.0,
                "UMBER_KEY", 3_000_000.0,
                "TUNGSTEN_KEY", 2_000_000.0,
                "SKELETON_KEY", 40_000_000.0));
        Map<String, String> ids = Map.of("Flawless Onyx Gemstone", "FLAWLESS_ONYX_GEM", "Enchanted Glacite", "ENCHANTED_GLACITE");
        CorpseTracker.prices = id -> preis.getOrDefault(id, 0.0);
        CorpseTracker.idsFor = drop -> ids.containsKey(drop.displayName()) ? List.of(ids.get(drop.displayName())) : List.of();
        CorpseTracker.speichern = () -> gespeichert++;
        CorpseTracker.warm = () -> {
        };
        CorpseTracker.zeigen = gezeigt::add;
        CorpseTracker.forgetForTests();
    }

    @AfterEach
    void restore() {
        CorpseTracker.restoreDefaults();
        CorpseTracker.forgetForTests();
    }

    private static CorpseTrackerCategory cfg() {
        return ModConfig.INSTANCE.mining.corpseTracker;
    }

    /** Einen ganzen Block lesen; die Strichzeile am Ende kommt zur Zeit {@code endAt} */
    private static void block(long endAt, String type, String... items) {
        CorpseTracker.onChatMessage(BAR, endAt - 100);
        CorpseTracker.onChatMessage("  " + type + " CORPSE LOOT!  ", endAt - 90);
        CorpseTracker.onChatMessage("", endAt - 80);
        CorpseTracker.onChatMessage("REWARDS", endAt - 70);
        long t = endAt - 60;
        for (String item : items) CorpseTracker.onChatMessage(item, t += 10);
        CorpseTracker.onChatMessage(BAR, endAt);
    }

    @Test
    void anUmberCorpseIsCountedWithTheKeyTakenOff() {
        block(T0, "UMBER", "Flawless Onyx Gemstone x3", "Enchanted Glacite x20");
        assertEquals(1, CorpseLedger.totalCorpses(cfg()));
        assertEquals(1, cfg().keysUsed.get("UMBER_KEY"));
        // Beute 1.540.000 minus Schluessel 3.000.000
        assertEquals(-1_460_000.0, CorpseLedger.totalProfit(cfg()), 1e-6);
        assertEquals(-1_460_000.0, cfg().recent.get(0).profit, 1e-6);
        assertTrue(gespeichert > 0, "der Stand wird gespeichert");
    }

    @Test
    void theChatLineComesAfterTheWaitNotBefore() {
        block(T0, "UMBER", "Flawless Onyx Gemstone x3");
        CorpseTracker.tick(T0 + 100);
        assertTrue(gezeigt.isEmpty(), "eine Rettung des Schluessels koennte noch kommen");
        CorpseTracker.tick(T0 + CorpseTracker.MESSAGE_DELAY_MS - 1);
        assertTrue(gezeigt.isEmpty());
        CorpseTracker.tick(T0 + CorpseTracker.MESSAGE_DELAY_MS);
        assertEquals(1, gezeigt.size());
        assertEquals("UMBER", gezeigt.get(0).type());
        assertEquals(1_500_000.0 - 3_000_000.0, gezeigt.get(0).profit(), 1e-6);
        CorpseTracker.tick(T0 + 10_000);
        assertEquals(1, gezeigt.size(), "nur einmal");
    }

    @Test
    void aLapisCorpseNeedsNoKey() {
        block(T0, "LAPIS", "Enchanted Glacite x10");
        assertTrue(cfg().keysUsed.isEmpty());
        assertEquals(20_000.0, CorpseLedger.totalProfit(cfg()), 1e-6);
    }

    @Test
    void eachSortUsesItsOwnKey() {
        block(T0, "TUNGSTEN", "Enchanted Glacite x1");
        block(T0 + 10_000, "VANGUARD", "Enchanted Glacite x1");
        assertEquals(1, cfg().keysUsed.get("TUNGSTEN_KEY"));
        assertEquals(1, cfg().keysUsed.get("SKELETON_KEY"));
        assertEquals(2_000_000.0 + 40_000_000.0, cfg().keysCost, 1e-6);
    }

    @Test
    void aSaveBeforeTheEndMeansNoKeyCost() {
        CorpseTracker.onChatMessage(BAR, T0 - 100);
        CorpseTracker.onChatMessage("UMBER CORPSE LOOT!", T0 - 90);
        CorpseTracker.onChatMessage("Flawless Onyx Gemstone x1", T0 - 80);
        CorpseTracker.onChatMessage(SAVED, T0 - 70);
        CorpseTracker.onChatMessage(BAR, T0);
        assertTrue(cfg().keysUsed.isEmpty());
        assertEquals(1, cfg().keysSaved);
        assertEquals(500_000.0, CorpseLedger.totalProfit(cfg()), 1e-6);
        CorpseTracker.tick(T0 + CorpseTracker.MESSAGE_DELAY_MS);
        assertTrue(gezeigt.get(0).keySaved());
    }

    @Test
    void aSaveRightAfterTheEndChangesTheMessageBeforeItIsShown() {
        block(T0, "UMBER", "Flawless Onyx Gemstone x1");
        assertEquals(1, CorpseLedger.totalKeys(cfg()));
        CorpseTracker.onChatMessage(SAVED, T0 + 400);
        assertEquals(0, CorpseLedger.totalKeys(cfg()), "der Schluessel ist aus dem Stand");
        assertEquals(1, cfg().keysSaved);
        assertEquals(500_000.0, CorpseLedger.totalProfit(cfg()), 1e-6);
        CorpseTracker.tick(T0 + CorpseTracker.MESSAGE_DELAY_MS);
        assertEquals(1, gezeigt.size());
        assertTrue(gezeigt.get(0).keySaved(), "die Chatzeile nennt schon den richtigen Gewinn");
        assertEquals(500_000.0, gezeigt.get(0).profit(), 1e-6);
    }

    @Test
    void aSaveAfterTheMessageStillCorrectsTheCountButSendsNothingNew() {
        block(T0, "UMBER", "Flawless Onyx Gemstone x1");
        CorpseTracker.tick(T0 + CorpseTracker.MESSAGE_DELAY_MS);
        assertEquals(1, gezeigt.size());
        CorpseTracker.onChatMessage(SAVED, T0 + 3_000);
        assertEquals(0, CorpseLedger.totalKeys(cfg()));
        assertEquals(500_000.0, CorpseLedger.totalProfit(cfg()), 1e-6);
        CorpseTracker.tick(T0 + 10_000);
        assertEquals(1, gezeigt.size());
    }

    @Test
    void aSaveMuchLaterIsNotForThisCorpse() {
        block(T0, "UMBER", "Flawless Onyx Gemstone x1");
        CorpseTracker.onChatMessage(SAVED, T0 + CorpseTracker.SAVE_WINDOW_MS + 1);
        assertEquals(1, CorpseLedger.totalKeys(cfg()));
        assertEquals(0, cfg().keysSaved);
    }

    @Test
    void aSaveForALapisCorpseChangesNothing() {
        block(T0, "LAPIS", "Enchanted Glacite x1");
        CorpseTracker.onChatMessage(SAVED, T0 + 100);
        assertEquals(0, cfg().keysSaved);
    }

    @Test
    void theSaveIsOnlyTakenOffOnce() {
        block(T0, "UMBER", "Flawless Onyx Gemstone x1");
        CorpseTracker.onChatMessage(SAVED, T0 + 100);
        CorpseTracker.onChatMessage(SAVED, T0 + 200);
        assertEquals(1, cfg().keysSaved, "die zweite Meldung findet keinen Schluessel mehr, den sie retten koennte");
    }

    @Test
    void theMessageCanBeSwitchedOffAndTheCountStays() {
        cfg().message = false;
        block(T0, "UMBER", "Flawless Onyx Gemstone x1");
        CorpseTracker.tick(T0 + CorpseTracker.MESSAGE_DELAY_MS);
        assertTrue(gezeigt.isEmpty());
        assertEquals(1, CorpseLedger.totalCorpses(cfg()));
    }

    @Test
    void withTheTrackerOffNothingIsReadOrCounted() {
        cfg().enabled = false;
        // Der oeffentliche Weg, wie der NetworkHandler ihn ruft
        for (String line : List.of(BAR, "UMBER CORPSE LOOT!", "Flawless Onyx Gemstone x1", BAR)) CorpseTracker.onChatMessage(line);
        assertEquals(0, CorpseLedger.totalCorpses(cfg()));
        assertEquals(0, gespeichert);
    }

    @Test
    void anItemWithoutAPriceIsCountedAsMissing() {
        block(T0, "LAPIS", "Mystery Thing x2", "Enchanted Glacite x1");
        assertEquals(1, cfg().unpriced);
        assertEquals(2, cfg().items.get("Mystery Thing").amount);
        assertEquals(0.0, cfg().items.get("Mystery Thing").value);
    }

    @Test
    void aKeyWithoutAKnownPriceIsMarkedInTheMessage() {
        preis.remove("UMBER_KEY");
        block(T0, "UMBER", "Flawless Onyx Gemstone x1");
        CorpseTracker.tick(T0 + CorpseTracker.MESSAGE_DELAY_MS);
        assertTrue(gezeigt.get(0).keyUnknown());
        assertTrue(CorpseLedger.message(gezeigt.get(0)).contains("key price unknown"));
    }

    @Test
    void severalCorpsesAddUp() {
        block(T0, "UMBER", "Flawless Onyx Gemstone x3");
        block(T0 + 30_000, "UMBER", "Flawless Onyx Gemstone x1", "Enchanted Glacite x10");
        assertEquals(2, CorpseLedger.totalCorpses(cfg()));
        assertEquals(2, cfg().keysUsed.get("UMBER_KEY"));
        assertEquals(4, cfg().items.get("Flawless Onyx Gemstone").amount);
        assertEquals(2_020_000.0 - 6_000_000.0, CorpseLedger.totalProfit(cfg()), 1e-6);
        assertEquals(2, cfg().recent.size());
        assertEquals(T0 + 30_000, cfg().recent.get(0).at, "die neueste vorn");
    }

    @Test
    void theFirstItemPriceThatWorksIsTaken() {
        // Eine Ware, die unter mehreren Kennungen laufen kann: die erste mit Preis zaehlt
        CorpseTracker.idsFor = drop -> List.of("NO_SUCH_ID", "ENCHANTED_GLACITE");
        block(T0, "LAPIS", "Whatever x5");
        assertEquals("ENCHANTED_GLACITE", cfg().items.get("Whatever").id);
        assertEquals(10_000.0, cfg().items.get("Whatever").value, 1e-6);
    }

    @Test
    void resettingClearsTheCountAndTheWaitingMessage() {
        block(T0, "UMBER", "Flawless Onyx Gemstone x1");
        CorpseTracker.reset();
        assertEquals(0, CorpseLedger.totalCorpses(cfg()));
        CorpseTracker.tick(T0 + CorpseTracker.MESSAGE_DELAY_MS);
        assertTrue(gezeigt.isEmpty(), "was nach dem Reset noch aussteht, kommt nicht mehr");
        assertFalse(CorpseLedger.summary(cfg(), 5).get(0).contains("corpses,"));
    }

    @Test
    void theTrackerIsOffFromTheStartAndTheMessageIsOnceItIsOn() {
        ModConfig.INSTANCE = new ModConfig();
        assertFalse(cfg().enabled);
        assertTrue(cfg().message);
        assertEquals(ModConfig.CorpsePriceSource.SELL_ORDER, cfg().source);
    }
}
