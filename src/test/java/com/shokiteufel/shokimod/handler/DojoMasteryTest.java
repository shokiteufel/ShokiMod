package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Dojo > Mastery helper (Wunsch des Users, 6.12.; Regeln von Skyblocker): wie lange der Pfeil fliegt, wann man loslassen muss, welche Bloecke in der Reihe stehen und wann
 * der Helfer arbeitet. Linien und Zeiten zeichnen braucht das Spiel; hier stehen die reinen Teile.
 */
class DojoMasteryTest {

    private static final String START = "[NPC] Master Tao: Ahhh, here we go! Let's get you into the Arena.";
    private static final long NOW = 1_000_000L;
    private ModConfig saved;

    @BeforeEach
    void vorher() {
        saved = ModConfig.INSTANCE;
        ModConfig.INSTANCE = new ModConfig();
        DojoState.reset();
        DojoMastery.clear();
    }

    @AfterEach
    void nachher() {
        ModConfig.INSTANCE = saved;
        DojoState.reset();
        DojoMastery.clear();
    }

    // ------------------------------------------------------------------ Rechnung

    @Test
    void theArrowFliesSixtyBlocksASecond() {
        assertEquals(1000L, DojoMastery.travelMillis(60.0));
        assertEquals(500L, DojoMastery.travelMillis(30.0));
        assertEquals(0L, DojoMastery.travelMillis(0.0));
        assertEquals(0L, DojoMastery.travelMillis(-5.0), "eine negative Entfernung gibt es nicht");
    }

    @Test
    void thePingAndTheFlightComeOffTheLifeOfTheBlock() {
        // 6550 ms Leben, 100 ms Ping, 30 Bloecke = 500 ms Flug
        assertEquals(NOW + 6550L - 100L - 500L, DojoMastery.endTime(NOW, 100L, 30.0));
        assertEquals(NOW + 6550L, DojoMastery.endTime(NOW, 0L, 0.0), "ohne Ping und ohne Weg die ganze Zeit");
    }

    @Test
    void anUnknownPingCountsAsZero() {
        assertEquals(DojoMastery.endTime(NOW, 0L, 12.0), DojoMastery.endTime(NOW, -1L, 12.0));
    }

    @Test
    void theTimeLeftNeverGoesBelowZero() {
        assertEquals(6.55f, DojoMastery.secondsLeft(NOW + 6550L, NOW), 1e-4f);
        assertEquals(0f, DojoMastery.secondsLeft(NOW, NOW), 1e-6f);
        assertEquals(0f, DojoMastery.secondsLeft(NOW - 2000L, NOW), 1e-6f);
    }

    @Test
    void theTextHasTwoDecimalsAlwaysWithADot() {
        assertEquals("6.55", DojoMastery.text(6.55f));
        assertEquals("0.00", DojoMastery.text(0f));
        assertEquals("1.23", DojoMastery.text(1.234f));
        assertEquals("3.00", DojoMastery.text(3f));
    }

    // ------------------------------------------------------------------ Reihe der Bloecke

    @Test
    void greenBlocksJoinTheLineInTheOrderTheyCame() {
        DojoMastery.apply(new BlockPos(1, 64, 1), true, false, NOW, 100L, 10.0);
        DojoMastery.apply(new BlockPos(2, 64, 2), true, false, NOW + 500L, 100L, 20.0);
        DojoMastery.apply(new BlockPos(3, 64, 3), true, false, NOW + 900L, 100L, 30.0);
        assertEquals(List.of(new BlockPos(1, 64, 1), new BlockPos(2, 64, 2), new BlockPos(3, 64, 3)), DojoMastery.order());
        assertEquals(DojoMastery.endTime(NOW, 100L, 10.0), DojoMastery.endTimeOf(new BlockPos(1, 64, 1)));
        assertEquals(DojoMastery.endTime(NOW + 900L, 100L, 30.0), DojoMastery.endTimeOf(new BlockPos(3, 64, 3)));
    }

    @Test
    void aBlockThatIsAlreadyInTheLineKeepsItsTime() {
        BlockPos pos = new BlockPos(4, 64, 4);
        DojoMastery.apply(pos, true, false, NOW, 100L, 10.0);
        long first = DojoMastery.endTimeOf(pos);
        DojoMastery.apply(pos, true, false, NOW + 3000L, 100L, 10.0);
        assertEquals(1, DojoMastery.order().size(), "nicht doppelt in der Reihe");
        assertEquals(first, DojoMastery.endTimeOf(pos), "die Zeit des ersten Updates gilt");
    }

