package com.shokiteufel.shokimod.fishingprofit;

import com.shokiteufel.shokimod.fishingprofit.Sources.Effect;
import com.shokiteufel.shokimod.fishingprofit.Sources.Item;
import com.shokiteufel.shokimod.fishingprofit.Sources.Place;
import com.shokiteufel.shokimod.fishingprofit.Sources.Reforge;
import com.shokiteufel.shokimod.fishingprofit.Sources.Source;

import java.util.ArrayList;
import java.util.List;

/**
 * Every source of the fishing and hunting stats, as the Hypixel SkyBlock Wiki lists them (December 2026): shards, consumables, other sources, gear and reforges.
 * Only the table; what it adds up to is calculated in {@link Sources}.
 */
final class SourceTable {

    private SourceTable() {
    }

    private static Effect e(int stat, double... values) {
        return new Effect(stat, "", values);
    }

    /** An effect that only counts under a condition, see {@link Sources#holds} */
    private static Effect when(String only, int stat, double... values) {
        return new Effect(stat, only, values);
    }

    private static int steps(Effect[] effects) {
        int max = 1;
        for (Effect effect : effects) max = Math.max(max, effect.values().length);
        return max;
    }

    private static Source shard(String shard, String attribute, Effect... effects) {
        Source source = new Source("shard:" + attribute, attribute, Source.SHARD, shard, 10, effects);
        source.attribute = attribute;
        return source;
    }

    private static Source use(String name, String note, Effect... effects) {
        return new Source("use:" + name, name, Source.CONSUMABLE, note, steps(effects), effects);
    }

    private static Source other(String name, String note, Effect... effects) {
        return new Source("other:" + name, name, Source.OTHER, note, steps(effects), effects);
    }

    /** A skill tree perk that starts with a base and grows with every level */
    private static double[] rising(double base, double each) {
        double[] values = new double[41];
        for (int i = 0; i < values.length; i++) values[i] = base + each * (i + 1);
        return values;
    }

    private static Source steps(String[] steps, String note, Effect... effects) {
        Source source = other(steps[steps.length - 1], note, effects);
        source.steps = steps;
        return source;
    }

    private static Source perLevel(String name, int max, String note, Effect... effects) {
        Source source = other(name, note, effects);
        source.max = max;
        return source;
    }

    /** Baits do not stand in the game's stat menu and are not raised by Bobbin' Time */
    private static Source bait(String name, String note, Effect... effects) {
        Source source = one("bait", use(name, note, effects));
        source.outside = true;
        return source;
    }

    private static Source stew(String name, String type) {
        return use(name, "Witches Stew, permanent", when("type:" + type, Stat.MF, 1));
    }

    private static Source one(String kind, Source source) {
        source.one = kind;
        return source;
    }

    private static Source fortune(String shard, String attribute, String type) {
        return shard(shard, attribute, when("type:" + type, Stat.MF, 0.5));
    }

    private static Source beacon(String name, int stat, double... values) {
        Source source = other(name, "one effect at a time", e(stat, values));
        String[] levels = {"I", "II", "III", "IV", "V", "V Scorched"};
        source.steps = new String[levels.length];
        for (int i = 0; i < levels.length; i++) source.steps[i] = name.replace("Beacon", "Beacon " + levels[i]);
        return source;
    }

    private static Item[] set(String[] names, int rarity, int stars, int gems, Effect... effects) {
        Item[] out = new Item[4];
        for (int i = 0; i < 4; i++) out[i] = new Item(Sources.ARMOR_SLOTS.get(i), names[i], rarity, stars, gems, effects);
        return out;
    }

    private static Item[] armor(String set, int rarity, int stars, int gems, Effect... effects) {
        return set(new String[] {set + " Helmet", set + " Chestplate", set + " Leggings", set + " Boots"}, rarity, stars, gems, effects);
    }

    private static Item piece(String slot, String name, int rarity, int stars, int gems, Effect... effects) {
        return new Item(slot, name, rarity, stars, gems, effects);
    }

    private static List<Item> items(Object... parts) {
        List<Item> out = new ArrayList<>();
        for (Object part : parts) {
            if (part instanceof Item item) out.add(item);
            else out.addAll(List.of((Item[]) part));
        }
        return List.copyOf(out);
    }

    private static Reforge reforge(String kind, String name, Effect... effects) {
        return new Reforge(kind, name, "", effects);
    }

    private static Reforge salty() {
        return new Reforge("rod", "Salty", "jerry", new Effect[] {e(Stat.SCC, 0.5, 1, 1.5, 2, 3, 4)});
    }

