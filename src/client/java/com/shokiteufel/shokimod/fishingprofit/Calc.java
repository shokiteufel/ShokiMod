package com.shokiteufel.shokimod.fishingprofit;

import com.shokiteufel.shokimod.fishingprofit.GameData.Creature;
import com.shokiteufel.shokimod.fishingprofit.GameData.Drop;
import com.shokiteufel.shokimod.fishingprofit.GameData.Treasure;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/**
 * What an hour of fishing brings at every spot: which creatures come how often, what they drop with the player's Magic Find, and what that is worth.
 * One instance holds one set of values and never changes it, so it may run beside the game.
 */
public final class Calc {

    public static final String NONE = "None";
    /** Precursor Drone with the Contraband mod: every catch of a sea creature has a chance for a treasure on top */
    public static final String DRONE = "Drone (Contraband)";
    public static final String DOLPHIN = "Dolphin (Mythic)";
    public static final String AMMONITE = "Ammonite (Legendary)";
    /** What Expert Cave Fisher of a level 100 Ammonite with Heart of the Mountain 10 adds in the Crystal Hollows */
    static final double AMMONITE_DOUBLE_HOOK = 5;
    /** Sea Creature Chance of the pets at level 100, the Ammonite with Heart of the Mountain 10; only used where an Ammonite is compared */
    private static final Map<String, Double> PET_SCC = Map.of(AMMONITE, 15.0, "Bat (Mythic)", 5.0, "Megalodon (Legendary)", 10.0,
            "Hermit Crab (Mythic)", 2.0, "Baby Yeti (Legendary)", 5.0, "Baby Yeti (Mythic)", 5.0, DRONE, 7.5, DOLPHIN, 6.5,
            "Seal (Legendary)", 5.0, "Reindeer (Legendary)", 5.0);
    /** Only items and treasure bite: no sea creatures, so no double hooks and no trophies either. It gives no Treasure Chance itself */
    public static final String TREASURE_HOOK = "Treasure Hook";
    private static final String HERMIT_CRAB = "Hermit Crab (Mythic)", SEAL = "Seal (Legendary)", REINDEER = "Reindeer (Legendary)";
    static final String TREASURE_DYE = "DYE_TREASURE";
    public static final List<String> HOOKS = List.of(NONE, "Common Hook", "Uncommon Hook", "Rare Hook", "Epic Hook", "Puddle Jumper Hook", "Spooky Hook", "Hotspot Hook", TREASURE_HOOK);
    public static final List<String> BAITS = List.of(NONE, "Common Bait", "Uncommon Bait", "Rare Bait", "Epic Bait", "Legendary Bait", "Mythic Bait", "Whale Bait",
            "Spooky Bait", "Shark Bait", "Hotspot Bait", "Carrot Bait", "Worm Bait", "Golden Bait", "Treasure Bait", "Blessed Bait", "Wooden Bait");
    /** The rare shards a good catch can be: what the Wooden Bait turns it into */
    private static final List<String> RARE_SHARDS = List.of("SHARD_SILENTDEPTH", "SHARD_ABYSSAL_LANTERN", "SHARD_INFERNO_KOI", "SHARD_PIRANHA",
            "SHARD_EEL", "SHARD_STINGRAY");
    public static final List<String> PETS = List.of(NONE, "Bat (Mythic)", "Megalodon (Legendary)", HERMIT_CRAB, "Baby Yeti (Legendary)", "Baby Yeti (Mythic)", DRONE, DOLPHIN, SEAL, REINDEER, AMMONITE);
    public static final List<String> BAIT_ACCESSORIES = List.of(NONE, "Bait Talisman", "Bait Ring", "Bait Artifact");
    /** The Beacon effects that change something here */
    public static final List<String> BEACONS = List.of("Sea Creature Chance", "Magic Find", "Tracking");
    private static final double[] BAIT_ACCESSORY_VALUE = {0, 2.5, 5, 10};

    private static final double CONTRABAND_CHANCE = 0.10;
    private static final List<String> NEVER_SHARED = List.of("Puddle Jumper", "Reindrake");
    /** On the Crimson Isle only these are worth sharing, however much health the others have */
    private static final List<String> CRIMSON_SHARED = List.of("Thunder", "Lord Jawbus", "Ragnarok", "Plhlegblast");
    private static final List<String> FORTUNE_TYPES = List.of("Magmatic", "Frozen", "Animal", "Arthropod", "Subterranean", "Undead", "Aquatic",
            "Critter", "Woodland", "Arcane", "Elusive", "Cubic", "Airborne", "Construct", "Mythological");

    /** A place to fish: the creature pools that count there, and creatures found nowhere else */
    public record Spot(String name, boolean lava, List<String> pools, List<String> extras, boolean fishingIsland, boolean foragingIsland) {

        boolean tomb() {
            return pools.contains("Tomb");
        }

        boolean junk() {
            return pools.contains("Junk");
        }

        boolean hollows() {
            return name.startsWith("Crystal Hollows");
        }

        boolean dwarven() {
            return name.startsWith("Dwarven");
        }

        public boolean mining() {
            return hollows() || dwarven();
        }

        public boolean combat() {
            return lava && pools.contains("Crimson Isle");
        }

        boolean canHotspot() {
            return !lava || pools.contains("Crimson Isle");
        }
    }

    public static final List<Spot> SPOTS = List.of(
            water("Water (normal islands)", "Basic"),
            water("Hub", "Hub"),
            new Spot("Backwater Bayou", false, List.of("Bayou"), List.of(), true, false),
            new Spot("Lotus Atoll", false, List.of("Lotus"), List.of(), true, false),
            new Spot("Moonglade Marsh (water)", false, List.of("Moonglade Marsh"), List.of(), false, true),
            new Spot("Torrhus Canyon", false, List.of("Torrhus Canyon"), List.of(), false, true),
            water("Jerry's Workshop", "Winter"),
            water("Dwarven Mines (Quarry)", "Basic", "Mithril Grubber", "Medium Mithril Grubber", "Large Mithril Grubber", "Bloated Mithril Grubber"),
            water("Oasis", "Basic", "Oasis Sheep", "Oasis Rabbit"),
            water("Crystal Hollows: Goblin Holdout", "Basic", "Water Worm", "Poisoned Water Worm"),
            water("Crystal Hollows: Mithril/Jungle", "Basic", "Abyssal Miner"),
            new Spot("Crimson Isle (lava)", true, List.of("Crimson Isle"), List.of(), false, false),
            new Spot("Plhlegblast Pool (lava)", true, List.of("Crimson Isle"), List.of("Plhlegblast"), false, false),
            new Spot("Moonglade Marsh (lava)", true, List.of("Moonglade Marsh"), List.of(), false, true),
            new Spot("Crystal Hollows: Magma Fields", true, List.of(), List.of("Lava Blaze", "Lava Pigman"), false, false),
            new Spot("Crystal Hollows: Precursor (lava)", true, List.of(), List.of("Flaming Worm"), false, false));

