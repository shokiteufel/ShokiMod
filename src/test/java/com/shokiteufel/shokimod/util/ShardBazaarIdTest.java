package com.shokiteufel.shokimod.util;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Shards that the Bazaar lists under a different name than the game shows (user report, 28.11.: Bogged, Loch Emperor and Endstone Protector had "no price" in the Hunting Box,
 * Bogged and Loch Emperor in the tracker have always had a "?"): Bogged is SHARD_SEA_ARCHER in the Bazaar, Loch Emperor SHARD_SEA_EMPEROR. This cannot be guessed from the name, the shard data
 * knows it - by the code from the description ("ID C14") and by the name.
 */
class ShardBazaarIdTest {

    /** An excerpt of the shard data: code, name, ID in the Bazaar (just as they are in shardprices.json) */
    private static final String[] CODES = {"C14", "E20", "L9", "C13", "U10"};
    private static final String[] NAMES = {"Bogged", "Loch Emperor", "End Stone Protector", "Fly", "Field Mouse"};
    private static final String[] IDS = {"SHARD_SEA_ARCHER", "SHARD_SEA_EMPEROR", "SHARD_ENDSTONE_PROTECTOR", "SHARD_FLY", "SHARD_PEST"};

    private static Map<String, Map<String, String>> tables() {
        return ShardProfitData.tablesOf(CODES, NAMES, IDS);
    }

    // ------------------------------------------------------------------ the tables

    @Test
    void theCodeFindsTheBazaarIdTheUsersExample() {
        Map<String, String> byCode = tables().get("code");
        assertEquals("SHARD_SEA_ARCHER", byCode.get("C14"), "Bogged");
        assertEquals("SHARD_SEA_EMPEROR", byCode.get("E20"), "Loch Emperor");
        assertEquals("SHARD_ENDSTONE_PROTECTOR", byCode.get("L9"), "Endstone Protector");
        assertNull(byCode.get("X99"), "an unknown code");
    }

    @Test
    void theNameFindsTheBazaarIdWhateverTheSpelling() {
        Map<String, String> byName = tables().get("name");
        assertEquals("SHARD_SEA_ARCHER", byName.get(ShardProfitData.normalize("Bogged")));
        assertEquals("SHARD_SEA_EMPEROR", byName.get(ShardProfitData.normalize("Loch Emperor")));
        // "End Stone Protector" in the data, "Endstone Protector" in the game - and "END_STONE_PROTECTOR" from the guessed ID: all the same name
        assertEquals("SHARD_ENDSTONE_PROTECTOR", byName.get(ShardProfitData.normalize("Endstone Protector")));
        assertEquals("SHARD_ENDSTONE_PROTECTOR", byName.get(ShardProfitData.normalize("END_STONE_PROTECTOR")));
        assertEquals("SHARD_ENDSTONE_PROTECTOR", byName.get(ShardProfitData.normalize("End Stone Protector Shard")), "an appended Shard is dropped");
        assertEquals("SHARD_PEST", byName.get(ShardProfitData.normalize("field mouse")), "case does not matter");
    }

    @Test
    void anEntryWithoutANameOrAnIdIsLeftOut() {
        Map<String, Map<String, String>> t = ShardProfitData.tablesOf(new String[] {"A1", "A2", "A3"}, new String[] {"One", null, "Three"}, new String[] {"SHARD_ONE", "SHARD_TWO", ""});
        assertEquals(Map.of("A1", "SHARD_ONE"), t.get("code"));
        assertEquals(1, t.get("name").size());
    }

    @Test
    void whenTheFieldsDifferInLengthTheTablesAreEmpty() {
        // Between swapping the recipes and swapping the prices the arrays briefly have different lengths
        Map<String, Map<String, String>> t = ShardProfitData.tablesOf(new String[] {"A1", "A2"}, new String[] {"One"}, new String[] {"SHARD_ONE"});
        assertEquals(0, t.get("code").size());
        assertEquals(0, t.get("name").size());
    }

    @Test
    void ofTwoShardsWithTheSameNameTheFirstCounts() {
        Map<String, Map<String, String>> t = ShardProfitData.tablesOf(new String[] {"A1", "A2"}, new String[] {"Dupe", "dupe"}, new String[] {"SHARD_FIRST", "SHARD_SECOND"});
        assertEquals("SHARD_FIRST", t.get("name").get(ShardProfitData.normalize("Dupe")));
    }

