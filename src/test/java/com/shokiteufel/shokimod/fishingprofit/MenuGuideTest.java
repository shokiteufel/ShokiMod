package com.shokiteufel.shokimod.fishingprofit;

import com.shokiteufel.shokimod.fishingprofit.MenuGuide.Mark;
import com.shokiteufel.shokimod.scanner.CalcExport;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.shokiteufel.shokimod.fishingprofit.ProfileTest.menu;
import static com.shokiteufel.shokimod.fishingprofit.ProfileTest.slot;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which slots light up on the way through the menus. Titles and slots as they were seen in game */
class MenuGuideTest {

    private final CalcExport.Export export = new CalcExport.Export();

    private Map<Integer, Mark> marks(View.Menu menu, String title, long from, CalcExport.Entry... slots) {
        return MenuGuide.marks(menu, title, List.of(slots), export, Profile.of(export, GameData.get()), from);
    }

    private MenuGuide.Progress progress(View.Menu menu, long from) {
        return MenuGuide.progress(menu, export, Profile.of(export, GameData.get()), from);
    }

    private static final CalcExport.Entry BACK = slot(48, "Go Back"), CLOSE = slot(49, "Close"), NEXT = slot(53, "Next Page"), BEFORE = slot(45, "Previous Page");

    @Test
    void theBestiaryShowsWhereTheSeaCreaturesAre() {
        CalcExport.Entry[] first = {slot(4, "Bestiary"), slot(11, "Hub"), slot(23, "Moonglade Marsh"), slot(24, "Torrhus Canyon"), slot(30, "Fishing"), slot(34, "Lotus Atoll"), CLOSE};
        assertEquals(Map.of(23, Mark.OPEN, 24, Mark.OPEN, 30, Mark.OPEN, 34, Mark.OPEN), marks(View.Menu.BESTIARY, "Bestiary", 0, first));
        menu(export, "Bestiary ➜ Lotus Atoll", "", slot(10, "gorF XX"));
        menu(export, "(1/2) Bestiary ➜ Moonglade Marsh", "", slot(10, "Bogged XV"));
        Map<Integer, Mark> now = marks(View.Menu.BESTIARY, "Bestiary", 0, first);
        assertEquals(Mark.DONE, now.get(34));
        assertEquals(Mark.OPEN, now.get(23), "the second page is missing");

        assertEquals(Map.of(21, Mark.OPEN, 24, Mark.OPEN), marks(View.Menu.BESTIARY, "Bestiary ➜ Fishing", 0, slot(4, "Fishing"), slot(21, "Lava"), slot(24, "Winter"), BACK));
        assertEquals(Map.of(53, Mark.OPEN), marks(View.Menu.BESTIARY, "(1/2) Bestiary ➜ Moonglade Marsh", 0, slot(10, "Bogged XV"), BACK, NEXT));
        assertEquals(Map.of(48, Mark.OPEN), marks(View.Menu.BESTIARY, "Fishing ➜ Agarimoo", 0, slot(4, "Agarimoo XX"), BACK, CLOSE));
        assertEquals(2 - 1, progress(View.Menu.BESTIARY, 0).done());

        for (String page : List.of("Fishing", "Lava", "Spooky Festival", "Fishing Festival", "Winter", "Backwater Bayou")) menu(export, "Fishing ➜ " + page, "", slot(4, page));
        menu(export, "(2/2) Bestiary ➜ Moonglade Marsh", "", slot(10, "Wetwing XV"));
        menu(export, "Bestiary ➜ Torrhus Canyon", "", slot(10, "Haggard XV"));
        assertTrue(progress(View.Menu.BESTIARY, 0).complete());
        now = marks(View.Menu.BESTIARY, "Bestiary", 0, first);
        assertEquals(Mark.DONE, now.get(30));
        assertEquals(Mark.LEAVE, now.get(49));
        // Wanted once more: everything lights up again
        assertEquals(Mark.OPEN, marks(View.Menu.BESTIARY, "Bestiary", Long.MAX_VALUE, first).get(30));
    }