    /** With the Junk Sinker on the rod junk takes the place of every treasure in the Backwater Bayou; only listed for treasure fishing, next to the Bayou without it */
    public static final Spot JUNK = new Spot("Backwater Bayou (Junk Sinker)", false, List.of("Bayou", "Junk"), List.of(), true, false);
    /** Part of Moonglade Marsh without sea creatures: 10 more Treasure Chance, and the only place for Flexbones */
    public static final Spot TOMB = new Spot("Tomb Floodway (Flexbone)", false, List.of("Moonglade Marsh", "Tomb"), List.of(), false, true);
    static final double JUNK_CHANCE = 10, TOMB_CHANCE = 10;
    /** Part of the treasures in the Tomb Floodway that are Flexbones instead, and how many that are in a good, great and outstanding catch */
    private static final double FLEXBONE_SHARE = 0.25;
    /** The attributes for Wet Books and Shinyfish: one percent of all treasures each, whatever their quality (46 and 49 of 5,903 in the user's logs). Shinyfish never come as junk */
    private static final double EXTRA_SHARE = 0.01;
    private static final int[] FLEXBONES = {1, 3, 8};

    private static Spot water(String name, String pool, String... extras) {
        return new Spot(name, false, List.of(pool), List.of(extras), false, false);
    }

    /**
     * The exchangeable part of the gear, which the search for the best one goes through.
     *
     * @param changes only for treasure fishing: gear that is not worn now
     * @param beacon  another Beacon effect than the one that is on, one of {@link #BEACONS}; empty = as it is
     */
    public record Rig(String hook, String bait, String pet, Set<TreasureGear.Upgrade> changes, String beacon) {
        public Rig(String hook, String bait, String pet) {
            this(hook, bait, pet, Set.of(), "");
        }

        Rig withBeacon(String effect) {
            return new Rig(hook, bait, pet, changes, effect);
        }
    }

    /** Everything the calculation needs to know about the player, already decided between "read from the game" and "typed in" */
    public static final class Settings {
        public double hooks = 1000;
        public double doubleHook;
        /** Base values: Bestiary, shards and Bobbin' Time are added per creature */
        public double magicFind = 100;
        public double tracking;
        public double huntingFortune;
        public double charm;
        /** The two salts that add Charm Chance on sea creatures, which the stat menu does not show */
        public boolean oceandy, brineTonic;
        /** What Bobbin' Time adds to Magic Find and Tracking on sea creatures, all bobbers together */
        public double bobbin;
        public Rig rig = new Rig(NONE, NONE, NONE);
        /** The Beacon effect inside these values: one of {@link #BEACONS}, {@link #NONE}, or empty if nobody knows; and its level, which every other effect would have too */
        public String beacon = "";
        public int beaconLevel = 6;
        /** Percent, with the Beacon that is on. Only to tell how many sea creatures another effect would cost */
        public double seaCreatureChance = 100;
        /** Level of the Carnival perk, 0 to 2 */
        public double elusiveHunter;
        /** Levels of the perks from Doug: 0 to 5, 0 to 5 and 0 to 2 */
        public double spookySavant, sharkSonar, sharkAffinity;
        public boolean squidHat, sharkScale, drakePiper, hotspotTonic;
        /** A Chumcap Bucket of one's own, which also brings the Agarimoo */
        public boolean ownBucket;
        public double buckets;
        public String baitAccessory = NONE;
        public double caster;
        public boolean stingySinker, pufferfishMask;
        /** The sinker on the rod by name: some put an item into the inventory with every catch */
        public String sinker = "";
        public boolean baitCost = true;
        public boolean mfOnDyes;
        public boolean spooky, shark, hotspot;
        /** Others sharing their loot, 0 to 5; they count with the player's own values */
        public int mates;
        /** The best gear is the one with the most dyes instead of the most coins */
        public boolean forDyes;
        /** Treasure fishing: every spot with the Treasure Hook */
        public boolean treasure;
        /** Before Bobbin' Time, without what only the Backwater Bayou, the bait and the pet add */
        public double treasureChance;
        /** What Bobbin' Time adds to all Treasure Chance, in percent */
        public double treasurePercent;
        /** What only counts in the Backwater Bayou */
        public double bayouTreasure;
        /** Level of the enchantment, 0 to 6 */
        public double blessing;
    }

    public static final class ItemRow {
        public final String id;
        public final String name;
        public double own;
        public double shared;

        ItemRow(String id, String name) {
            this.id = id;
            this.name = name;
        }

        public double amount() {
            return own + shared;
        }
    }

    public static final class CreatureRow {
        public final Creature creature;
        public double chance;
        public double own;
        public double shared;
        public double magicFind;
        public double coins;
        final Map<String, Double> drops = new HashMap<>();

        CreatureRow(Creature creature) {
            this.creature = creature;
        }
    }

    public static final class Result {
        public final Spot spot;
        public final Rig rig;
        public final Map<String, ItemRow> items = new LinkedHashMap<>();
        public final Map<String, CreatureRow> creatures = new LinkedHashMap<>();
        public double ownCoins;
        public double sharedCoins;
        public double baitCost;
        /** Treasure fishing: the chance in percent, and which parts of the treasures are great and outstanding */
        public double treasureChance, great, outstanding;

        Result(Spot spot, Rig rig) {
            this.spot = spot;
            this.rig = rig;
        }

        public double total() {
            return ownCoins + sharedCoins - baitCost;
        }

        /** A Treasure Dye through the Drone is so rare that it only gets in the way; it counts where treasure is what one fishes for (the user's rule, 16.12.) */
        private boolean countsAsDye(ItemRow row) {
            return row.id.startsWith("DYE_") && (treasure() || !row.id.equals(TREASURE_DYE));
        }

        /** With the Treasure Hook no sea creature bites */
        public boolean treasure() {
            return rig.hook.equals(TREASURE_HOOK);
        }

        /** Dyes of any kind per hour */
        public double dyes() {
            double sum = 0;
            for (ItemRow row : items.values()) {
                if (countsAsDye(row)) sum += row.amount();
            }
            return sum;
        }

