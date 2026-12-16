package com.shokiteufel.shokimod.fishingprofit;

import com.shokiteufel.shokimod.scanner.CalcExport;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the calculation understands from the game's menus. The lines are shortened copies of real ones; only the Attribute Menu is put together from what other mods expect there */
class ProfileTest {

    private static long clock = 1000;

    static CalcExport.Entry slot(int slot, String name, String... lore) {
        CalcExport.Entry entry = new CalcExport.Entry();
        entry.slot = slot;
        entry.name = name;
        entry.lore = List.of(lore);
        return entry;
    }

    static void menu(CalcExport.Export export, String title, String area, CalcExport.Entry... slots) {
        CalcExport.Screen screen = new CalcExport.Screen();
        screen.time = ++clock;
        screen.area = area;
        screen.held = "Stiff Giant Fishing Rod";
        screen.slots.addAll(List.of(slots));
        export.screens.put(title, screen);
    }

    static CalcExport.Export fisher() {
        CalcExport.Export export = new CalcExport.Export();
        menu(export, "Your Equipment and Stats", "Backwater Bayou",
                slot(2, "Stiff Giant Fishing Rod", "Sea Creature Chance: +23%", "Magic Find: +25", "", "Angler VI, Caster VI, Looting VII", "", "ථ Hotspot Hook",
                        "Grants a +20% chance to catch", "Hotspot Sea Creatures.", "", "ꨃ Titan Line", "Grants +2 Double Hook Chance.", "", "࿉ Stingy Sinker", "Grants a +10% chance to not consume Bait.", "", "a MYTHIC FISHING ROD a"),
                slot(11, "Festive Tiki Mask ✦", "Sea Creature Chance: +2.25%", "", "Bobbin' Time V, Growth VI", "", "MYTHIC HELMET"),
                slot(20, "✿ Festive Magma Lord Chestplate ✪✪✪✪✪", "Sea Creature Chance: +5.65%", "", "Bobbin' Time IV", "", "MYTHIC CHESTPLATE"),
                slot(47, "[Lvl 100] Hermit Crab", "Sea Creature Chance: +10%", "", "Held Item: Snake Eyes", "", "MYTHIC"),
                slot(24, "Fishing Stats", "☂ Fishing Speed 200", "α Sea Creature Chance 100.8%", "⚓ Double Hook Chance 32.4%"),
                slot(25, "Misc Stats", "✯ Magic Find 110.5", "Tracking 32.5"),
                slot(26, "Hunting Stats", "Hunting Fortune 180.96", "Charm Chance 3.6%"));
        return export;
    }

    static CalcExport.Entry attribute(String name, String... lore) {
        return slot(10, name, lore);
    }

    private static Profile read(CalcExport.Export export) {
        return Profile.of(export, GameData.get());
    }

    @Test
    void statsAndGear() {
        Profile p = read(fisher());
        assertEquals(110.5, p.stat("Magic Find"));
        assertEquals(3.6, p.stat("Charm Chance"));
        assertTrue(Double.isNaN(p.stat("Trophy Chance")));
        assertEquals("Backwater Bayou", p.statsArea);
        Gear rod = p.worn("rod");
        assertEquals("Hotspot Hook", rod.hook);
        assertEquals("Grants a +20% chance to catch Hotspot Sea Creatures.", rod.hookText);
        assertEquals("Titan Line", rod.line);
        assertEquals("Stingy Sinker", rod.sinker);
        assertEquals(6, rod.enchant("Caster"));
        assertEquals(0, rod.enchant("Piscary"));
        assertEquals("Snake Eyes", p.worn("pet").held);
        assertEquals(List.of("200", "100.8%", "32.4%"), p.groups.get("Fishing").values());
    }

    @Test
    void readingsTakeTheShardsOutOfTheMenu() {
        // Nothing is known about the shards: they count as level 10, so Magic Find and Fisher's Fortune are 5 each, both trackers 6.5
        Map<Input, String> read = Inputs.readings(read(fisher()), new Inputs.Live(1234, "Whale Bait", "", "", Set.of("God Potion"), null, null));
        assertEquals("100.5", read.get(Input.MAGIC_FIND));
        assertEquals("19.5", read.get(Input.TRACKING));
        assertEquals("32.4", read.get(Input.DOUBLE_HOOK));
        assertEquals("1234", read.get(Input.HOOKS));
        assertEquals("Hotspot Hook", read.get(Input.HOOK));
        assertEquals("Hermit Crab (Mythic)", read.get(Input.PET));
        assertEquals("1.8", read.get(Input.BOBBIN));
        assertEquals("6", read.get(Input.CASTER));
        assertEquals("true", read.get(Input.STINGY_SINKER));
        assertEquals("false", read.get(Input.HOTSPOT_TONIC));
        assertFalse(read.containsKey(Input.BAIT_ACCESSORY), "the Accessory Bag was never open");
        assertFalse(read.containsKey(Input.DRAKE_PIPER), "no menu shows the perk");
    }