    @Test
    void theWayToTheFlatBonuses() {
        CalcExport.Entry combat = slot(14, "Combat Stats", "Strength 1,468.12", "Mending 132.5"), misc = slot(25, "Miscellaneous Stats", " Magic Find 215", "Tracking 32.5"),
                hunting = slot(32, "Hunting Stats", "Pull 0", "Hunting Fortune 180.96");
        assertEquals(Map.of(25, Mark.OPEN, 32, Mark.OPEN), marks(View.Menu.SOURCES, "Stats & Equipment", 0, combat, misc, hunting, CLOSE));
        assertEquals(Map.of(10, Mark.OPEN, 11, Mark.OPEN), marks(View.Menu.SOURCES, "Your Stats Breakdown", 0, slot(10, " Magic Find 215"), slot(11, "Tracking 32.5"), slot(12, "Fear 6"), BACK));
        assertEquals(Map.of(21, Mark.OPEN), marks(View.Menu.SOURCES, "Stats ➜ Tracking", 0, slot(4, "Tracking 32.5"), slot(21, " Flat Bonuses"), BACK));
        menu(export, "Tracking ➜ Flat Bonuses", "", slot(10, "Brain Food"));
        assertEquals(Map.of(48, Mark.OPEN), marks(View.Menu.SOURCES, "Tracking ➜ Flat Bonuses", 0, slot(10, "Brain Food"), BACK, CLOSE));
        assertEquals(Map.of(10, Mark.OPEN, 11, Mark.DONE), marks(View.Menu.SOURCES, "Your Stats Breakdown", 0, slot(10, "Magic Find 215"), slot(11, "Tracking 32.5"), BACK));
        assertEquals(new MenuGuide.Progress(1, 3), progress(View.Menu.SOURCES, 0));
        assertEquals(Map.of(48, Mark.OPEN), marks(View.Menu.SOURCES, "Stats ➜ Fishing Speed", 0, slot(21, "Flat Bonuses"), BACK), "this stat is not needed");
    }

    @Test
    void pagesAreTurnedUntilNoneIsMissing() {
        menu(export, "(1/3) Accessory Bag", "", slot(10, "Pulse Heirloom"));
        menu(export, "(3/3) Accessory Bag", "", slot(10, "Magic 8 Ball"));
        assertEquals(new MenuGuide.Progress(2, 3), progress(View.Menu.ACCESSORIES, 0));
        assertEquals(Map.of(53, Mark.OPEN), marks(View.Menu.ACCESSORIES, "(1/3) Accessory Bag", 0, BACK, CLOSE, NEXT));
        assertEquals(Map.of(45, Mark.OPEN), marks(View.Menu.ACCESSORIES, "(3/3) Accessory Bag", 0, BEFORE, BACK, CLOSE));
        menu(export, "(2/3) Accessory Bag", "", slot(10, "Seal Ring"));
        assertEquals(Map.of(49, Mark.LEAVE), marks(View.Menu.ACCESSORIES, "(2/3) Accessory Bag", 0, BEFORE, NEXT, CLOSE));
    }

    @Test
    void treesAreScrolled() {
        CalcExport.Entry luck = slot(31, "Hunter's Luck"), fisher = slot(20, "Forest Fisher"), down = slot(53, "Scroll Down");
        menu(export, "Heart of the Forest", "", fisher);
        assertEquals(Map.of(20, Mark.DONE, 53, Mark.OPEN), marks(View.Menu.FOREST, "Heart of the Forest", 0, fisher, down, CLOSE));
        menu(export, "Heart of the Forest", "", fisher, luck);
        assertEquals(Map.of(31, Mark.DONE, 49, Mark.LEAVE), marks(View.Menu.FOREST, "Heart of the Forest", 0, luck, down, CLOSE));
    }

    @Test
    void thePerksOfTheSkyBlockLevel() {
        assertEquals(Map.of(34, Mark.OPEN), marks(View.Menu.PERKS, "SkyBlock Level", 0, slot(34, "Ways to Level Up"), BACK, CLOSE));
        menu(export, "Tasks ➜ Event", "", slot(13, "Fishing", "✔ Shark Sonar (5/5)"));
        assertEquals(Map.of(20, Mark.DONE, 21, Mark.OPEN), marks(View.Menu.PERKS, "Ways to Level Up", 0, slot(20, "Event Tasks"), slot(21, "Essence Shop Tasks"), BACK));
        assertEquals(new MenuGuide.Progress(1, 2), progress(View.Menu.PERKS, 0));
    }

