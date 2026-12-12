package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The star mobs in the dungeon: names as in Schiggy's recording (09.11., Catacombs Floor V) and the switches. */
class StarMobTargetTest {

    @BeforeEach
    void frisch() {
        ModConfig.INSTANCE = new ModConfig();
        StarMobTarget.setInDungeon(false);
    }

    @AfterEach
    void aufraeumen() {
        StarMobTarget.setInDungeon(false);
    }

    @Test
    void theNamesOfStarMobsAreRecognised() {
        // In front are private-use characters (symbols of the mob kind), then the star, name and health - this is how it comes from the server
        assertTrue(StarMobTarget.isStar(" ✯ Zombie Soldier 240k❤"));
        assertTrue(StarMobTarget.isStar(" ✯ Speedy Crypt Lurker 92,250❤"));
        assertTrue(StarMobTarget.isStar(" ✯ Angry Archaeologist 141.8k❤"));
        assertTrue(StarMobTarget.isStar(" ✯ Fortified Skeleton Soldier 243.8k❤"));
    }

    @Test
    void namesWithoutTheStarAreNot() {
        assertFalse(StarMobTarget.isStar("Zombie Soldier 240k❤"));
        assertFalse(StarMobTarget.isStar("[Lv100] Revenant Horror"));
        assertFalse(StarMobTarget.isStar(""));
        assertFalse(StarMobTarget.isStar(null));
    }

    @Test
    void theBodyStandsOneIdBeforeItsNameTagAndThreeForAWithermancer() {
        assertEquals(1, StarMobTarget.bodyIdOffset(" ✯ Zombie Soldier 240k❤"));
        assertEquals(1, StarMobTarget.bodyIdOffset(" ✯ Angry Archaeologist 141.8k❤"));
        assertEquals(1, StarMobTarget.bodyIdOffset("✯ Fortified Fels 450k❤"));
        assertEquals(3, StarMobTarget.bodyIdOffset(" ✯ Healthy Withermancer 733.2k❤"));
        assertEquals(1, StarMobTarget.bodyIdOffset(null));
    }

    @Test
    void everythingIsOffFromTheStart() {
        assertFalse(StarMobTarget.enabled());
        assertFalse(StarMobTarget.scanning());
        assertFalse(StarMobTarget.INSTANCE.highlight());
        assertFalse(StarMobTarget.INSTANCE.tracer());
        assertFalse(StarMobTarget.INSTANCE.box());
    }

    @Test
    void itScansOnlyInsideADungeon() {
        ModConfig.INSTANCE.ikohS.dungeon.starMobs.enabled = true;
        assertTrue(StarMobTarget.enabled());
        assertFalse(StarMobTarget.scanning(), "outside, the star means nothing");
        StarMobTarget.setInDungeon(true);
        assertTrue(StarMobTarget.scanning());
        assertTrue(StarMobTarget.INSTANCE.highlight());
    }

    @Test
    void itHasItsOwnSwitchAndDoesNotNeedTheMobVisualsMasterSwitch() {
        ModConfig.INSTANCE.ikohS.dungeon.starMobs.enabled = true;
        ModConfig.INSTANCE.mobVisuals.masterEnabled = false;
        StarMobTarget.setInDungeon(true);
        assertTrue(StarMobTarget.enabled());
        assertTrue(StarMobTarget.scanning());
        assertTrue(FeatureGate.mobMarkers(), "even without the main switch of the mob markers the marker has to run");
    }

    @Test
    void itIsOffFromTheStartEvenWhenAnOldFileStillCarriesTheOdinKeys() {
        // Up to 2.2.3 the switches were with Odin; an old file still carries them. They are not carried over: off by default
        ModConfig alt = new com.google.gson.Gson().fromJson("{\"odin\":{\"starMobs\":true,\"starMobsLine\":true,\"starMobsBox\":true}}", ModConfig.class);
        ModConfig.migrateIkohS(alt);
        assertFalse(alt.ikohS.dungeon.starMobs.enabled);
        assertFalse(alt.ikohS.dungeon.starMobs.line);
        assertFalse(alt.ikohS.dungeon.starMobs.box);
    }

    @Test
    void lineAndBoxAreOptionalExtras() {
        ModConfig.INSTANCE.ikohS.dungeon.starMobs.enabled = true;
        assertFalse(StarMobTarget.INSTANCE.tracer());
        assertFalse(StarMobTarget.INSTANCE.box());
        ModConfig.INSTANCE.ikohS.dungeon.starMobs.line = true;
        ModConfig.INSTANCE.ikohS.dungeon.starMobs.box = true;
        assertTrue(StarMobTarget.INSTANCE.tracer());
        assertTrue(StarMobTarget.INSTANCE.box());
        assertFalse(StarMobTarget.INSTANCE.nameplate(), "the server itself hangs a nameplate above it");
    }

    @Test
    void theMarkerGateSeesTheStarMobs() {
        ModConfig.INSTANCE.ikohS.dungeon.starMobs.enabled = true;
        assertTrue(FeatureGate.mobMarkers());
        // Yellow as in NoammAddons (Star Mob Color); up to 2.2.12 it was a lighter yellow
        assertEquals(0xFFFF00, StarMobTarget.INSTANCE.glowColorRGB());
    }

    @Test
    void theRoomRuleIsOffByDefaultAndNeedsTheMarkingToBeOn() {
        assertFalse(StarMobTarget.onlyCurrentRoom(), "off by default");
        ModConfig.INSTANCE.ikohS.dungeon.starMobs.onlyCurrentRoom = true;
        assertFalse(StarMobTarget.onlyCurrentRoom(), "without the marking the rule does not apply either");
        ModConfig.INSTANCE.ikohS.dungeon.starMobs.enabled = true;
        assertTrue(StarMobTarget.onlyCurrentRoom());
        assertTrue(FeatureGate.roomScan(), "the rule needs the rooms from the world scan, even without the map");
    }

