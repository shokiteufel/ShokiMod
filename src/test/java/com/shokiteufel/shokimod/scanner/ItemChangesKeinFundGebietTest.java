package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * User report (18.11.): "when you buy something at the Dark Auction, the item goes into the tracker, which it should not".
 * Nothing drops there: whatever comes into the inventory was bought or taken from the stash - not a find, for no listener.
 */
class ItemChangesKeinFundGebietTest {

    private static final List<Map<String, Integer>> gehoert = new ArrayList<>();
    private static boolean angemeldet = false;

    private String altesGebiet;
    private String alteSpielart;

    @BeforeEach
    void vorbereiten() {
        altesGebiet = GameState.Server.map;
        alteSpielart = GameState.Server.gametype;
        ModConfig.INSTANCE = new ModConfig();
        ModConfig.INSTANCE.profit.enabled = true;
        GameState.Server.gametype = ModConstants.GAME_TYPE_SKYBLOCK;
        if (!angemeldet) {
            ItemChanges.listen(gehoert::add);
            angemeldet = true;
        }
        gehoert.clear();
    }

    @AfterEach
    void aufraeumen() {
        GameState.Server.map = altesGebiet;
        GameState.Server.gametype = alteSpielart;
    }

    @Test
    void theDarkAuctionIsNoPlaceForFinds() {
        assertTrue(ItemChanges.keinFundGebiet("Dark Auction"));
        assertTrue(ItemChanges.keinFundGebiet("  Dark Auction "));
    }

    @Test
    void everyOtherPlaceIsLeftAlone() {
        for (String gebiet : new String[]{"Hub", "Crimson Isle", "The Rift", "Dungeons", "Private Island", "Unknown", "", "Dark Auction House", null}) {
            assertFalse(ItemChanges.keinFundGebiet(gebiet), "gebiet=" + gebiet);
        }
    }

    @Test
    void whatComesInTheDarkAuctionReachesNobody() {
        // The preconditions of the core: it is running, and we are in SkyBlock. Otherwise the test would stay silent without the rule doing anything
        // (a counter-check via a different location is not possible here: there the core asks the game's price cache, which does not exist in the test)
        assertTrue(FeatureGate.itemChanges(), "the core is running");
        assertTrue(GameState.Server.isSkyblock(), "we are in SkyBlock");

        GameState.Server.map = "Dark Auction";
        ItemChanges.report(Map.of("HOCUS_POCUS_CIPHER", 1), "inventory");
        assertEquals(0, gehoert.size(), "the item bought at auction is not a find");
    }
}