        /** Every dye on its own, the most likely one first */
        public List<ItemRow> dyeRows() {
            return items.values().stream().filter(row -> countsAsDye(row) && row.amount() > 0).sorted(Comparator.comparingDouble(row -> -row.amount())).toList();
        }

        private void add(String id, String name, double amount, boolean shared) {
            ItemRow row = items.computeIfAbsent(id, key -> new ItemRow(key, name));
            if (shared) row.shared += amount;
            else row.own += amount;
        }
    }

    /** One change on the way from the gear worn now to the best one, with what an hour brings before and after it */
    public record Step(String part, String from, String to, Result before, Result after) {
        public double coins() {
            return after.total() - before.total();
        }

        /** The gain in dyes as a part of what it was, NaN if there were none before */
        public double dyes() {
            return before.dyes() > 0 ? after.dyes() / before.dyes() - 1 : Double.NaN;
        }
    }

    /** One spot with the gear worn now and with the best hook, bait and pet for it, for treasure fishing with everything else that helps too. "Missing": what to change for that, the change that brings most first; all of them together are the whole difference. "Beacons": the gear worn now with each effect */
    public record SpotRow(Result worn, Result best, List<Step> missing, Map<String, Result> beacons) {
    }

    private final GameData data;
    private final Profile profile;
    private final Settings s;
    private final ToDoubleFunction<String> price;
    private final ToDoubleFunction<String> cost;
    /** For the perks and accessories that count on one kind of creature: read in the game or ticked in the builder */
    private final Sources sources;
    private final List<TreasureGear.Upgrade> upgrades;

    public Calc(GameData data, Profile profile, Settings settings, ToDoubleFunction<String> price, ToDoubleFunction<String> cost) {
        this(data, profile, settings, price, cost, new Sources.Build());
    }

    public Calc(GameData data, Profile profile, Settings settings, ToDoubleFunction<String> price, ToDoubleFunction<String> cost, Sources.Build build) {
        this.data = data;
        this.profile = profile;
        this.s = settings;
        this.price = price;
        this.cost = cost;
        sources = new Sources(build, profile);
        upgrades = TreasureGear.upgrades(profile, settings.blessing);
    }

    // ------------------------------------------------------------------ levels

    /** Level of an attribute, 0 to 10. What nobody has read counts as maxed */
    int level(String attribute) {
        return level(profile, attribute);
    }

    static int level(Profile profile, String attribute) {
        int level = profile.levelOf(attribute);
        return level < 0 ? 10 : level;
    }

    /** Bestiary tier of a creature; one that was never read counts as maxed */
    int tier(Creature c) {
        Integer tier = profile.bestiary.get(Profile.key(c.label()));
        return tier == null ? c.maxTier : Math.clamp(tier, 0, c.maxTier);
    }

    /** The shard that gives Magic Find on a mob type */
    private static String fortuneOf(String type) {
        return type.equals("Magmatic") ? "Blazing Fortune" : type.equals("Airborne") ? "Flying Fortune" : type + " Fortune";
    }

    /** Echo of Tracking makes tracker shards up to 20 percent stronger, Echo of Echoes that up to 50 percent stronger: 1.3 at most */
    static double trackerEcho(Profile profile) {
        return 1 + 0.02 * level(profile, "Echo of Tracking") * (1 + 0.05 * level(profile, "Echo of Echoes"));
    }

    /** Magic Find of the shards that stand in the stat menu of a place */
    static double menuShards(Profile profile, boolean fishing, boolean foraging) {
        return 0.5 * (level(profile, "Magic Find") + (fishing ? level(profile, "Fisher's Fortune") : 0) + (foraging ? level(profile, "Forager's Fortune") : 0));
    }

    /** Tracking of the shards that stand in the stat menu of a place */
    static double menuTrackers(Profile profile, boolean fishing, boolean foraging, boolean mining, boolean combat) {
        int levels = level(profile, "Tracking");
        if (fishing) levels += level(profile, "Underwater Tracker");
        if (foraging) levels += level(profile, "Foraging Tracker");
        if (mining) levels += level(profile, "Cavernous Tracker");
        if (combat) levels += level(profile, "Battle Tracker");
        return levels * 0.5 * trackerEcho(profile);
    }

    // ------------------------------------------------------------------ stats on one creature

    public double magicFind(Creature c, Spot spot, Rig rig) {
        double shards = menuShards(profile, spot.fishingIsland, spot.foragingIsland);
        for (String type : FORTUNE_TYPES) {
            if (c.is(type)) shards += 0.5 * level(fortuneOf(type));
        }
        shards += sources.onMob(c);
        // Level 100 pets on their own kind
        double pet = rig.pet.startsWith("Baby Yeti") && c.pool.equals("Winter") || rig.pet.startsWith("Megalodon") && c.pool.equals("Shark") ? 10 : 0;
        return Math.min(500, s.magicFind + beaconChange(rig, "Magic Find") + 3 * tier(c) + shards + s.bobbin + pet);
    }

    public double tracking(Creature c, Spot spot, Rig rig) {
        double single = switch (c.name) {
            case "Titanoboa" -> level("Titanoboa Tracker");
            case "Yeti" -> level("Yeti Tracker");
            case "Wiki Tiki" -> level("Tiki Tracker");
            default -> 0;
        };
        // The mythic Baby Yeti tracks in Jerry's Workshop
        double pet = rig.pet.equals("Baby Yeti (Mythic)") && spot.pools.contains("Winter") ? 10 : 0;
        double carnival = c.is("Elusive") ? 2.5 * s.elusiveHunter : 0;
        return s.tracking + beaconChange(rig, "Tracking") + carnival + menuTrackers(profile, spot.fishingIsland, spot.foragingIsland, spot.mining(), spot.combat())
                + single * 0.5 * trackerEcho(profile) + s.bobbin + pet;
    }

    /** The Beacon effect with this gear: the one of the gear, or the one that is on */
    public String beacon(Rig rig) {
        return rig.beacon.isEmpty() ? s.beacon : rig.beacon;
    }

    /** What a Beacon gives to a stat: half a point per level, Sea Creature Chance a whole one */
    private double beaconValue(String effect, String stat) {
        return effect.equals(stat) ? s.beaconLevel * (stat.equals("Sea Creature Chance") ? 1 : 0.5) : 0;
    }

    private double beaconChange(Rig rig, String stat) {
        return rig.beacon.isEmpty() ? 0 : beaconValue(rig.beacon, stat) - beaconValue(s.beacon, stat);
    }

    /** Sea Creature Chance with another Beacon effect; Bobbin' Time raises that part too */
    private double seaCreatureChance(Rig rig) {
        double change = beaconChange(rig, "Sea Creature Chance") + petChange(rig);
        return Math.max(0, s.seaCreatureChance + change * (1 + s.bobbin / 100));
    }

