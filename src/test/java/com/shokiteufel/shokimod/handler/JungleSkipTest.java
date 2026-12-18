package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.JungleSkip.Pos;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Mining > Reminder > Jungle Skip: the right guardian and the three points counted from it */
class JungleSkipTest {

    @Test
    void offFromTheStart() {
        assertFalse(new ModConfig().mining.reminder.jungleSkip);
    }

    @Test
    void thePointsAreTheOffsetsOfThePicture() {
        List<Pos> points = JungleSkip.points(new Pos(500, 100, 400));
        assertEquals(List.of(new Pos(504, 110, 465), new Pos(529, 68, 465), new Pos(529, 68, 448)), points);
        assertEquals("1: 504 110 465", JungleSkip.line(1, points.get(0)));
        assertEquals("Jungle Skip 2 (73m)", JungleSkip.label(2, 72.6));
    }

    @Test
    void theRightGuardianHasTheSmallerX() {
        Pos west = new Pos(500, 100, 400), east = new Pos(507, 100, 400);
        // Wherever the player stands, also behind the gate
        assertEquals(west, JungleSkip.right(west, east, 503, 390));
        assertEquals(west, JungleSkip.right(east, west, 503, 420));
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
