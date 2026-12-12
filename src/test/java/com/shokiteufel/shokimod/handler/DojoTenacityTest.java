package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Dojo > Tenacity helper (requested by the user, 6.12.; rules from Skyblocker): which armor stands count, in which direction the line of a fireball points, to which
 * fireball a particle belongs and when the helper works. The ray up to the block and the drawing need the game; the pure parts are here.
 */
class DojoTenacityTest {

    private static final String START = "[NPC] Master Tao: Ahhh, here we go! Let's get you into the Arena.";
    private static final double EPS = 1e-9;
    private ModConfig saved;

    @BeforeEach
    void vorher() {
        saved = ModConfig.INSTANCE;
        ModConfig.INSTANCE = new ModConfig();
        DojoState.reset();
        DojoTenacity.clear();
    }

    @AfterEach
    void nachher() {
        ModConfig.INSTANCE = saved;
        DojoState.reset();
        DojoTenacity.clear();
    }

    private static void assertVec(double x, double y, double z, Vec3 actual) {
        assertEquals(x, actual.x, EPS, "x");
        assertEquals(y, actual.y, EPS, "y");
        assertEquals(z, actual.z, EPS, "z");
    }

    // ------------------------------------------------------------------ which armor stands count

    @Test
    void anArmorStandCountsOnlyIfItAppearsCloseToThePlayer() {
        assertTrue(DojoTenacity.spawnNear(0, 0, 0));
        assertTrue(DojoTenacity.spawnNear(30, 4, 30), "horizontally a good 42 blocks, vertically under five");
        assertFalse(DojoTenacity.spawnNear(50, 0, 0), "exactly fifty blocks horizontally: no longer");
        assertFalse(DojoTenacity.spawnNear(0, 5, 0), "exactly five blocks higher: no longer");
        assertFalse(DojoTenacity.spawnNear(40, 0, 40), "horizontally over fifty");
        assertTrue(DojoTenacity.spawnNear(-10, -4.9, 10), "also below");
    }

    // ------------------------------------------------------------------ direction of the line

    @Test
    void theLineGoesFromTheStartInTheDirectionTheFireballFlew() {
        Vec3[] line = DojoTenacity.trajectory(new Vec3(0, 10, 0), new Vec3(3, 10, 4), Vec3.ZERO);
        assertNotNull(line);
        assertVec(0, 10, 0, line[0]);
        // direction (3,0,4) / 5 = (0.6; 0; 0.8), 100 blocks long
        assertVec(60, 10, 80, line[1]);
        assertEquals(DojoTenacity.LINE_LENGTH, line[0].distanceTo(line[1]), 1e-9);
    }

    @Test
    void theOffsetOfTheParticleShiftsTheWholeLine() {
        Vec3[] plain = DojoTenacity.trajectory(new Vec3(0, 10, 0), new Vec3(2, 10, 0), Vec3.ZERO);
        Vec3[] shifted = DojoTenacity.trajectory(new Vec3(0, 10, 0), new Vec3(2, 10, 0), new Vec3(0, 1.5, -0.5));
        assertNotNull(plain);
        assertNotNull(shifted);
        assertVec(0, 11.5, -0.5, shifted[0]);
        assertVec(100, 11.5, -0.5, shifted[1]);
        // the same direction, only shifted
        assertEquals(plain[1].subtract(plain[0]).x, shifted[1].subtract(shifted[0]).x, EPS);
        assertEquals(plain[1].subtract(plain[0]).y, shifted[1].subtract(shifted[0]).y, EPS);
    }

    @Test
    void withoutEnoughMovementThereIsNoLine() {
        assertNull(DojoTenacity.trajectory(new Vec3(5, 5, 5), new Vec3(5, 5, 5), Vec3.ZERO), "not moved yet");
        assertNull(DojoTenacity.trajectory(new Vec3(0, 0, 0), new Vec3(0.02, 0, 0), Vec3.ZERO), "exactly 0.02: no direction yet");
        assertNotNull(DojoTenacity.trajectory(new Vec3(0, 0, 0), new Vec3(0.03, 0, 0), Vec3.ZERO), "0.03 is enough");
    }

    @Test
    void aFireballFlyingDownwardsPointsDownwards() {
        Vec3[] line = DojoTenacity.trajectory(new Vec3(0, 20, 0), new Vec3(0, 18, 0), Vec3.ZERO);
        assertNotNull(line);
        assertVec(0, -80, 0, line[1]);
    }

