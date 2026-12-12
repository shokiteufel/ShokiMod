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
 * Dojo > Mastery helper (requested by the user, 6.12.; rules from Skyblocker): how long the arrow flies, when you have to release, which blocks are in the row and when
 * the helper works. Drawing lines and times needs the game; the pure parts are here.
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

    // ------------------------------------------------------------------ calculation

    @Test
    void theArrowFliesSixtyBlocksASecond() {
        assertEquals(1000L, DojoMastery.travelMillis(60.0));
        assertEquals(500L, DojoMastery.travelMillis(30.0));
        assertEquals(0L, DojoMastery.travelMillis(0.0));
        assertEquals(0L, DojoMastery.travelMillis(-5.0), "there is no such thing as a negative distance");
    }

    @Test
    void thePingAndTheFlightComeOffTheLifeOfTheBlock() {
        // 6550 ms lifetime, 100 ms ping, 30 blocks = 500 ms flight
        assertEquals(NOW + 6550L - 100L - 500L, DojoMastery.endTime(NOW, 100L, 30.0));
        assertEquals(NOW + 6550L, DojoMastery.endTime(NOW, 0L, 0.0), "without ping and without distance the whole time");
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

    // ------------------------------------------------------------------ row of blocks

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
        assertEquals(1, DojoMastery.order().size(), "not twice in the row");
        assertEquals(first, DojoMastery.endTimeOf(pos), "the time of the first update counts");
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
        assertEquals(List.of(b, c), DojoMastery.order(), "the next one moves up");
        assertNull(DojoMastery.endTimeOf(a));
        DojoMastery.apply(new BlockPos(9, 9, 9), false, true, NOW, 0L, 5.0);
        assertEquals(List.of(b, c), DojoMastery.order(), "air at an unrelated spot changes nothing");
    }

    @Test
    void otherBlocksChangeNothing() {
        BlockPos a = new BlockPos(1, 64, 1);
        DojoMastery.apply(a, true, false, NOW, 0L, 5.0);
        // The block turns red: neither green nor air - it stays in the row until it disappears
        DojoMastery.apply(a, false, false, NOW + 7000L, 0L, 5.0);
        DojoMastery.apply(null, true, false, NOW, 0L, 5.0);
        assertEquals(List.of(a), DojoMastery.order());
    }

    @Test
    void theLineHoldsAFixedCopyOfThePosition() {
        BlockPos.MutableBlockPos moving = new BlockPos.MutableBlockPos(3, 70, 4);
        DojoMastery.apply(moving, true, false, NOW, 0L, 5.0);
        moving.set(9, 9, 9);
        assertEquals(List.of(new BlockPos(3, 70, 4)), DojoMastery.order(), "the packet passes on its mutable position");
    }

    @Test
    void aNewTestForgetsTheOldLine() {
        DojoMastery.syncGeneration(1);
        DojoMastery.apply(new BlockPos(1, 64, 1), true, false, NOW, 0L, 5.0);
        assertFalse(DojoMastery.syncGeneration(1), "same number: nothing to do");
        assertEquals(1, DojoMastery.order().size());
        assertTrue(DojoMastery.syncGeneration(2), "a different number: new test");
        assertTrue(DojoMastery.order().isEmpty(), "nothing from the old test may remain");
        assertNull(DojoMastery.endTimeOf(new BlockPos(1, 64, 1)));
    }

    @Test
    void theConstantsAreTheOnesOfSkyblocker() {
        assertEquals(6550L, DojoMastery.BLOCK_LIFE_MS);
        assertEquals(60.0, DojoMastery.ARROW_BLOCKS_PER_SECOND, 1e-9);
    }

    // ------------------------------------------------------------------ when the helper works

    @Test
    void itRunsOnlyWithTheSwitchInTheArenaAndInTheTestOfMastery() {
        assertFalse(DojoMastery.active(), "switch off");
        ModConfig.INSTANCE.dojo.mastery = true;
        assertFalse(DojoMastery.active(), "not in the arena");
        DojoState.onChatMessage(START);
        assertFalse(DojoMastery.active(), "the test has not been named yet");
        DojoState.onChatMessage("  Test of Swiftness OBJECTIVES");
        assertFalse(DojoMastery.active(), "a different test");
        DojoState.reset();
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Mastery OBJECTIVES");
        assertTrue(DojoMastery.active());
        assertFalse(DojoSwiftness.active(), "the other block helper stays out");
        DojoState.onChatMessage("  CHALLENGE COMPLETED");
        assertFalse(DojoMastery.active(), "test over");
    }

    @Test
    void theSwitchOf263StopsIt() {
        ModConfig.INSTANCE.dojo.mastery = true;
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Mastery OBJECTIVES");
        assertTrue(DojoMastery.active());
        ModConfig.INSTANCE.update263.enabled = false;
        assertFalse(DojoMastery.active(), "with the 26.3 switch off the helper rests, the setting remains");
        assertTrue(ModConfig.INSTANCE.dojo.mastery);
    }
}
