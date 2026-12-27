package com.shokiteufel.shokimod.minion;

import com.google.gson.Gson;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * The game values of the minions from {@code assets/shokimod/minions.json}, shipped with the mod (iron and gold ore count as ingots): seconds between actions per tier, drops per
 * harvest, what each tier costs and what a Super Compactor 3000 makes of a drop. Plain game numbers, checked against NotEnoughUpdates-REPO and
 * the community data of Herodirk's Minion Calculator.
 */
public final class MinionData {

    private static final String FILE = "/assets/shokimod/minions.json";

    public static final class Compact {
        public String into = "";
        public double per = 160;
        public double amount = 1;
    }

    public static final class Minion {
        public String id = "";
        public String name = "";
        /** The item the minion is known by: a vanilla item ("minecraft:...") or a SkyBlock id */
        public String icon = "";
        /** How many items its own inventory holds, tier 1 first */
        public int[] storage = new int[0];
        /** Seconds between two actions, tier 1 first */
        public double[] speed = new double[0];
        /** Items per harvest, by Bazaar id */
        public Map<String, Double> drops = Map.of();
        /** What the step to each tier costs, tier 1 first; "COIN" is plain coins */
        public List<Map<String, Double>> costs = List.of();
        public Map<String, Compact> compact = Map.of();
        /** Kinds the island boosts ask for: mining_minion, farming_crop_minion, farm_animal_minion, foraging_minion, winter_minion */
        public List<String> tags = List.of();

        public int maxTier() {
            return speed.length;
        }
    }

    /** The collection an item counts for and what its last tier asks for */
    public static final class Collection {
        public String id = "";
        public double max;
    }

    public Map<String, Collection> collections = Map.of();
    /** What the compactor makes of the items only an upgrade brings */
    public Map<String, Compact> compact = Map.of();
    public List<Minion> minions = List.of();

    private static MinionData loaded;

    public static synchronized MinionData get() {
        if (loaded == null) {
            try (InputStream in = MinionData.class.getResourceAsStream(FILE)) {
                if (in == null) throw new IOException(FILE + " is missing in the jar");
                try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                    loaded = new Gson().fromJson(reader, MinionData.class);
                }
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
        return loaded;
    }
}
