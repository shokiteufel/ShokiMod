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
 * Meldung des Users (10.12.): Ein Beacon V, auf der eigenen Insel abgebaut, stand mit 74 Mio. Coins im Tracker und als "RARE DROP" in der
 * Gilde. Auf der Insel zählt nur ein Mob-Drop; der Zugang des Kerns erreicht dort keinen Hörer.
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
        assertTrue(FeatureGate.itemChanges(), "der Kern laeuft");
        assertTrue(GameState.Server.isSkyblock(), "wir sind in SkyBlock");
    }

    /**
     * Kommt der Zugang bis zum Verteilen an die Hörer? Im Test scheitert dort der Preis-Cache (kein Spielordner: NPE in {@code dispatch}),
     * im Spiel bekäme ein Hörer den Fund. Beides heißt: Der Zugang wurde als Fund gewertet. Ein unterdrückter Zugang tut weder das eine
     * noch das andere.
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
        assertFalse(erreichtDasVerteilen(beacon(Kern.Ursache.AUFGESAMMELT)), "auf der Insel ist das die eigene Ware");
        assertFalse(erreichtDasVerteilen(beacon(Kern.Ursache.UNBEKANNT)), "auch ohne erkennbare Quelle");
        assertEquals(0, gehoert.size());
    }

    @Test
    void theSamePickUpAnywhereElseStillIsAFind() {
        // Gegenprobe: ohne sie schwiege der Test auch, wenn der Kern gar nichts mehr lieferte
        GameState.Server.map = "Hub";
        assertTrue(erreichtDasVerteilen(beacon(Kern.Ursache.AUFGESAMMELT)), "im Hub bleibt es ein Fund");
    }

    @Test
    void aMobDropOnTheOwnIslandIsStillAFind() {
        GameState.Server.map = "Private Island";
        assertTrue(erreichtDasVerteilen(beacon(Kern.Ursache.MOB_DROP)), "ein Mob gibt auch auf der Insel Beute");
    }
}
