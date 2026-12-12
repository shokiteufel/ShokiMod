package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Auction duration: off by default with 14 days, saving and loading, and not a feature of the 26.3 transition */
class ModConfigAuctionDurationTest {

    @Test
    void itIsOffFromTheStartWithFourteenDays() {
        ModConfig.AuctionDurationCategory c = new ModConfig().inventory.bazaarAuction.auctionDuration;
        assertFalse(c.enabled);
        assertEquals(14, c.days);
        assertFalse(FeatureGate.auctionDuration(), "the question in every tick");
    }

    @Test
    void itSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.inventory.bazaarAuction.auctionDuration.enabled = true;
        c.inventory.bazaarAuction.auctionDuration.days = 7;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.inventory.bazaarAuction.auctionDuration.enabled);
        assertEquals(7, again.inventory.bazaarAuction.auctionDuration.days);
    }

    @Test
    void aFileFromBeforeGetsTheDefaults() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"auctions\":{},\"bazaar\":{}}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.bazaarAuction.auctionDuration);
        assertFalse(loaded.inventory.bazaarAuction.auctionDuration.enabled);
        assertEquals(14, loaded.inventory.bazaarAuction.auctionDuration.days);
    }

    @Test
    void anExplicitNullBlockIsRepairedOnLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"auctionDuration\":null}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.bazaarAuction.auctionDuration);
        assertEquals(14, loaded.inventory.bazaarAuction.auctionDuration.days);
    }

    @Test
    void theDaysAreBroughtIntoTheRangeOnLoading() {
        ModConfig low = ModConfig.GSON.fromJson("{\"inventory\":{\"auctionDuration\":{\"days\":1}}}", ModConfig.class);
        ModConfig.repairInventory(low);
        assertEquals(3, low.inventory.bazaarAuction.auctionDuration.days, "2 Days already exists as a button");

        ModConfig high = ModConfig.GSON.fromJson("{\"inventory\":{\"auctionDuration\":{\"days\":40}}}", ModConfig.class);
        ModConfig.repairInventory(high);
        assertEquals(14, high.inventory.bazaarAuction.auctionDuration.days, "14 is the maximum in the Auction House");

        ModConfig zero = ModConfig.GSON.fromJson("{\"inventory\":{\"auctionDuration\":{\"days\":0}}}", ModConfig.class);
        ModConfig.repairInventory(zero);
        assertEquals(3, zero.inventory.bazaarAuction.auctionDuration.days);
    }

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.BazaarAuctionCategory.class.getField("auctionDuration");
        assertFalse(Update263Scope.categoryFields().contains(field), "Auction duration does not belong to 26.3: it must not disappear with the switch");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.inventory.bazaarAuction.auctionDuration.enabled = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.auctionDuration(), "with the 26.3 switch off the button stays on");
            c.update263.enabled = true;
            assertTrue(FeatureGate.auctionDuration());
            c.inventory.bazaarAuction.auctionDuration.enabled = false;
            assertFalse(FeatureGate.auctionDuration());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