    private static Place place(String name, double cap, String tags, double[] mild, double[] extreme) {
        return new Place(name, cap, List.of(tags.split(" ")), mild, extreme);
    }

    private static double[] w(double... values) {
        return values;
    }

    private static final double[] CALM = new double[5];

    static final List<Place> PLACES = List.of(
            place("Backwater Bayou", 200, "fishing bayou", w(25, 2.5, 0, 0, 1), w(50, 5, 0, 0, 2.5)),
            place("Lotus Atoll", 250, "fishing lotus", w(25, 2.5, 0, 2.5, 0), w(50, 5, 0, 5, 0)),
            place("Moonglade Marsh", 300, "foraging", w(25, 2.5, 0, 0, 0), w(50, 5, 0, 0, 0)),
            place("Torrhus Canyon", 300, "foraging", CALM, CALM),
            place("Jerry's Workshop", 300, "jerry", w(25, 5, 0, 0, 2.5), w(50, 10, 0, 0, 5)),
            place("Hub", 100, "hub", CALM, CALM),
            place("The Farming Islands", 300, "farming", CALM, CALM),
            place("Spider's Den", 300, "combat", w(25, 2.5, 0, 0, 0), w(50, 5, 0, 0, 0)),
            place("Crimson Isle", 350, "combat crimson", w(25, 0, 0, 2.5, 0), w(50, 0, 0, 5, 0)),
            place("Dwarven Mines", 300, "mining", w(25, 0, 0, 0, 0), w(50, 0, 0, 0, 0)),
            place("Glacite Tunnels", 300, "mining glacite", w(25, 0, 0, 0, 0), w(50, 0, 0, 0, 0)),
            place("Crystal Hollows", 300, "mining hollows", w(25, 0, 0, 0, 0), w(50, 0, 0, 0, 0)),
            place("Private Island / Garden", 300, "home", CALM, CALM));