    @Test
    void aBlockThatBecomesAirLeavesTheLine() {
        BlockPos a = new BlockPos(1, 64, 1);
        BlockPos b = new BlockPos(2, 64, 2);
        BlockPos c = new BlockPos(3, 64, 3);
        DojoMastery.apply(a, true, false, NOW, 0L, 5.0);
        DojoMastery.apply(b, true, false, NOW, 0L, 5.0);
        DojoMastery.apply(c, true, false, NOW, 0L, 5.0);
        DojoMastery.apply(a, false, true, NOW + 2000L, 0L, 5.0);
        assertEquals(List.of(b, c), DojoMastery.order(), "der naechste rueckt vor");
        assertNull(DojoMastery.endTimeOf(a));
        DojoMastery.apply(new BlockPos(9, 9, 9), false, true, NOW, 0L, 5.0);
        assertEquals(List.of(b, c), DojoMastery.order(), "Luft an einer fremden Stelle aendert nichts");
    }

    @Test
    void otherBlocksChangeNothing() {
        BlockPos a = new BlockPos(1, 64, 1);
        DojoMastery.apply(a, true, false, NOW, 0L, 5.0);
        // Der Block wird rot: weder gruen noch Luft - er bleibt in der Reihe, bis er verschwindet
        DojoMastery.apply(a, false, false, NOW + 7000L, 0L, 5.0);
        DojoMastery.apply(null, true, false, NOW, 0L, 5.0);
        assertEquals(List.of(a), DojoMastery.order());
    }

    @Test
    void theLineHoldsAFixedCopyOfThePosition() {
        BlockPos.MutableBlockPos moving = new BlockPos.MutableBlockPos(3, 70, 4);
        DojoMastery.apply(moving, true, false, NOW, 0L, 5.0);
        moving.set(9, 9, 9);
        assertEquals(List.of(new BlockPos(3, 70, 4)), DojoMastery.order(), "das Paket reicht seine veraenderliche Position weiter");
    }

    @Test
    void aNewTestForgetsTheOldLine() {
        DojoMastery.syncGeneration(1);
        DojoMastery.apply(new BlockPos(1, 64, 1), true, false, NOW, 0L, 5.0);
        assertFalse(DojoMastery.syncGeneration(1), "dieselbe Zahl: nichts zu tun");
        assertEquals(1, DojoMastery.order().size());
        assertTrue(DojoMastery.syncGeneration(2), "eine andere Zahl: neuer Test");
        assertTrue(DojoMastery.order().isEmpty(), "nichts aus dem alten Test darf bleiben");
        assertNull(DojoMastery.endTimeOf(new BlockPos(1, 64, 1)));
    }

    @Test
    void theConstantsAreTheOnesOfSkyblocker() {
        assertEquals(6550L, DojoMastery.BLOCK_LIFE_MS);
        assertEquals(60.0, DojoMastery.ARROW_BLOCKS_PER_SECOND, 1e-9);
    }

    // ------------------------------------------------------------------ wann der Helfer arbeitet

    @Test
    void itRunsOnlyWithTheSwitchInTheArenaAndInTheTestOfMastery() {
        assertFalse(DojoMastery.active(), "Schalter aus");
        ModConfig.INSTANCE.dojo.mastery = true;
        assertFalse(DojoMastery.active(), "nicht in der Arena");
        DojoState.onChatMessage(START);
        assertFalse(DojoMastery.active(), "der Test ist noch nicht genannt");
        DojoState.onChatMessage("  Test of Swiftness OBJECTIVES");
        assertFalse(DojoMastery.active(), "ein anderer Test");
        DojoState.reset();
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Mastery OBJECTIVES");
        assertTrue(DojoMastery.active());
        assertFalse(DojoSwiftness.active(), "der andere Block-Helfer bleibt draussen");
        DojoState.onChatMessage("  CHALLENGE COMPLETED");
        assertFalse(DojoMastery.active(), "Test zu Ende");
    }

    @Test
    void theSwitchOf263StopsIt() {
        ModConfig.INSTANCE.dojo.mastery = true;
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Mastery OBJECTIVES");
        assertTrue(DojoMastery.active());
        ModConfig.INSTANCE.update263.enabled = false;
        assertFalse(DojoMastery.active(), "mit dem 26.3-Schalter aus ruht der Helfer, die Einstellung bleibt");
        assertTrue(ModConfig.INSTANCE.dojo.mastery);
    }
}
