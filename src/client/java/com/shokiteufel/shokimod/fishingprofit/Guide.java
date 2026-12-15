package com.shokiteufel.shokimod.fishingprofit;

import com.shokiteufel.shokimod.fishingprofit.GameData.Creature;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

/** What raises Tracking and Magic Find at one spot: shards with what is still missing, baits, pets and Bestiary tiers */
public final class Guide {

    /** One line; id and count say what to buy on the bazaar, for the cost, "known" whether the level was read. A headline only has a name and a note */
    public record Row(boolean head, String source, String effect, String bonus, String applies, String amount, String id, int count, boolean known) {
    }

    /** Shards per level, level 1 to 10, by the rarity of the shard */
    private static final Map<String, int[]> STEPS = Map.of(
            "COMMON", new int[] {1, 3, 5, 6, 7, 8, 10, 14, 18, 24}, "UNCOMMON", new int[] {1, 2, 3, 4, 5, 6, 7, 8, 12, 16},
            "RARE", new int[] {1, 2, 3, 3, 4, 4, 5, 6, 8, 12}, "EPIC", new int[] {1, 1, 2, 2, 3, 3, 4, 4, 5, 7},
            "LEGENDARY", new int[] {1, 1, 1, 2, 2, 2, 3, 3, 4, 5});

    /** Mob type, then shard and attribute that give Magic Find on it; every one of these shards is rare */
    private static final String[][] TYPE_SHARDS = {
            {"Magmatic", "Lava Flame", "Blazing Fortune"}, {"Frozen", "Billygoat", "Frozen Fortune"}, {"Animal", "Wild Hog", "Animal Fortune"},
            {"Arthropod", "Black Widow", "Arthropod Fortune"}, {"Subterranean", "Chuckwalla", "Subterranean Fortune"}, {"Undead", "Drowned", "Undead Fortune"},
            {"Aquatic", "Giant Water Bug", "Aquatic Fortune"}, {"Critter", "Hewver", "Critter Fortune"}, {"Woodland", "Hideonfloor", "Woodland Fortune"},
            {"Arcane", "Hideonwall", "Arcane Fortune"}, {"Elusive", "Hideyho", "Elusive Fortune"}, {"Cubic", "Hivethief", "Cubic Fortune"},
            {"Airborne", "Parakeet", "Flying Fortune"}, {"Construct", "Wiki Tiki", "Construct Fortune"}, {"Mythological", "Minotaur", "Mythological Fortune"}
    };

    private static final String ECHOED = "+5 (+6.5 with echo)";

    private final Profile profile;
    private final List<Row> rows = new ArrayList<>();

    private Guide(Profile profile) {
        this.profile = profile;
    }

    private void head(String text, String note) {
        rows.add(new Row(true, text, "", "", note, "", "", 0, true));
    }

    private void item(String source, String effect, String bonus, String applies, String amount) {
        rows.add(new Row(false, source, effect, bonus, applies, amount, "", 0, true));
    }

