package com.shokiteufel.shokimod.fishingprofit;

import com.shokiteufel.shokimod.scanner.CalcExport;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.shokiteufel.shokimod.fishingprofit.ProfileTest.menu;
import static com.shokiteufel.shokimod.fishingprofit.ProfileTest.slot;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/** What a stat is made of, the event perks and the Starborn Temple. Names and values as they were seen in game, the layout of the slots put together from what SBO reads there */
class BonusesTest {

    private static int level(Profile p, String name) {
        return new Sources(new Sources.Build(), p).read(Sources.all().stream().filter(s -> s.name.equals(name)).findFirst().orElseThrow());
    }

    private static Profile read(CalcExport.Export export) {
        return Profile.of(export, GameData.get());
    }

    private static CalcExport.Entry bonus(String name, String category, String value) {
        return slot(10, name, category, "", "Value: +" + value + "✯");
    }

    @Test
    void theListOfBonusesSaysWhatThePlayerHas() {
        CalcExport.Export export = new CalcExport.Export();
        menu(export, "Tracking ➜ Flat Bonuses", "Torrhus Canyon", bonus("Brain Food", "Consumable", "5"), bonus("Beastslayer's Codex", "Accessory Bag", "2"),
                slot(49, "Close"));
        menu(export, "(1/2) Magic Find ➜ Flat Bonuses", "Torrhus Canyon", bonus("Magic Find", "Attribute", "5"), bonus("Magic Find", "Community Shop", "4"),
                bonus("Pulse Heirloom", "Accessory Bag", "2"), bonus("Pet Score Bonus", "Innate", "13"));
        Profile p = read(export);
        assertEquals(new Profile.Bonus("Brain Food", "Consumable", 5), p.bonuses("Tracking").get(0));
        assertEquals(2, p.bonuses("Tracking").size(), "a button is no bonus");
        assertEquals(5, level(p, "Brain Food"));
        assertEquals(2, level(p, "Beastslayer's Codex (Mythic)"));
        assertEquals(0, level(p, "Enderman Slayer 9"), "the list is complete and does not name it");
        assertEquals(4, level(p, "Community Shop"));
        assertEquals(4, level(p, "Pulse Heirloom"));
        assertEquals(13, level(p, "Pet Score"));
        assertEquals(-1, level(p, "Divine Gift"), "the second page is missing");
        assertEquals(-1, level(p, "Extremely Real Shuriken"));
    }

    @Test
    void groupedBonusesAreTakenApart() {
        CalcExport.Export export = new CalcExport.Export();
        menu(export, "Tracking ➜ Flat Bonuses", "", slot(10, "Consumable", "", "+4✯ Brain Food", "", "Value: +4✯"));
        assertEquals(List.of(new Profile.Bonus("Brain Food", "", 4)), read(export).bonuses("Tracking"));
        assertEquals(4, level(read(export), "Brain Food"));
    }

    @Test
    void eventPerks() {
        CalcExport.Export export = new CalcExport.Export();
        menu(export, "Tasks ➜ Event", "", slot(12, "Carnival", "✔ Elusive Hunter (2/2)", "✖ Diana's Favor (1/3)"),
                slot(13, "Fishing", "✔ Shark Sonar (5/5)", "✖ Spooky Savant (3/5)", "✖ Denture Collector (0/3)", "✔ Effervescent Bouillon", "✖ Bone Broth"));
        Profile p = read(export);
        Map<Input, String> inputs = Inputs.readings(p, Inputs.Live.UNKNOWN);
        assertEquals("2", inputs.get(Input.ELUSIVE_HUNTER));
        assertEquals("5", inputs.get(Input.SHARK_SONAR));
        assertEquals("3", inputs.get(Input.SPOOKY_SAVANT));
        assertFalse(inputs.containsKey(Input.SHARK_AFFINITY));
        assertEquals(2, level(p, "Elusive Hunter"));
        assertEquals(0, level(p, "Denture Collector"));
        assertEquals(1, level(p, "Effervescent Bouillon"));
        assertEquals(0, level(p, "Bone Broth"));
        assertEquals(-1, level(p, "Smelly Jelly"));
    }

    @Test
    void theCarnivalPerkCountsOnElusiveCreaturesOnly() {
        GameData data = GameData.get();
        Calc.Settings with = new Calc.Settings();
        with.elusiveHunter = 2;
        Calc old = new Calc(data, new Profile(), new Calc.Settings(), id -> 0, id -> 0), now = new Calc(data, new Profile(), with, id -> 0, id -> 0);
        GameData.Creature elusive = data.creatures.stream().filter(c -> c.is("Elusive")).findFirst().orElseThrow();
        GameData.Creature other = data.creatures.stream().filter(c -> !c.is("Elusive")).findFirst().orElseThrow();
        Calc.Spot spot = Calc.SPOTS.get(0);
        assertEquals(5, now.tracking(elusive, spot, with.rig) - old.tracking(elusive, spot, with.rig), 1e-9);
        assertEquals(0, now.tracking(other, spot, with.rig) - old.tracking(other, spot, with.rig), 1e-9);
    }

