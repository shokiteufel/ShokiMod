package com.shokiteufel.shokimod.fishingprofit;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** The bazaar ids of the attribute shards */
public final class Guide {

    private Guide() {
    }

    /** The bazaar writes two of them differently from the game */
    static String shardId(String name) {
        return name.equals("Cinderbat") ? "SHARD_CINDER_BAT" : name.equals("Bogged") ? "SHARD_SEA_ARCHER" : "SHARD_" + name.toUpperCase(Locale.ROOT).replace(' ', '_');
    }

    /** Every shard behind an attribute of the calculation: bazaar id to name */
    static Map<String, String> shardIds() {
        Map<String, String> ids = new HashMap<>();
        for (String[] pair : Profile.SHARDS) ids.put(shardId(pair[1]), pair[1] + " Shard");
        return ids;
    }
}
