package com.shokiteufel.shokimod.util;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which entries of Hypixel's item list can be put into the Auction House */
class ItemNamesAuctionableTest {

    private static JsonObject item(String extra) {
        return JsonParser.parseString("{\"id\":\"X\",\"name\":\"X\"" + extra + "}").getAsJsonObject();
    }

    @Test
    void soulboundAndBlockedItemsCannotBeAuctioned() {
        assertTrue(ItemNames.auctionable(item("")));
        assertTrue(ItemNames.auctionable(item(",\"can_auction\":true")));
        assertFalse(ItemNames.auctionable(item(",\"soulbound\":\"SOLO\"")));
        assertFalse(ItemNames.auctionable(item(",\"soulbound\":\"COOP\"")));
        assertFalse(ItemNames.auctionable(item(",\"can_auction\":false")));
    }
}
