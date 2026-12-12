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
 * Dojo > Stamina helper (requested by the user, 6.12.; rules from Skyblocker): the search for the centre, walls and holes, the direction of the holes and when the helper works.
 * Checked on a test grid instead of the world: a small arena with a floor, chiselled stone in the centre and walls with holes.
 */
class DojoStaminaTest {

    private static final String START = "[NPC] Master Tao: Ahhh, here we go! Let's get you into the Arena.";
    /** Centre of the test arena: the chiselled stone; the walls start one level above it */
    private static final Pos CENTRE = new Pos(0, 64, 0);
    private ModConfig saved;

    /** A grid of blocks that are not air; plus the spots with chiselled stone */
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

        /** A wall in z direction at fixed x: from z0 to z1, starting at y0 with height h */
        TestGrid wallAlongZ(int x, int z0, int z1, int y0, int h) {
            for (int z = z0; z <= z1; z++) {
                for (int y = y0; y < y0 + h; y++) set(x, y, z);
            }
            return this;
        }

        /** A wall in x direction at fixed z */
        TestGrid wallAlongX(int z, int x0, int x1, int y0, int h) {
            for (int x = x0; x <= x1; x++) {
                for (int y = y0; y < y0 + h; y++) set(x, y, z);
            }
            return this;
        }

        /** A hole in z direction: air for z0..z1 and y0..y1 at fixed x */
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

    /** Floor under the walls (y = 64, the level of the centre) within the search area */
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

    // ------------------------------------------------------------------ centre

    @Test
    void theCentreIsTheFirstChiselledBlockUnderTheFeet() {
        TestGrid g = new TestGrid().chiselledAt(3, 60, 4);
        assertEquals(new Pos(3, 60, 4), DojoStamina.findCentre(g, 0, 62, 0));
    }

    @Test
    void theCentreSearchKeepsToItsRange() {
        // horizontally +-10 (10 itself no longer), vertically the five blocks below the feet (not at foot level)
        assertEquals(new Pos(-10, 60, -10), DojoStamina.findCentre(new TestGrid().chiselledAt(-10, 60, -10), 0, 62, 0), "-10 gehoert dazu");
        assertNull(DojoStamina.findCentre(new TestGrid().chiselledAt(10, 60, 0), 0, 62, 0), "exactly +10: no longer");
        assertNull(DojoStamina.findCentre(new TestGrid().chiselledAt(0, 62, 0), 0, 62, 0), "not at foot level");
        assertEquals(new Pos(0, 57, 0), DojoStamina.findCentre(new TestGrid().chiselledAt(0, 57, 0), 0, 62, 0), "five below the feet still");
        assertNull(DojoStamina.findCentre(new TestGrid().chiselledAt(0, 56, 0), 0, 62, 0), "six below no longer");
        assertNull(DojoStamina.findCentre(new TestGrid().set(0, 60, 0), 0, 62, 0), "a different stone is not the centre");
    }

    @Test
    void theChiselledBlockIsRecognisedByItsNameInTheRegister() {
        assertTrue(DojoStamina.isChiselledPath("chiseled_stone_bricks"));
        assertFalse(DojoStamina.isChiselledPath("stone_bricks"));
        assertFalse(DojoStamina.isChiselledPath("chiseled_deepslate"));
        assertFalse(DojoStamina.isChiselledPath(null));
    }

    // ------------------------------------------------------------------ walls

    @Test
    void theBottomRowOfTheWallsIsWhatIsNotAirOnePlaneAboveTheCentre() {
        TestGrid g = new TestGrid().set(5, 65, 5).set(-15, 65, -15).set(14, 65, 14).set(15, 65, 0).set(0, 66, 0).set(-16, 65, 0);
        List<Pos> bottoms = DojoStamina.wallBottoms(g, CENTRE);
        assertEquals(3, bottoms.size());
        assertTrue(bottoms.contains(new Pos(5, 65, 5)));
        assertTrue(bottoms.contains(new Pos(-15, 65, -15)), "-15 gehoert dazu");
        assertTrue(bottoms.contains(new Pos(14, 65, 14)), "+14 is the last one");
        assertFalse(bottoms.contains(new Pos(15, 65, 0)), "+15 no longer");
    }

    @Test
    void aRowOfThirteenIsAWallAndTwelveIsNot() {
        TestGrid thirteen = new TestGrid().wallAlongZ(10, -6, 6, 65, 1);
        List<Box> walls = DojoStamina.walls(DojoStamina.wallBottoms(thirteen, CENTRE));
        assertEquals(1, walls.size());
        TestGrid twelve = new TestGrid().wallAlongZ(10, -6, 5, 65, 1);
        assertTrue(DojoStamina.walls(DojoStamina.wallBottoms(twelve, CENTRE)).isEmpty(), "twelve blocks are not a wall yet");
    }