    @Test
    void theTempleStandsInTheTabList() {
        Temple temple = Temple.read(List.of("Stats:", " Hunting Fortune: 181", "Starborn Temple:", " Benefactor Bonus: 66d 15h 10m 21s", " Hunting Fortune: 3.96", "Skills:"), 1000);
        assertEquals(3.96, temple.fortune());
        assertEquals(1000 + ((66L * 24 + 15) * 3600 + 10 * 60 + 21) * 1000, temple.until());
        assertNull(Temple.read(List.of("Starborn Temple:", "Stats:", " Hunting Fortune: 181"), 1000));
        assertNull(Temple.read(List.of("Stats:", " Hunting Fortune: 181"), 1000));

        Profile p = new Profile();
        assertEquals(-1, level(p, Sources.TEMPLE));
        p.temple = 3.96;
        double before = new Sources(new Sources.Build(), new Profile()).sum(null).menu[Stat.HF];
        assertEquals(3.96, new Sources(new Sources.Build(), p).sum(null).menu[Stat.HF] - before, 1e-9);
    }

    @Test
    void drakePiperStandsInTheIceEssenceShop() {
        CalcExport.Export export = new CalcExport.Export();
        menu(export, "Essence Shop ➜ Ice Essence Shop", "", slot(24, "Drake Piper", "1 Tasks", "", " ✔ Drake Piper 1", "", "Total Progress: 100%"));
        assertEquals("true", Inputs.readings(read(export), Inputs.Live.UNKNOWN).get(Input.DRAKE_PIPER));
        menu(export, "Essence Shop ➜ Ice Essence Shop", "", slot(24, "Drake Piper", "1 Tasks", "", " ✖ Drake Piper 1"));
        assertEquals("false", Inputs.readings(read(export), Inputs.Live.UNKNOWN).get(Input.DRAKE_PIPER));
    }

    @Test
    void thePartyBringsBobbersAndBuckets() {
        Inputs inputs = new Inputs(new java.util.HashMap<>());
        inputs.set(Input.BOBBIN_LEVEL, "V");
        assertEquals(4, inputs.settings().bobbin, "one bobber, four pieces");
        assertEquals(0, inputs.settings().buckets);
        inputs.set(Input.CHUMCAP, "true");
        inputs.set(Input.MATES, "2");
        assertEquals(12, inputs.settings().bobbin);
        assertEquals(3, inputs.settings().buckets);
        inputs.set(Input.MATES, "5");
        inputs.set(Input.BOBBIN_LEVEL, "III");
        assertEquals(12, inputs.settings().bobbin, 1e-9);
        assertEquals(4, inputs.settings().buckets);
        Sources.Build build = new Sources.Build();
        build.take(inputs);
        assertEquals(16, new Sources(build, new Profile()).sum(null).parts.stream().filter(part -> part.name().equals(Sources.CHUMCAP)).findFirst().orElseThrow().value());
    }

    @Test
    void anotherBeaconReplacesTheOneInTheStats() {
        CalcExport.Export export = ProfileTest.fisher();
        menu(export, "Magic Find ➜ Flat Bonuses", "", bonus("Beacon", "Uncategorized", "3"));
        menu(export, "Tracking ➜ Flat Bonuses", "", bonus("Brain Food", "Consumable", "5"));
        Profile p = read(export);
        assertEquals(6, level(p, "Beacon (MF)"));
        assertEquals(0, level(p, "Beacon (Tracking)"));
        assertEquals(-1, level(p, "Beacon (SCC)"));
        Inputs inputs = new Inputs(new java.util.HashMap<>());
        inputs.read(Inputs.readings(p, Inputs.Live.UNKNOWN));
        double mf = inputs.settings().magicFind, tracking = inputs.settings().tracking;
        inputs.set(Input.BEACON, "Magic Find");
        assertEquals(mf, inputs.settings().magicFind, 1e-9, "it was already in");
        inputs.set(Input.BEACON, "Tracking");
        assertEquals(mf - 3, inputs.settings().magicFind, 1e-9);
        assertEquals(tracking + 3, inputs.settings().tracking, 1e-9);
        inputs.set(Input.BEACON_LEVEL, "IV");
        assertEquals(tracking + 2, inputs.settings().tracking, 1e-9);
    }

    @Test
    void sharkPerksCountOnSharks() {
        GameData data = GameData.get();
        CalcExport.Export export = new CalcExport.Export();
        Calc.Spot spot = Calc.SPOTS.get(0);
        Calc.Settings s = new Calc.Settings();
        s.shark = true;
        Calc before = new Calc(data, read(export), s, id -> 1, id -> 0);
        double fins = before.run(spot, s.rig).items.get("SHARK_FIN").amount();
        double sharks = before.run(spot, s.rig).creatures.values().stream().filter(r -> r.creature.pool.equals("Shark")).mapToDouble(r -> r.own).sum();
        s.sharkAffinity = 2;
        assertEquals(fins + sharks, before.run(spot, s.rig).items.get("SHARK_FIN").amount(), 1e-6);

        menu(export, "Tasks ➜ Event", "", slot(13, "Fishing", "✔ Denture Collector (3/3)", "✔ Waterlice Liquor"));
        Calc after = new Calc(data, read(export), s, id -> 1, id -> 0);
        GameData.Creature shark = data.creature("Tiger Shark");
        assertEquals(shark.is("Aquatic") ? 4 : 3, after.magicFind(shark, spot, s.rig) - before.magicFind(shark, spot, s.rig), 1e-9);
    }

