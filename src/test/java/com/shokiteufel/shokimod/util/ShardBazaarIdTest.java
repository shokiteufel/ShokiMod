package com.shokiteufel.shokimod.util;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Shards, die der Basar unter einem anderen Namen fuehrt als das Spiel zeigt (Meldung des Users, 28.11.: Bogged, Loch Emperor und Endstone Protector hatten in der Hunting Box "no price",
 * Bogged und Loch Emperor im Tracker schon immer ein "?"): Bogged ist im Basar SHARD_SEA_ARCHER, Loch Emperor SHARD_SEA_EMPEROR. Aus dem Namen laesst sich das nicht raten, die Shard-Daten
 * kennen es - nach dem Code aus der Beschreibung ("ID C14") und nach dem Namen.
 */
class ShardBazaarIdTest {

    /** Ein Ausschnitt der Shard-Daten: Code, Name, Kennung im Basar (so, wie sie in shardprices.json stehen) */
    private static final String[] CODES = {"C14", "E20", "L9", "C13", "U10"};
    private static final String[] NAMES = {"Bogged", "Loch Emperor", "End Stone Protector", "Fly", "Field Mouse"};
    private static final String[] IDS = {"SHARD_SEA_ARCHER", "SHARD_SEA_EMPEROR", "SHARD_ENDSTONE_PROTECTOR", "SHARD_FLY", "SHARD_PEST"};

    private static Map<String, Map<String, String>> tables() {
        return ShardProfitData.tablesOf(CODES, NAMES, IDS);
    }

    // ------------------------------------------------------------------ die Tabellen

    @Test
    void theCodeFindsTheBazaarIdTheUsersExample() {
        Map<String, String> byCode = tables().get("code");
        assertEquals("SHARD_SEA_ARCHER", byCode.get("C14"), "Bogged");
        assertEquals("SHARD_SEA_EMPEROR", byCode.get("E20"), "Loch Emperor");
        assertEquals("SHARD_ENDSTONE_PROTECTOR", byCode.get("L9"), "Endstone Protector");
        assertNull(byCode.get("X99"), "ein unbekannter Code");
    }

    @Test
    void theNameFindsTheBazaarIdWhateverTheSpelling() {
        Map<String, String> byName = tables().get("name");
        assertEquals("SHARD_SEA_ARCHER", byName.get(ShardProfitData.normalize("Bogged")));
        assertEquals("SHARD_SEA_EMPEROR", byName.get(ShardProfitData.normalize("Loch Emperor")));
        // "End Stone Protector" in den Daten, "Endstone Protector" im Spiel - und "END_STONE_PROTECTOR" aus der geratenen Kennung: alles derselbe Name
        assertEquals("SHARD_ENDSTONE_PROTECTOR", byName.get(ShardProfitData.normalize("Endstone Protector")));
        assertEquals("SHARD_ENDSTONE_PROTECTOR", byName.get(ShardProfitData.normalize("END_STONE_PROTECTOR")));
        assertEquals("SHARD_ENDSTONE_PROTECTOR", byName.get(ShardProfitData.normalize("End Stone Protector Shard")), "ein angehaengtes Shard faellt weg");
        assertEquals("SHARD_PEST", byName.get(ShardProfitData.normalize("field mouse")), "Gross und Klein egal");
    }

    @Test
    void anEntryWithoutANameOrAnIdIsLeftOut() {
        Map<String, Map<String, String>> t = ShardProfitData.tablesOf(new String[] {"A1", "A2", "A3"}, new String[] {"One", null, "Three"}, new String[] {"SHARD_ONE", "SHARD_TWO", ""});
        assertEquals(Map.of("A1", "SHARD_ONE"), t.get("code"));
        assertEquals(1, t.get("name").size());
    }

    @Test
    void whenTheFieldsDifferInLengthTheTablesAreEmpty() {
        // Zwischen dem Tausch der Rezepte und dem der Preise sind die Felder kurz verschieden lang
        Map<String, Map<String, String>> t = ShardProfitData.tablesOf(new String[] {"A1", "A2"}, new String[] {"One"}, new String[] {"SHARD_ONE"});
        assertEquals(0, t.get("code").size());
        assertEquals(0, t.get("name").size());
    }

    @Test
    void ofTwoShardsWithTheSameNameTheFirstCounts() {
        Map<String, Map<String, String>> t = ShardProfitData.tablesOf(new String[] {"A1", "A2"}, new String[] {"Dupe", "dupe"}, new String[] {"SHARD_FIRST", "SHARD_SECOND"});
        assertEquals("SHARD_FIRST", t.get("name").get(ShardProfitData.normalize("Dupe")));
    }

