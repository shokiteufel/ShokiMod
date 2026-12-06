package com.shokiteufel.shokimod.garden;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Yaw und Pitch fuer das Farming HUD: der Yaw wie bei SkyHanni auf -180 bis 180, feste Nachkommastellen */
class FarmingAnglesTest {

    @Test
    void theYawIsBroughtBackToMinus180Until180LikeSkyHanni() {
        assertEquals(0f, FarmingAngles.wrapYaw(0f), 1e-4f);
        assertEquals(90f, FarmingAngles.wrapYaw(90f), 1e-4f);
        assertEquals(-90f, FarmingAngles.wrapYaw(-90f), 1e-4f);
        assertEquals(-90f, FarmingAngles.wrapYaw(270f), 1e-4f);
        assertEquals(-179f, FarmingAngles.wrapYaw(181f), 1e-4f);
        assertEquals(0f, FarmingAngles.wrapYaw(360f), 1e-4f);
        assertEquals(5f, FarmingAngles.wrapYaw(725f), 1e-4f);
        assertEquals(90f, FarmingAngles.wrapYaw(-270f), 1e-4f);
    }

    @Test
    void exactly180StaysPlus180AndMinus180BecomesPlus180() {
        // anders als Mth.wrapDegrees, das 180 zu -180 macht: SkyHanni rechnet so
        assertEquals(180f, FarmingAngles.wrapYaw(180f), 1e-4f);
        assertEquals(180f, FarmingAngles.wrapYaw(-180f), 1e-4f);
        assertEquals(180f, FarmingAngles.wrapYaw(540f), 1e-4f);
    }

    @Test
    void anAngleHasAFixedNumberOfDecimals() {
        assertEquals("-45.00", FarmingAngles.format(-45.0f, 2));
        assertEquals("2.5", FarmingAngles.format(2.5f, 1));
        assertEquals("2.5000", FarmingAngles.format(2.5f, 4));
        assertEquals("90", FarmingAngles.format(90.0f, 0));
    }

    @Test
    void neverMinusZero() {
        assertEquals("0.00", FarmingAngles.format(-0.001f, 2));
        assertEquals("0", FarmingAngles.format(-0.4f, 0));
        assertEquals("0.00", FarmingAngles.format(-0.0f, 2));
        assertEquals("-0.01", FarmingAngles.format(-0.01f, 2), "ein echter kleiner Wert behaelt sein Vorzeichen");
    }

    @Test
    void theDecimalsAreHeldBetweenZeroAndSix() {
        assertEquals("1.500000", FarmingAngles.format(1.5f, 99));
        assertEquals("1", FarmingAngles.format(1.25f, -3));
    }

    @Test
    void anUnreadableAngleIsADash() {
        assertEquals("-", FarmingAngles.format(Float.NaN, 2));
        assertEquals("-", FarmingAngles.format(Float.POSITIVE_INFINITY, 2));
    }
}