    @Test
    void aWallIsABoxFiveBlocksAboveItsBottomRow() {
        TestGrid g = new TestGrid().wallAlongZ(10, -6, 7, 65, 1);
        Box wall = DojoStamina.walls(DojoStamina.wallBottoms(g, CENTRE)).get(0);
        // x: one block (10..11); y: from 65 on six rows (the bottom one plus five); z: -6 to 7 inclusive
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

    // ------------------------------------------------------------------ holes

    @Test
    void aHoleInAWallAlongZIsFoundWithItsWholeSize() {
        TestGrid g = arenaWithFloor().wallAlongZ(10, -14, 14, 65, 5).holeAlongZ(10, 2, 4, 65, 67);
        List<Box> holes = DojoStamina.scan(g, CENTRE);
        // x: 10..11, y: 65..68 (three rows), z: 2..5 (three blocks)
        assertEquals(List.of(new Box(10, 65, 2, 11, 68, 5)), holes);
    }

    @Test
    void aHoleInAWallAlongXIsFoundToo() {
        TestGrid g = arenaWithFloor().wallAlongX(-10, -14, 14, 65, 5).holeAlongX(-10, -3, 0, 65, 68);
        List<Box> holes = DojoStamina.scan(g, CENTRE);
        // z: -10..-9, x: -3..1 (four blocks), y: 65..69 (four rows)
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

    // ------------------------------------------------------------------ direction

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
        assertEquals(Direction.NEW, DojoStamina.directionOf(now, List.of(now.move(3, 0, 0))), "too far away to be the same hole");
    }

    @Test
    void aStillHoleKeepsItsOldDirectionAndAnUnknownOldOneCountsAsNew() {
        Box a = new Box(10, 65, 2, 11, 68, 5);
        Box b = new Box(10, 65, 8, 11, 68, 10);
        Map<Box, Direction> lastDirections = new HashMap<>();
        lastDirections.put(a, Direction.POSITIVE_Z);
        Map<Box, Direction> now = DojoStamina.updateDirections(List.of(a, b), List.of(a, b), lastDirections);
        assertEquals(Direction.POSITIVE_Z, now.get(a), "still and known: the old direction");
        assertEquals(Direction.NEW, now.get(b), "still, but previously without direction: NEW instead of an error");
    }

    @Test
    void aMovingHoleGetsTheDirectionItCameFrom() {
        Box before = new Box(10, 65, 4, 11, 68, 7);
        Box after = before.move(0, 0, -1);
        Map<Box, Direction> now = DojoStamina.updateDirections(List.of(after), List.of(before), new HashMap<>());
        assertEquals(Direction.POSITIVE_Z, now.get(after), "previously at a larger z: comes from +z");
    }

    @Test
    void aHoleIsIncomingWhileYouStandInFrontOfItAndOutgoingOnceYouAreThrough() {
        Box hole = new Box(10, 65, 2, 11, 68, 5);
        // comes from +x (moves towards smaller x): you stand in front of it at a smaller x
        assertTrue(DojoStamina.incoming(hole, Direction.POSITIVE_X, 5, 0), "player at x=5, hole at x=10 and coming");
        assertFalse(DojoStamina.incoming(hole, Direction.POSITIVE_X, 12, 0), "player already behind it");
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

    // ------------------------------------------------------------------ state and when the helper works

    @Test
    void aNewTestForgetsTheOldArena() {
        DojoStamina.syncGeneration(1);
        assertNull(DojoStamina.centre());
        assertFalse(DojoStamina.syncGeneration(1), "same number: nothing to do");
        assertTrue(DojoStamina.syncGeneration(2), "a different number: new test");
        assertNull(DojoStamina.centre());
        assertTrue(DojoStamina.holes().isEmpty());
    }

    @Test
    void itRunsOnlyWithTheSwitchInTheArenaAndInTheTestOfStamina() {
        assertFalse(DojoStamina.active(), "switch off");
        ModConfig.INSTANCE.dojo.stamina = true;
        assertFalse(DojoStamina.active(), "not in the arena");
        DojoState.onChatMessage(START);
        assertFalse(DojoStamina.active(), "the test has not been named yet");
        DojoState.onChatMessage("  Test of Tenacity OBJECTIVES");
        assertFalse(DojoStamina.active(), "a different test");
        DojoState.reset();
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Stamina OBJECTIVES");
        assertTrue(DojoStamina.active());
        assertFalse(DojoTenacity.active(), "another helper stays out");
        DojoState.onChatMessage("  CHALLENGE COMPLETED");
        assertFalse(DojoStamina.active(), "test over");
    }

    @Test
    void theSwitchOf263StopsIt() {
        ModConfig.INSTANCE.dojo.stamina = true;
        DojoState.onChatMessage(START);
        DojoState.onChatMessage("  Test of Stamina OBJECTIVES");
        assertTrue(DojoStamina.active());
        ModConfig.INSTANCE.update263.enabled = false;
        assertFalse(DojoStamina.active(), "with the 26.3 switch off the helper rests, the setting remains");
        assertNotNull(ModConfig.INSTANCE.dojo);
        assertTrue(ModConfig.INSTANCE.dojo.stamina);
    }
}
