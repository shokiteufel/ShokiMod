package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.DojoStamina.Box;
import com.shokiteufel.shokimod.handler.DojoStamina.Direction;
import com.shokiteufel.shokimod.handler.DojoStamina.Grid;
import com.shokiteufel.shokimod.handler.DojoStamina.Pos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Dojo > Stamina helper (Wunsch des Users, 6.12.; Regeln von Skyblocker): Die Suche nach Mitte, Waenden und Loechern, die Richtung der Loecher und wann der Helfer arbeitet.
 * Gepruft an einem Testgitter statt der Welt: eine kleine Arena mit Boden, gemeisseltem Stein in der Mitte und Waenden mit Loechern.
 */
class DojoStaminaTest {

    private static final String START = "[NPC] Master Tao: Ahhh, here we go! Let's get you into the Arena.";
    /** Mitte der Testarena: der gemeisselte Stein; die Waende beginnen eine Ebene darueber */
    private static final Pos CENTRE = new Pos(0, 64, 0);
    private ModConfig saved;

    /** Ein Gitter aus Bloecken, die nicht Luft sind; dazu die Stellen mit gemeisseltem Stein */
    private static final class TestGrid implements Grid {
        private final Set<Pos> solid = new HashSet<>();
        private final Set<Pos> chiselled = new HashSet<>();

        TestGrid set(int x, int y, int z) {
            solid.add(new Pos(x, y, z));
            return this;
        }

        TestGrid clearAt(int x, int y, int z) {
            solid.remove(new Pos(x, y, z));
            return this;
        }

        TestGrid chiselledAt(int x, int y, int z) {
            chiselled.add(new Pos(x, y, z));
            solid.add(new Pos(x, y, z));
            return this;
        }

        /** Eine Wand in z-Richtung bei festem x: von z0 bis z1, ab y0 mit der Hoehe h */
        TestGrid wallAlongZ(int x, int z0, int z1, int y0, int h) {
            for (int z = z0; z <= z1; z++) {
                for (int y = y0; y < y0 + h; y++) set(x, y, z);
            }
            return this;
        }

        /** Eine Wand in x-Richtung bei festem z */
        TestGrid wallAlongX(int z, int x0, int x1, int y0, int h) {
            for (int x = x0; x <= x1; x++) {
                for (int y = y0; y < y0 + h; y++) set(x, y, z);
            }
            return this;
        }

        /** Ein Loch in z-Richtung: Luft fuer z0..z1 und y0..y1 bei festem x */
        TestGrid holeAlongZ(int x, int z0, int z1, int y0, int y1) {
            for (int z = z0; z <= z1; z++) {
                for (int y = y0; y <= y1; y++) clearAt(x, y, z);
            }
            return this;
        }

        TestGrid holeAlongX(int z, int x0, int x1, int y0, int y1) {
            for (int x = x0; x <= x1; x++) {
                for (int y = y0; y <= y1; y++) clearAt(x, y, z);
            }
            return this;
        }

        @Override
        public boolean air(int x, int y, int z) {
            return !solid.contains(new Pos(x, y, z));
        }

        @Override
        public boolean chiselled(int x, int y, int z) {
            return chiselled.contains(new Pos(x, y, z));
        }
    }

    /** Boden unter den Waenden (y = 64, die Ebene der Mitte) im Bereich der Suche */
    private static TestGrid arenaWithFloor() {
        TestGrid g = new TestGrid();
        for (int x = -15; x < 15; x++) {
            for (int z = -15; z < 15; z++) g.set(x, 64, z);
        }
        return g.chiselledAt(0, 64, 0);
    }

    @BeforeEach
    void vorher() {
        saved = ModConfig.INSTANCE;
        ModConfig.INSTANCE = new ModConfig();
        DojoState.reset();
        DojoStamina.clear();
    }

    @AfterEach
    void nachher() {
        ModConfig.INSTANCE = saved;
        DojoState.reset();
        DojoStamina.clear();
    }

    // ------------------------------------------------------------------ Mitte

    @Test
    void theCentreIsTheFirstChiselledBlockUnderTheFeet() {
        TestGrid g = new TestGrid().chiselledAt(3, 60, 4);
        assertEquals(new Pos(3, 60, 4), DojoStamina.findCentre(g, 0, 62, 0));
    }

