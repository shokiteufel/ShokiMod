package com.shokiteufel.shokimod.fishingprofit;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The numbers with a comment "calculator" are what the Fishing Profit calculator outside the game gives for the same input */
class CalcTest {

    private static final GameData DATA = GameData.get();

    /** A price that depends on nothing but the name, the same in both programs */
    static double price(String id) {
        double sum = 0;
        for (char c : id.toCharArray()) sum += c;
        return sum * sum / 10;
    }

    private static Calc calc(Calc.Settings s) {
        return new Calc(DATA, new Profile(), s, CalcTest::price, CalcTest::price);
    }

    private static Calc.Settings busy() {
        Calc.Settings s = new Calc.Settings();
        s.hooks = 1200;
        s.doubleHook = 30;
        s.magicFind = 100;
        s.tracking = 32.5;
        s.huntingFortune = 180;
        s.charm = 5;
        s.mfOnDyes = true;
        s.baitAccessory = "Bait Artifact";
        s.caster = 6;
        s.rig = new Calc.Rig("Rare Hook", "Shark Bait", Calc.DOLPHIN);
        s.spooky = s.shark = s.hotspot = true;
        s.drakePiper = s.sharkScale = true;
        s.spookySavant = s.sharkSonar = 5;
        s.buckets = 4;
        s.mates = 5;
        return s;
    }

    @Test
    void sameAsTheCalculator() {
        Map<String, Calc.SpotRow> rows = new HashMap<>();
        for (Calc.SpotRow row : calc(busy()).compare()) rows.put(row.worn().spot.name(), row);
        assertEquals(Calc.SPOTS.size(), rows.size());
        check(rows.get("Jerry's Workshop"), 1642561226.737, 1067329386.632, 0.012324, 19948330092.544, "Epic Hook/Epic Bait/Drone (Contraband)"); // calculator; loot share only above 1500 HP
        check(rows.get("Moonglade Marsh (water)"), 2599801102.540, 2563578372.314, 0.009272, 18771658229.557, "Rare Hook/Rare Bait/Drone (Contraband)"); // calculator; loot share only above 1500 HP
        check(rows.get("Hub"), 1245209976.537, 919882991.251, 0.008686, 3252791644.889, "Hotspot Hook/Hotspot Bait/Hermit Crab (Mythic)"); // calculator; loot share only above 1500 HP
        assertEquals(20793600, rows.get("Hub").worn().baitCost, 0.01); // calculator
    }

    @Test
    void theAmmoniteAddsDoubleHookInTheCrystalHollowsAndSeaCreatureChance() {
        Calc.Settings s = busy();
        s.seaCreatureChance = 60;
        Calc.Spot hollows = Calc.SPOTS.stream().filter(spot -> spot.name().startsWith("Crystal Hollows")).findFirst().orElseThrow();
        Calc.Spot hub = Calc.SPOTS.stream().filter(spot -> spot.name().equals("Hub")).findFirst().orElseThrow();
        Calc calc = calc(s);
        Calc.Rig dolphin = new Calc.Rig(Calc.NONE, Calc.NONE, Calc.DOLPHIN), ammonite = new Calc.Rig(Calc.NONE, Calc.NONE, Calc.AMMONITE);
        double inHub = calc.run(hub, ammonite).total() / calc.run(hub, dolphin).total();
        double inHollows = calc.run(hollows, ammonite).total() / calc.run(hollows, dolphin).total();
        assertTrue(inHub > 1);
        assertTrue(inHollows > inHub);
    }

    @Test
    void theWoodenBaitTurnsGoodCatchesIntoTheRareShardOfThePlace() {
        Calc.Settings s = busy();
        s.treasure = true;
        s.treasureChance = 20;
        Calc.Spot torrhus = Calc.SPOTS.stream().filter(spot -> spot.name().startsWith("Torrhus")).findFirst().orElseThrow();
        Calc.Spot hub = Calc.SPOTS.stream().filter(spot -> spot.name().equals("Hub")).findFirst().orElseThrow();
        Calc calc = calc(s);
        Calc.Rig without = new Calc.Rig("Treasure Hook", Calc.NONE, Calc.NONE), wooden = new Calc.Rig("Treasure Hook", "Wooden Bait", Calc.NONE);
        double stingray = calc.run(torrhus, without).items.get("SHARD_STINGRAY").own;
        assertTrue(calc.run(torrhus, wooden).items.get("SHARD_STINGRAY").own > 10 * stingray);
        // No rare shard in the Hub: nothing changes, and no bait is used up
        assertEquals(calc.run(hub, without).total(), calc.run(hub, wooden).total(), 1e-6);
    }