    /**
     * Sea Creature Chance won or lost by swapping to or from an Ammonite - it is the pet that is taken for exactly that. Between other
     * pets the difference is not counted.
     */
    private double petChange(Rig rig) {
        if (!rig.pet.equals(AMMONITE) && !s.rig.pet.equals(AMMONITE)) return 0;
        return PET_SCC.getOrDefault(rig.pet, 0.0) - PET_SCC.getOrDefault(s.rig.pet, 0.0);
    }

    /** Catches of sea creatures per hour: less Sea Creature Chance than now means fewer of them, above 100 percent it changes nothing */
    private double catches(Rig rig) {
        double now = Math.min(100, s.seaCreatureChance);
        return rig.beacon.isEmpty() && petChange(rig) == 0 || now <= 0 ? s.hooks : s.hooks * Math.min(100, seaCreatureChance(rig)) / now;
    }

    /** Marina's Double Trouble: 0.1 percent for every whole point of Sea Creature Chance */
    private double doubleHook(Spot spot, Rig rig) {
        double change = rig.beacon.isEmpty() && petChange(rig) == 0 || !sources.doubleTrouble() ? 0 : 0.1 * (Math.floor(seaCreatureChance(rig) + 1e-6) - Math.floor(s.seaCreatureChance + 1e-6));
        if (rig.pet.equals(AMMONITE) && spot.hollows()) change += AMMONITE_DOUBLE_HOOK;
        return Math.clamp(s.doubleHook + change, 0, 100);
    }

    /** Decent, Good, Great and Excellent Karma: Hunting Fortune on shards of one rarity, not part of the stat in the menu */
    private double karma(Creature c) {
        return switch (c.shardRarity) {
            case "COMMON" -> 2 * level("Decent Karma");
            case "UNCOMMON" -> 2 * level("Good Karma");
            case "RARE" -> level("Great Karma");
            case "EPIC" -> level("Excellent Karma");
            default -> 0;
        };
    }

    /** Chance in percent that a bait is not used up; every source adds up, 81 at most */
    public double baitSaved(Rig rig) {
        return baitSaved(rig, s.stingySinker);
    }

    private double baitSaved(Rig rig, boolean stingySinker) {
        double saved = level("Fisherman");
        saved += BAIT_ACCESSORY_VALUE[Math.max(0, BAIT_ACCESSORIES.indexOf(s.baitAccessory))];
        saved += 5 * Math.clamp(Math.floor(s.caster), 0, 6);
        if (stingySinker) saved += 10;
        if (s.pufferfishMask) saved += 1;
        if (rig.pet.equals(DOLPHIN)) saved += 20;
        return Math.min(81, saved);
    }

    // ------------------------------------------------------------------ what comes

    private double weight(Creature c, Spot spot, Rig rig, double base) {
        double w = base;
        if (c.is("Elusive")) w *= 1 + (tracking(c, spot, rig) + baitTracking(rig.bait, c)) / 100;
        String rarity = Sources.capital(c.rarity);
        if (s.drakePiper && c.name.equals("Reindrake")) w *= 1.1;
        if (rig.hook.equals("Puddle Jumper Hook") && c.name.equals("Puddle Jumper")) w *= 5;
        if (rig.hook.equals(rarity + " Hook")) w *= 1.25;
        if (s.squidHat && (c.name.equals("Squid") || c.name.equals("Inkling"))) w *= 2;
        // Legendary and Mythic Bait work through Tracking instead
        if (rig.bait.equals(rarity + " Bait") && !c.rarity.equals("LEGENDARY") && !c.rarity.equals("MYTHIC")) w *= 1.25;
        return w;
    }

    /** Tracking only ever counts for Elusive creatures: Whale Bait for all of them, the Legendary and Mythic Bait for their rarity */
    private static double baitTracking(String bait, Creature c) {
        return bait.equals("Whale Bait") || bait.equals("Legendary Bait") && c.rarity.equals("LEGENDARY") || bait.equals("Mythic Bait") && c.rarity.equals("MYTHIC") ? 25 : 0;
    }

    /** The weighted table of one pool set, including the creatures with a fixed chance */
    private Map<Creature, Double> table(List<Creature> list, Spot spot, Rig rig) {
        Map<Creature, Double> table = new LinkedHashMap<>();
        Map<Creature, Double> fixed = new LinkedHashMap<>();
        double sum = 0, fixedSum = 0;
        for (Creature c : list) {
            if (c.fixedChance > 0) {
                if (!c.needs.isEmpty() && !(c.needs.equals("CARROT") && rig.bait.equals("Carrot Bait"))) continue;
                double chance = c.fixedChance + (c.name.equals("Plhlegblast") && s.squidHat ? 0.001 : 0);
                fixed.put(c, chance);
                fixedSum += chance;
            } else {
                table.put(c, c.weight);
                sum += c.weight;
            }
        }
        for (Map.Entry<Creature, Double> f : fixed.entrySet()) table.put(f.getKey(), sum > 0 ? f.getValue() / (1 - fixedSum) * sum : f.getValue());
        double total = 0;
        for (Map.Entry<Creature, Double> e : table.entrySet()) {
            e.setValue(weight(e.getKey(), spot, rig, e.getValue()));
            total += e.getValue();
        }
        for (Map.Entry<Creature, Double> e : table.entrySet()) e.setValue(e.getValue() / total);
        return table;
    }

