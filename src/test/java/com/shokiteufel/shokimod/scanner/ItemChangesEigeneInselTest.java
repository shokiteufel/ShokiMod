package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConstants;
import com.shokiteufel.shokimod.paket.kern.Kern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * User report (11.12.): A Beacon V, mined on the own island, showed up in the tracker with 74 million coins and as a "RARE DROP" in the
 * guild. On the island only a mob drop counts; the core's gain reaches no listener there.
 */
class ItemChangesEigeneInselTest {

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
        ItemChanges.verwerfen();
    }

    @AfterEach
    void aufraeumen() {
        ItemChanges.verwerfen();
        GameState.Server.map = altesGebiet;
        GameState.Server.gametype = alteSpielart;
    }

    private static Kern.Zugang beacon(Kern.Ursache u) {
        return new Kern.Zugang(1L, u, "BEACON_5", 1, null, "Beacon V", 0, 12, "b");
    }

    @Test
    void preconditions() {
        assertTrue(FeatureGate.itemChanges(), "the core is running");
        assertTrue(GameState.Server.isSkyblock(), "we are in SkyBlock");
    }

    /**
     * Does the gain make it to the distribution to the listeners? In the test the price cache fails there (no game folder: NPE in {@code dispatch}),
     * in the game a listener would get the find. Both mean: the gain was counted as a find. A suppressed gain does neither
     * the one nor the other.
     */
    private static boolean erreichtDasVerteilen(Kern.Zugang z) {
        try {
            ItemChanges.zugang(z);
        } catch (NullPointerException e) {
            return Arrays.stream(e.getStackTrace()).anyMatch(s -> "dispatch".equals(s.getMethodName()));
        }
        return !gehoert.isEmpty();
    }

    @Test
    void aBrokenBeaconOnTheOwnIslandReachesNobody() {
        GameState.Server.map = "Private Island";
        assertFalse(erreichtDasVerteilen(beacon(Kern.Ursache.AUFGESAMMELT)), "on the island that is one's own item");
        assertFalse(erreichtDasVerteilen(beacon(Kern.Ursache.UNBEKANNT)), "even without a recognizable source");
        assertEquals(0, gehoert.size());
    }

    @Test
    void theSamePickUpAnywhereElseStillIsAFind() {
        // Counter-check: without it the test would also stay silent if the core delivered nothing at all anymore
        GameState.Server.map = "Hub";
        assertTrue(erreichtDasVerteilen(beacon(Kern.Ursache.AUFGESAMMELT)), "in the hub it remains a find");
    }

    @Test
    void aMobDropOnTheOwnIslandIsStillAFind() {
        GameState.Server.map = "Private Island";
        assertTrue(erreichtDasVerteilen(beacon(Kern.Ursache.MOB_DROP)), "a mob gives loot on the island too");
    }
}
