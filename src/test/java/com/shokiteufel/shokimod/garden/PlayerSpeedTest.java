package com.shokiteufel.shokimod.garden;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Tempo fuer das Farming HUD: gemittelt ueber eine halbe Sekunde, nur auf dem Boden, Teleports leeren */
class PlayerSpeedTest {

    @Test
    void withoutTwoPointsItIsZero() {
        PlayerSpeed speed = new PlayerSpeed();
        assertEquals(0.0, speed.blocksPerSecond());
        speed.sample(1.0, 1.0);
        assertEquals(0.0, speed.blocksPerSecond());
    }

    @Test
    void standingStillIsZero() {
        PlayerSpeed speed = new PlayerSpeed();
        for (int i = 0; i < 15; i++) speed.sample(5.0, -3.0);
        assertEquals(0.0, speed.blocksPerSecond(), 1e-9);
    }

    @Test
    void walkingIsTheDistancePerTickTimesTwenty() {
        PlayerSpeed speed = new PlayerSpeed();
        for (int i = 0; i < PlayerSpeed.TICKS + 1; i++) speed.sample(i * 0.28, 0.0);
        // 0,28 Bloecke je Tick = 5,6 Bloecke je Sekunde
        assertEquals(5.6, speed.blocksPerSecond(), 1e-6);
    }

    @Test
    void onlyTheLastHalfSecondCounts() {
        PlayerSpeed speed = new PlayerSpeed();
        // erst schnell (1 Block je Tick), dann langsam (0,1)
        double x = 0;
        for (int i = 0; i < 20; i++) speed.sample(x += 1.0, 0.0);
        for (int i = 0; i < 20; i++) speed.sample(x += 0.1, 0.0);
        assertEquals(2.0, speed.blocksPerSecond(), 1e-6);
    }

    @Test
    void diagonalWalkingUsesBothDirections() {
        PlayerSpeed speed = new PlayerSpeed();
        for (int i = 0; i < PlayerSpeed.TICKS + 1; i++) speed.sample(i * 0.3, i * 0.4);
        // 0,5 Bloecke je Tick (3-4-5) = 10 Bloecke je Sekunde
        assertEquals(10.0, speed.blocksPerSecond(), 1e-6);
    }

    @Test
    void aTeleportEmptiesTheMeasurementInsteadOfCountingAsSpeed() {
        PlayerSpeed speed = new PlayerSpeed();
        speed.sample(0.0, 0.0);
        speed.sample(0.28, 0.0);
        speed.sample(500.0, 500.0);
        assertEquals(0.0, speed.blocksPerSecond(), 1e-9, "nach dem Sprung gibt es nur noch einen Punkt");
        speed.sample(500.28, 500.0);
        assertEquals(5.6, speed.blocksPerSecond(), 1e-6);
    }

    @Test
    void clearForgets() {
        PlayerSpeed speed = new PlayerSpeed();
        speed.sample(0.0, 0.0);
        speed.sample(1.0, 0.0);
        speed.clear();
        assertEquals(0.0, speed.blocksPerSecond());
    }
}