    @Test
    void huntingFortuneMultipliesTreasureShardsExceptOnGalatea() {
        Calc.Settings s = busy();
        s.treasure = true;
        s.treasureChance = 20;
        Calc.Rig rig = new Calc.Rig("Treasure Hook", Calc.NONE, Calc.NONE);
        Calc.Spot torrhus = Calc.SPOTS.stream().filter(spot -> spot.name().startsWith("Torrhus")).findFirst().orElseThrow();
        Calc.Spot galatea = Calc.SPOTS.stream().filter(spot -> spot.name().equals("Moonglade Marsh (water)")).findFirst().orElseThrow();
        Calc with = calc(s);
        double sepialot = with.run(torrhus, rig).items.get("SHARD_SEPIALOT").own;
        double verdant = with.run(galatea, rig).items.get("SHARD_VERDANT").own;
        double shiny = with.run(galatea, rig).items.get("SHARD_SHINYFISH").own;
        s.huntingFortune = 0;
        Calc without = calc(s);
        assertEquals(2.8, sepialot / without.run(torrhus, rig).items.get("SHARD_SEPIALOT").own, 1e-9);
        assertEquals(1, verdant / without.run(galatea, rig).items.get("SHARD_VERDANT").own, 1e-9);
        assertEquals(2.8, shiny / without.run(galatea, rig).items.get("SHARD_SHINYFISH").own, 1e-9);
    }

    private static void check(Calc.SpotRow row, double own, double shared, double dyes, double best, String gear) {
        assertEquals(own, row.worn().ownCoins, 0.01);
        assertEquals(shared, row.worn().sharedCoins, 0.01);
        assertEquals(dyes, row.worn().dyes(), 1e-6);
        assertEquals(best, row.best().total(), 0.01);
        Calc.Rig rig = row.best().rig;
        assertEquals(gear, rig.hook() + "/" + rig.bait() + "/" + rig.pet());
    }

    @Test
    void treasureHookCatchesOnlyItemsAndTreasure() {
        Calc.Settings s = busy();
        s.treasure = true;
        s.treasureChance = 4;
        s.bayouTreasure = 8.5;
        s.blessing = 6;
        Calc calc = calc(s);
        Calc.Spot hub = Calc.SPOTS.get(1), bayou = Calc.SPOTS.get(2);
        Calc.Rig rig = new Calc.Rig(Calc.TREASURE_HOOK, "Golden Bait", Calc.NONE);
        assertEquals(9, calc.treasureChance(hub, rig), 1e-9);
        assertEquals(17.5, calc.treasureChance(bayou, rig), 1e-9);
        Calc.Result result = calc.run(hub, rig);
        assertTrue(result.creatures.isEmpty());
        assertEquals(0, result.sharedCoins);
        // 1200 hooks: 108 treasures, the rest is one Raw Cod each
        assertEquals(1092, result.items.get("RAW_FISH").own, 1e-6);
        // 10 and 1 percent, 10 percent more through the attributes and 12 through Blessing
        double great = 0.122, outstanding = 0.0122;
        assertEquals(108 * ((1 - great - outstanding) * 1e-6 + great * 1e-5 + outstanding * 1e-4), result.dyes(), 1e-12);
        List<Calc.SpotRow> rows = calc.compare();
        assertEquals(Calc.SPOTS.size() + 2, rows.size(), "and the Junk Sinker and the Tomb Floodway");
        assertTrue(rows.stream().allMatch(row -> row.worn().total() != 0));
        for (Calc.SpotRow row : rows) assertTrue(row.best().total() >= row.worn().total() - 1, row.worn().spot.name());
    }

    @Test
    void theJunkSinkerTurnsTreasureIntoJunk() {
        Calc.Settings s = busy();
        s.treasure = true;
        s.treasureChance = 4;
        s.bayouTreasure = 6;
        s.blessing = 6;
        Calc.Result result = calc(s).run(Calc.JUNK, new Calc.Rig(Calc.TREASURE_HOOK, Calc.NONE, Calc.NONE));
        // 1200 hooks with 20 percent: 240 pieces of junk and 960 Lily Pads
        assertEquals(960, result.items.get("WATER_LILY").own, 1e-6);
        assertEquals(240 * 0.99 * 0.8658, result.items.get("RUSTY_COIN").own, 0.001);
        assertEquals(240 * 0.99 * 0.0122 * 25 / 30, result.items.get("OLD_LEATHER_BOOT").own, 0.001);
        assertEquals(0, result.items.keySet().stream().filter(id -> id.equals("ENCHANTED_WATER_LILY")).count());
        s.treasure = false;
        assertTrue(calc(s).compare().stream().noneMatch(row -> row.worn().spot.junk()));
    }

    @Test
    void flexbonesInTheTombFloodway() {
        Calc.Settings s = busy();
        s.treasureChance = 10;
        Calc.Result result = calc(s).run(Calc.TOMB, new Calc.Rig(Calc.TREASURE_HOOK, Calc.NONE, Calc.NONE));
        // 1200 hooks with 20 percent: 240 treasures, 25 percent of them Flexbones and a quarter more with the attribute
        assertEquals(240 * 0.98 * 0.3125 * (0.879 + 0.11 * 3 + 0.011 * 8), result.items.get("FLEXBONE").own, 0.001);
    }