    @Test
    void theWorldScanRunsForTheStarMobsAndOnlyForThem() {
        assertFalse(FeatureGate.roomScan(), "everything off: no scan");
        ModConfig.INSTANCE.ikohS.dungeon.starMobs.enabled = true;
        assertTrue(FeatureGate.roomScan(), "the star mobs need the room names (named figures) and the room rule");
        ModConfig.INSTANCE.ikohS.dungeon.starMobs.enabled = false;
        ModConfig.INSTANCE.ikohS.dungeon.funnyMap.enabled = true;
        assertTrue(FeatureGate.roomScan());
    }

    @Test
    void aStarTagNeedsTheStarAndTheHeartAtTheEnd() {
        assertTrue(StarMobTarget.isStarTag("✯ Zombie Soldier 240k❤"));
        assertTrue(StarMobTarget.isStarTag("✯ Withermancer 1.5M❤  "), "spaces at the end do not matter");
        assertFalse(StarMobTarget.isStarTag("✯ Zombie Soldier"), "without the heart it is a different armor stand");
        assertFalse(StarMobTarget.isStarTag("Zombie Soldier 240k❤"), "no star, no star mob");
        assertFalse(StarMobTarget.isStarTag(null));
        assertFalse(StarMobTarget.isStarTag(""));
    }

    @Test
    void theFourNamedFiguresAreAlwaysStarMobs() {
        assertTrue(StarMobTarget.isNamedStar("Shadow Assassin"));
        assertTrue(StarMobTarget.isNamedStar("Lost Adventurer"));
        assertTrue(StarMobTarget.isNamedStar("Diamond Guy"));
        assertTrue(StarMobTarget.isNamedStar("King Midas"));
        assertFalse(StarMobTarget.isNamedStar("Shadow Assassin 2"));
        assertFalse(StarMobTarget.isNamedStar("shadow assassin"), "upper and lower case count, as in Noamm");
        assertFalse(StarMobTarget.isNamedStar("Notch"));
        assertFalse(StarMobTarget.isNamedStar(null));
    }

    @Test
    void theNamedFiguresDoNotCountInTheRoomsWhereTheyAreOnlyBystanders() {
        for (String raum : new String[] {"Duncan", "Balcony", "Wizard", "Pit", "Waterfall", "Atlas", "Chambers", "Layers", "Perch", "Golden Oasis"}) {
            assertFalse(StarMobTarget.raumErlaubt(raum, 70), raum);
        }
        assertTrue(StarMobTarget.raumErlaubt("Blaze", 70));
        assertTrue(StarMobTarget.raumErlaubt("Stairs", 80), "in Stairs they count up to height 80");
        assertFalse(StarMobTarget.raumErlaubt("Stairs", 80.5), "not above that");
        assertTrue(StarMobTarget.raumErlaubt(null, 200), "room unknown: they count");
    }

    @Test
    void theBatsOfTheDungeonHaveFixedHealth() {
        assertTrue(StarMobTarget.isDungeonBatHealth(100f));
        assertTrue(StarMobTarget.isDungeonBatHealth(200f));
        assertTrue(StarMobTarget.isDungeonBatHealth(400f));
        assertTrue(StarMobTarget.isDungeonBatHealth(800f));
        assertFalse(StarMobTarget.isDungeonBatHealth(6f), "an ordinary bat");
        assertFalse(StarMobTarget.isDungeonBatHealth(300f));
    }

    @Test
    void theBatsAreOnByDefaultButOnlyCountWithTheMarkingOn() {
        assertTrue(ModConfig.INSTANCE.ikohS.dungeon.starMobs.highlightBats, "on in Noamm");
        assertFalse(StarMobTarget.highlightBats(), "not without the marking");
        ModConfig.INSTANCE.ikohS.dungeon.starMobs.enabled = true;
        assertTrue(StarMobTarget.highlightBats());
        assertTrue(StarMobTarget.BAT.highlight());
        assertFalse(StarMobTarget.BAT.tracer(), "bats: outline only");
        assertFalse(StarMobTarget.BAT.box());
        ModConfig.INSTANCE.ikohS.dungeon.starMobs.highlightBats = false;
        assertFalse(StarMobTarget.BAT.highlight());
    }

    @Test
    void theColoursAreTheOnesOfNoammAddons() {
        assertEquals(0xFFFF00, StarMobTarget.INSTANCE.glowColorRGB(), "Star Mob Color: yellow");
        assertEquals(0xFFAFAF, StarMobTarget.FEL.glowColorRGB(), "Fel Color: pink");
        assertEquals(0x00FF00, StarMobTarget.BAT.glowColorRGB(), "Bat Color: gruen");
    }

    @Test
    void aChosenColourIsUsed() {
        ModConfig.INSTANCE.ikohS.dungeon.starMobs.starColour = com.shokiteufel.shokimod.data.ColourText.ofRgb(0x112233);
        assertEquals(0x112233, StarMobTarget.INSTANCE.glowColorRGB());
    }

    @Test
    void theFelFollowsTheSwitchesOfTheStarMobs() {
        ModConfig.INSTANCE.ikohS.dungeon.starMobs.enabled = true;
        ModConfig.INSTANCE.ikohS.dungeon.starMobs.line = true;
        ModConfig.INSTANCE.ikohS.dungeon.starMobs.box = true;
        assertTrue(StarMobTarget.FEL.highlight());
        assertTrue(StarMobTarget.FEL.tracer());
        assertTrue(StarMobTarget.FEL.box());
    }
}
