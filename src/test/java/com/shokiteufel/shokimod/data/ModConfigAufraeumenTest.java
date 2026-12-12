package com.shokiteufel.shokimod.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.notenoughupdates.moulconfig.annotations.Category;
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 2.4.15: the Hunting Tracker and the Collections category (with the Collection Tracker) are gone, "Profit" is called "Profit Tracker", and the
 * Bazaar trading (tax, trades per day) lives under Inventory instead of in a tab of its own at the top.
 */
class ModConfigAufraeumenTest {

    private static String kategorieName(Class<?> in, String feld) throws Exception {
        Field f = in.getField(feld);
        Category c = f.getAnnotation(Category.class);
        return c == null ? null : c.name();
    }

    /** The name of a folder (accordion): is in the entry, not in the tab */
    private static String ordnerName(Class<?> in, String feld) throws Exception {
        ConfigOption o = in.getField(feld).getAnnotation(ConfigOption.class);
        return o == null ? null : o.name();
    }

    @Test
    void noTabIsCalledCollectionsAnyMore() {
        for (Field f : ModConfig.class.getFields()) {
            Category c = f.getAnnotation(Category.class);
            if (c != null) assertNotEquals("Collections", c.name());
        }
    }

    @Test
    void huntingKeepsOnlyTheFusions() throws Exception {
        for (Field f : ModConfig.HuntingCategory.class.getFields()) {
            Category c = f.getAnnotation(Category.class);
            if (c != null) assertNotEquals("Hunting Tracker", c.name());
        }
        assertEquals("Fusions", kategorieName(ModConfig.HuntingCategory.class, "fusion"));
    }

    @Test
    void profitIsCalledProfitTracker() throws Exception {
        assertEquals("Profit Tracker", kategorieName(ModConfig.class, "profit"));
    }

    @Test
    void theBazaarFlipsAreASubTabOfInventoryAndNoTabOnTop() throws Exception {
        assertNull(kategorieName(ModConfig.class, "bazaar"), "there is no Bazaar tab at the top any more");
        // Since 2.11.9 both folders are in the Bazaar / Auction House sub-tab (no sub-tab of their own any more)
        assertEquals("Bazaar / Auction House", kategorieName(ModConfig.InventoryCategory.class, "bazaarAuction"));
        assertNull(kategorieName(ModConfig.BazaarAuctionCategory.class, "flips"), "a folder, not a tab");
        assertEquals("Bazaar flips", ordnerName(ModConfig.BazaarAuctionCategory.class, "flips"));
        assertEquals("Bazaar", ordnerName(ModConfig.BazaarAuctionCategory.class, "bazaar"), "the helpers in the Bazaar are still called Bazaar");
    }

    @Test
    void aFreshConfigCarriesTheFlipsInInventory() {
        ModConfig c = new ModConfig();
        assertNull(c.bazaar, "the old field is only there for taking over");
        assertEquals(ModConfig.SellTax.PLAIN, c.inventory.bazaarAuction.flips.tax);
        assertEquals(1000f, c.inventory.bazaarAuction.flips.minPerDay);
    }

    @Test
    void theOldBazaarSettingsMoveIntoInventoryOnce() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"bazaar\":{\"tax\":\"COMMUNITY\",\"minPerDay\":2500.0}}", ModConfig.class);
        assertNotNull(loaded.bazaar);
        assertTrue(ModConfig.migrateBazaarFlips(loaded));
        assertEquals(ModConfig.SellTax.COMMUNITY, loaded.inventory.bazaarAuction.flips.tax);
        assertEquals(2500f, loaded.inventory.bazaarAuction.flips.minPerDay);
        assertNull(loaded.bazaar);
        assertFalse(ModConfig.migrateBazaarFlips(loaded), "a second run finds nothing any more");
        JsonObject root = JsonParser.parseString(ModConfig.GSON.toJson(loaded)).getAsJsonObject();
        assertFalse(root.has("bazaar"), "nothing is written at the top any more");
        assertEquals("COMMUNITY", root.getAsJsonObject("inventory").getAsJsonObject("bazaarAuction").getAsJsonObject("flips").get("tax").getAsString());
    }

    @Test
    void aFileWithTheFlipsAlreadyInInventoryIsLeftAlone() {
        // A file from before 2.11.9 still carries the flips in inventory.flips: they move with the others into the sub-tab
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"flips\":{\"tax\":\"FLIPPER\",\"minPerDay\":300.0}}}", ModConfig.class);
        assertFalse(ModConfig.migrateBazaarFlips(loaded));
        assertTrue(ModConfig.migrateInventoryGroups(loaded));
        assertEquals(ModConfig.SellTax.FLIPPER, loaded.inventory.bazaarAuction.flips.tax);
        assertEquals(300f, loaded.inventory.bazaarAuction.flips.minPerDay);
    }

    @Test
    void anUnknownTaxIsRepairedToThePlainRate() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"flips\":{\"tax\":\"NOPE\"}}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertEquals(ModConfig.SellTax.PLAIN, loaded.inventory.bazaarAuction.flips.tax);
        ModConfig second = ModConfig.GSON.fromJson("{\"inventory\":{\"flips\":null}}", ModConfig.class);
        ModConfig.repairInventory(second);
        assertNotNull(second.inventory.bazaarAuction.flips);
        assertEquals(ModConfig.SellTax.PLAIN, second.inventory.bazaarAuction.flips.tax);
    }

    @Test
    void theSavedDataOfTheRemovedTrackersIsIgnoredAndNotWrittenAgain() {
        String old = "{\"hunting\":{\"tracker\":{\"enabled\":true,\"counts\":{\"SHARD_X\":3}}},"
                + "\"collections\":{\"tracker\":{\"enabled\":true,\"gains\":{\"WHEAT\":9}}}}";
        ModConfig loaded = ModConfig.GSON.fromJson(old, ModConfig.class);
        assertNotNull(loaded.hunting.fusion, "the fusions stay");
        JsonObject root = JsonParser.parseString(ModConfig.GSON.toJson(loaded)).getAsJsonObject();
        assertFalse(root.has("collections"));
        assertFalse(root.getAsJsonObject("hunting").has("tracker"));
    }
}