    @Test
    void theCentreSearchKeepsToItsRange() {
        // waagrecht +-10 (10 selbst nicht mehr), senkrecht die fuenf Bloecke unter den Fuessen (nicht auf Fusshoehe)
        assertEquals(new Pos(-10, 60, -10), DojoStamina.findCentre(new TestGrid().chiselledAt(-10, 60, -10), 0, 62, 0), "-10 gehoert dazu");
        assertNull(DojoStamina.findCentre(new TestGrid().chiselledAt(10, 60, 0), 0, 62, 0), "genau +10: nicht mehr");
        assertNull(DojoStamina.findCentre(new TestGrid().chiselledAt(0, 62, 0), 0, 62, 0), "auf Fusshoehe nicht");
        assertEquals(new Pos(0, 57, 0), DojoStamina.findCentre(new TestGrid().chiselledAt(0, 57, 0), 0, 62, 0), "fuenf unter den Fuessen noch");
        assertNull(DojoStamina.findCentre(new TestGrid().chiselledAt(0, 56, 0), 0, 62, 0), "sechs darunter nicht mehr");
        assertNull(DojoStamina.findCentre(new TestGrid().set(0, 60, 0), 0, 62, 0), "ein anderer Stein ist nicht die Mitte");
    }

    @Test
    void theChiselledBlockIsRecognisedByItsNameInTheRegister() {
        assertTrue(DojoStamina.isChiselledPath("chiseled_stone_bricks"));
        assertFalse(DojoStamina.isChiselledPath("stone_bricks"));
        assertFalse(DojoStamina.isChiselledPath("chiseled_deepslate"));
        assertFalse(DojoStamina.isChiselledPath(null));
    }

    // ------------------------------------------------------------------ Waende

    @Test
    void theBottomRowOfTheWallsIsWhatIsNotAirOnePlaneAboveTheCentre() {
        TestGrid g = new TestGrid().set(5, 65, 5).set(-15, 65, -15).set(14, 65, 14).set(15, 65, 0).set(0, 66, 0).set(-16, 65, 0);
        List<Pos> bottoms = DojoStamina.wallBottoms(g, CENTRE);
        assertEquals(3, bottoms.size());
        assertTrue(bottoms.contains(new Pos(5, 65, 5)));
        assertTrue(bottoms.contains(new Pos(-15, 65, -15)), "-15 gehoert dazu");
        assertTrue(bottoms.contains(new Pos(14, 65, 14)), "+14 ist das letzte");
        assertFalse(bottoms.contains(new Pos(15, 65, 0)), "+15 nicht mehr");
    }

    @Test
    void aRowOfThirteenIsAWallAndTwelveIsNot() {
        TestGrid thirteen = new TestGrid().wallAlongZ(10, -6, 6, 65, 1);
        List<Box> walls = DojoStamina.walls(DojoStamina.wallBottoms(thirteen, CENTRE));
        assertEquals(1, walls.size());
        TestGrid twelve = new TestGrid().wallAlongZ(10, -6, 5, 65, 1);
        assertTrue(DojoStamina.walls(DojoStamina.wallBottoms(twelve, CENTRE)).isEmpty(), "zwoelf Bloecke sind noch keine Wand");
    }

    @Test
    void aWallIsABoxFiveBlocksAboveItsBottomRow() {
        TestGrid g = new TestGrid().wallAlongZ(10, -6, 7, 65, 1);
        Box wall = DojoStamina.walls(DojoStamina.wallBottoms(g, CENTRE)).get(0);
        // x: ein Block (10..11); y: von 65 an sechs Reihen (die unterste plus fuenf); z: -6 bis 7 einschliesslich
        assertEquals(new Box(10, 65, -6, 11, 71, 8), wall);
    }

    @Test
    void wallsAlongBothAxesAreFound() {
        TestGrid g = new TestGrid().wallAlongZ(10, -8, 8, 65, 1).wallAlongX(-12, -9, 9, 65, 1);
        List<Box> walls = DojoStamina.walls(DojoStamina.wallBottoms(g, CENTRE));
        assertEquals(2, walls.size());
        assertTrue(walls.contains(new Box(10, 65, -8, 11, 71, 9)));
        assertTrue(walls.contains(new Box(-9, 65, -12, 10, 71, -11)));
    }