    /** Chance per catch for every creature: the spot's own table, partly replaced by event and hotspot creatures */
    public Map<Creature, Double> chances(Spot spot, Rig rig) {
        List<Creature> normal = new ArrayList<>();
        for (Creature c : data.creatures) {
            boolean here = c.lava == spot.lava && (spot.pools.contains(c.pool) || spot.extras.contains(c.name));
            // Carrot King comes in any water
            if (here || !spot.lava && c.name.equals("Carrot King")) normal.add(c);
        }
        // Worm Bait: in the Crystal Hollows only worms bite
        if (rig.bait.equals("Worm Bait") && spot.hollows() && normal.stream().anyMatch(c -> c.name.endsWith("Worm"))) {
            normal.removeIf(c -> !c.name.endsWith("Worm"));
        }

        List<String> pools = new ArrayList<>();
        List<Double> odds = new ArrayList<>();
        if (s.spooky && !spot.lava) {
            pools.add("Spooky");
            odds.add(Math.min(0.75, 0.15 + 0.01 * s.spookySavant + (rig.bait.equals("Spooky Bait") ? 0.15 : 0)
                    + (rig.hook.equals("Spooky Hook") ? 0.2 : 0) + (rig.pet.equals("Bat (Mythic)") ? 0.2 : 0)));
        }
        if (s.shark && !spot.lava) {
            pools.add("Shark");
            odds.add(Math.min(0.8, 0.15 + 0.01 * s.sharkSonar + (rig.bait.equals("Shark Bait") ? 0.2 : 0)
                    + (rig.pet.equals("Megalodon (Legendary)") ? 0.2 : 0) + (s.sharkScale ? 0.2 : 0)));
        }
        if (s.hotspot && spot.canHotspot()) {
            pools.add("Hotspot");
            odds.add(Math.min(0.85, 0.15 + (s.hotspotTonic ? 0.1 : 0) + (rig.hook.equals("Hotspot Hook") ? 0.2 : 0)
                    + (rig.bait.equals("Hotspot Bait") ? 0.2 : 0) + (rig.pet.equals("Hermit Crab (Mythic)") ? 0.2 : 0)));
        }

        // Every category rolls on its own; if several succeed, one of them is picked at random
        double[] share = new double[pools.size()];
        double none = 0;
        for (int mask = 0; mask < 1 << pools.size(); mask++) {
            double p = 1;
            for (int i = 0; i < pools.size(); i++) p *= (mask & 1 << i) != 0 ? odds.get(i) : 1 - odds.get(i);
            int hits = Integer.bitCount(mask);
            if (hits == 0) none += p;
            for (int i = 0; i < pools.size(); i++) {
                if ((mask & 1 << i) != 0) share[i] += p / hits;
            }
        }

        Map<Creature, Double> result = new LinkedHashMap<>();
        double left = none;
        table(normal, spot, rig).forEach((c, p) -> result.merge(c, p * left, Double::sum));
        for (int i = 0; i < pools.size(); i++) {
            String pool = pools.get(i);
            double part = share[i];
            List<Creature> list = data.creatures.stream().filter(c -> c.pool.equals(pool) && c.lava == spot.lava).toList();
            table(list, spot, rig).forEach((c, p) -> result.merge(c, p * part, Double::sum));
        }
        // The Agarimoo rolls after everything else and only for the owner of the placed bucket
        Creature agarimoo = data.creature("Agarimoo");
        if (s.ownBucket && !spot.lava && !rig.bait.equals("Worm Bait") && agarimoo != null) {
            result.replaceAll((c, p) -> p * (1 - agarimoo.fixedChance));
            result.merge(agarimoo, agarimoo.fixedChance, Double::sum);
        }
        return result;
    }

    // ------------------------------------------------------------------ an hour

    /** Creatures per hour: every catch is one, a double hook brings a second */
    private double perHour(Spot spot, Rig rig) {
        return catches(rig) * (1 + doubleHook(spot, rig) / 100);
    }

    /** What a sinker puts into the inventory with each catch; one item is assumed, the Prismarine Sinker's two in equal parts */
    private void addSinker(Result result) {
        double catches = catches(result.rig);
        switch (s.sinker) {
            case "Cod Sinker" -> result.add("RAW_FISH", "Raw Cod", catches, false);
            case "Icy Sinker" -> result.add("ICE", "Ice", catches, false);
            case "Sponge Sinker" -> result.add("SPONGE", "Sponge", catches, false);
            case "Chum Sinker" -> result.add("CHUM", "Chum", catches, false);
            case "Lotus Sinker" -> result.add("LOTUS", "Lotus", catches, false);
            case "Prismarine Sinker" -> {
                result.add("PRISMARINE_SHARD", "Prismarine Shard", catches / 2, false);
                result.add("PRISMARINE_CRYSTALS", "Prismarine Crystals", catches / 2, false);
            }
            case "Festive Sinker" -> {
                if (result.spot.name().startsWith("Jerry")) {
                    result.add("WHITE_GIFT", "White Gift", catches * 0.04, false);
                    result.add("GREEN_GIFT", "Green Gift", catches * 0.008, false);
                    result.add("RED_GIFT", "Red Gift", catches * 0.002, false);
                }
            }
            default -> {
            }
        }
    }

    public Result run(Spot spot, Rig rig) {
        Result result = new Result(spot, rig);
        if (result.treasure()) addTreasureFishing(result);
        else addCreatureFishing(result);
        addSinker(result);
        for (ItemRow row : result.items.values()) {
            double each = price.applyAsDouble(row.id);
            result.ownCoins += row.own * each;
            result.sharedCoins += row.shared * each;
        }
        for (CreatureRow row : result.creatures.values()) {
            row.drops.forEach((id, amount) -> row.coins += amount * price.applyAsDouble(id));
        }
        // A bait is used up by every catch; a double hook takes no second one
        if (s.baitCost && !rig.bait.equals(NONE) && !(rig.bait.equals("Wooden Bait") && !hasRareShard(spot))) result.baitCost = s.hooks * (1 - baitSaved(rig, s.stingySinker && !spot.junk()) / 100) * cost.applyAsDouble(baitId(rig.bait));
        return result;
    }

    /** What another player's catch is worth to you, and how much health a creature needs to be shared at all */
    private static final double LOOT_SHARE = 0.2, LOOT_SHARE_HEALTH = 1500;

    private void addCreatureFishing(Result result) {
        Spot spot = result.spot;
        Rig rig = result.rig;
        Map<Creature, Double> chances = chances(spot, rig);
        addKills(result, chances, 1, false);
        // Every sea creature killed near placed Chumcap Buckets drops one Chum per bucket, up to four; Bucket Lover gives 5 percent per level for an extra one
        double buckets = Math.min(4, Math.max(Math.floor(s.buckets), s.ownBucket ? 1 : 0));
        if (buckets > 0 && !spot.lava) result.add("CHUM", "Chum", perHour(spot, rig) * buckets * (1 + 0.05 * level("Bucket Lover")), false);
        if (rig.pet.equals(DRONE)) addTreasure(result, spot, catches(rig) * CONTRABAND_CHANCE, 0, 0);
        if (s.mates > 0) {
            Map<Creature, Double> shared = new LinkedHashMap<>();
            boolean crimson = spot.lava && spot.pools.contains("Crimson Isle");
            chances.forEach((c, p) -> {
                // The weak die before loot share counts, and the others keep some creatures to themselves
                if ((c.health > LOOT_SHARE_HEALTH || c.shielded) && !NEVER_SHARED.contains(c.name)
                        && (!crimson || CRIMSON_SHARED.contains(c.name))) shared.put(c, p);
            });
            addKills(result, shared, s.mates, true);
        }
    }

