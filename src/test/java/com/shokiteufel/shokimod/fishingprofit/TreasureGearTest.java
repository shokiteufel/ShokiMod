package com.shokiteufel.shokimod.fishingprofit;

import com.shokiteufel.shokimod.scanner.CalcExport;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.shokiteufel.shokimod.fishingprofit.ProfileTest.menu;
import static com.shokiteufel.shokimod.fishingprofit.ProfileTest.slot;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Treasure Chance and better catches from the worn gear. The numbers of the Bayou are the ones the game showed on 16.12.2026 */
class TreasureGearTest {

    private static final GameData DATA = GameData.get();
    private static final String BAYOU = "Backwater Bayou", CRAB = "Hermit Crab (Mythic)";

    private static CalcExport.Entry bonus(String name, String category, String value) {
        return slot(10, name, category, "", "Value: +" + value);
    }

    private static CalcExport.Export recording() {
        CalcExport.Export export = new CalcExport.Export();
        menu(export, "Stats & Equipment", BAYOU,
                slot(2, "Lucky Rod of the Sea", "Treasure Chance: +16.1% (+0.6%)", "", "Blessing V, Luck of the Sea VII", "", "࿉ Junk Sinker", "Grants +10 Treasure Chance while", "", "a MYTHIC FISHING ROD a"),
                slot(11, "Festive Abyssal Helmet", "Fishing Speed: +15", "", "a MYTHIC HELMET a"),
                slot(47, "[Lvl 100] Hermit Crab", "Fishing Pet", "", "Treasure Chance: +1.1%", "", "Held Item: Snake Eyes", "", "MYTHIC PET"));
        menu(export, "Your Stats Breakdown", BAYOU, slot(14, "Treasure Chance 37.9", "Flat: +31.6", "Additive: +20%", "Stat Cap: 100 Treasure Chance"), slot(15, "Magic Find 100"));
        menu(export, "Treasure Chance ➜ Flat Bonuses", BAYOU,
                slot(10, "Lucky Rod of the Sea", "Held Item", "", "Value: +16.1", "", "+10 Junk Sinker", "+3.5 Luck of the Sea VII", "+2 Base Value", "+0.6 Lucky"),
                bonus("Junk Artifact", "Item Ability (Passive)", "7.5"), bonus("Abyssal Armor", "Armor (Passive)", "2.5"), bonus("Hermit Crab Pet", "Pet Stats", "1.1"),
                bonus("Treasure Fisher", "Attribute", "1"), bonus("Bayou Treasure", "Attribute", "1"), bonus("Pearl of the Swamp", "Uncategorized", "1"),
                bonus("Century Cake", "Uncategorized", "1"), bonus("Crab Rave", "Pet Perk", "0.2"), bonus("Seal Ring", "Accessory Bag", "0.2"));
        menu(export, "Accessory Bag", BAYOU, slot(1, "Junk Artifact", "a EPIC ACCESSORY a"), slot(2, "Seal Ring", "a EPIC ACCESSORY a"));
        return export;
    }

    private static Calc.Settings settings(Profile p) {
        Inputs inputs = new Inputs(new HashMap<>(Map.of("TREASURE", "true", "BAIT", "Blessed Bait", "PET", CRAB, "HOOKS", "1000")));
        inputs.read(Inputs.readings(p, Inputs.Live.UNKNOWN));
        return inputs.settings();
    }

    private static Calc calc(Profile p) {
        return new Calc(DATA, p, settings(p), CalcTest::price, id -> 0);
    }

    @Test
    void sameTreasureChanceAsInTheGame() {
        Profile p = Profile.of(recording(), DATA);
        assertTrue(p.bonusesFresh("Treasure Chance"));
        Calc.Settings s = settings(p);
        assertEquals(12.9, s.treasureChance, 1e-9);
        assertEquals(8.5, s.bayouTreasure, 1e-9);
        assertEquals(20, s.treasurePercent, 1e-9);
        Calc.Result junk = calc(p).run(Calc.JUNK, new Calc.Rig(Calc.TREASURE_HOOK, "Blessed Bait", CRAB));
        assertEquals(37.92, junk.treasureChance, 1e-9);
        // Attribute 10, Blessing V 10, Blessed Bait 50, Hermit Crab 10, and Lucky 7 for outstanding: the logs say 17.8 and 1.8
        assertEquals(0.18, junk.great, 1e-9);
        assertEquals(0.0187, junk.outstanding, 1e-9);
    }