    // ------------------------------------------------------------------ Loecher

    @Test
    void aHoleInAWallAlongZIsFoundWithItsWholeSize() {
        TestGrid g = arenaWithFloor().wallAlongZ(10, -14, 14, 65, 5).holeAlongZ(10, 2, 4, 65, 67);
        List<Box> holes = DojoStamina.scan(g, CENTRE);
        // x: 10..11, y: 65..68 (drei Reihen), z: 2..5 (drei Bloecke)
        assertEquals(List.of(new Box(10, 65, 2, 11, 68, 5)), holes);
    }

    @Test
    void aHoleInAWallAlongXIsFoundToo() {
        TestGrid g = arenaWithFloor().wallAlongX(-10, -14, 14, 65, 5).holeAlongX(-10, -3, 0, 65, 68);
        List<Box> holes = DojoStamina.scan(g, CENTRE);
        // z: -10..-9, x: -3..1 (vier Bloecke), y: 65..69 (vier Reihen)
        assertEquals(List.of(new Box(-3, 65, -10, 1, 69, -9)), holes);
    }

    @Test
    void twoHolesInOneWallAreBothFoundInOrder() {
        TestGrid g = arenaWithFloor().wallAlongZ(10, -14, 14, 65, 5).holeAlongZ(10, -8, -6, 65, 67).holeAlongZ(10, 5, 6, 65, 66);
        List<Box> holes = DojoStamina.scan(g, CENTRE);
        assertEquals(List.of(new Box(10, 65, -8, 11, 68, -5), new Box(10, 65, 5, 11, 67, 7)), holes);
    }

    @Test
    void aWallWithoutAHoleHasNone() {
        TestGrid g = arenaWithFloor().wallAlongZ(10, -14, 14, 65, 5);
        assertTrue(DojoStamina.scan(g, CENTRE).isEmpty());
    }

    @Test
    void holesInTwoWallsAreAllFound() {
        TestGrid g = arenaWithFloor().wallAlongZ(10, -14, 14, 65, 5).holeAlongZ(10, 2, 4, 65, 67)
                .wallAlongX(-12, -14, 14, 65, 5).holeAlongX(-12, -6, -4, 65, 67);
        List<Box> holes = DojoStamina.scan(g, CENTRE);
        assertEquals(2, holes.size());
        assertTrue(holes.contains(new Box(10, 65, 2, 11, 68, 5)));
        assertTrue(holes.contains(new Box(-6, 65, -12, -3, 68, -11)));
    }

    // ------------------------------------------------------------------ Richtung

    @Test
    void aHoleThatStoodOneBlockFurtherInPositiveXCameFromThere() {
        Box now = new Box(10, 65, 2, 11, 68, 5);
        assertEquals(Direction.POSITIVE_X, DojoStamina.directionOf(now, List.of(now.move(1, 0, 0))));
        assertEquals(Direction.NEGATIVE_X, DojoStamina.directionOf(now, List.of(now.move(-1, 0, 0))));
        assertEquals(Direction.POSITIVE_Z, DojoStamina.directionOf(now, List.of(now.move(0, 0, 1))));
        assertEquals(Direction.NEGATIVE_Z, DojoStamina.directionOf(now, List.of(now.move(0, 0, -1))));
    }

    @Test
    void aHoleThatStandsStillIsUnchangedAndAnUnknownOneIsNew() {
        Box now = new Box(10, 65, 2, 11, 68, 5);
        assertEquals(Direction.UNCHANGED, DojoStamina.directionOf(now, List.of(now)));
        assertEquals(Direction.NEW, DojoStamina.directionOf(now, List.of()));
        assertEquals(Direction.NEW, DojoStamina.directionOf(now, List.of(now.move(3, 0, 0))), "zu weit weg, um dasselbe Loch zu sein");
    }

    @Test
    void aStillHoleKeepsItsOldDirectionAndAnUnknownOldOneCountsAsNew() {
        Box a = new Box(10, 65, 2, 11, 68, 5);
        Box b = new Box(10, 65, 8, 11, 68, 10);
        Map<Box, Direction> lastDirections = new HashMap<>();
        lastDirections.put(a, Direction.POSITIVE_Z);
        Map<Box, Direction> now = DojoStamina.updateDirections(List.of(a, b), List.of(a, b), lastDirections);
        assertEquals(Direction.POSITIVE_Z, now.get(a), "still und bekannt: die alte Richtung");
        assertEquals(Direction.NEW, now.get(b), "still, aber vorher ohne Richtung: NEW statt eines Fehlers");
    }