    @Test
    void theProfileViewerKnowsTheWholeBestiary() {
        menu(export, "Fishing ➜ Fishing", "", slot(10, "Squid X"), slot(11, "Mithril Grubber X"));
        assertFalse(progress(View.Menu.VIEWER, 0).complete());
        export.viewer = new CalcExport.Viewer();
        export.viewer.time = 5;
        export.viewer.upgrades.put("drake_piper", 1);
        for (GameData.Creature c : GameData.get().creatures) {
            if (!c.name.endsWith(" Mithril Grubber")) export.viewer.bestiary.put(Profile.key(c.label()), 5);
        }
        Profile p = Profile.of(export, GameData.get());
        assertEquals(10, p.bestiary.get("squid"), "a tier never goes down");
        assertEquals(5, p.bestiary.get("yeti"));
        assertEquals(10, p.bestiary.get("large mithril grubber"), "one family for all sizes");
        assertEquals("true", Inputs.readings(p, Inputs.Live.UNKNOWN).get(Input.DRAKE_PIPER));
        assertEquals(new MenuGuide.Progress(1, CalcExport.VIEWER_PARTS), progress(View.Menu.VIEWER, 0));
        assertTrue(progress(View.Menu.BESTIARY, 0).complete());
    }

    @Test
    void theProfileViewerStandsForFourMenus() {
        menu(export, "Attribute Menu", "", slot(10, "Magic Find IX"), slot(11, "Tracking II", "Enabled: No"));
        export.viewer = new CalcExport.Viewer();
        export.viewer.time = 1_000_000;
        export.viewer.bestiary.put("squid", 1);
        // Magic Find (legendary): 24 shards are level 10. Creature Fisher (common) and Tracking have other IDs
        export.viewer.attributes = Map.of("magic_find", 24, "hunter", 9, "rare_bird", 3, "fishers_fortune", 31);
        export.viewer.accessories = List.of("Strong Fish Affinity Heirloom");
        export.viewer.mountain = Map.of("subterranean_fisher", 12);
        export.viewer.forest = Map.of("hunters_luck", 0, "daily_wishes", 1);
        Profile p = Profile.of(export, GameData.get());
        assertEquals(10, p.levelOf("Magic Find"));
        assertEquals(3, p.levelOf("Creature Fisher"));
        assertEquals(9, p.levelOf("Fisher's Fortune"));
        assertEquals(0, p.levelOf("Tracking"), "switched off in the menu");
        assertEquals(0, p.levelOf("Loch Hook"), "no shard in it");
        assertTrue(p.attributePages.complete());
        assertTrue(p.accessoryPages.complete());
        assertEquals(java.util.Set.of("Strong Fish Affinity Heirloom"), p.accessories);
        assertEquals(12, p.tree.get("subterranean fisher").level());
        assertEquals(0, p.tree.get("hunter's luck").level());
        assertEquals(0, p.tree.get(Profile.FOREST_FISHER).level());
        for (View.Menu menu : List.of(View.Menu.VIEWER, View.Menu.ATTRIBUTES, View.Menu.ACCESSORIES, View.Menu.MOUNTAIN, View.Menu.FOREST)) {
            assertTrue(progress(menu, 0).complete(), menu.name());
            assertFalse(progress(menu, 2_000_000).complete(), menu + " opened again to read it fresh");
        }
    }

    @Test
    void theNewerLookAtTheBagCounts() {
        export.viewer = new CalcExport.Viewer();
        export.viewer.accessories = List.of("Old Talisman");
        CalcExport.Screen bag = new CalcExport.Screen();
        bag.time = 50;
        CalcExport.Entry ring = slot(10, "New Ring", "RARE ACCESSORY");
        bag.slots.add(ring);
        export.screens.put("Accessory Bag", bag);
        export.viewer.time = 10;
        assertEquals(java.util.Set.of("New Ring"), Profile.of(export, GameData.get()).accessories);
        export.viewer.time = 90;
        assertEquals(java.util.Set.of("Old Talisman"), Profile.of(export, GameData.get()).accessories);
    }

    @Test
    void shardsBecomeLevels() {
        assertEquals(0, Profile.syphoned("C", 0));
        assertEquals(1, Profile.syphoned("C", 3));
        assertEquals(2, Profile.syphoned("C", 4));
        for (Map.Entry<String, Integer> full : Map.of("C", 96, "U", 64, "R", 48, "E", 32, "L", 24).entrySet()) {
            assertEquals(10, Profile.syphoned(full.getKey(), full.getValue()));
            assertEquals(9, Profile.syphoned(full.getKey(), full.getValue() - 1));
        }
    }
}
