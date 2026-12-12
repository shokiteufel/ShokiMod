package com.shokiteufel.shokimod.garden;

import com.shokiteufel.shokimod.garden.FarmingHudLines.Line;
import com.shokiteufel.shokimod.garden.FarmingHudLines.Show;
import com.shokiteufel.shokimod.garden.FarmingHudLines.Values;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The lines of the Farming HUD: order, only what is on, number format */
class FarmingHudLinesTest {

    private static final Values VALUES = new Values(-45.0f, 2.5f, 11.34, 1234L, 5.64);

    @Test
    void theDefaultLinesAreYawPitchAndBps() {
        List<Line> lines = FarmingHudLines.lines(new Show(true, true, true, false, false, 2), VALUES);
        assertEquals(List.of(new Line("Yaw", "-45.00"), new Line("Pitch", "2.50"), new Line("BPS", "11.3")), lines);
    }

    @Test
    void everythingOnKeepsTheOrderYawPitchBpsBlocksSpeed() {
        List<Line> lines = FarmingHudLines.lines(new Show(true, true, true, true, true, 1), VALUES);
        assertEquals(List.of("Yaw", "Pitch", "BPS", "Blocks", "Speed"), lines.stream().map(Line::label).toList());
        assertEquals("1,234", lines.get(3).value(), "thousands separators as in SkyHanni");
        assertEquals("5.6", lines.get(4).value());
        assertEquals("-45.0", lines.get(0).value());
    }

    @Test
    void onlyTheSwitchedOnLinesAppear() {
        assertEquals(List.of(new Line("BPS", "11.3")), FarmingHudLines.lines(new Show(false, false, true, false, false, 2), VALUES));
        assertEquals(List.of(new Line("Speed", "5.6")), FarmingHudLines.lines(new Show(false, false, false, false, true, 2), VALUES));
        assertTrue(FarmingHudLines.lines(new Show(false, false, false, false, false, 2), VALUES).isEmpty());
    }

    @Test
    void theDecimalsOnlyTouchTheAngles() {
        List<Line> lines = FarmingHudLines.lines(new Show(true, true, true, false, false, 4), VALUES);
        assertEquals("-45.0000", lines.get(0).value());
        assertEquals("2.5000", lines.get(1).value());
        assertEquals("11.3", lines.get(2).value(), "BPS stays at one decimal place");
    }

    @Test
    void anUnreadableOrNegativeRateIsZero() {
        Show show = new Show(false, false, true, false, true, 2);
        assertEquals("0.0", FarmingHudLines.lines(show, new Values(0f, 0f, Double.NaN, 0L, -3.0)).get(0).value());
        assertEquals("0.0", FarmingHudLines.lines(show, new Values(0f, 0f, -1.0, 0L, -3.0)).get(0).value());
        assertEquals("0.0", FarmingHudLines.lines(show, new Values(0f, 0f, 0.0, 0L, -3.0)).get(1).value());
    }

    @Test
    void aNegativeBlockCountShowsZero() {
        List<Line> lines = FarmingHudLines.lines(new Show(false, false, false, true, false, 2), new Values(0f, 0f, 0.0, -5L, 0.0));
        assertEquals("0", lines.get(0).value());
    }
}