    static final List<Source> ALL = List.of(new Source[] {
            // Shards: fishing stats
            shard("Water Hydra", "Fishing Speed", e(Stat.FS, 3)),
            shard("Tepid", "Lake Fishing", when("fishing", Stat.FS, 3)),
            shard("Verdant", "Forest Fishing", when("foraging", Stat.FS, 3)),
            shard("Cavernfish", "Cave Fishing", when("mining", Stat.FS, 3)),
            shard("Bogged", "Creature Fisher", e(Stat.SCC, 0.5)),
            shard("Titanoboa", "Bayou Hook", when("fishing", Stat.DHC, 0.5)),
            shard("Nessie", "Loch Hook", when("foraging", Stat.DHC, 0.5)),
            shard("Lord Jawbus", "Crimson Hook", when("combat", Stat.DHC, 0.5)),
            shard("Fire Eel", "Trophy Hunter", e(Stat.TPC, 2)),
            shard("Lotusfish", "Lotus Trophy", when("lotus", Stat.TPC, 1)),
            shard("Ghost Crab", "Treasure Fisher", e(Stat.TRC, 0.1)),
            shard("Cheeky Tiki", "Bayou Treasure", when("bayou", Stat.TRC, 0.1)),
            // Shards: Magic Find
            shard("Cinderbat", "Magic Find", e(Stat.MF, 0.5)),
            shard("Giant Isopod", "Fisher's Fortune", when("fishing", Stat.MF, 0.5)),
            shard("Silkbreeze", "Forager's Fortune", when("foraging", Stat.MF, 0.5)),
            fortune("Giant Water Bug", "Aquatic Fortune", "Aquatic"), fortune("Lava Flame", "Blazing Fortune", "Magmatic"),
            fortune("Wild Hog", "Animal Fortune", "Animal"), fortune("Hideyho", "Elusive Fortune", "Elusive"),
            fortune("Billygoat", "Frozen Fortune", "Frozen"), fortune("Black Widow", "Arthropod Fortune", "Arthropod"),
            fortune("Drowned", "Undead Fortune", "Undead"), fortune("Chuckwalla", "Subterranean Fortune", "Subterranean"),
            fortune("Hivethief", "Cubic Fortune", "Cubic"), fortune("Hideonwall", "Arcane Fortune", "Arcane"),
            fortune("Wiki Tiki", "Construct Fortune", "Construct"), fortune("Parakeet", "Flying Fortune", "Airborne"),
            fortune("Hideonfloor", "Woodland Fortune", "Woodland"), fortune("Hewver", "Critter Fortune", "Critter"),
            fortune("Minotaur", "Mythological Fortune", "Mythological"),
            // Shards: Tracking; the echoes make the others stronger
            shard("Dodo", "Tracking", e(Stat.TRACK, 0.5)),
            shard("Nozzlenose", "Underwater Tracker", when("fishing", Stat.TRACK, 0.5)),
            shard("Fluffling", "Foraging Tracker", when("foraging", Stat.TRACK, 0.5)),
            shard("Rockmite", "Cavernous Tracker", when("mining", Stat.TRACK, 0.5)),
            shard("Badger", "Battle Tracker", when("combat", Stat.TRACK, 0.5)),
            shard("Water Snake", "Titanoboa Tracker", when("name:Titanoboa", Stat.TRACK, 0.5)),
            shard("Shuddersquid", "Yeti Tracker", when("name:Yeti", Stat.TRACK, 0.5)),
            shard("Sneaky Tiki", "Tiki Tracker", when("name:Wiki Tiki", Stat.TRACK, 0.5)),
            shard("Doomspiral", "Echo of Tracking", e(Stat.TRACK, 0)),
            shard("Tiamat", "Echo of Echoes", e(Stat.TRACK, 0)),
            // Shards: Hunting Fortune
            shard("Megalith", "Hunter's Karma", e(Stat.HF, 1)),
            shard("Sea Serpent", "Echo of Hunter", e(Stat.HF, 0)),
            shard("Newt", "Decent Karma", when("shard:COMMON", Stat.HF, 2)),
            shard("Salamander", "Good Karma", when("shard:UNCOMMON", Stat.HF, 2)),
            shard("Lizard King", "Great Karma", when("shard:RARE", Stat.HF, 1)),
            shard("Leviathan", "Excellent Karma", when("shard:EPIC", Stat.HF, 1)),

            // Consumables: fishing stats
            one("mush", use("Glowing Mush Mixin", "mixin for the God Potion", e(Stat.FS, 30))),
            one("mush", use("Mushed Glowy Tonic", "not together with the mixin", e(Stat.FS, 30))),
            use("Magic 8 Ball", "only on \"As I see it, yes.\"", e(Stat.FS, 25)),
            use(Sources.CHUMCAP, "one per player, 4 at most", e(Stat.FS, 4, 8, 12, 16)),
            use("Blizzard in a Bottle Mixin", "weather is 10% stronger", e(Stat.FS, 0)),
            use("Umberella", "placed", e(Stat.TPC, 5), when("weather", Stat.TPC, 5)),
            use("Sea Emperor Century Cake", "cake", e(Stat.SCC, 1)),
            use("Seven Seas Century Cake", "cake", e(Stat.TRC, 1)),
            bait("Fish Bait", "bait", e(Stat.FS, 45)),
            bait("Minnow Bait", "bait", e(Stat.FS, 25)),
            bait("Spooky Bait", "bait", e(Stat.FS, 25)),
            bait("Worm Bait", "bait", when("hollows", Stat.FS, 60)),
            bait("Spiked Bait", "bait", e(Stat.SCC, 6)),
            bait("Glowy Chum Bait", "bait", e(Stat.FS, 25), e(Stat.SCC, 3)),
            bait("Ice Bait", "bait", when("jerry", Stat.FS, 25), when("jerry", Stat.SCC, 4)),
            bait("Frozen Bait", "bait", when("jerry", Stat.FS, 50), when("jerry", Stat.SCC, 8)),
            bait("Hot Bait", "bait", e(Stat.FS, 15), e(Stat.TPC, 5)),
            bait("Golden Bait", "bait", e(Stat.TRC, 5)),
            bait("Treasure Bait", "bait", e(Stat.FS, 25), e(Stat.TRC, 2.5)),
            // Consumables: Magic Find
            use("God Potion", "Magic Find IV", e(Stat.MF, 10)),
            use("Booster Cookie", "buff", e(Stat.MF, 10)),
            use("Next Dungeon Floor Century Cake", "cake", e(Stat.MF, 1)),
            use("Extremely Real Shuriken", "on the creature it hit", when("mob", Stat.MF, 5)),
            use("Divine Gift", "permanent", e(Stat.MF, 1, 2, 3, 4, 5)),
            use("Diana's Bookshelf", "permanent", e(Stat.MF, 1), e(Stat.TRACK, 1)),
            use("Necron's Ladder", "permanent", e(Stat.MF, 1)),
            use("Celestial Mason Jar", "buff", e(Stat.MF, 1), e(Stat.TRACK, 5)),
            // Witches Stews, one of each per profile
            stew("Mayfly Stew", "Undead"), stew("Spider Eye Soup", "Arthropod"), stew("Hopefully-not-human Hodgepodge", "Humanoid"),
            stew("Flaming Hot Chilli", "Infernal"), stew("Smelly Jelly", "Cubic"), stew("Straight Ice Slushie", "Frozen"),
            stew("Gemstone Goulash", "Subterranean"), stew("Waterlice Liquor", "Aquatic"), stew("Frogspawn Chowder", "Animal"),
            stew("Effervescent Bouillon", "Elusive"), stew("Electronic Elixir", "Construct"), stew("Spellweaver's Soup", "Arcane"),
            stew("Dusty Bisque", "Shielded"), stew("Aerodynamic Potpourri", "Airborne"), stew("Bone Broth", "Skeletal"),
            stew("Cremated Cereal", "Magmatic"), stew("Leafy Lentil Soup", "Woodland"),
            // Consumables: Tracking
            use("Brain Food", "permanent", e(Stat.TRACK, 1, 2, 3, 4, 5)),
            use("Hephaestus Century Cake", "cake", e(Stat.TRACK, 1)),
            bait("Whale Bait", "bait", when("type:Elusive", Stat.TRACK, 25)),
            bait("Legendary Bait", "bait", when("rarity:LEGENDARY", Stat.TRACK, 25)),
            bait("Mythic Bait", "bait", when("rarity:MYTHIC", Stat.TRACK, 25)),
            // Consumables: Hunting Fortune
            use("Starborn Century Cake", "cake", e(Stat.HF, 1)),

            // Other: fishing stats
            steps(new String[] { "Agarimoo Talisman", "Agarimoo Ring", "Agarimoo Artifact" }, "accessory", e(Stat.FS, 1, 2, 3)),
            steps(new String[] { "Fish Affinity Talisman", "Fish Affinity Ring", "Fish Affinity Artifact", "Fish Affinity Relic", "Fish Affinity Heirloom" }, "accessory", e(Stat.FS, 5, 10, 15, 20, 25)),
            other("Chumming Talisman", "accessory", e(Stat.FS, 1)),
            other("Speed Relic", "accessory", e(Stat.FS, 1)),
            other("Relic of Power", "accessory with a Perfect Aquamarine", e(Stat.FS, 2.5)),
            steps(new String[] { "Hotspot Talisman", "Hotspot Ring", "Hotspot Artifact" }, "accessory", when("hotspot", Stat.FS, 2.5, 5, 10), when("hotspot", Stat.SCC, 0, 0.5, 1), when("hotspot", Stat.TRC, 0, 0, 0.5)),
            other("Comfort Zone", "Hermit Crab, 30s after a treasure", when("pet:Hermit Crab", Stat.FS, 40)),
            other("Pod Tactics", "Dolphin: players close by", when("pet:Dolphin", Stat.FS, 5, 10, 15, 20, 25)),
            steps(new String[] { "Pocket Lightning Rod", "Exposed Pocket Lightning Rod", "Weathered Pocket Lightning Rod", "Oxidized Pocket Lightning Rod" }, "weather is 5 to 20% stronger", e(Stat.FS, 0, 0, 0, 0)),
            steps(new String[] { "Sea Creature Talisman", "Sea Creature Ring", "Sea Creature Artifact" }, "accessory", e(Stat.SCC, 0.1, 0.2, 0.3)),
            steps(new String[] { "Seal Talisman", "Seal Ring" }, "accessory", e(Stat.SCC, 0.5, 1), e(Stat.TRC, 0.1, 0.2)),
            steps(new String[] { "Emperor's Talisman", "Emperor's Ring", "Emperor's Artifact" }, "accessory", e(Stat.SCC, 0.5, 1, 1.5)),
            steps(new String[] { "Odger's Bronze Tooth", "Odger's Silver Tooth", "Odger's Gold Tooth", "Odger's Diamond Tooth" }, "accessory", e(Stat.SCC, 0.5, 1, 1.5, 2), e(Stat.TPC, 1, 2, 3, 4), when("type:Magmatic", Stat.MF, 1, 2, 3, 4)),
            one("beacon", beacon("Beacon (SCC)", Stat.SCC, 1, 2, 3, 4, 5, 6)),
            perLevel("Subterranean Fisher", 40, "Heart of the Mountain", when("mining", Stat.SCC, rising(1, 0.1)), when("mining", Stat.FS, rising(5, 0.5))),
            perLevel(Sources.FOREST_FISHER, 40, "Heart of the Forest", when("foraging", Stat.SCC, rising(1, 0.1)), when("foraging", Stat.FS, rising(5, 0.5))),
            perLevel("Icy Hook", 5, "perk from Doug", when("jerry", Stat.SCC, 0.5)),
            other("Marina: Luck of the Sea 2.0", "mayor perk", e(Stat.SCC, 15)),
            other("Marina: Double Trouble", "mayor perk: 0.1 per SCC", e(Stat.DHC, 0)),
            steps(new String[] { "Applicant's Statement", "Student's Studies", "Master's Thesis", "PhD's Grimoire" }, "accessory", e(Stat.TPC, 1, 2, 3, 4), when("type:Animal", Stat.MF, 1, 2, 3, 4)),
            other("Pearl of the Lotus", "Golden Pearl", e(Stat.TPC, 2.5)),
            other("Pearl of the Swamp", "Golden Pearl", e(Stat.TRC, 1)),
            steps(new String[] { "Junk Talisman", "Junk Ring", "Junk Artifact" }, "accessory", when("bayou", Stat.TRC, 2.5, 5, 7.5)),
            other("Crab Rave", "players with a Hermit Crab", when("pet:Hermit Crab", Stat.TRC, 0.2, 0.4, 0.6, 0.8, 1)),
            // Other: Magic Find
            other("Combat Level 60", "Skill", e(Stat.MF, 20)),
            other("Pet Score", "step 13 = 500 points", e(Stat.MF, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13)),
            perLevel("Community Shop", 5, "account upgrade", e(Stat.MF, 1)),
            other("Bestiary", "tier read for the creature, otherwise max", when("mob", Stat.MF, 0)),
            other("Four-leaf Clover", "accessory", e(Stat.MF, 4)),
            steps(new String[] { "Pulse Ring", "Pulse Artifact", "Pulse Relic", "Pulse Heirloom" }, "accessory", e(Stat.MF, 0.5, 1, 1.5, 2)),
            steps(new String[] { "Anguish Talisman", "Anguish Ring", "Anguish Artifact" }, "accessory", e(Stat.MF, 0.5, 1, 1.5)),
            steps(new String[] { "Beastslayer's Codex (Legendary)", "Beastslayer's Codex (Mythic)" }, "accessory", e(Stat.MF, 0, 1), e(Stat.TRACK, 1, 2)),
            steps(new String[] { "Shark Tooth Talisman", "Shark Tooth Ring", "Shark Tooth Artifact", "Shark Tooth Relic", "Shark Tooth Heirloom" }, "accessory", when("pool:Shark", Stat.MF, 1, 2, 3, 4, 5)),
            other("Denture Collector", "perk from Doug", when("pool:Shark", Stat.MF, 1, 2, 3)),
            one("beacon", beacon("Beacon (MF)", Stat.MF, 0.5, 1, 1.5, 2, 2.5, 3)),
            other("Aatrox: Pathfinder", "mayor perk", e(Stat.MF, 20)),
            // Other: Tracking
            other("Enderman Slayer 9", "slayer reward", e(Stat.TRACK, 5)),
            other("Elusive Hunter", "Carnival perk", when("type:Elusive", Stat.TRACK, 2.5, 5)),
            other("Future Calories Talisman", "accessory", e(Stat.TRACK, 0.5)),
            one("beacon", beacon("Beacon (Tracking)", Stat.TRACK, 0.5, 1, 1.5, 2, 2.5, 3)),
            other("Mayor Diana", "mayor perk", e(Stat.TRACK, 10)),
            other("Mayor Aura", "mayor perk", e(Stat.TRACK, 25)),
            // Other: Hunting Fortune
            perLevel("Hunting Level", 50, "Skill", e(Stat.HF, 1)),
            perLevel("Hunter's Luck", 50, "Heart of the Forest", e(Stat.HF, 1)),
            steps(new String[] { "Burning Kuudra Core", "Fiery Kuudra Core", "Infernal Kuudra Core" }, "accessory", e(Stat.HF, 1, 2, 3)),
            // Its value depends on what was donated and comes from the tab list
            other(Sources.TEMPLE, "Benefactor Bonus", e(Stat.HF, 1))
    });