    @Test
    void theSumIsEnoughWithoutTheList() {
        CalcExport.Export export = recording();
        export.screens.remove("Treasure Chance ➜ Flat Bonuses");
        Profile p = Profile.of(export, DATA);
        // Only Crab Rave and the armor under water cannot be told apart then
        assertEquals(13.1, settings(p).treasureChance, 1e-9);
        assertEquals(20, settings(p).treasurePercent, 1e-9);
    }

    @Test
    void aListReadWithAnotherRodDoesNotCount() {
        CalcExport.Export export = recording();
        for (CalcExport.Screen screen : export.screens.values()) screen.held = "Lucky Rod of the Sea";
        assertTrue(Profile.of(export, DATA).bonusesFresh("Treasure Chance"));
        export.screens.get("Treasure Chance ➜ Flat Bonuses").held = "Stiff Giant Fishing Rod";
        assertFalse(Profile.of(export, DATA).bonusesFresh("Treasure Chance"));
    }

    @Test
    void bobbersWithoutAReading() {
        Inputs inputs = new Inputs(new HashMap<>(Map.of("BOBBIN_LEVEL", "V")));
        assertEquals(4, inputs.settings().treasurePercent, 1e-9);
        inputs.set(Input.MATES, "4");
        assertEquals(20, inputs.settings().treasurePercent, 1e-9);
        inputs.set(Input.TREASURE_PERCENT, "8");
        assertEquals(8, inputs.settings().treasurePercent, 1e-9);
    }

    @Test
    void underWaterOnlyWithoutLava() {
        Calc calc = calc(Profile.of(recording(), DATA));
        Calc.Rig rig = new Calc.Rig(Calc.TREASURE_HOOK, Calc.NONE, Calc.NONE);
        Calc.Spot hub = Calc.SPOTS.get(1), lava = Calc.SPOTS.stream().filter(Calc.Spot::lava).findFirst().orElseThrow();
        assertEquals(12.9 * 1.2, calc.treasureChance(hub, rig), 1e-9);
        assertEquals(10.4 * 1.2, calc.treasureChance(lava, rig), 1e-9);
    }

    @Test
    void theWeatherOfTheBayou() {
        Profile p = Profile.of(recording(), DATA);
        Calc.Settings s = settings(p);
        s.bayouWeather = "Acid Rain";
        Calc.Rig rig = new Calc.Rig(Calc.TREASURE_HOOK, Calc.NONE, Calc.NONE);
        Calc.Result dry = calc(p).run(Calc.JUNK, rig), rain = new Calc(DATA, p, s, CalcTest::price, id -> 0).run(Calc.JUNK, rig);
        assertEquals(dry.treasureChance + 2.5 * 1.2, rain.treasureChance, 1e-9);
        assertEquals(dry.items.get("RUSTY_COIN").own / dry.treasureChance * rain.treasureChance * 1.2, rain.items.get("RUSTY_COIN").own, 1e-6);
        assertEquals(1000 * (1 - rain.treasureChance / 100), rain.items.get("WATER_LILY").own, 1e-6, "the second piece takes no catch");
    }

    @Test
    void onlyWhatIsReallyMissingIsSuggested() {
        Profile p = Profile.of(recording(), DATA);
        List<String> parts = TreasureGear.upgrades(p, 5).stream().map(TreasureGear.Upgrade::to).toList();
        assertEquals(List.of("Trashy", "Treacherous", "Blessing VI", "Stereo Pants, rest Backwater", "Backwater set"), parts);
        assertTrue(TreasureGear.upgrades(new Profile(), 0).isEmpty());
        for (Calc.SpotRow row : calc(p).compare()) {
            assertTrue(row.best().total() >= row.worn().total() - 1, row.worn().spot.name());
            assertTrue(row.best().rig.changes().stream().filter(c -> c.part().equals(TreasureGear.REFORGE)).count() <= 1);
            assertTrue(row.best().rig.changes().stream().allMatch(c -> c.worksAt(row.best().spot)));
            if (!row.missing().isEmpty()) assertEquals(row.best().rig, row.missing().get(row.missing().size() - 1).after().rig, "all changes together are the best gear");
        }
    }
}
