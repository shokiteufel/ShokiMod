package com.shokiteufel.shokimod.data;

import com.shokiteufel.shokimod.data.ModConfig.FunnyMapCategory;
import com.shokiteufel.shokimod.data.ModConfig.MistCategory;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ikohS: Funny Map and The Mist are in a category of their own, not with the normal features (the user's request, 09.11.). A file from
 * the first version of 0.2.1 (Funny Map at the very top, The Mist under Mining) is carried over once.
 */
class ModConfigIkohSTest {

    @Test
    void aFreshConfigHasBothCategoriesUnderIkohSAndNothingAtTheOldPlaces() {
        ModConfig c = new ModConfig();
        assertNotNull(c.ikohS);
        assertNotNull(c.ikohS.dungeon.funnyMap);
        assertNotNull(c.ikohS.mist);
        assertNull(c.funnyMap, "the old place stays empty");
        assertNull(c.mining.mist, "the old place stays empty");
        assertFalse(c.ikohS.dungeon.funnyMap.enabled, "off by default");
        assertFalse(c.ikohS.mist.runicGhosts, "off by default");
    }

    @Test
    void anOldFileMovesBothCategoriesAndKeepsTheValues() {
        ModConfig c = new ModConfig();
        c.funnyMap = new FunnyMapCategory();
        c.funnyMap.enabled = true;
        c.funnyMap.followNoamm = false;
        c.funnyMap.x = 77;
        c.mining.mist = new MistCategory();
        c.mining.mist.runicGhosts = true;
        c.mining.mist.runicGhostsBox = true;

        assertTrue(ModConfig.migrateIkohS(c));

        assertTrue(c.ikohS.dungeon.funnyMap.enabled);
        assertFalse(c.ikohS.dungeon.funnyMap.followNoamm);
        assertEquals(77, c.ikohS.dungeon.funnyMap.x);
        assertTrue(c.ikohS.mist.runicGhosts);
        assertTrue(c.ikohS.mist.runicGhostsBox);
        assertNull(c.funnyMap);
        assertNull(c.mining.mist);
        assertFalse(ModConfig.migrateIkohS(c), "a second run changes nothing more");
    }

    @Test
    void theRealJsonOfTheFirstBuildIsReadAndMoved() {
        String json = "{\"funnyMap\":{\"enabled\":true,\"style\":\"SECRETS\"},\"mining\":{\"mist\":{\"runicGhosts\":true,\"runicGhostsLine\":true}}}";
        ModConfig c = ModConfig.GSON.fromJson(json, ModConfig.class);
        assertNotNull(c.funnyMap);
        assertNotNull(c.mining.mist);

        assertTrue(ModConfig.migrateIkohS(c));

        assertTrue(c.ikohS.dungeon.funnyMap.enabled);
        assertEquals(ModConfig.FunnyStyle.SECRETS, c.ikohS.dungeon.funnyMap.style);
        assertTrue(c.ikohS.mist.runicGhosts);
        assertTrue(c.ikohS.mist.runicGhostsLine);
    }

    @Test
    void theSavedFileHasNoOldPlacesLeft() {
        ModConfig c = new ModConfig();
        c.funnyMap = new FunnyMapCategory();
        c.mining.mist = new MistCategory();
        ModConfig.migrateIkohS(c);
        String json = ModConfig.GSON.toJson(c);
        assertTrue(json.contains("\"ikohS\""));
        assertFalse(json.contains("\"funnyMap\":null"), "Gson does not write null fields");
        ModConfig back = ModConfig.GSON.fromJson(json, ModConfig.class);
        assertNull(back.funnyMap);
        assertNull(back.mining.mist);
        assertNotNull(back.ikohS.dungeon.funnyMap);
    }

    @Test
    void aFileWithoutIkohSGetsFreshCategories() {
        ModConfig c = ModConfig.GSON.fromJson("{}", ModConfig.class);
        c.ikohS = null;
        assertFalse(ModConfig.migrateIkohS(c));
        assertNotNull(c.ikohS);
        assertNotNull(c.ikohS.dungeon.funnyMap);
        assertNotNull(c.ikohS.mist);
    }

    @Test
    void aMissingStyleOrPlayerNamesFallBackToTheDefaultAndValuesStayInTheirRange() {
        FunnyMapCategory f = new FunnyMapCategory();
        f.style = null;
        f.playerNames = null;
        f.scale = 99f;
        f.darken = -5;
        f.textScale = 9f;
        f.doorWidth = 2;
        f.borderWidth = 40;
        ModConfig.clampFunnyMap(f);
        assertSame(ModConfig.FunnyStyle.CHECKMARKS, f.style, "as in NoammAddons: Checkmarks");
        assertSame(ModConfig.FunnyPlayerNames.OFF, f.playerNames);
        assertEquals(5f, f.scale, "up to 5 as in Noamm's HUD editor");
        assertEquals(0, f.darken);
        assertEquals(1.5f, f.textScale);
        assertEquals(6, f.doorWidth);
        assertEquals(5, f.borderWidth);
    }

    @Test
    void theDefaultsAreTheDefaultsOfNoammAddons() {
        FunnyMapCategory f = new FunnyMapCategory();
        assertEquals(ModConfig.FunnyStyle.CHECKMARKS, f.style);
        assertFalse(f.extraLine, "its line below the map is off by default");
        assertEquals(50, f.darken);
        assertEquals(6, f.doorWidth);
    }

    @Test
    void theFileOf2210MovesFunnyMapAndStarMobsIntoTheDungeonCategory() {
        // Up to 2.2.10 both were directly under ikohS; since 2.2.11 under ikohS > Dungeon
        String json = "{\"ikohS\":{\"funnyMap\":{\"enabled\":true,\"x\":55.0,\"followNoamm\":false},"
                + "\"starMobs\":{\"enabled\":true,\"box\":true},\"mist\":{\"runicGhosts\":true}}}";
        ModConfig c = ModConfig.GSON.fromJson(json, ModConfig.class);
        assertNotNull(c.ikohS.funnyMap, "the old place is read");
        assertNotNull(c.ikohS.starMobs, "the old place is read");

        assertTrue(ModConfig.migrateIkohS(c));

        assertTrue(c.ikohS.dungeon.funnyMap.enabled);
        assertEquals(55f, c.ikohS.dungeon.funnyMap.x);
        assertFalse(c.ikohS.dungeon.funnyMap.followNoamm);
        assertTrue(c.ikohS.dungeon.starMobs.enabled);
        assertTrue(c.ikohS.dungeon.starMobs.box);
        assertTrue(c.ikohS.mist.runicGhosts, "The Mist stays where it was");
        assertNull(c.ikohS.funnyMap, "the old place is empty");
        assertNull(c.ikohS.starMobs, "the old place is empty");
        assertFalse(ModConfig.migrateIkohS(c), "a second run changes nothing more");
    }

    @Test
    void theSavedFileWritesTheDungeonCategoryAndNoLegacyKeys() {
        ModConfig c = new ModConfig();
        c.ikohS.dungeon.starMobs.enabled = true;
        String json = ModConfig.GSON.toJson(c);
        com.google.gson.JsonObject ikohS = com.google.gson.JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("ikohS");
        assertTrue(ikohS.has("dungeon"));
        assertFalse(ikohS.has("funnyMap"), "the Funny Map is no longer under ikohS");
        assertFalse(ikohS.has("starMobs"), "the star mobs are no longer under ikohS");
        assertTrue(ikohS.getAsJsonObject("dungeon").has("funnyMap"));
        assertTrue(ikohS.getAsJsonObject("dungeon").getAsJsonObject("starMobs").get("enabled").getAsBoolean());
        ModConfig back = ModConfig.GSON.fromJson(json, ModConfig.class);
        assertTrue(back.ikohS.dungeon.starMobs.enabled, "and comes back in that way");
    }

    @Test
    void aFileWithAnEmptyDungeonGetsFreshGroups() {
        ModConfig c = ModConfig.GSON.fromJson("{\"ikohS\":{\"dungeon\":{}}}", ModConfig.class);
        c.ikohS.dungeon.funnyMap = null;
        c.ikohS.dungeon.starMobs = null;
        c.ikohS.dungeon.iHateDoors = null;
        ModConfig.migrateIkohS(c);
        assertNotNull(c.ikohS.dungeon.funnyMap);
        assertNotNull(c.ikohS.dungeon.starMobs);
        assertNotNull(c.ikohS.dungeon.iHateDoors, "the I hate doors group is always there too (a file up to 2.2.11 does not know it)");
    }
}
