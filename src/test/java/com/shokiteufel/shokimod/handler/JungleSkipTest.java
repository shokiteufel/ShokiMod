package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.JungleSkip.Pos;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Mining > Nucleus runs > Jungle Skip: the right guardian and the three points counted from it */
class JungleSkipTest {

    @Test
    void offFromTheStart() {
        assertFalse(new ModConfig().mining.nucleus.jungleSkip);
    }

    @Test
    void theSwitchMovesFromReminderToNucleusRuns() {
        ModConfig.MiningCategory mining = new ModConfig().mining;
        mining.reminder.jungleSkip = true;
        ModConfig.migrateJungleSkip(mining);
        assertEquals(true, mining.nucleus.jungleSkip);
        assertEquals(null, mining.reminder.jungleSkip);
    }

    @Test
    void thePointsAreTheOffsetsOfThePicture() {
        List<Pos> points = JungleSkip.points(new Pos(500, 100, 400));
        assertEquals(List.of(new Pos(504, 110, 465), new Pos(529, 68, 465), new Pos(529, 68, 448)), points);
        assertEquals("1: 504 110 465", JungleSkip.line(1, points.get(0)));
        assertEquals("Jungle Skip 2 (73m)", JungleSkip.label(2, 72.6));
    }

    @Test
    void theRightGuardianHasTheLargerX() {
        // The user's lobby of 18 December: guardians at x 373 and 379, and the right points were 383 124 411, 408 82 411 and 408 82 394
        Pos west = new Pos(373, 114, 346), east = new Pos(379, 114, 346);
        // Wherever the player stands, also behind the gate
        assertEquals(east, JungleSkip.right(west, east, 376, 360));
        assertEquals(east, JungleSkip.right(east, west, 376, 330));
        assertEquals(List.of(new Pos(383, 124, 411), new Pos(408, 82, 411), new Pos(408, 82, 394)), JungleSkip.points(east));
    }

    @Test
    void guardiansInALineAlongZAreTakenFromThePlayersSide() {
        Pos north = new Pos(500, 100, 400), south = new Pos(500, 100, 407);
        // Looking east (+x): the right hand points south
        assertEquals(south, JungleSkip.right(north, south, 490, 403.5));
        // Looking west (-x): the right hand points north
        assertEquals(north, JungleSkip.right(north, south, 510, 403.5));
    }
}
