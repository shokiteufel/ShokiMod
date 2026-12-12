package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Dojo > Control helper (requested by the user, 6.12.; rules from Skyblocker): how far the skeleton is led, where the box is, when it turns green, which skeleton
 * counts and when the helper works. The measuring in the tick and the drawing need the game; the pure parts are here.
 */
class DojoControlTest {

    private static final String START = "[NPC] Master Tao: Ahhh, here we go! Let's get you into the Arena.";
    private static final double EPS = 1e-9;
    private ModConfig saved;

    @BeforeEach
    void vorher() {
        saved = ModConfig.INSTANCE;
        ModConfig.INSTANCE = new ModConfig();
        DojoState.reset();
        DojoControl.clear();
    }

    @AfterEach
    void nachher() {
        ModConfig.INSTANCE = saved;
        DojoState.reset();
        DojoControl.clear();
    }

    private static void assertVec(double x, double y, double z, Vec3 actual) {
        assertVec(x, y, z, actual, "");
    }

    private static void assertVec(double x, double y, double z, Vec3 actual, String message) {
        assertEquals(x, actual.x, EPS, message + " x");
        assertEquals(y, actual.y, EPS, message + " y");
        assertEquals(z, actual.z, EPS, message + " z");
    }

    // ------------------------------------------------------------------ calculation

    @Test
    void theHeightOfTheMovementCountsOnlyAsATenth() {
        assertVec(2.0, 0.2, 4.0, DojoControl.movement(new Vec3(10, 5, 20), new Vec3(8, 3, 16)));
        assertVec(0.0, 0.0, 0.0, DojoControl.movement(new Vec3(1, 2, 3), new Vec3(1, 2, 3)));
        assertVec(-1.0, -0.5, 0.0, DojoControl.movement(new Vec3(0, 0, 0), new Vec3(1, 5, 0)));
    }

    @Test
    void theLeadGrowsWithTheTimeOfTheArrowAndThePing() {
        // 1 + 3/20 = 1.15 without ping; with 100 ms ping 1.25
        assertVec(2.3, 0.23, 4.6, DojoControl.lead(new Vec3(2.0, 0.2, 4.0), 0.0));
        assertVec(2.5, 0.25, 5.0, DojoControl.lead(new Vec3(2.0, 0.2, 4.0), 0.1));
        assertVec(2.3, 0.23, 4.6, DojoControl.lead(new Vec3(2.0, 0.2, 4.0), -0.5), "an unknown (negative) ping counts as zero");
    }

    @Test
    void thePercentOfTheMeasuringTimeStaysBetweenZeroAndOne() {
        assertEquals(0.0, DojoControl.updatePercent(1000L, 1000L), EPS);
        assertEquals(0.5, DojoControl.updatePercent(1075L, 1000L), EPS);
        assertEquals(1.0, DojoControl.updatePercent(1150L, 1000L), EPS);
        assertEquals(1.0, DojoControl.updatePercent(1600L, 1000L), EPS, "when delayed, no further than up to the next measurement");
        assertEquals(0.0, DojoControl.updatePercent(900L, 1000L), EPS, "never before");
    }

    @Test
    void theAimMixesTheLastAndTheOneBeforeByThePercent() {
        Vec3 eye = new Vec3(0, 0, 0);
        Vec3 newer = new Vec3(1, 0, 0);
        Vec3 older = new Vec3(3, 0, 0);
        assertVec(3.0, 0.0, 0.0, DojoControl.aim(eye, newer, older, 0.0));
        assertVec(1.0, 0.0, 0.0, DojoControl.aim(eye, newer, older, 1.0));
        assertVec(2.5, 0.0, 0.0, DojoControl.aim(eye, newer, older, 0.25));
        assertVec(11.0, 6.0, 1.0, DojoControl.aim(new Vec3(10, 6, 1), newer, older, 1.0), "plus the skeleton's eyes");
    }