    // ------------------------------------------------------------------ der Tracker (ItemValue.canonicalShard)

    @Test
    void theGuessedIdBecomesTheRealOneThroughTheData() {
        Map<String, String> byName = tables().get("name");
        // Der Tracker raet SHARD_BOGGED aus dem Namen; die Daten sagen, was der Basar fuehrt
        assertEquals("SHARD_SEA_ARCHER", ItemValue.shardIdFromData("SHARD_BOGGED", name -> byName.get(ShardProfitData.normalize(name)), id -> true));
        assertEquals("SHARD_SEA_EMPEROR", ItemValue.shardIdFromData("SHARD_LOCH_EMPEROR", name -> byName.get(ShardProfitData.normalize(name)), id -> true));
        assertEquals("SHARD_ENDSTONE_PROTECTOR", ItemValue.shardIdFromData("SHARD_END_STONE_PROTECTOR", name -> byName.get(ShardProfitData.normalize(name)), id -> true));
        assertEquals("SHARD_PEST", ItemValue.shardIdFromData("SHARD_FIELD_MOUSE", name -> byName.get(ShardProfitData.normalize(name)), id -> true));
    }

    @Test
    void anIdTheBazaarDoesNotCarryIsNotTaken() {
        Map<String, String> byName = tables().get("name");
        assertNull(ItemValue.shardIdFromData("SHARD_BOGGED", name -> byName.get(ShardProfitData.normalize(name)), id -> false),
                "steht die Kennung der Daten nicht im Basar, bleibt es beim Raten und beim Buchstabenabstand");
    }

    @Test
    void anUnknownShardOrNoShardGivesNone() {
        Map<String, String> byName = tables().get("name");
        assertNull(ItemValue.shardIdFromData("SHARD_NEVER_HEARD_OF", name -> byName.get(ShardProfitData.normalize(name)), id -> true));
        assertNull(ItemValue.shardIdFromData("ENCHANTED_COAL", name -> "SHARD_X", id -> true), "keine Shard-Kennung");
        assertNull(ItemValue.shardIdFromData("SHARD_", name -> "SHARD_X", id -> true), "ohne Namen");
        assertNull(ItemValue.shardIdFromData(null, name -> "SHARD_X", id -> true));
        assertNull(ItemValue.shardIdFromData("SHARD_BOGGED", name -> "", id -> true), "die Daten haben eine leere Kennung");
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

    // ------------------------------------------------------------------ die Namen (BazaarIds)

    @Test
    void aNameWithShardAtTheEndAsksTheDataForTheRealId() {
        Map<String, String> byName = tables().get("name");
        assertEquals("SHARD_SEA_ARCHER", BazaarIds.shardDataId("Bogged Shard", name -> byName.get(ShardProfitData.normalize(name))));
        assertEquals("SHARD_SEA_EMPEROR", BazaarIds.shardDataId("§9Loch Emperor Shard", name -> byName.get(ShardProfitData.normalize(name))), "Farbcodes stoeren nicht");
        assertEquals("SHARD_ENDSTONE_PROTECTOR", BazaarIds.shardDataId("Endstone Protector Shard", name -> byName.get(ShardProfitData.normalize(name))));
    }

    @Test
    void otherNamesAndUnknownShardsAreNotAskedOrGiveNone() {
        Map<String, String> byName = tables().get("name");
        assertNull(BazaarIds.shardDataId("Enchanted Coal", name -> "SHARD_X"), "kein Shard: die Daten werden nicht gefragt");
        assertNull(BazaarIds.shardDataId("Hyperion", name -> "SHARD_X"));
        assertNull(BazaarIds.shardDataId("Unknown Shard", name -> byName.get(ShardProfitData.normalize(name))));
        assertNull(BazaarIds.shardDataId(null, name -> "SHARD_X"));
        assertNull(BazaarIds.shardDataId("Bogged Shard", name -> null), "solange die Daten fehlen: keine Kennung, es bleibt bei den geratenen");
    }

    @Test
    void theGuessedIdsStayAsTheFallback() {
        // Ohne Daten bleibt die Ableitung aus dem Namen, wie sie war
        assertEquals(java.util.List.of("SHARD_BOGGED", "BOGGED_SHARD"), BazaarIds.derived("Bogged Shard").subList(0, 2));
    }
}