    private void addKills(Result result, Map<Creature, Double> chances, int anglers, boolean shared) {
        // Loot share: one's own chances, cut to the loot share factor
        double factor = shared ? LOOT_SHARE : 1;
        for (Map.Entry<Creature, Double> entry : chances.entrySet()) {
            Creature c = entry.getKey();
            // A Puddle Jumper never comes as a double hook
            double kills = entry.getValue() * anglers * (c.name.equals("Puddle Jumper") ? catches(result.rig) : perHour(result.spot, result.rig));
            CreatureRow row = result.creatures.computeIfAbsent(c.name, name -> new CreatureRow(c));
            if (shared) {
                row.shared += kills;
            } else {
                row.own += kills;
                row.chance = entry.getValue();
            }
            row.magicFind = magicFind(c, result.spot, result.rig);
            for (Drop d : c.drops) {
                boolean mf = !d.noMf && (!d.dye || s.mfOnDyes);
                // Above 100 percent the whole part is guaranteed, so the expected amount stays linear
                double expected = kills * d.count * d.chance * (mf ? 1 + row.magicFind / 100 : 1) * factor;
                result.add(d.id, d.item, expected, shared);
                row.drops.merge(d.id, expected, Double::sum);
            }
            // Elasmobranchii Affinity: 50 percent per level for one more fin during the festival
            if (c.pool.equals("Shark") && s.shark && s.sharkAffinity > 0) {
                double fins = kills * 0.5 * s.sharkAffinity * factor;
                result.add("SHARK_FIN", "Shark Fin", fins, shared);
                row.drops.merge("SHARK_FIN", fins, Double::sum);
            }
            if (c.shard.isEmpty()) continue;
            double charm = c.elusive ? 1 : Math.min(100, charm(s, result.spot)) / 100;
            // No loot share factor: every shared kill gives the full shard chance
            double expected = kills * charm * (1 + (s.huntingFortune + karma(c)) / 100);
            if (expected <= 0) continue;
            result.add(c.shard, shardName(c), expected, shared);
            row.drops.merge(c.shard, expected, Double::sum);
        }
    }

    private static final double OCEANDY = 1.38, BRINE_TONIC = 2.75;

    /** Charm Chance against the sea creatures of a spot */
    static double charm(Settings s, Spot spot) {
        return s.charm + (s.oceandy ? OCEANDY : 0) + (s.brineTonic && spot.foragingIsland ? BRINE_TONIC : 0);
    }

    // ------------------------------------------------------------------ treasure

    /** Which treasure table a spot uses; the lava of Moonglade Marsh has the same one as its water (the user, 16.12.) */
    static String treasurePool(Spot spot) {
        if (spot.junk()) return "Junk";
        if (spot.lava) return spot.pools.contains("Crimson Isle") ? "Crimson Isle" : spot.foragingIsland ? "Moonglade Marsh" : "Lava";
        return switch (spot.pools.get(0)) {
            case "Hub" -> "Hub";
            case "Bayou" -> "Backwater Bayou";
            case "Lotus" -> "Lotus Atoll";
            case "Moonglade Marsh" -> "Moonglade Marsh";
            case "Torrhus Canyon" -> "Torrhus Canyon";
            case "Winter" -> "Winter";
            default -> "Water";
        };
    }

    private static final String[] QUALITIES = {"good", "great", "outstanding"};
    /** 10 / 1 percent, the rest is good */
    private static final double GREAT = 0.10, OUTSTANDING = 0.01;
    private static final double[] QUALITY_DYE = {1e-6, 1e-5, 1e-4};

    /** Chance in percent that a catch without a sea creature is a treasure */
    public double treasureChance(Spot spot, Rig rig) {
        double chance = s.treasureChance + (spot.pools.contains("Bayou") ? s.bayouTreasure : 0) + (spot.junk() ? JUNK_CHANCE : 0) + (spot.tomb() ? TOMB_CHANCE : 0);
        if (spot.lava) chance -= Math.min(chance, TreasureGear.underWater(profile));
        for (TreasureGear.Upgrade change : rig.changes) {
            chance += change.chance();
            // The change away from Trashy takes a point with it that was only there in the Bayou
            if (change.from().equals("Trashy") && !spot.pools.contains("Bayou")) chance += 1;
        }
        if (rig.bait.equals("Golden Bait")) chance += 5;
        if (rig.bait.equals("Treasure Bait")) chance += 2.5;
        if (rig.pet.equals(SEAL)) chance += 1;
        if (rig.pet.equals(REINDEER) && spot.pools.contains("Winter")) chance += 5;
        if (rig.pet.equals(HERMIT_CRAB)) chance += TreasureGear.crabRave(profile);
        return Math.min(100, chance * (1 + s.treasurePercent / 100));
    }

    /** Every catch is a treasure or one of the plain items of the place. Nobody shares them, and the Chumcap Bucket and the Drone need sea creatures */
    private void addTreasureFishing(Result result) {
        Spot spot = result.spot;
        List<Treasure> table = data.treasure.get(treasurePool(spot));
        if (table == null) return;
        result.treasureChance = treasureChance(spot, result.rig);
        double treasures = s.hooks * result.treasureChance / 100;
        // Junk too: 17.8 and 1.8 percent of 13,000 junk catches in the user's logs were great and outstanding
        double more = 0.02 * Math.min(6, s.blessing) + (result.rig.bait.equals("Blessed Bait") ? 0.5 : 0) + (result.rig.pet.equals(HERMIT_CRAB) ? 0.1 : 0);
        double moreGreat = more, moreOutstanding = more + TreasureGear.lucky(profile);
        for (TreasureGear.Upgrade change : result.rig.changes) {
            moreGreat += change.great();
            moreOutstanding += change.outstanding();
        }
        result.great = great(spot, moreGreat);
        result.outstanding = outstanding(spot, moreOutstanding);
        // Acid Rain: every fifth piece of junk brings a second one
        addTreasure(result, spot, treasures, moreGreat, moreOutstanding);
        List<Treasure> plain = table.stream().filter(t -> t.quality.equals("normal")).toList();
        double sum = plain.stream().mapToDouble(t -> t.weight).sum();
        for (Treasure t : plain) result.add(t.id, t.item, (s.hooks - treasures) * t.weight / sum * t.count, false);
    }

    /** Part of the treasures that are great; the attributes give 1 percent more per level, junk has its own */
    private double great(Spot spot, double more) {
        return GREAT * (1 + 0.01 * level(spot.junk() ? "Buckle Fisher" : "Great Treasure") + more);
    }

