package com.shokiteufel.shokimod.chat;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The suggestions for the Auction House leave out what nobody can sell there */
class SearchNamesSoulboundTest {

    @Test
    void soulboundItemsAreMissingButASharedNameStays() {
        Map<String, String> names = Map.of("DOJO_BLACK_BELT", "Black Belt", "HYPERION", "Hyperion", "OLD_CLOAK", "Cloak", "CLOAK", "Cloak");
        Set<String> blocked = Set.of("DOJO_BLACK_BELT", "OLD_CLOAK");
        List<String> ids = SearchNames.sellable(names.keySet(), id -> !blocked.contains(id));
        assertEquals(List.of("Cloak", "Hyperion"), SearchNames.auctionNamesOf(ids, List.of(), names::get, List.of()));
    }
}