    /** Perks and accessories with Magic Find on one kind of creature, which /stats does not show. The shards are counted on their own */
    static final List<Source> MOB_PERKS = ALL.stream().filter(s -> s.section != Source.SHARD && java.util.Arrays.stream(s.effects).anyMatch(SourceTable::onMob)).toList();

    static boolean onMob(Effect effect) {
        return effect.stat() == Stat.MF && (effect.only().startsWith("type:") || effect.only().startsWith("pool:"));
    }

    static final List<Item> ITEMS = items(
            armor("Magma Lord", 4, 10, 2, e(Stat.SCC, 4.5)),
            armor("Thunder", 3, 10, 1, e(Stat.SCC, 4)),
            set(new String[] { "Taurus Helmet", "Flaming Chestplate", "Moogma Leggings", "Slug Boots" }, 2, 10, 1, e(Stat.SCC, 3)),
            armor("Shark Scale", 4, 0, 1, e(Stat.SCC, 2.5)),
            armor("Abyssal", 4, 0, 1, e(Stat.SCC, 2)),
            armor("Diver's", 3, 0, 1, e(Stat.SCC, 2)),
            armor("Sponge", 3, 0, 1, e(Stat.SCC, 2)),
            armor("Backwater", 1, 0, 0, e(Stat.SCC, 2), e(Stat.TRC, 0.5)),
            armor("Nutcracker", 4, 0, 1, e(Stat.SCC, 1.5), when("jerry", Stat.SCC, 1.5)),
            armor("Salmon", 2, 0, 1, e(Stat.SCC, 1.5)),
            armor("Angler", 0, 0, 0, e(Stat.SCC, 1)),
            armor("Diamond Hunter", 4, 0, 2, e(Stat.FS, 10)),
            armor("Gold Hunter", 3, 0, 2, e(Stat.FS, 7)),
            armor("Silver Hunter", 2, 0, 1, e(Stat.FS, 4)),
            armor("Bronze Hunter", 1, 0, 0, e(Stat.FS, 2)),
            piece("helmet", "Tiki Mask", 4, 0, 1, e(Stat.SCC, 2)),
            piece("helmet", "Water Hydra Head", 3, 0, 0, e(Stat.SCC, 2)),
            piece("helmet", "Salmon Mask", 3, 0, 0, e(Stat.FS, 10)),
            piece("helmet", "Diamond Froggles", 4, 0, 0, e(Stat.FS, 4)),
            piece("chestplate", "Red Sweater", 2, 0, 0, e(Stat.TPC, 4)),
            piece("leggings", "Stereo Pants", 3, 0, 0, e(Stat.TRC, 1)),
            piece("necklace", "Magma Lord Necklace", 4, 0, 0, e(Stat.SCC, 2.5)),
            piece("necklace", "Thunderbolt Necklace", 3, 0, 0, e(Stat.SCC, 1.5)),
            piece("necklace", "Delirium Necklace", 3, 0, 0, e(Stat.SCC, 1)),
            piece("necklace", "Frozen Amulet", 2, 0, 0, e(Stat.FS, 3), e(Stat.SCC, 1), e(Stat.TRC, 0.5)),
            piece("necklace", "Backwater Necklace", 1, 0, 0, e(Stat.FS, 2), e(Stat.SCC, 1), e(Stat.TRC, 0.5)),
            piece("necklace", "Prismarine Necklace", 2, 0, 0, e(Stat.FS, 2), e(Stat.SCC, 0.5), e(Stat.TPC, 1)),
            piece("necklace", "Angler Necklace", 0, 0, 0, e(Stat.FS, 1), e(Stat.SCC, 0.5)),
            piece("cloak", "David's Cloak", 4, 0, 0, e(Stat.HF, 30)),
            piece("cloak", "Gillsplash Cloak", 4, 10, 0, e(Stat.FS, 14)),
            piece("cloak", "Finwave Cloak", 3, 10, 0, e(Stat.FS, 10)),
            piece("cloak", "Ichthyic Cloak", 2, 10, 0, e(Stat.FS, 6)),
            piece("cloak", "Backwater Cloak", 1, 0, 0, e(Stat.FS, 2), e(Stat.SCC, 1), e(Stat.TRC, 0.5)),
            piece("cloak", "Tropical Cloak", 2, 0, 0, e(Stat.FS, 2), e(Stat.SCC, 0.5), e(Stat.TPC, 1)),
            piece("cloak", "Angler Cloak", 0, 0, 0, e(Stat.FS, 1), e(Stat.SCC, 0.5)),
            piece("belt", "Safari Belt", 4, 0, 0, e(Stat.HF, 30)),
            // No fishing stat: it raises explosion damage by 25%
            piece("belt", "Implosion Belt", 3, 0, 0),
            piece("belt", "Gillsplash Belt", 4, 10, 0, e(Stat.FS, 14)),
            piece("belt", "Finwave Belt", 3, 10, 0, e(Stat.FS, 10)),
            piece("belt", "Ichthyic Belt", 2, 10, 0, e(Stat.FS, 6)),
            piece("belt", "Backwater Belt", 1, 0, 0, e(Stat.FS, 2), e(Stat.SCC, 1), e(Stat.TRC, 0.5)),
            piece("belt", "Sponge Belt", 2, 0, 0, e(Stat.FS, 2), e(Stat.SCC, 0.5), e(Stat.TPC, 1)),
            piece("belt", "Angler Belt", 0, 0, 0, e(Stat.FS, 1), e(Stat.SCC, 0.5)),
            piece("gloves", "Gillsplash Gloves", 4, 10, 0, e(Stat.FS, 14)),
            piece("gloves", "Finwave Gloves", 3, 10, 0, e(Stat.FS, 10)),
            piece("gloves", "Ichthyic Gloves", 2, 10, 0, e(Stat.FS, 6)),
            piece("gloves", "Backwater Gloves", 1, 0, 0, e(Stat.FS, 2), e(Stat.SCC, 1), e(Stat.TRC, 0.5)),
            piece("gloves", "Clay Bracelet", 2, 0, 0, e(Stat.FS, 2), e(Stat.SCC, 0.5), e(Stat.TPC, 1)),
            piece("gloves", "Luminous Bracelet", 1, 0, 0, e(Stat.FS, 1), e(Stat.SCC, 1)),
            piece("gloves", "Angler Bracelet", 0, 0, 0, e(Stat.FS, 1)),
            // Rods: their enchants are added in Gear()
            piece("rod", "Giant Fishing Rod", 4, 0, 0, e(Stat.DHC, 10)),
            piece("rod", "Rod of the Sea", 4, 0, 2, e(Stat.FS, 80), e(Stat.SCC, 15), e(Stat.TRC, 2)),
            piece("rod", "Rod of Legends", 3, 0, 1, e(Stat.FS, 65), e(Stat.SCC, 12), e(Stat.TRC, 1.5)),
            piece("rod", "Rod of Champions", 2, 0, 1, e(Stat.FS, 50), e(Stat.SCC, 8), e(Stat.TRC, 1)),
            piece("rod", "Challenging Rod", 1, 0, 0, e(Stat.FS, 35), e(Stat.SCC, 4), e(Stat.TRC, 0.5)),
            piece("rod", "Hellfire Rod", 4, 10, 2, e(Stat.FS, 60), e(Stat.SCC, 20), e(Stat.TPC, 25)),
            piece("rod", "Inferno Rod", 3, 10, 1, e(Stat.FS, 50), e(Stat.SCC, 15), e(Stat.TPC, 20)),
            piece("rod", "Magma Rod", 2, 3, 1, e(Stat.FS, 40), e(Stat.SCC, 10), e(Stat.TPC, 15)),
            piece("rod", "Topaz Rod", 2, 0, 1, e(Stat.FS, 40), e(Stat.SCC, 10)),
            piece("rod", "Fishing Rod", 0, 0, 0, e(Stat.FS, 20), e(Stat.SCC, 1)),
            piece("line", "Titan Line", 0, 0, 0, e(Stat.DHC, 2)),
            piece("line", "Speedy Line", 0, 0, 0, e(Stat.FS, 10)),
            piece("line", "Trophy Line", 0, 0, 0, e(Stat.TPC, 5)),
            // The Hotspot Sinker doubles what the hotspot gives, see Sum()
            piece("sinker", "Hotspot Sinker", 0, 0, 0),
            piece("sinker", "Junk Sinker", 0, 0, 0, when("bayou", Stat.TRC, 10)),
            piece("pet", "Hermit Crab (Mythic)", 5, 0, 0, e(Stat.FS, 20), e(Stat.SCC, 2)),
            piece("pet", "Megalodon (Legendary)", 4, 0, 0, e(Stat.FS, 40), e(Stat.SCC, 10), when("festival", Stat.FS, 40), when("festival", Stat.SCC, 10), when("pool:Shark", Stat.MF, 10)),
            piece("pet", "Flying Fish (Legendary)", 4, 0, 0, e(Stat.FS, 80)),
            piece("pet", "Dolphin (Mythic)", 5, 0, 0, e(Stat.FS, 20), e(Stat.SCC, 6.5), when("hub", Stat.SCC, 4)),
            piece("pet", "Precursor Drone (Legendary)", 4, 0, 0, e(Stat.SCC, 7.5)),
            piece("pet", "Ammonite (Legendary, HotM 10)", 4, 0, 0, e(Stat.SCC, 15), e(Stat.FS, 55)),
            piece("pet", "Spinosaurus (Legendary)", 4, 0, 0, e(Stat.FS, 50), e(Stat.SCC, 5), e(Stat.TPC, 5), when("weather", Stat.FS, 25), when("weather", Stat.SCC, 2.5), when("weather", Stat.TPC, 2.5)),
            piece("pet", "Bat (Mythic)", 5, 0, 0, e(Stat.FS, 40), e(Stat.SCC, 5), when("farming", Stat.FS, 40), when("farming", Stat.SCC, 5), when("pool:Spooky", Stat.DHC, 5)),
            piece("pet", "Baby Yeti (Legendary)", 4, 0, 0, e(Stat.FS, 50), e(Stat.SCC, 5), when("pool:Winter", Stat.MF, 10)),
            piece("pet", "Baby Yeti (Mythic)", 5, 0, 0, e(Stat.FS, 50), e(Stat.SCC, 5), when("pool:Winter", Stat.MF, 10), when("jerry", Stat.TRACK, 10)),
            piece("pet", "Reindeer (Legendary)", 4, 0, 0, e(Stat.FS, 25), e(Stat.SCC, 5), when("jerry", Stat.FS, 75), when("jerry", Stat.TRC, 5)),
            piece("pet", "Penguin (Legendary)", 4, 0, 0, e(Stat.SCC, 10), when("glacite", Stat.FS, 75)),
            piece("pet", "Seal (Legendary)", 4, 0, 0, e(Stat.FS, 35), e(Stat.SCC, 5), e(Stat.TRC, 1)),
            piece("pet", "Frog (Mythic)", 5, 0, 0, e(Stat.FS, 40), e(Stat.TPC, 5)),
            piece("pet", "Kuudra (Legendary)", 4, 0, 0, when("crimson", Stat.TPC, 20)),
            piece("petitem", "Hephaestus Souvenir", 0, 0, 0, e(Stat.SCC, 10)),
            piece("petitem", "Washed-up Souvenir", 0, 0, 0, e(Stat.SCC, 5)),
            piece("petitem", "Snake Eyes", 0, 0, 0, e(Stat.TRC, 1.1)),
            piece("petitem", "Edible Seaweed", 0, 0, 0, e(Stat.FS, 10)),
            piece("petitem", "Burnt Texts", 0, 0, 0, e(Stat.DHC, 5), e(Stat.FS, -50)),
            // The relics raise the pet's own stats, see RelicFactor
            piece("petitem", "Hephaestus Relic", 0, 0, 0),
            piece("petitem", "Minos Relic", 0, 0, 0));