    private double outstanding(Spot spot, double more) {
        return OUTSTANDING * (1 + 0.01 * level(spot.junk() ? "Boot Fisher" : "Outstanding Fisher") + more);
    }

    /**
     * Treasure catches of every quality.
     *
     * @param moreGreat what makes great catches more likely besides the attributes, 0.1 = 10 percent; all of it adds up
     */
    private void addTreasure(Result result, Spot spot, double rolls, double moreGreat, double moreOutstanding) {
        List<Treasure> table = data.treasure.get(treasurePool(spot));
        if (table == null) return;
        double great = great(spot, moreGreat), outstanding = outstanding(spot, moreOutstanding);
        // Hunting Fortune multiplies the shards of a treasure catch (the user's logs: Silentdepth comes as x2 or x3, not alone). On Galatea
        // they come one at a time, only the Shinyfish Shard does not
        double fortune = 1 + s.huntingFortune / 100;
        double placeFortune = treasurePool(spot).equals("Moonglade Marsh") ? 1 : fortune;
        double[] qualityShare = {1 - great - outstanding, great, outstanding};
        for (int q = 0; q < QUALITIES.length; q++) {
            String quality = QUALITIES[q];
            List<Treasure> pool = new ArrayList<>(table.stream().filter(t -> t.quality.equals(quality)).toList());
            if (q == 0) {
                addPlaceShard(pool, spot);
                if (result.rig.bait.equals("Wooden Bait")) pool = woodenPool(pool);
            }
            double catches = rolls * qualityShare[q];
            // The Treasure Dye takes the place of a catch of any quality
            result.add(data.extras.get("Treasure Dye"), "Treasure Dye", catches * QUALITY_DYE[q], false);
            catches *= 1 - QUALITY_DYE[q];
            result.add(data.extras.get("Wet Book"), "Wet Book", catches * EXTRA_SHARE, false);
            if (!spot.junk()) result.add(data.extras.get("Shinyfish Shard"), "Shinyfish Shard", catches * EXTRA_SHARE * fortune, false);
            catches *= 1 - EXTRA_SHARE * (spot.junk() ? 1 : 2);
            if (q == 1 && spot.dwarven()) {
                // Abandoned Quarry: every tenth great catch is a Speckled Teacup
                result.add(data.extras.get("Speckled Teacup"), "Speckled Teacup", catches * 0.1, false);
                catches *= 0.9;
            }
            if (spot.tomb()) {
                // Flexible Fisher: 2.5 percent more of them per level
                double flex = FLEXBONE_SHARE * (1 + 0.025 * level("Flexible Fisher"));
                result.add(data.extras.get("Flexbone"), "Flexbone", catches * flex * FLEXBONES[q], false);
                catches *= 1 - flex;
            }
            double sum = 0;
            for (Treasure t : pool) sum += treasureWeight(t);
            for (Treasure t : pool) {
                // Cheapstake: 10 percent more coins
                double each = t.id.equals("COINS") ? 1.1 : t.id.startsWith("SHARD_") ? placeFortune : 1;
                result.add(t.id, t.item, catches * treasureWeight(t) / sum * t.count * each, false);
            }
        }
    }

    /** One shard each for three places */
    private void addPlaceShard(List<Treasure> good, Spot spot) {
        if (spot.junk()) return;
        if (spot.hollows()) good.add(extra("Silentdepth Shard", 0.5));
        if (spot.dwarven()) good.add(extra("Abyssal Lanternfish Shard", 0.5));
        if (spot.pools.contains("Crimson Isle")) good.add(extra("Inferno Koi Shard", 0.5));
    }

    /**
     * Wooden Bait: "Ensures your next GOOD CATCH hooks a Rare Fish Shard. Will not be consumed if no Rare Shards are available to catch."
     * So a good catch is one of the rare shards of the place, and everything stays as it is where there is none. The Piranha is listed
     * twice in the Moonglade Marsh; the wiki counts the rarer entry for this bait.
     */
    private static List<Treasure> woodenPool(List<Treasure> good) {
        Map<String, Treasure> rare = new LinkedHashMap<>();
        for (Treasure t : good) {
            if (RARE_SHARDS.contains(t.id)) rare.merge(t.id, t, (a, b) -> a.weight <= b.weight ? a : b);
        }
        return rare.isEmpty() ? good : new ArrayList<>(rare.values());
    }

    private boolean hasRareShard(Spot spot) {
        List<Treasure> table = data.treasure.get(treasurePool(spot));
        if (table == null) return false;
        List<Treasure> good = new ArrayList<>(table.stream().filter(t -> t.quality.equals("good")).toList());
        addPlaceShard(good, spot);
        return good.stream().anyMatch(t -> RARE_SHARDS.contains(t.id));
    }

    /** Lucky Rod: treasure shards are 10 percent easier to find */
    private static double treasureWeight(Treasure t) {
        return t.weight * (t.id.startsWith("SHARD_") ? 1.1 : 1);
    }

    private Treasure extra(String name, double weight) {
        return Treasure.of(name, data.extras.get(name), weight);
    }

    // ------------------------------------------------------------------ the best gear

    /** False for gear that changes nothing at this spot right now, so the search can leave it out */
    private boolean canMatter(String gear, Spot spot) {
        boolean forTreasure = List.of(TREASURE_HOOK, "Golden Bait", "Treasure Bait", "Blessed Bait", SEAL, REINDEER).contains(gear);
        if (gear.equals("Wooden Bait")) return s.treasure && hasRareShard(spot);
        if (s.treasure) {
            if (gear.equals(REINDEER)) return spot.pools.contains("Winter");
            return forTreasure || gear.equals(HERMIT_CRAB) || gear.equals(DOLPHIN) && s.baitCost || gear.equals(NONE);
        }
        if (forTreasure) return false;
        if (gear.startsWith("Spooky") || gear.startsWith("Bat ")) return s.spooky && !spot.lava;
        if (gear.startsWith("Shark") || gear.startsWith("Megalodon")) return s.shark && !spot.lava;
        if (gear.startsWith("Hotspot") || gear.startsWith("Hermit Crab")) return s.hotspot && spot.canHotspot();
        if (gear.startsWith("Baby Yeti")) return spot.pools.contains("Winter");
        if (gear.equals("Worm Bait")) return spot.hollows();
        if (gear.equals("Puddle Jumper Hook")) return spot.pools.contains("Lotus");
        // Never suggested: it only pays through the rare Carrot King
        return !gear.equals("Carrot Bait");
    }

    /** Only a real gain counts, so gear without effect stays off */
    private boolean better(Result now, Result best) {
        return best == null || (s.forDyes ? now.dyes() > best.dyes() * (1 + 1e-9) : now.total() > best.total() + 0.5);
    }