    @Test
    void aMovingHoleGetsTheDirectionItCameFrom() {
        Box before = new Box(10, 65, 4, 11, 68, 7);
        Box after = before.move(0, 0, -1);
        Map<Box, Direction> now = DojoStamina.updateDirections(List.of(after), List.of(before), new HashMap<>());
        assertEquals(Direction.POSITIVE_Z, now.get(after), "vorher bei groesserem z: kommt von +z");
    }

    @Test
    void aHoleIsIncomingWhileYouStandInFrontOfItAndOutgoingOnceYouAreThrough() {
        Box hole = new Box(10, 65, 2, 11, 68, 5);
        // kommt von +x (wandert zu kleinerem x): vor ihm steht man bei kleinerem x
        assertTrue(DojoStamina.incoming(hole, Direction.POSITIVE_X, 5, 0), "Spieler bei x=5, Loch bei x=10 und kommt");
        assertFalse(DojoStamina.incoming(hole, Direction.POSITIVE_X, 12, 0), "Spieler schon dahinter");
        assertTrue(DojoStamina.incoming(hole, Direction.NEGATIVE_X, 12, 0));
        assertFalse(DojoStamina.incoming(hole, Direction.NEGATIVE_X, 5, 0));
        assertTrue(DojoStamina.incoming(hole, Direction.POSITIVE_Z, 0, 0));
        assertFalse(DojoStamina.incoming(hole, Direction.POSITIVE_Z, 0, 3));
        assertTrue(DojoStamina.incoming(hole, Direction.NEGATIVE_Z, 0, 9));
        assertFalse(DojoStamina.incoming(hole, Direction.NEGATIVE_Z, 0, 0));
    }

    @Test
    void aNewOrStillHoleWithoutADirectionCountsAsIncoming() {
        Box hole = new Box(10, 65, 2, 11, 68, 5);
        assertTrue(DojoStamina.incoming(hole, Direction.NEW, 100, 100));
        assertTrue(DojoStamina.incoming(hole, Direction.UNCHANGED, -100, -100));
    }

    // ------------------------------------------------------------------ Stand und wann der Helfer arbeitet

    @Test
    void aNewTestForgetsTheOldArena() {
        DojoStamina.syncGeneration(1);
        assertNull(DojoStamina.centre());
        assertFalse(DojoStamina.syncGeneration(1), "dieselbe Zahl: nichts zu tun");
        assertTrue(DojoStamina.syncGeneration(2), "eine andere Zahl: neuer Test");
        assertNull(DojoStamina.centre());
        assertTrue(DojoStamina.holes().isEmpty());
    }

    @Test
    void itRunsOnlyWithTheSwitchInTheArenaAndInTheTestOfStamina() {
        assertFalse(DojoStamina.active(), "Schalter aus");
        ModConfig.INSTANCE.dojo.stamina = true;
        assertFalse(DojoStamina.active(), "nicht in der Arena");
        DojoState.onChatMessage(START);
        assertFalse(DojoStamina.active(), "der Test ist noch nicht genannt");
        DojoState.onChatMessage("  Test of Tenacity OBJECTIVES");
        assertFalse(DojoStamina.active(), "ein anderer Test");
        DojoState.reset();
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Stamina OBJECTIVES");
        assertTrue(DojoStamina.active());
        assertFalse(DojoTenacity.active(), "ein anderer Helfer bleibt draussen");
        DojoState.onChatMessage("  CHALLENGE COMPLETED");
        assertFalse(DojoStamina.active(), "Test zu Ende");
    }

    @Test
    void theSwitchOf263StopsIt() {
        ModConfig.INSTANCE.dojo.stamina = true;
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Stamina OBJECTIVES");
        assertTrue(DojoStamina.active());
        ModConfig.INSTANCE.update263.enabled = false;
        assertFalse(DojoStamina.active(), "mit dem 26.3-Schalter aus ruht der Helfer, die Einstellung bleibt");
        assertNotNull(ModConfig.INSTANCE.dojo);
        assertTrue(ModConfig.INSTANCE.dojo.stamina);
    }
}