    /** Values from common to mythic */
    static final List<Reforge> REFORGES = List.of(new Reforge[] {
            reforge("armor", "Festive", e(Stat.FS, 2, 3, 4, 6, 8, 10), e(Stat.SCC, 0.05, 0.05, 0.1, 0.15, 0.2, 0.25)),
            reforge("armor", "Submerged", e(Stat.FS, 1, 1, 2, 3, 4, 5), e(Stat.SCC, 0.5, 0.6, 0.7, 0.8, 0.9, 1)),
            reforge("equipment", "Snowy", e(Stat.FS, 0.5, 1, 1.5, 2, 2.5, 3), e(Stat.SCC, 0.2, 0.2, 0.4, 0.6, 0.8, 1)),
            reforge("equipment", "Marshy", e(Stat.FS, 0.2, 0.4, 0.6, 1, 1.4, 1.8), e(Stat.SCC, 0.1, 0.2, 0.3, 0.5, 0.7, 0.9)),
            reforge("equipment", "Majestic", e(Stat.HF, 0.5, 1, 1.5, 2, 3, 4)),
            reforge("rod", "Stiff", e(Stat.SCC, 1, 2, 2, 3, 5, 7)),
            reforge("rod", "Pitchin'", e(Stat.SCC, 1, 1, 2, 3, 4, 5), e(Stat.FS, 1, 2, 4, 6, 8, 10)),
            reforge("rod", "Trashy", e(Stat.SCC, 0.5, 1, 1.5, 2, 3, 4), e(Stat.FS, 1, 2, 3, 4, 6, 8)),
            salty(),
            reforge("rod", "Treacherous", e(Stat.SCC, 0.5, 1, 1.5, 2, 2.5, 3.5), e(Stat.TRC, 0.1, 0.2, 0.3, 0.4, 0.6, 0.8)),
            reforge("rod", "Lucky", e(Stat.TRC, 0.1, 0.2, 0.3, 0.4, 0.5, 0.6), e(Stat.FS, 1, 2, 3, 4, 5, 6)),
            reforge("rod", "Chomp", e(Stat.FS, 2, 3, 5, 7, 9, 11))
    });
}