    // ------------------------------------------------------------------ particles

    @Test
    void aParticleBelongsToTheNearestFireball() {
        Map<Integer, Vec3> balls = new HashMap<>();
        balls.put(10, new Vec3(0, 0, 0));
        balls.put(11, new Vec3(10, 0, 0));
        balls.put(12, new Vec3(20, 0, 0));
        assertEquals(11, DojoTenacity.nearestFireball(new Vec3(9, 0, 0), balls));
        assertEquals(10, DojoTenacity.nearestFireball(new Vec3(-1, 0, 0), balls));
        assertEquals(12, DojoTenacity.nearestFireball(new Vec3(25, 3, 0), balls));
    }

    @Test
    void aParticleFarFromEveryFireballBelongsToNone() {
        Map<Integer, Vec3> balls = new HashMap<>();
        balls.put(10, new Vec3(0, 0, 0));
        assertEquals(-1, DojoTenacity.nearestFireball(new Vec3(50, 0, 0), balls), "exactly fifty: no longer");
        assertEquals(10, DojoTenacity.nearestFireball(new Vec3(49.9, 0, 0), balls));
        assertEquals(-1, DojoTenacity.nearestFireball(new Vec3(0, 0, 0), new HashMap<>()), "no fireball there");
    }

    @Test
    void theOffsetIsTheParticleMinusTheArmorStand() {
        assertVec(0.5, 1.0, -0.25, DojoTenacity.offsetFor(new Vec3(10.5, 21.0, 4.75), new Vec3(10, 20, 5)));
    }

    // ------------------------------------------------------------------ memo list

    @Test
    void aFireballIsRememberedByItsNumberAndForgottenWithItsOffset() {
        DojoTenacity.track(7, new Vec3(1, 2, 3));
        DojoTenacity.offsets().put(7, new Vec3(0, 1, 0));
        assertEquals(new Vec3(1, 2, 3), DojoTenacity.starts().get(7));
        DojoTenacity.untrack(7);
        assertTrue(DojoTenacity.starts().isEmpty());
        assertTrue(DojoTenacity.offsets().isEmpty());
        DojoTenacity.untrack(99);
        assertTrue(DojoTenacity.starts().isEmpty(), "an unknown armor stand does no harm");
    }

    @Test
    void aNewTestForgetsTheOldFireballs() {
        DojoTenacity.syncGeneration(1);
        DojoTenacity.track(7, new Vec3(1, 2, 3));
        assertFalse(DojoTenacity.syncGeneration(1), "same number: nothing to do");
        assertEquals(1, DojoTenacity.starts().size());
        assertTrue(DojoTenacity.syncGeneration(2), "a different number: new test");
        assertTrue(DojoTenacity.starts().isEmpty(), "the game numbers are reused: nothing from the old test may remain");
    }

    // ------------------------------------------------------------------ when the helper works

    @Test
    void itRunsOnlyWithTheSwitchInTheArenaAndInTheTestOfTenacity() {
        assertFalse(DojoTenacity.active(), "switch off");
        ModConfig.INSTANCE.dojo.tenacity = true;
        assertFalse(DojoTenacity.active(), "not in the arena");
        DojoState.onChatMessage(START);
        assertFalse(DojoTenacity.active(), "the test has not been named yet");
        DojoState.onChatMessage("  Test of Control OBJECTIVES");
        assertFalse(DojoTenacity.active(), "a different test");
        DojoState.reset();
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Tenacity OBJECTIVES");
        assertTrue(DojoTenacity.active());
        assertFalse(DojoControl.active(), "another helper stays out");
        DojoState.onChatMessage("  CHALLENGE COMPLETED");
        assertFalse(DojoTenacity.active(), "test over");
    }

    @Test
    void theSwitchOf263StopsIt() {
        ModConfig.INSTANCE.dojo.tenacity = true;
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Tenacity OBJECTIVES");
        assertTrue(DojoTenacity.active());
        ModConfig.INSTANCE.update263.enabled = false;
        assertFalse(DojoTenacity.active(), "with the 26.3 switch off the helper rests, the setting remains");
        assertTrue(ModConfig.INSTANCE.dojo.tenacity);
    }
}