    /** Tries every hook with every bait and pet for one spot and returns what earns most */
    public Result best(Spot spot) {
        Result best = null;
        for (String pet : PETS) {
            if (!canMatter(pet, spot)) continue;
            Result withPet = null;
            for (String hook : HOOKS) {
                if (!canMatter(hook, spot) || s.treasure && hook.equals(NONE)) continue;
                for (String bait : BAITS) {
                    if (!canMatter(bait, spot)) continue;
                    Result now = run(spot, new Rig(hook, bait, pet));
                    if (better(now, withPet)) withPet = now;
                }
            }
            if (withPet != null && better(withPet, best)) best = withPet;
        }
        return s.treasure ? upgraded(spot, best) : withBeacon(spot, best);
    }

    /** The best Beacon effect for the best gear; which hook and bait are best hardly depends on it. Nothing changes if nobody knows what is on now */
    private Result withBeacon(Spot spot, Result start) {
        Result best = start;
        if (s.beacon.isEmpty()) return best;
        for (String effect : BEACONS) {
            if (effect.equals(s.beacon)) continue;
            Result with = run(spot, start.rig.withBeacon(effect));
            if (better(with, best)) best = with;
        }
        return best;
    }

    /** Treasure fishing: goes on from the best hook, bait and pet with everything else that can be changed, until no single change brings more */
    private Result upgraded(Spot spot, Result start) {
        Result best = start;
        while (true) {
            Result now = best;
            for (TreasureGear.Upgrade change : upgrades) {
                if (best.rig.changes.contains(change) || !change.worksAt(spot)) continue;
                Result with = run(spot, with(now.rig, change));
                if (better(with, best)) best = with;
            }
            // What pays more, chance or quality, depends on the rest
            for (String pet : PETS) {
                if (!canMatter(pet, spot)) continue;
                for (String bait : BAITS) {
                    if (!canMatter(bait, spot)) continue;
                    Result with = run(spot, new Rig(now.rig.hook, bait, pet, now.rig.changes, now.rig.beacon));
                    if (better(with, best)) best = with;
                }
            }
            if (best == now) return best;
        }
    }

    /** The gear with one more change; a rod has only one reforge */
    private static Rig with(Rig rig, TreasureGear.Upgrade change) {
        Set<TreasureGear.Upgrade> changes = new LinkedHashSet<>(rig.changes);
        if (change.part().equals(TreasureGear.REFORGE)) changes.removeIf(other -> other.part().equals(TreasureGear.REFORGE));
        changes.add(change);
        return new Rig(rig.hook, rig.bait, rig.pet, changes, rig.beacon);
    }

    /** Every spot under the events switched on, best first */
    public List<SpotRow> compare() {
        List<SpotRow> list = new ArrayList<>();
        for (Spot spot : spots(s.treasure)) list.add(row(spot));
        sort(list, s.forDyes);
        return list;
    }

    /** Where one can fish; the two extra places only matter when fishing for treasure */
    static List<Spot> spots(boolean treasure) {
        List<Spot> spots = new ArrayList<>(SPOTS);
        if (treasure) spots.addAll(List.of(JUNK, TOMB));
        return spots;
    }

    static void sort(List<SpotRow> rows, boolean forDyes) {
        rows.sort(Comparator.comparingDouble((SpotRow row) -> forDyes ? row.best.dyes() : row.best.total()).reversed());
    }

    /** One spot: what the gear worn brings there, the best gear and the Beacon effects */
    SpotRow row(Spot spot) {
        Result worn = run(spot, s.treasure ? new Rig(TREASURE_HOOK, s.rig.bait, s.rig.pet) : s.rig), best = best(spot);
        Map<String, Result> beacons = new LinkedHashMap<>();
        if (!s.treasure && !s.beacon.isEmpty()) {
            for (String effect : BEACONS) beacons.put(effect, run(spot, worn.rig.withBeacon(effect.equals(s.beacon) ? "" : effect)));
        }
        return new SpotRow(worn, best, missing(spot, worn, best), beacons);
    }

    private List<Step> missing(Spot spot, Result worn, Result best) {
        List<Step> steps = new ArrayList<>();
        // What is worn can be better than the search, which leaves some gear out
        if (!better(best, worn)) return steps;
        Result now = worn;
        while (true) {
            Step next = null;
            Rig has = now.rig, goal = best.rig;
            if (!has.hook.equals(goal.hook)) next = step(spot, "Hook", has.hook, goal.hook, now, new Rig(goal.hook, has.bait, has.pet, has.changes, has.beacon), next);
            if (!has.bait.equals(goal.bait)) next = step(spot, "Bait", has.bait, goal.bait, now, new Rig(has.hook, goal.bait, has.pet, has.changes, has.beacon), next);
            if (!has.pet.equals(goal.pet)) next = step(spot, "Pet", has.pet, goal.pet, now, new Rig(has.hook, has.bait, goal.pet, has.changes, has.beacon), next);
            if (!has.beacon.equals(goal.beacon)) next = step(spot, "Beacon", s.beacon, goal.beacon, now, has.withBeacon(goal.beacon), next);
            for (TreasureGear.Upgrade change : goal.changes) {
                if (!has.changes.contains(change)) next = step(spot, change.part(), change.from(), change.to(), now, with(has, change), next);
            }
            if (next == null) return steps;
            steps.add(next);
            now = next.after;
        }
    }

    private Step step(Spot spot, String part, String from, String to, Result now, Rig rig, Step other) {
        Result after = run(spot, rig);
        return other == null || better(after, other.after) ? new Step(part, from, to, now, after) : other;
    }

    // ------------------------------------------------------------------ names

    /** The bazaar still knows two baits by their former names */
    static String baitId(String bait) {
        if (bait.equals("Epic Bait")) return "DARK_BAIT";
        if (bait.equals("Legendary Bait")) return "LIGHT_BAIT";
        return bait.toUpperCase(Locale.ROOT).replace(' ', '_');
    }

    /** The bazaar lists a few shards under another name than the creature's; that name is shown too */
    public static String shardName(Creature c) {
        String own = c.label().startsWith("The ") ? c.label().substring(4) : c.label();
        StringBuilder listed = new StringBuilder();
        for (String word : c.shard.replace("SHARD_", "").split("_")) listed.append(listed.isEmpty() ? "" : " ").append(Sources.capital(word));
        if (listed.toString().replace(" ", "").equalsIgnoreCase(own.replace(" ", ""))) return own + " Shard";
        return own + " Shard (= " + listed + ")";
    }
}
