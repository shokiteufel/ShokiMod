package com.shokiteufel.shokimod.fishingprofit;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What the Hypixel SkyBlock Wiki says about sea creatures, their drops and treasure: {@code assets/shokimod/fishing-profit.json}, shipped with the mod */
public final class GameData {

    private static final String FILE = "/assets/shokimod/fishing-profit.json";
    public static final List<String> RARITIES = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC");

    public static final class Drop {
        public String item = "";
        public String id = "";
        public double count;
        public double chance;
        public boolean noMf;
        public boolean dye;
    }

    public static final class Creature {
        public String name = "";
        public String rarity = "";
        public String pool = "";
        public boolean lava;
        public boolean elusive;
        public double weight;
        /** Full health, for the loot share limit */
        public double health;
        /** Its health is a number of hits */
        public boolean shielded;
        /** Chance that ignores the weight table (needs a certain bait or place), 0 = weighted */
        @SerializedName("fixed")
        public double fixedChance;
        public String needs = "";
        public String shard = "";
        /** Rarity of that shard, decides which karma attribute applies */
        public String shardRarity = "";
        public List<Drop> drops = List.of();
        public List<String> types = List.of();
        /** Highest Bestiary tier of the creature */
        public int maxTier;

        public String label() {
            return name.replace(" (mob)", "");
        }

        /** Does one of its types start with this word? Upper and lower case do not matter */
        public boolean is(String type) {
            for (String own : types) {
                if (own.regionMatches(true, 0, type, 0, type.length())) return true;
            }
            return false;
        }
    }

    /** One entry of a treasure table: catches of one quality are drawn by weight */
    public static final class Treasure {
        public String item = "";
        public String id = "";
        public double count;
        public String quality = "";
        public double weight;

        static Treasure of(String item, String id, double weight) {
            Treasure t = new Treasure();
            t.item = item;
            t.id = id;
            t.count = 1;
            t.weight = weight;
            return t;
        }
    }

    public String updated = "";
    public Map<String, Double> npc = new HashMap<>();
    public List<Creature> creatures = List.of();
    public Map<String, List<Treasure>> treasure = new HashMap<>();
    /** IDs of the items that places and attributes add to treasure pools, by name */
    public Map<String, String> extras = new HashMap<>();

    private static GameData loaded;

    public static synchronized GameData get() {
        if (loaded == null) {
            try (InputStream in = GameData.class.getResourceAsStream(FILE)) {
                if (in == null) throw new IOException(FILE + " is missing in the jar");
                try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                    loaded = new Gson().fromJson(reader, GameData.class);
                }
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
        return loaded;
    }

    /** The creature with this label, or null */
    public Creature creature(String label) {
        for (Creature c : creatures) {
            if (c.label().equals(label)) return c;
        }
        return null;
    }
}
