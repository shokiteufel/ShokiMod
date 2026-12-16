package com.shokiteufel.shokimod.fishingprofit;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which Beacon effect brings most */
class BeaconTest {

    private static final GameData DATA = GameData.get();
    private static final String SCC = "Sea Creature Chance", MF = "Magic Find", TRACKING = "Tracking";

    private static Calc.Settings settings(String beacon, double chance) {
        Calc.Settings s = new Calc.Settings();
        s.beacon = beacon;
        s.seaCreatureChance = chance;
        s.mfOnDyes = true;
        return s;
    }

    private static Calc calc(Calc.Settings s) {
        return new Calc(DATA, new Profile(), s, CalcTest::price, CalcTest::price);
    }

    private static double kills(Calc.Result result) {
        return result.creatures.values().stream().mapToDouble(row -> row.own).sum();
    }

    @Test
    void anotherEffectTakesTheOldOneOut() {
        Calc calc = calc(settings(SCC, 130));
        Calc.Spot hub = Calc.SPOTS.get(1);
        Calc.Rig rig = new Calc.Rig(Calc.NONE, Calc.NONE, Calc.NONE);
        GameData.Creature squid = DATA.creature("Squid");
        assertEquals(3, calc.magicFind(squid, hub, rig.withBeacon(MF)) - calc.magicFind(squid, hub, rig), 1e-9);
        assertEquals(3, calc.tracking(squid, hub, rig.withBeacon(TRACKING)) - calc.tracking(squid, hub, rig), 1e-9);
        Calc magic = calc(settings(MF, 130));
        assertEquals(-3, magic.magicFind(squid, hub, rig.withBeacon(TRACKING)) - magic.magicFind(squid, hub, rig), 1e-9);
        // Above 100 percent the points are not missed
        assertEquals(kills(calc.run(hub, rig)), kills(calc.run(hub, rig.withBeacon(MF))), 1e-6);
        Calc tight = calc(settings(SCC, 100));
        assertEquals(0.94 * kills(tight.run(hub, rig)), kills(tight.run(hub, rig.withBeacon(MF))), 1e-6);
        Calc below = calc(settings(MF, 80));
        assertEquals(86 / 80.0 * kills(below.run(hub, rig)), kills(below.run(hub, rig.withBeacon(SCC))), 1e-6);
    }

    @Test
    void theBestGearNamesTheBeacon() {
        for (Calc.SpotRow row : calc(settings(SCC, 130)).compare()) {
            assertEquals(List.of(SCC, MF, TRACKING), List.copyOf(row.beacons().keySet()));
            assertEquals(row.worn().total(), row.beacons().get(SCC).total(), 1e-6);
            assertTrue(row.missing().stream().anyMatch(step -> step.part().equals("Beacon") && step.from().equals(SCC)), row.worn().spot.name());
            assertEquals(row.best().rig, row.missing().get(row.missing().size() - 1).after().rig);
        }
        // Nobody knows what is on: nothing is suggested
        for (Calc.SpotRow row : calc(settings("", 130)).compare()) {
            assertTrue(row.beacons().isEmpty());
            assertSame("", row.best().rig.beacon());
        }
    }

    @Test
    void whichEffectIsOn() {
        Inputs inputs = new Inputs(new HashMap<>());
        assertEquals("", inputs.settings().beacon);
        inputs.read(Map.of(Input.BEACON_SCC, "0", Input.BEACON_MF, "2.5", Input.BEACON_TRACKING, "0", Input.SEA_CREATURE_CHANCE, "90"));
        assertEquals(MF, inputs.settings().beacon);
        assertEquals(5, inputs.settings().beaconLevel);
        assertEquals(90, inputs.settings().seaCreatureChance, 1e-9);
        inputs.set(Input.BEACON, SCC);
        assertEquals(SCC, inputs.settings().beacon);
        assertEquals(96, inputs.settings().seaCreatureChance, 1e-9);
        inputs.set(Input.BEACON, "None");
        assertEquals(Calc.NONE, inputs.settings().beacon);
        inputs.clear(Input.BEACON);
        inputs.read(Map.of(Input.BEACON_SCC, "0", Input.BEACON_MF, "0", Input.BEACON_TRACKING, "0"));
        assertEquals(Calc.NONE, inputs.settings().beacon);
    }
}