    @Test
    void theTreasureDyeOfTheDroneIsNotListed() {
        Calc.Result result = calc(busy()).run(Calc.SPOTS.get(1), new Calc.Rig(Calc.NONE, Calc.NONE, Calc.DRONE));
        assertTrue(result.items.containsKey("DYE_TREASURE"));
        assertTrue(result.dyeRows().stream().noneMatch(row -> row.id.equals("DYE_TREASURE")));
    }

    @Test
    void chancesAddUp() {
        Calc calc = calc(busy());
        for (Calc.Spot spot : Calc.SPOTS) {
            for (String bait : Calc.BAITS) {
                double sum = calc.chances(spot, new Calc.Rig("Hotspot Hook", bait, "Bat (Mythic)")).values().stream().mapToDouble(p -> p).sum();
                assertEquals(1, sum, 1e-9, spot.name() + " with " + bait);
            }
        }
    }

    @Test
    void creaturesAndItemsTellTheSameStory() {
        Calc.Result result = calc(busy()).run(Calc.SPOTS.get(2), new Calc.Rig(Calc.NONE, Calc.NONE, Calc.NONE));
        double byCreature = result.creatures.values().stream().mapToDouble(row -> row.coins).sum();
        // Chum drops near the bucket and belongs to no single creature
        assertEquals(result.ownCoins + result.sharedCoins - result.items.get("CHUM").own * price("CHUM"), byCreature, 1);
    }

    @Test
    void pricesOfOnesOwnWin() {
        PriceList.Market market = new PriceList.Market() {
            @Override
            public double sellOrder(String id) {
                return id.equals("CHUM") ? 200 : -1;
            }

            @Override
            public double instantSell(String id) {
                return id.equals("CHUM") ? 100 : -1;
            }

            @Override
            public double lowestBin(String id) {
                return id.startsWith("DYE_") ? 1000 : -1;
            }
        };
        assertEquals(198, new PriceList(DATA, market, PriceList.SELL_ORDER, 1, Map.of()).value("CHUM"), 1e-9);
        assertEquals(99, new PriceList(DATA, market, PriceList.INSTANT, 1, Map.of()).value("CHUM"), 1e-9);
        assertEquals(200, new PriceList(DATA, market, PriceList.INSTANT, 1, Map.of()).cost("CHUM"), 1e-9);
        PriceList own = new PriceList(DATA, market, PriceList.SELL_ORDER, 1, Map.of("CHUM", 5.0));
        assertEquals(5, own.value("CHUM"), 1e-9);
        assertEquals(1, own.value("COINS"), 1e-9);
        String dye = PriceList.names(DATA).keySet().stream().filter(id -> id.startsWith("DYE_")).findFirst().orElseThrow();
        assertEquals("BIN", own.marketOf(dye).source());
        assertTrue(new PriceList(DATA, market, PriceList.NPC, 1, Map.of()).value(dye) < 990);
    }

    @Test
    void inputs() {
        Inputs inputs = new Inputs(new HashMap<>());
        assertEquals(Inputs.Origin.STANDARD, inputs.origin(Input.HOOKS));
        inputs.read(Map.of(Input.HOOKS, "900"));
        assertEquals(900, inputs.number(Input.HOOKS));
        assertTrue(inputs.set(Input.HOOKS, "1.2k"));
        assertEquals(Inputs.Origin.OWN, inputs.origin(Input.HOOKS));
        assertEquals(1200, inputs.settings().hooks);
        assertEquals(false, inputs.set(Input.HOOKS, "many"));
        assertEquals(false, inputs.set(Input.BAIT, "Bread"));
        inputs.clear(Input.HOOKS);
        assertEquals(900, inputs.number(Input.HOOKS));
        assertEquals("1200", Inputs.plain(1200));
        assertEquals("12.5", Inputs.plain(12.50));
    }

    @Test
    void theSaltsAddCharmWhereTheyWork() {
        Calc.Settings s = new Calc.Settings();
        s.charm = 3.6;
        Calc.Spot marsh = Calc.SPOTS.stream().filter(spot -> spot.name().equals("Torrhus Canyon")).findFirst().orElseThrow();
        Calc.Spot isle = Calc.SPOTS.stream().filter(spot -> spot.name().equals("Crimson Isle (lava)")).findFirst().orElseThrow();
        s.oceandy = true;
        s.brineTonic = true;
        assertEquals(7.73, Calc.charm(s, marsh), 1e-9);
        assertEquals(4.98, Calc.charm(s, isle), 1e-9);
    }

    @Test
    void shardsMissingToLevelTen() {
        Profile profile = new Profile();
        String[] cinderbat = Profile.SHARDS.stream().filter(shard -> shard[1].equals("Cinderbat")).findFirst().orElseThrow();
        assertEquals(0, profile.shardsMissing(cinderbat));
        profile.attributes.put("magic find", 9);
        assertEquals(5, profile.shardsMissing(cinderbat));
        profile.attributes.put("magic find", 10);
        assertEquals(0, profile.shardsMissing(cinderbat));
    }
}