    // ------------------------------------------------------------------ the tracker (ItemValue.canonicalShard)

    @Test
    void theGuessedIdBecomesTheRealOneThroughTheData() {
        Map<String, String> byName = tables().get("name");
        // The tracker guesses SHARD_BOGGED from the name; the data say what the Bazaar lists
        assertEquals("SHARD_SEA_ARCHER", ItemValue.shardIdFromData("SHARD_BOGGED", name -> byName.get(ShardProfitData.normalize(name)), id -> true));
        assertEquals("SHARD_SEA_EMPEROR", ItemValue.shardIdFromData("SHARD_LOCH_EMPEROR", name -> byName.get(ShardProfitData.normalize(name)), id -> true));
        assertEquals("SHARD_ENDSTONE_PROTECTOR", ItemValue.shardIdFromData("SHARD_END_STONE_PROTECTOR", name -> byName.get(ShardProfitData.normalize(name)), id -> true));
        assertEquals("SHARD_PEST", ItemValue.shardIdFromData("SHARD_FIELD_MOUSE", name -> byName.get(ShardProfitData.normalize(name)), id -> true));
    }

    @Test
    void anIdTheBazaarDoesNotCarryIsNotTaken() {
        Map<String, String> byName = tables().get("name");
        assertNull(ItemValue.shardIdFromData("SHARD_BOGGED", name -> byName.get(ShardProfitData.normalize(name)), id -> false),
                "if the ID from the data is not in the Bazaar, it stays with guessing and the letter distance");
    }

    @Test
    void anUnknownShardOrNoShardGivesNone() {
        Map<String, String> byName = tables().get("name");
        assertNull(ItemValue.shardIdFromData("SHARD_NEVER_HEARD_OF", name -> byName.get(ShardProfitData.normalize(name)), id -> true));
        assertNull(ItemValue.shardIdFromData("ENCHANTED_COAL", name -> "SHARD_X", id -> true), "not a shard ID");
        assertNull(ItemValue.shardIdFromData("SHARD_", name -> "SHARD_X", id -> true), "without a name");
        assertNull(ItemValue.shardIdFromData(null, name -> "SHARD_X", id -> true));
        assertNull(ItemValue.shardIdFromData("SHARD_BOGGED", name -> "", id -> true), "the data have an empty ID");
    }

    @Test
    void theDataAreAskedForTheNameAfterThePrefix() {
        String[] asked = new String[1];
        ItemValue.shardIdFromData("SHARD_LOCH_EMPEROR", name -> {
            asked[0] = name;
            return null;
        }, id -> true);
        assertEquals("LOCH_EMPEROR", asked[0]);
    }

    // ------------------------------------------------------------------ the names (BazaarIds)

    @Test
    void aNameWithShardAtTheEndAsksTheDataForTheRealId() {
        Map<String, String> byName = tables().get("name");
        assertEquals("SHARD_SEA_ARCHER", BazaarIds.shardDataId("Bogged Shard", name -> byName.get(ShardProfitData.normalize(name))));
        assertEquals("SHARD_SEA_EMPEROR", BazaarIds.shardDataId("§9Loch Emperor Shard", name -> byName.get(ShardProfitData.normalize(name))), "color codes do not interfere");
        assertEquals("SHARD_ENDSTONE_PROTECTOR", BazaarIds.shardDataId("Endstone Protector Shard", name -> byName.get(ShardProfitData.normalize(name))));
    }

    @Test
    void otherNamesAndUnknownShardsAreNotAskedOrGiveNone() {
        Map<String, String> byName = tables().get("name");
        assertNull(BazaarIds.shardDataId("Enchanted Coal", name -> "SHARD_X"), "not a shard: the data are not asked");
        assertNull(BazaarIds.shardDataId("Hyperion", name -> "SHARD_X"));
        assertNull(BazaarIds.shardDataId("Unknown Shard", name -> byName.get(ShardProfitData.normalize(name))));
        assertNull(BazaarIds.shardDataId(null, name -> "SHARD_X"));
        assertNull(BazaarIds.shardDataId("Bogged Shard", name -> null), "as long as the data are missing: no ID, it stays with the guessed ones");
    }

    @Test
    void theGuessedIdsStayAsTheFallback() {
        // Without data the derivation from the name stays as it was
        assertEquals(java.util.List.of("SHARD_BOGGED", "BOGGED_SHARD"), BazaarIds.derived("Bogged Shard").subList(0, 2));
    }
}
