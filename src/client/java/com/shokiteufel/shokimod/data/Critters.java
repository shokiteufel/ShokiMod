package com.shokiteufel.shokimod.data;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The 37 species of the Critterdex, with biome, rarity and number per run.
 *
 * Taken over from crittermod's Critters. The number is the point that is easily
 * overlooked: for most species one catch is enough, but some appear in a
 * fixed number and only count as done once all of them are caught.
 */
public final class Critters {

    /** One species. Number 0 means: the first catch is enough */
    public record Critter(String name, SafariBiome biome, Rarity rarity, int spawnQuota) {

        public Critter(String name, SafariBiome biome, Rarity rarity) {
            this(name, biome, rarity, 0);
        }

        public boolean hasQuota() {
            return spawnQuota > 0;
        }

        /** How often the species must be caught to count as done */
        public int required(boolean firstCatchIsEnough) {
            return firstCatchIsEnough || !hasQuota() ? 1 : spawnQuota;
        }
    }

    public enum Rarity {
        COMMON("§f"), UNCOMMON("§a"), RARE("§9"), EPIC("§5"), LEGENDARY("§6");

        private final String colourCode;

        Rarity(String colourCode) {
            this.colourCode = colourCode;
        }

        public String colourCode() {
            return colourCode;
        }
    }

    public static final List<Critter> ALL = List.of(
            new Critter("Foxtrot", SafariBiome.FOREST, Rarity.COMMON),
            new Critter("Bluebird", SafariBiome.FOREST, Rarity.UNCOMMON),
            new Critter("Honeybug", SafariBiome.FOREST, Rarity.UNCOMMON),
            new Critter("Treefrog", SafariBiome.FOREST, Rarity.UNCOMMON),
            new Critter("Woodchucker", SafariBiome.FOREST, Rarity.UNCOMMON),
            new Critter("Fluffling", SafariBiome.FOREST, Rarity.RARE),
            new Critter("Hideonfloor", SafariBiome.FOREST, Rarity.RARE),
            new Critter("Parakeet", SafariBiome.FOREST, Rarity.RARE),
            new Critter("Macaw", SafariBiome.FOREST, Rarity.LEGENDARY),

            new Critter("Cavernfish", SafariBiome.CAVERN, Rarity.COMMON),
            new Critter("Flitter", SafariBiome.CAVERN, Rarity.COMMON),
            new Critter("Shyworm", SafariBiome.CAVERN, Rarity.COMMON),
            new Critter("Driftling", SafariBiome.CAVERN, Rarity.UNCOMMON),
            new Critter("Chuckwalla", SafariBiome.CAVERN, Rarity.RARE),
            new Critter("Rockmite", SafariBiome.CAVERN, Rarity.RARE),
            new Critter("Scrappy", SafariBiome.CAVERN, Rarity.RARE),
            new Critter("Snoozle", SafariBiome.CAVERN, Rarity.RARE),
            new Critter("Gemzie", SafariBiome.CAVERN, Rarity.EPIC, 3),

            new Critter("Strongarm", SafariBiome.ICY, Rarity.COMMON),
            new Critter("Tepid", SafariBiome.ICY, Rarity.COMMON),
            new Critter("Polaris", SafariBiome.ICY, Rarity.UNCOMMON),
            new Critter("Shuddersquid", SafariBiome.ICY, Rarity.UNCOMMON),
            new Critter("Billygoat", SafariBiome.ICY, Rarity.RARE),
            new Critter("Mantis Shrimp", SafariBiome.ICY, Rarity.RARE),
            new Critter("Nozzlenose", SafariBiome.ICY, Rarity.RARE),
            new Critter("Troodon", SafariBiome.ICY, Rarity.RARE, 3),
            new Critter("Wumpa", SafariBiome.ICY, Rarity.LEGENDARY, 1),

            new Critter("Areita", SafariBiome.HAUNTED, Rarity.UNCOMMON),
            new Critter("Bloodbat", SafariBiome.HAUNTED, Rarity.UNCOMMON),
            new Critter("Duplico", SafariBiome.HAUNTED, Rarity.UNCOMMON),
            new Critter("Gazer", SafariBiome.HAUNTED, Rarity.UNCOMMON, 4),
            new Critter("Litterbug", SafariBiome.HAUNTED, Rarity.UNCOMMON),
            new Critter("Solsnatcher", SafariBiome.HAUNTED, Rarity.UNCOMMON),
            new Critter("Gimmiegold", SafariBiome.HAUNTED, Rarity.RARE),
            new Critter("Hideonwall", SafariBiome.HAUNTED, Rarity.RARE),
            new Critter("Hideyho", SafariBiome.HAUNTED, Rarity.RARE, 1),
            new Critter("Doomspiral", SafariBiome.HAUNTED, Rarity.LEGENDARY, 1));

    private static final Map<String, Critter> BY_NAME = new LinkedHashMap<>();
    private static final Map<SafariBiome, List<Critter>> BY_BIOME = new EnumMap<>(SafariBiome.class);
    /**
     * By name length, descending. When searching in running text the longest name
     * has to be checked first, otherwise "Hideonwall" does not swallow the hit "Hideonfloor",
     * but shorter names would get stuck inside longer ones.
     */
    private static final List<Critter> BY_NAME_LENGTH_DESC;

    static {
        for (Critter critter : ALL) {
            BY_NAME.put(critter.name().toLowerCase(Locale.ROOT), critter);
            BY_BIOME.computeIfAbsent(critter.biome(), b -> new ArrayList<>()).add(critter);
        }
        for (SafariBiome biome : SafariBiome.values()) {
            BY_BIOME.putIfAbsent(biome, List.of());
        }
        List<Critter> sorted = new ArrayList<>(ALL);
        sorted.sort(Comparator.comparingInt((Critter c) -> c.name().length()).reversed());
        BY_NAME_LENGTH_DESC = List.copyOf(sorted);
    }

    private Critters() {
    }

    public static int total() {
        return ALL.size();
    }

    public static List<Critter> inBiome(SafariBiome biome) {
        return BY_BIOME.getOrDefault(biome, List.of());
    }

    public static int totalIn(SafariBiome biome) {
        return inBiome(biome).size();
    }

    public static Critter byName(String name) {
        return name == null ? null : BY_NAME.get(name.trim().toLowerCase(Locale.ROOT));
    }

    /** The first species whose name occurs in the text - longest first */
    public static Critter findIn(String text) {
        if (text == null) return null;
        String haystack = text.toLowerCase(Locale.ROOT);
        for (Critter critter : BY_NAME_LENGTH_DESC) {
            if (haystack.contains(critter.name().toLowerCase(Locale.ROOT))) return critter;
        }
        return null;
    }
}
