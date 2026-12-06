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
 * Dojo > Control helper (Wunsch des Users, 6.12.; Regeln von Skyblocker): wie weit das Skelett vorgehalten wird, wo der Kasten steht, wann er gruen wird, welches Skelett
 * gilt und wann der Helfer arbeitet. Das Messen im Tick und das Zeichnen brauchen das Spiel; hier stehen die reinen Teile.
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

    // ------------------------------------------------------------------ Rechnung

    @Test
    void theHeightOfTheMovementCountsOnlyAsATenth() {
        assertVec(2.0, 0.2, 4.0, DojoControl.movement(new Vec3(10, 5, 20), new Vec3(8, 3, 16)));
        assertVec(0.0, 0.0, 0.0, DojoControl.movement(new Vec3(1, 2, 3), new Vec3(1, 2, 3)));
        assertVec(-1.0, -0.5, 0.0, DojoControl.movement(new Vec3(0, 0, 0), new Vec3(1, 5, 0)));
    }

    @Test
    void theLeadGrowsWithTheTimeOfTheArrowAndThePing() {
        // 1 + 3/20 = 1,15 ohne Ping; mit 100 ms Ping 1,25
        assertVec(2.3, 0.23, 4.6, DojoControl.lead(new Vec3(2.0, 0.2, 4.0), 0.0));
        assertVec(2.5, 0.25, 5.0, DojoControl.lead(new Vec3(2.0, 0.2, 4.0), 0.1));
        assertVec(2.3, 0.23, 4.6, DojoControl.lead(new Vec3(2.0, 0.2, 4.0), -0.5), "ein unbekannter (negativer) Ping zaehlt als null");
    }

    @Test
    void thePercentOfTheMeasuringTimeStaysBetweenZeroAndOne() {
        assertEquals(0.0, DojoControl.updatePercent(1000L, 1000L), EPS);
        assertEquals(0.5, DojoControl.updatePercent(1075L, 1000L), EPS);
        assertEquals(1.0, DojoControl.updatePercent(1150L, 1000L), EPS);
        assertEquals(1.0, DojoControl.updatePercent(1600L, 1000L), EPS, "bei Verzug nicht weiter als bis zur naechsten Messung");
        assertEquals(0.0, DojoControl.updatePercent(900L, 1000L), EPS, "nie davor");
    }

    @Test
    void theAimMixesTheLastAndTheOneBeforeByThePercent() {
        Vec3 eye = new Vec3(0, 0, 0);
        Vec3 newer = new Vec3(1, 0, 0);
        Vec3 older = new Vec3(3, 0, 0);
        assertVec(3.0, 0.0, 0.0, DojoControl.aim(eye, newer, older, 0.0));
        assertVec(1.0, 0.0, 0.0, DojoControl.aim(eye, newer, older, 1.0));
        assertVec(2.5, 0.0, 0.0, DojoControl.aim(eye, newer, older, 0.25));
        assertVec(11.0, 6.0, 1.0, DojoControl.aim(new Vec3(10, 6, 1), newer, older, 1.0), "plus die Augen des Skeletts");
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
        assertTrue(DojoControl.looking(DojoControl.boxAround(new Vec3(10, 0, 0)), eye, view), "mitten drauf");
        assertTrue(DojoControl.looking(DojoControl.boxAround(new Vec3(10, 0.4, 0)), eye, view), "am Rand");
        assertFalse(DojoControl.looking(DojoControl.boxAround(new Vec3(10, 5, 0)), eye, view), "darueber");
        assertFalse(DojoControl.looking(DojoControl.boxAround(new Vec3(-10, 0, 0)), eye, view), "hinter dem Ruecken");
        assertFalse(DojoControl.looking(DojoControl.boxAround(new Vec3(40, 0, 0)), eye, view), "ueber die Reichweite hinaus (30 Bloecke)");
    }

    @Test
    void theColourTellsIfYouAreOnTarget() {
        assertNotEquals(DojoControl.colour(true), DojoControl.colour(false));
        assertEquals(0xFF00FF00, DojoControl.colour(true));
    }

    // ------------------------------------------------------------------ welches Skelett

    @Test
    void theSkeletonYouFollowStaysAsLongAsItIsThere() {
        assertEquals(12, DojoControl.chooseId(12, true, List.of(3, 7)), "das bisherige bleibt, auch wenn ein anderes eine kleinere Nummer hat");
    }

    @Test
    void withoutOneThefirstCreatedWinsWhichIsTheLowestNumber() {
        assertEquals(3, DojoControl.chooseId(-1, false, List.of(7, 3, 9)));
        assertEquals(3, DojoControl.chooseId(12, false, List.of(7, 3, 9)), "das bisherige ist weg: das mit der kleinsten Nummer");
        assertEquals(5, DojoControl.chooseId(-1, false, List.of(5)));
    }

    @Test
    void withoutAnyThereIsNone() {
        assertEquals(-1, DojoControl.chooseId(-1, false, List.of()));
        assertEquals(-1, DojoControl.chooseId(12, false, List.of()), "das bisherige ist weg und kein neues da");
    }

    @Test
    void aNewTestForgetsTheOldSkeleton() {
        DojoControl.syncGeneration(1);
        assertEquals(-1, DojoControl.selectedId());
        assertFalse(DojoControl.syncGeneration(1), "dieselbe Zahl: nichts zu tun");
        assertTrue(DojoControl.syncGeneration(2), "eine andere Zahl: neuer Test");
        assertEquals(-1, DojoControl.selectedId());
    }

    // ------------------------------------------------------------------ wann der Helfer arbeitet

    @Test
    void itRunsOnlyWithTheSwitchInTheArenaAndInTheTestOfControl() {
        assertFalse(DojoControl.active(), "Schalter aus");
        ModConfig.INSTANCE.dojo.control = true;
        assertFalse(DojoControl.active(), "nicht in der Arena");
        DojoState.onChatMessage(START);
        assertFalse(DojoControl.active(), "der Test ist noch nicht genannt");
        DojoState.onChatMessage("  Test of Mastery OBJECTIVES");
        assertFalse(DojoControl.active(), "ein anderer Test");
        DojoState.reset();
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Control OBJECTIVES");
        assertTrue(DojoControl.active());
        assertFalse(DojoMastery.active(), "ein anderer Helfer bleibt draussen");
        DojoState.onChatMessage("  CHALLENGE FAILED");
        assertFalse(DojoControl.active(), "Test zu Ende");
    }

    @Test
    void theSwitchOf263StopsIt() {
        ModConfig.INSTANCE.dojo.control = true;
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Control OBJECTIVES");
        assertTrue(DojoControl.active());
        ModConfig.INSTANCE.update263.enabled = false;
        assertFalse(DojoControl.active(), "mit dem 26.3-Schalter aus ruht der Helfer, die Einstellung bleibt");
        assertTrue(ModConfig.INSTANCE.dojo.control);
    }
}