    @Test
    void aBaitOnlyForSpeedCountsAsNone() {
        Map<Input, String> read = Inputs.readings(new Profile(), new Inputs.Live(-1, "Fish Bait", "Bat", "LEGENDARY", null, null, null));
        assertEquals("None", read.get(Input.BAIT));
        assertEquals("None", read.get(Input.PET));
        assertFalse(read.containsKey(Input.HOOKS));
        assertFalse(read.containsKey(Input.HOTSPOT_TONIC));
    }

    @Test
    void huntingBoxKnowsOnlyWhatIsInIt() {
        CalcExport.Export export = new CalcExport.Export();
        menu(export, "(1/1) Hunting Box", "Hub", slot(10, "Nozzlenose", "Underwater Tracker X (Hunting)", "Grants +5 Tracking"), slot(11, "Dodo", "Tracking III (Hunting)"));
        Profile p = read(export);
        assertEquals(10, p.levelOf("Underwater Tracker"));
        assertEquals(3, p.levelOf("Tracking"));
        assertEquals(-1, p.levelOf("Yeti Tracker"));
        assertEquals(10, Calc.level(p, "Yeti Tracker"));
    }

    @Test
    void attributeMenuIsCompleteOnlyWithEveryPage() {
        CalcExport.Export export = new CalcExport.Export();
        menu(export, "(1/2) Attribute Menu", "Hub",
                attribute("Magic Find VII", "Grants +3.5 Magic Find", "", "Source: Cinderbat Shard (L12)", "Enabled: Yes", "Syphon 3 shards to level up!"),
                attribute("Fisherman", "Source: Inkling Shard (U4)", "Syphon 1 shard to unlock!"),
                attribute("Tracking X", "Source: Dodo Shard (L40)", "Enabled: No"));
        Profile half = read(export);
        assertEquals(7, half.levelOf("Magic Find"));
        assertEquals(0, half.levelOf("Fisherman"));
        assertEquals(0, half.levelOf("Tracking"), "switched off");
        assertEquals(-1, half.levelOf("Yeti Tracker"));
        assertFalse(half.attributePages.complete());

        menu(export, "(2/2) Attribute Menu", "Hub", attribute("Echo of Echoes II"));
        Profile whole = read(export);
        assertTrue(whole.attributePages.complete());
        assertEquals(2, whole.levelOf("Echo of Echoes"));
        assertEquals(0, whole.levelOf("Yeti Tracker"), "every page was read and it is on none");
    }

    @Test
    void pagesSinceAMoment() {
        CalcExport.Export export = new CalcExport.Export();
        menu(export, "(1/3) Attribute Menu", "Hub", attribute("Magic Find VII"));
        long later = clock + 1;
        menu(export, "(2/3) Attribute Menu", "Hub", attribute("Tracking X"));
        assertEquals(2, Profile.pages(export, "Attribute Menu").read());
        assertEquals(1, Profile.pages(export, "Attribute Menu", later).read());
        assertEquals(3, Profile.pages(export, "Attribute Menu", later).total());
    }

    @Test
    void bestiary() {
        CalcExport.Export export = new CalcExport.Export();
        menu(export, "Fishing ➜ Backwater Bayou", "Hub", slot(10, "Alligator XV", "Kills: 1,000"), slot(11, "Titanoboa", "Kills: 0"), slot(12, "Next Page"));
        assertEquals(Map.of("alligator", 15), read(export).bestiary);
    }

    @Test
    void accessoriesWithAReforge() {
        CalcExport.Export export = new CalcExport.Export();
        menu(export, "Accessory Bag", "Hub", slot(0, "Bizarre Bait Ring", "RARE ACCESSORY"), slot(1, "Itchy Seal Ring", "EPIC ACCESSORY"));
        Profile p = read(export);
        assertEquals("Bait Ring", Inputs.readings(p, Inputs.Live.UNKNOWN).get(Input.BAIT_ACCESSORY));
        Sources sources = new Sources(new Sources.Build(), p);
        for (Sources.Source source : Sources.all()) {
            if (source.nameAt(2).equals("Seal Ring")) assertEquals(2, sources.level(source));
            if (source.name.equals("Four-leaf Clover")) assertEquals(0, sources.read(source));
        }
    }

    @Test
    void emptyAndOldFiles() {
        assertEquals(-1, read(null).levelOf("Tracking"));
        FishingProfit.Saved saved = FishingProfit.parse("{\"own\":null,\"build\":{\"levels\":null}}");
        assertTrue(saved.own.isEmpty());
        assertTrue(saved.build.levels.isEmpty());
    }
}