    @Test
    void skillTrees() {
        CalcExport.Export export = new CalcExport.Export();
        menu(export, "Heart of the Mountain", "", slot(10, "Subterranean Fisher", "Level 20/40", "", "Grants +15☂ Fishing Speed", "and +3α Sea Creature Chance", "while on Mining Islands.", "", "ENABLED"));
        menu(export, "Heart of the Forest", "", slot(10, "Hunter's Luck", "Level 50", "", "Grants +50 Hunting Fortune.", "", "ENABLED"),
                slot(11, "Some Name", "Level 7/40", "", "Grants +8.5 Fishing Speed and", "+1.7 Sea Creature Chance while", "on Foraging Islands.", "", "DISABLED"));
        Profile p = read(export);
        assertEquals(20, level(p, "Subterranean Fisher"));
        assertEquals(50, level(p, "Hunter's Luck"));
        assertEquals(0, level(p, Sources.FOREST_FISHER), "switched off");
        assertEquals(-1, level(new Profile(), Sources.FOREST_FISHER));
        Sources.Build build = new Sources.Build();
        build.place = "Crystal Hollows";
        Sources.Total total = new Sources(build, p).sum(null);
        assertEquals(15, total.parts.stream().filter(x -> x.name().equals("Subterranean Fisher") && x.stat() == Stat.FS).findFirst().orElseThrow().value());
    }

    @Test
    void perksScrolledOutOfViewStay() {
        CalcExport.Screen before = new CalcExport.Screen(), seen = new CalcExport.Screen();
        before.slots.addAll(List.of(slot(1, "A", "Level 1"), slot(2, "B", "Level 1")));
        seen.slots.addAll(List.of(slot(1, "B", "Level 2"), slot(2, "C", "Level 1")));
        com.shokiteufel.shokimod.scanner.CalcExportTreeAccess.keep(before, seen);
        assertEquals(List.of("B", "C", "A"), seen.slots.stream().map(e -> e.name).toList());
        assertEquals(List.of("Level 2"), seen.slots.get(0).lore);
    }

    @Test
    void mayors() {
        Profile p = new Profile();
        assertEquals(-1, level(p, "Aatrox: Pathfinder"));
        p.mayorPerks = java.util.Set.of("fishing festival", "double trouble", "mythological ritual");
        assertEquals(1, level(p, "Marina: Double Trouble"));
        assertEquals(0, level(p, "Marina: Luck of the Sea 2.0"));
        assertEquals(0, level(p, "Mayor Diana"), "she is minister, but without that perk");
        p.mayorPerks = java.util.Set.of("perkpocalypse");
        assertEquals(-1, level(p, "Mayor Diana"));
    }

    @Test
    void accessoriesOfTheBag() {
        CalcExport.Export export = new CalcExport.Export();
        menu(export, "Accessory Bag (1/2)", "", slot(10, "Shiny Shark Tooth Relic", "Grants +4 Magic Find on Sharks.", "", "EPIC ACCESSORY"));
        Profile half = read(export);
        assertEquals(4, level(half, "Shark Tooth Heirloom"));
        assertEquals(-1, level(half, "PhD's Grimoire"));
        menu(export, "Accessory Bag (2/2)", "", slot(10, "Master's Thesis", "", "RARE ACCESSORY"));
        Profile p = read(export);
        assertEquals(3, level(p, "PhD's Grimoire"));
        assertEquals(0, level(p, "Seal Ring"));
        GameData data = GameData.get();
        Calc.Settings s = new Calc.Settings();
        Calc.Spot spot = Calc.SPOTS.get(0);
        GameData.Creature shark = data.creature("Blue Shark");
        double animal = shark.is("Animal") ? 3 : 0;
        assertEquals(4 + animal, new Calc(data, p, s, id -> 1, id -> 0).magicFind(shark, spot, s.rig) - new Calc(data, new Profile(), s, id -> 1, id -> 0).magicFind(shark, spot, s.rig), 1e-9);
    }

    @Test
    void olderFilesAreTakenOver() {
        FishingProfit.Saved saved = FishingProfit.parse("{\"own\":{\"SHARK_SONAR\":\"true\",\"BUCKETS\":\"4\",\"MATES\":\"5\"},\"build\":{\"levels\":{\"other:Beacon (SCC)\":6}}}");
        assertEquals(Map.of("SHARK_SONAR", "5", "CHUMCAP", "true", "MATES", "5", "BEACON", "Sea Creature Chance", "BEACON_LEVEL", "V Scorched"), saved.own);
        assertEquals(Map.of(), saved.build.levels);
    }
}