    private void shard(String name, String attribute, String rarity, String bonus, String applies) {
        int level = profile.levelOf(attribute);
        int missing = 0;
        int[] steps = STEPS.get(rarity);
        for (int i = Math.max(0, level); i < steps.length; i++) missing += steps[i];
        String amount = level < 0 ? "not read, " + missing + " in total" : level >= 10 ? "level 10, done" : "level " + level + ", " + missing + " to go";
        rows.add(new Row(false, name + " Shard", attribute, bonus, applies, amount, shardId(name), missing, level >= 0));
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

    private static String names(List<Creature> list) {
        List<String> names = list.stream().map(Creature::label).distinct().toList();
        return names.size() > 4 ? String.join(", ", names.subList(0, 4)) + " +" + (names.size() - 4) : String.join(", ", names);
    }

    private static List<Creature> only(List<Creature> list, Predicate<Creature> wanted) {
        return list.stream().filter(wanted).toList();
    }

    public static List<Row> rows(Calc calc, Profile profile, Calc.Spot spot, Calc.Rig rig) {
        Guide guide = new Guide(profile);
        guide.fill(calc, spot, calc.chances(spot, rig).keySet().stream().sorted(Comparator.comparing(Creature::label)).toList());
        return guide.rows;
    }

    private void fill(Calc calc, Calc.Spot spot, List<Creature> creatures) {
        List<Creature> elusive = only(creatures, c -> c.is("Elusive"));
        head("Tracking", elusive.isEmpty() ? "only works on Elusive creatures: none here" : "only works on Elusive: " + names(elusive));
        if (!elusive.isEmpty()) {
            shard("Dodo", "Tracking", "LEGENDARY", ECHOED, "everywhere");
            shard("Doomspiral", "Echo of Tracking", "LEGENDARY", "tracker shards +20%", "all tracker shards");
            shard("Tiamat", "Echo of Echoes", "LEGENDARY", "echo +50%", "all echo shards");
            if (spot.fishingIsland()) shard("Nozzlenose", "Underwater Tracker", "RARE", ECHOED, "Bayou, Lotus Atoll");
            if (spot.foragingIsland()) shard("Fluffling", "Foraging Tracker", "RARE", ECHOED, "foraging islands");
            if (spot.mining()) shard("Rockmite", "Cavernous Tracker", "RARE", ECHOED, "mining islands");
            if (spot.combat()) shard("Badger", "Battle Tracker", "RARE", ECHOED, "combat islands");
            for (Creature c : elusive) {
                switch (c.name) {
                    case "Titanoboa" -> shard("Water Snake", "Titanoboa Tracker", "UNCOMMON", ECHOED, "Titanoboa");
                    case "Yeti" -> shard("Shuddersquid", "Yeti Tracker", "UNCOMMON", ECHOED, "Yeti");
                    case "Wiki Tiki" -> shard("Sneaky Tiki", "Tiki Tracker", "UNCOMMON", ECHOED, "Wiki Tiki");
                    default -> {
                    }
                }
            }
            item("Whale Bait", "Bait", "+25", "all Elusive", "1 per catch");
            List<Creature> legendary = only(elusive, c -> c.rarity.equals("LEGENDARY"));
            List<Creature> mythic = only(elusive, c -> c.rarity.equals("MYTHIC"));
            if (!legendary.isEmpty()) item("Legendary Bait", "Bait", "+25", names(legendary), "1 per catch");
            if (!mythic.isEmpty()) item("Mythic Bait", "Bait", "+25", names(mythic), "1 per catch");
            if (spot.pools().contains("Winter")) item("Baby Yeti Pet (Mythic)", "Family Gathering", "+10", "Jerry's Workshop", "level 100");
            item("Bobbin' Time V", "Enchant on armor", "+20, also Magic Find", "sea creatures", "4 pieces, 5 bobbers close by");

            head("Tracking: base value", "already in the number of your stat menu");
            item("Brain Food", "eaten once each", "+5", "everywhere", "5");
            item("Enderman Slayer 9", "Slayer level", "+5", "everywhere", "level 9");
            item("Celestial Mason Jar", "Mixin", "+5", "everywhere", "while it lasts");
            item("Beacon V", "Beacon stat", "+2.5", "everywhere", "level 5");
            item("Beastslayer's Codex (Mythic)", "Accessory", "+2", "everywhere", "1");
            item("Diana's Bookshelf", "once", "+1", "everywhere", "1");
            item("Hephaestus Century Cake", "48 hours", "+1", "everywhere", "1");
            item("Future Calories Talisman", "Accessory", "+0.5", "everywhere", "1");
            item("Scorched Power Crystal", "in the Beacon", "+0.5", "everywhere", "1");
            item("Mayor Aura / Diana", "during their term", "+25 / +10", "everywhere", "");
        }

        head("Magic Find: shards", "");
        shard("Cinderbat", "Magic Find", "LEGENDARY", "+5", "everywhere");
        if (spot.fishingIsland()) shard("Giant Isopod", "Fisher's Fortune", "EPIC", "+5", "Bayou, Lotus Atoll");
        if (spot.foragingIsland()) shard("Silkbreeze", "Forager's Fortune", "EPIC", "+5", "foraging islands");
        for (String[] type : TYPE_SHARDS) {
            List<Creature> hit = only(creatures, c -> c.is(type[0]));
            if (!hit.isEmpty()) shard(type[1], type[2], "RARE", "+5", type[0] + ": " + names(hit));
        }

        head("Sea Creature Chance and Fishing Speed", "more catches: already part of your hooks per hour");
        shard("Bogged", "Creature Fisher", "COMMON", "+5 Sea Creature Chance", "everywhere");
        shard("Water Hydra", "Fishing Speed", "EPIC", "+30 Fishing Speed", "everywhere");
        if (spot.fishingIsland()) shard("Tepid", "Lake Fishing", "COMMON", "+30 Fishing Speed", "Bayou, Lotus Atoll");
        if (spot.foragingIsland()) shard("Verdant", "Forest Fishing", "COMMON", "+30 Fishing Speed", "foraging islands");
        if (spot.mining()) shard("Cavernfish", "Cave Fishing", "COMMON", "+30 Fishing Speed", "mining islands");

        head("Magic Find: pet and armor", "");
        List<Creature> winter = only(creatures, c -> c.pool.equals("Winter"));
        List<Creature> sharks = only(creatures, c -> c.pool.equals("Shark"));
        if (!winter.isEmpty()) item("Baby Yeti Pet", "level 100", "+10", names(winter), "1");
        if (!sharks.isEmpty()) item("Megalodon Pet (Legendary)", "level 100", "+10", names(sharks), "1");
        item("Bobbin' Time V", "Enchant on armor", "+20, also Tracking", "sea creatures", "4 pieces, 5 bobbers close by");

        head("Magic Find: Bestiary", "+3 per tier, only on that creature");
        for (Creature c : creatures) {
            if (c.maxTier <= 0) continue;
            boolean known = profile.bestiary.containsKey(Profile.key(c.label()));
            int tier = calc.tier(c);
            item(c.label(), "kills", "+" + 3 * c.maxTier, "", !known ? "not read, highest is " + c.maxTier : tier >= c.maxTier ? "tier " + tier + ", done" : "tier " + tier + " of " + c.maxTier);
        }
    }
}