    @Test
    void theBoxIsOneBlockAroundTheTarget() {
        AABB box = DojoControl.boxAround(new Vec3(10, 20, 30));
        assertEquals(9.5, box.minX, EPS);
        assertEquals(10.5, box.maxX, EPS);
        assertEquals(19.5, box.minY, EPS);
        assertEquals(20.5, box.maxY, EPS);
        assertEquals(29.5, box.minZ, EPS);
        assertEquals(30.5, box.maxZ, EPS);
    }

    @Test
    void theBoxTurnsGreenWhenTheCrosshairPointsIntoIt() {
        Vec3 eye = new Vec3(0, 0, 0);
        Vec3 view = new Vec3(1, 0, 0);
        assertTrue(DojoControl.looking(DojoControl.boxAround(new Vec3(10, 0, 0)), eye, view), "right in the middle of it");
        assertTrue(DojoControl.looking(DojoControl.boxAround(new Vec3(10, 0.4, 0)), eye, view), "at the edge");
        assertFalse(DojoControl.looking(DojoControl.boxAround(new Vec3(10, 5, 0)), eye, view), "darueber");
        assertFalse(DojoControl.looking(DojoControl.boxAround(new Vec3(-10, 0, 0)), eye, view), "behind your back");
        assertFalse(DojoControl.looking(DojoControl.boxAround(new Vec3(40, 0, 0)), eye, view), "beyond the range (30 blocks)");
    }

    @Test
    void theColourTellsIfYouAreOnTarget() {
        assertNotEquals(DojoControl.colour(true), DojoControl.colour(false));
        assertEquals(0xFF00FF00, DojoControl.colour(true));
    }

    // ------------------------------------------------------------------ which skeleton

    @Test
    void theSkeletonYouFollowStaysAsLongAsItIsThere() {
        assertEquals(12, DojoControl.chooseId(12, true, List.of(3, 7)), "the current one stays, even if another has a smaller number");
    }

    @Test
    void withoutOneThefirstCreatedWinsWhichIsTheLowestNumber() {
        assertEquals(3, DojoControl.chooseId(-1, false, List.of(7, 3, 9)));
        assertEquals(3, DojoControl.chooseId(12, false, List.of(7, 3, 9)), "the current one is gone: the one with the smallest number");
        assertEquals(5, DojoControl.chooseId(-1, false, List.of(5)));
    }

    @Test
    void withoutAnyThereIsNone() {
        assertEquals(-1, DojoControl.chooseId(-1, false, List.of()));
        assertEquals(-1, DojoControl.chooseId(12, false, List.of()), "the current one is gone and there is no new one");
    }

    @Test
    void aNewTestForgetsTheOldSkeleton() {
        DojoControl.syncGeneration(1);
        assertEquals(-1, DojoControl.selectedId());
        assertFalse(DojoControl.syncGeneration(1), "same number: nothing to do");
        assertTrue(DojoControl.syncGeneration(2), "a different number: new test");
        assertEquals(-1, DojoControl.selectedId());
    }

    // ------------------------------------------------------------------ when the helper works

    @Test
    void itRunsOnlyWithTheSwitchInTheArenaAndInTheTestOfControl() {
        assertFalse(DojoControl.active(), "switch off");
        ModConfig.INSTANCE.dojo.control = true;
        assertFalse(DojoControl.active(), "not in the arena");
        DojoState.onChatMessage(START);
        assertFalse(DojoControl.active(), "the test has not been named yet");
        DojoState.onChatMessage("  Test of Mastery OBJECTIVES");
        assertFalse(DojoControl.active(), "a different test");
        DojoState.reset();
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Control OBJECTIVES");
        assertTrue(DojoControl.active());
        assertFalse(DojoMastery.active(), "another helper stays out");
        DojoState.onChatMessage("  CHALLENGE FAILED");
        assertFalse(DojoControl.active(), "test over");
    }

    @Test
    void theSwitchOf263StopsIt() {
        ModConfig.INSTANCE.dojo.control = true;
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Control OBJECTIVES");
        assertTrue(DojoControl.active());
        ModConfig.INSTANCE.update263.enabled = false;
        assertFalse(DojoControl.active(), "with the 26.3 switch off the helper rests, the setting remains");
        assertTrue(ModConfig.INSTANCE.dojo.control);
    }
}
