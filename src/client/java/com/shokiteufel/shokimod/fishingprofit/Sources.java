package com.shokiteufel.shokimod.fishingprofit;

import com.shokiteufel.shokimod.fishingprofit.GameData.Creature;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The sum over every stat source the player has: the arithmetic behind the character builder. The sources themselves are in {@link SourceTable} */
public final class Sources {

    /** What a source gives to one stat. "only" names the condition under which it counts, empty = always; a single value is multiplied by the level */
    public record Effect(int stat, String only, double[] values) {
        double at(int level) {
            if (level <= 0) return 0;
            return values.length == 1 ? values[0] * level : values[Math.min(level, values.length) - 1];
        }
    }

    public static final class Source {
        public static final int SHARD = 0, CONSUMABLE = 1, OTHER = 2;
        public static final List<String> SECTIONS = List.of("Shards", "Consumables", "Other sources");

        public final String id;
        public final String name;
        public final int section;
        public int max;
        /** Names of the steps ("Seal Talisman", "Seal Ring"); null = just numbers */
        String[] steps;
        public final String note;
        /** Only one source of the same kind can be active: baits, Beacon, the mush drinks */
        String one = "";
        /** Attribute behind a shard; its level is read from the game */
        public String attribute = "";
        /** Does not stand in the game's stat menu */
        boolean outside;
        public final Effect[] effects;

        Source(String id, String name, int section, String note, int max, Effect[] effects) {
            this.id = id;
            this.name = name;
            this.section = section;
            this.note = note;
            this.max = max;
            this.effects = effects;
        }

        public int group() {
            return Stat.groupOf(effects[0].stat());
        }

        public String nameAt(int level) {
            return steps == null ? name : steps[Math.clamp(level, 1, steps.length) - 1];
        }
    }

    /** A wearable piece with the base values of the wiki; rarity 0 = common to 5 = mythic */
    public record Item(String slot, String name, int rarity, int stars, int gems, Effect[] effects) {
    }

    public record Reforge(String kind, String name, String doubledIn, Effect[] values) {
    }

    /** Weather is left out on purpose: it is a bonus on top and not something to plan with */
    public record Place(String name, double cap, List<String> tags) {
    }

    /** One of the five setups: gear, hook, bait and the hooks per hour it was fished with */
    public static final class Loadout {
        public Map<String, String> gear = new HashMap<>();
        public Map<String, String> reforge = new HashMap<>();
        /** Empty: as on the rod and in the hotbar */
        public String hook = "", bait = "";
        /** The Beacon effect by name, "None", or empty for the one set elsewhere */
        public String beacon = "";
        /** 0 = the general hooks per hour */
        public double hooks;
    }

    /** What the player picked in the builder; only what differs from the read values is kept */
    public static final class Build {
        public Map<String, Integer> levels = new HashMap<>();
        /** Slot to name of a wiki item, "-" = empty; missing = the piece from the game */
        public Map<String, String> gear = new HashMap<>();
        public Map<String, String> reforge = new HashMap<>();
        /** 0 = as the game lists it, otherwise 50 */
        public int fishingLevel;
        /** The other loadouts; the active one lives in gear and reforge above */
        public List<Loadout> loadouts = new ArrayList<>();
        public int active;
        /** The Glowing Mush Mixin in the God Potion, on its own */
        public boolean mixin;
        /** Also count the mayor perks, which are only there while the mayor is */
        public boolean countTicks;

        /** Loadout "index" as it is now */
        public Loadout loadout(int index) {
            while (loadouts.size() < Loadouts.COUNT) loadouts.add(new Loadout());
            Loadout loadout = loadouts.get(index);
            if (index == active) {
                loadout.gear = gear;
                loadout.reforge = reforge;
            }
            return loadout;
        }

        /** Makes another loadout the one that is shown and calculated with */
        public void select(int index) {
            Loadout now = loadout(active);
            now.gear = new HashMap<>(gear);
            now.reforge = new HashMap<>(reforge);
            active = Math.clamp(index, 0, Loadouts.COUNT - 1);
            gear = new HashMap<>(loadouts.get(active).gear);
            reforge = new HashMap<>(loadouts.get(active).reforge);
        }
        /** Empty: where the stats were read */
        public String place = "";
        /** Number of the stat the hotspot gives, -1 = not in a hotspot */
        public int hotspot = -1;
        public boolean festival;
        public String creature = "";
        /** Index into {@link #BOBBIN}, -1 = as on the armor read from the game */
        public transient int bobbin = -1;
        public transient int bobbers = 5;
        /** Placed Chumcap Buckets close by */
        public transient int buckets;
        /** The stat the Beacon gives, {@link Stat#COUNT} = none, -1 = what the game shows */
        public transient int beacon = -1;
        public transient int beaconLevel;

        /** What the setup page decides for the whole window is the same here */
        void take(Inputs inputs) {
            bobbin = inputs.bobbin();
            bobbers = inputs.bobbers();
            buckets = inputs.buckets();
            beacon = inputs.beacon();
            beaconLevel = inputs.beaconLevel();
        }
    }

    /** One line of the sum behind a stat: whether it stands in the game's stat menu as well, and whether Bobbin' Time raises it */
    public record Part(String name, int stat, double value, boolean menu, boolean boosted) {
    }

    public static final class Total {
        public final List<Part> parts = new ArrayList<>();
        public double percent;
        public double bobbinPercent;
        public final double[] raw = new double[Stat.COUNT];
        public final double[] value = new double[Stat.COUNT];
        public final double[] menu = new double[Stat.COUNT];
        public final double[] cap = new double[Stat.COUNT];

        private void add(String name, int stat, double value, boolean menu, boolean boosted) {
            if (Math.abs(value) < 1e-9) return;
            parts.add(new Part(name, stat, value, menu, boosted && Stat.percent(stat)));
        }
    }

    static final List<String> ARMOR_SLOTS = List.of("helmet", "chestplate", "leggings", "boots");
    public static final List<String> SLOTS = List.of("rod", "line", "sinker", "helmet", "chestplate", "leggings", "boots", "necklace", "cloak", "belt", "gloves", "pet", "petitem");
    public static final List<String> SLOT_NAMES = List.of("Rod", "Line", "Sinker", "Helmet", "Chestplate", "Leggings", "Boots", "Necklace", "Cloak", "Belt", "Gloves", "Pet (Lvl 100)", "Pet item");

    /** Percent on the fishing stats for each worn piece and each bobber */
    public static final List<String> BOBBIN = List.of("None", "III", "IV", "V");
    static final double[] BOBBIN_VALUE = {0, 0.6, 0.8, 1};
    private static final double[] HOTSPOT_VALUE = {15, 5, 2, 5, 1};
    /** Perfect Aquamarine per slot */
    private static final double[] GEM = {2.5, 2.5, 3.5, 4, 4.5, 5};
    private static final Pattern STAT_LINE = Pattern.compile("^([A-Z][A-Za-z ]+): ([+-][\\d,]+(?:\\.\\d+)?).*");

    static final String TEMPLE = "Starborn Temple", CHUMCAP = "Chumcap Buckets", FOREST_FISHER = "Forest fishing perk";
    /** Sources that are a mayor's perk, by the name Hypixel's election data uses */
    private static final Map<String, String> MAYOR = Map.of("Marina: Luck of the Sea 2.0", "luck of the sea 2.0", "Marina: Double Trouble", "double trouble",
            "Aatrox: Pathfinder", "pathfinder", "Mayor Diana", "huntress' intuition", "Mayor Aura", "work better");

    /**
     * Sources the game's list of bonuses calls by a name that was seen there, "name|category" where the name alone is not enough. If such a list was read completely
     * and does not name the source, the player does not have it.
     */
    private static final Map<String, String> LISTED = Map.ofEntries(Map.entry("Brain Food", "Brain Food"), Map.entry("Diana's Bookshelf", "Diana's Bookshelf"),
            Map.entry("Necron's Ladder", "Necron's Ladder"), Map.entry("Booster Cookie", "Booster Cookie"), Map.entry("Divine Gift", "Divine Gift"),
            Map.entry("Community Shop", "Magic Find|Community Shop"), Map.entry("Combat Level 60", "Combat Skill"), Map.entry("Pet Score", "Pet Score Bonus"),
            Map.entry("Enderman Slayer 9", "Voidgloom Seraph"), Map.entry("Future Calories Talisman", "Future Calories Talisman"));
    /** Event perks and stews by their name in "Tasks ➜ Event" */
    private static final List<String> TASKS = List.of("Elusive Hunter", "Denture Collector", "Icy Hook");

    private final Build build;
    private final Profile profile;

    public Sources(Build build, Profile profile) {
        this.build = build;
        this.profile = profile;
    }

    public static List<Source> all() {
        return SourceTable.ALL;
    }

    public static List<Place> places() {
        return SourceTable.PLACES;
    }

    public static List<String> itemsFor(String slot) {
        return SourceTable.ITEMS.stream().filter(i -> i.slot().equals(slot)).map(Item::name).toList();
    }

    public static List<String> reforgesFor(String slot) {
        String kind = kindOf(slot);
        return SourceTable.REFORGES.stream().filter(r -> r.kind().equals(kind)).map(Reforge::name).toList();
    }

    public static String kindOf(String slot) {
        if (slot.equals("rod")) return "rod";
        if (ARMOR_SLOTS.contains(slot)) return "armor";
        return List.of("necklace", "cloak", "belt", "gloves").contains(slot) ? "equipment" : "";
    }

    public Place place() {
        String wanted = build.place.isEmpty() ? profile.statsArea : build.place;
        for (Place place : places()) {
            if (place.name().equals(wanted)) return place;
        }
        return places().get(0);
    }

    // ------------------------------------------------------------------ what the player has

    /** Level of a source: as the player set it, otherwise as read from the game, otherwise 0 (a shard nobody has seen yet: maxed, as in the rest of the calculator) */
    public int level(Source source) {
        if (source.name.equals(CHUMCAP)) return build.buckets;
        if (source.one.equals("beacon") && build.beacon >= 0) return build.beacon == source.effects[0].stat() ? build.beaconLevel : 0;
        Integer own = build.levels.get(source.id);
        if (own != null) return Math.clamp(own, 0, source.max);
        int read = read(source);
        return read >= 0 ? read : source.attribute.isEmpty() ? 0 : 10;
    }

    /** The level the game's menus showed, or -1: not read, or not readable at all */
    public int read(Source source) {
        if (!source.attribute.isEmpty()) return profile.levelOf(source.attribute);
        if (source.name.equals("Bestiary")) return 1;
        if (source.one.equals("bait")) return profile.bait.isEmpty() ? -1 : source.name.equals(profile.bait) ? 1 : 0;
        if (source.one.equals("beacon")) {
            double value = profile.beacon(Stat.NAMES.get(source.effects[0].stat()));
            return value <= 0 ? (int) value : levelFor(source, source.effects[0], value);
        }
        // The list of bonuses names it only on the Crimson Isle, so what was seen once is kept
        if (source.name.equals(SourceTable.TROPHY_BAIT)) return profile.trophyBait > 0 ? (int) Math.min(source.max, Math.round(profile.trophyBait)) : -1;
        if (source.name.equals(TEMPLE)) return profile.temple < 0 ? -1 : profile.temple > 0 ? 1 : 0;
        if (TASKS.contains(source.name) || source.note.startsWith("Witches Stew")) {
            Profile.Task task = profile.tasks.get(Profile.lower(source.name));
            return task == null ? -1 : task.max() == 0 ? task.done() ? source.max : 0 : Math.min(source.max, task.level());
        }
        if (MAYOR.containsKey(source.name)) {
            if (profile.mayorPerks == null) return -1;
            if (profile.mayorPerks.contains(MAYOR.get(source.name))) return 1;
            // Jerry lends himself another mayor's perks, and the election data does not say whose
            return profile.mayorPerks.contains("perkpocalypse") ? -1 : 0;
        }
        Profile.Perk perk = profile.tree.get(Profile.lower(source.name));
        if (perk != null) return Math.min(source.max, perk.level());
        int listed = listed(source);
        if (listed >= 0) return listed;
        if (source.section == Source.CONSUMABLE && source.max == 1 && profile.effects != null && profile.effects.contains(source.name)) return 1;
        if (!isAccessory(source)) return -1;
        int best = 0;
        for (int step = 1; step <= (source.steps == null ? 1 : source.steps.length); step++) {
            String name = source.nameAt(step);
            for (String own : profile.accessories) {
                // A reforge stands in front of the name
                if (own.equals(name) || own.endsWith(" " + name)) best = step;
            }
        }
        if (best > 0) return best;
        return profile.accessoryPages.complete() ? 0 : -1;
    }

    /** The level behind the value in the game's list of bonuses, 0 if a complete list does not name the source, -1 if nobody knows */
    private int listed(Source source) {
        String known = LISTED.get(source.name);
        boolean missing = false;
        for (Effect effect : source.effects) {
            if (!effect.only().isEmpty()) continue;
            String stat = Stat.NAMES.get(effect.stat());
            for (Profile.Bonus bonus : profile.bonuses(stat)) {
                if (!names(source, known, bonus)) continue;
                int level = levelFor(source, effect, bonus.value());
                if (level > 0) return level;
            }
            missing |= known != null && profile.bonusesComplete(stat);
        }
        return missing ? 0 : -1;
    }

    private static boolean names(Source source, String known, Profile.Bonus bonus) {
        if (known != null) {
            int bar = known.indexOf('|');
            return bar < 0 ? bonus.name().equals(known) : bonus.name().equals(known.substring(0, bar)) && bonus.category().equals(known.substring(bar + 1));
        }
        for (int step = 1; step <= (source.steps == null ? 1 : source.steps.length); step++) {
            // "Beastslayer's Codex (Mythic)" is a Beastslayer's Codex
            String name = source.nameAt(step).replaceAll(" \\(.*", "");
            if (bonus.name().equals(name) || bonus.name().endsWith(" " + name)) return true;
        }
        return false;
    }

    /** The level that gives exactly this value; -1 if none does or several do */
    private static int levelFor(Source source, Effect effect, double value) {
        int found = -1;
        for (int level = 1; level <= source.max; level++) {
            if (Math.abs(effect.at(level) - value) > 0.01) continue;
            if (found > 0) return -1;
            found = level;
        }
        return found;
    }

    /** Can the Accessory Bag tell? Accessories whose steps are called differently from the list here are left to the player */
    private static boolean isAccessory(Source source) {
        return source.section == Source.OTHER && (source.note.equals("accessory") || source.note.startsWith("accessory with"))
                && !source.name.startsWith("Pulse") && !source.name.startsWith("Beastslayer");
    }

    /** Magic Find on this creature from perks and accessories that /stats does not show */
    double onMob(Creature creature) {
        double sum = 0;
        for (Source source : SourceTable.MOB_PERKS) {
            for (Effect effect : source.effects) {
                if (SourceTable.onMob(effect) && holds(effect.only(), creature)) sum += effect.at(level(source));
            }
        }
        return sum;
    }

    /** Ticks of the player's own where the game showed a value too */
    public List<String> ownButRead() {
        return all().stream().filter(source -> build.levels.containsKey(source.id) && read(source) >= 0).map(source -> source.id).toList();
    }

    /** Sets a level; of baits, Beacon effects and mush drinks only one stays on */
    public void set(Source source, int level) {
        build.levels.put(source.id, level);
        if (level <= 0 || source.one.isEmpty()) return;
        for (Source other : all()) {
            if (other != source && other.one.equals(source.one) && level(other) > 0) build.levels.put(other.id, 0);
        }
    }

    /** The stats in a piece's description; the first number of a line already holds reforge, stars and gems */
    static double[] worn(Gear gear) {
        double[] sum = new double[Stat.COUNT];
        for (String text : gear.lore) {
            Matcher m = STAT_LINE.matcher(text.trim());
            int stat = m.matches() ? Stat.NAMES.indexOf(m.group(1)) : -1;
            if (stat >= 0) sum[stat] += Double.parseDouble(m.group(2).replace(",", ""));
        }
        return sum;
    }

    static final String OWN = "own:";

    /** The piece in a slot as the game described it: a remembered one of the player's that was picked, else the worn one */
    Gear piece(String slot) {
        String chosen = choice(slot);
        if (chosen.startsWith(OWN)) return profile.owned.get(chosen.substring(OWN.length()));
        return chosen.isEmpty() ? profile.worn(slot) : null;
    }

    /** The hook on the rod of this setup; {@code otherwise} where the rod is not known by its description (picked from the table) */
    String rodHook(String otherwise) {
        if (choice("rod").equals("-")) return Calc.NONE;
        Gear rod = piece("rod");
        if (rod == null) return otherwise;
        return Calc.HOOKS.contains(rod.hook) ? rod.hook : Calc.NONE;
    }

    private static final java.util.Set<String> LAVA_RODS = java.util.Set.of("Hellfire Rod", "Inferno Rod", "Magma Rod", "Topaz Rod");

    /** Does the rod of this setup fish in lava (true) or in water (false)? Null without a rod: then nothing is ruled out */
    Boolean lavaRod() {
        String name = nameIn("rod");
        if (name.isEmpty()) return null;
        Gear rod = piece("rod");
        if (rod != null) return rod.lore.stream().anyMatch(line -> line.trim().equals("Lava Rod"));
        return LAVA_RODS.contains(name);
    }

    /** What is chosen for a slot: the name of a wiki item, "" = the game's piece, "-" = nothing, "own:..." = a remembered item */
    public String choice(String slot) {
        return build.gear.getOrDefault(slot, "");
    }

    /** Name of the piece in a slot: from the game or picked; "" = empty */
    public String nameIn(String slot) {
        String chosen = choice(slot);
        if (chosen.startsWith(OWN)) return chosen.substring(OWN.length());
        if (chosen.isEmpty() && (slot.equals("line") || slot.equals("sinker")) && choice("rod").startsWith(OWN)) {
            Gear rod = piece("rod");
            return rod == null ? "" : slot.equals("line") ? rod.line : rod.sinker;
        }
        return chosen.equals("-") ? "" : chosen.isEmpty() ? gameName(slot) : chosen;
    }

    /** Name of the piece the game showed in a slot, "" = none */
    public String gameName(String slot) {
        String owner = slot.equals("line") || slot.equals("sinker") ? "rod" : slot.equals("petitem") ? "pet" : slot;
        Gear piece = profile.worn(owner);
        if (piece == null) return "";
        return switch (slot) {
            case "line" -> piece.line;
            case "sinker" -> piece.sinker;
            case "petitem" -> piece.held;
            default -> piece.name;
        };
    }

    private static Item find(String slot, String name) {
        for (Item item : SourceTable.ITEMS) {
            if (item.slot().equals(slot) && item.name().equals(name)) return item;
        }
        return null;
    }

    // ------------------------------------------------------------------ conditions

    /** Does a condition hold for the chosen place, pet and creature? */
    public boolean holds(String only, Creature creature) {
        switch (only) {
            case "" -> {
                return true;
            }
            case "hotspot" -> {
                return build.hotspot >= 0;
            }
            case "festival" -> {
                return build.festival;
            }
            case "mob" -> {
                return creature != null;
            }
            case "lava" -> {
                return creature != null && creature.lava;
            }
            default -> {
            }
        }
        int colon = only.indexOf(':');
        if (colon < 0) return place().tags().contains(only);
        String kind = only.substring(0, colon);
        String value = only.substring(colon + 1);
        if (kind.equals("pet")) return nameIn("pet").contains(value);
        if (creature == null) return false;
        return switch (kind) {
            case "type" -> value.equals("Elusive") && creature.elusive || creature.is(value);
            case "pool" -> creature.pool.equals(value);
            case "name" -> creature.label().equals(value);
            case "rarity" -> creature.rarity.equalsIgnoreCase(value);
            case "shard" -> creature.shardRarity.equals(value);
            default -> false;
        };
    }

    /** Depends on the creature or on the hotspot: the game's stat menu cannot show it */
    private static boolean inMenu(String only) {
        return !only.equals("hotspot") && !only.equals("mob") && (only.indexOf(':') < 0 || only.startsWith("pet:"));
    }

    /** A condition in words, "" for none */
    public static String words(String only) {
        String value = only.substring(only.indexOf(':') + 1);
        return switch (only) {
            case "" -> "";
            case "fishing" -> "Bayou/Lotus only";
            case "foraging" -> "foraging islands only";
            case "mining" -> "mining islands only";
            case "combat" -> "combat islands only";
            case "farming" -> "Farming Islands only";
            case "bayou" -> "Bayou only";
            case "lotus" -> "Lotus Atoll only";
            case "jerry" -> "Jerry's only";
            case "hollows" -> "Crystal Hollows only";
            case "glacite" -> "Glacite Tunnels only";
            case "crimson" -> "Crimson Isle only";
            case "hub" -> "Hub only";
            case "hotspot" -> "in a hotspot only";
            case "festival" -> "Fishing Festival only";
            case "mob" -> "per creature";
            default -> only.startsWith("pet:") ? "with " + value + " only"
                    : only.startsWith("rarity:") ? "on " + capital(value) + " creatures only"
                    : only.startsWith("shard:") ? "on " + capital(value) + " shards only"
                    : only.startsWith("pool:") ? "on " + value + " creatures only"
                    : "on " + value + " only";
        };
    }

    static String capital(String text) {
        return text.isEmpty() ? text : text.charAt(0) + Profile.lower(text.substring(1));
    }

    // ------------------------------------------------------------------ the sum

    /** How strong the shards of one kind are made by their echo */
    private double echo(String attribute) {
        return 1 + 0.02 * levelOf(attribute) * (1 + 0.05 * levelOf("Echo of Echoes"));
    }

    /** Is Marina's perk on that makes double hooks out of Sea Creature Chance? */
    boolean doubleTrouble() {
        return levelOf("Marina: Double Trouble") > 0;
    }

    private int levelOf(String name) {
        for (Source source : all()) {
            if (source.name.equals(name) || source.attribute.equals(name)) return level(source);
        }
        return 0;
    }

    /** What one source gives at a level; whether its condition holds is not asked here, so that the list can show it either way */
    public double value(Source source, Effect effect, int level, Creature creature) {
        double value = effect.at(level);
        if (source.name.equals("Bestiary")) return creature == null || level == 0 ? 0 : 3 * tier(creature);
        if (source.name.equals(TEMPLE)) return level == 0 ? 0 : Math.max(0, profile.temple);
        Profile.Perk perk = profile.tree.get(Profile.lower(source.name));
        if (perk != null && level > 0 && level == Math.min(source.max, perk.level()) && perk.gives()[effect.stat()] > 0) return perk.gives()[effect.stat()];
        if (source.attribute.isEmpty()) return value;
        if (effect.stat() == Stat.TRACK) return value * echo("Echo of Tracking");
        return source.attribute.equals("Hunter's Karma") ? value * echo("Echo of Hunter") : value;
    }

    /** Per level, for the shards whose use is not a number of the stat menu */
    private static final Map<String, Object[]> SHARD_TEXTS = Map.of(
            "Fisherman", new Object[] {"chance to keep the bait", 1.0}, "Bucket Lover", new Object[] {"chance for an extra Chum per bucket", 5.0},
            "Great Treasure", new Object[] {"great treasures", 1.0}, "Outstanding Fisher", new Object[] {"outstanding treasures", 1.0},
            "Buckle Fisher", new Object[] {"great junk", 1.0}, "Boot Fisher", new Object[] {"outstanding junk", 1.0},
            "Flexible Fisher", new Object[] {"Flexbone", 2.5}, "Echo of Tracking", new Object[] {"stronger tracker shards", 2.0},
            "Echo of Echoes", new Object[] {"stronger echo shards", 5.0}, "Echo of Hunter", new Object[] {"stronger Hunter's Karma", 2.0});

    /** What an attribute gives at a level, in words */
    String shardText(String attribute, int level) {
        Object[] text = SHARD_TEXTS.get(attribute);
        if (text != null) return "+" + Inputs.plain((double) text[1] * level) + "% " + text[0];
        StringBuilder gives = new StringBuilder();
        for (Source source : all()) {
            if (!source.attribute.equals(attribute)) continue;
            for (Effect e : source.effects) {
                double each = level <= 0 ? 0 : value(source, e, level, null);
                String only = words(e.only());
                gives.append(gives.isEmpty() ? "" : ", ").append('+').append(Inputs.plain(each)).append(' ').append(Stat.NAMES.get(e.stat()))
                        .append(only.isEmpty() ? "" : " (" + only + ")");
            }
        }
        return gives.toString();
    }

    private int tier(Creature c) {
        Integer tier = profile.bestiary.get(Profile.key(c.label()));
        return tier == null ? c.maxTier : Math.clamp(tier, 0, c.maxTier);
    }

    /** The level of Bobbin' Time that counts, as an index into {@link #BOBBIN}: picked, or the highest on the worn armor */
    public int bobbin() {
        if (build.bobbin >= 0) return Math.min(3, build.bobbin);
        int level = 0;
        for (String slot : ARMOR_SLOTS) {
            Gear piece = piece(slot);
            // A piece of the table says nothing about enchants: it is taken to have the worn one's
            if (piece == null && !choice(slot).equals("-")) piece = profile.worn(slot);
            if (piece != null) level = Math.max(level, piece.enchant("Bobbin' Time"));
        }
        return Math.clamp(level - 2, 0, 3);
    }

    static int bobbinOn(Profile profile) {
        int level = 0;
        for (String slot : ARMOR_SLOTS) {
            Gear piece = profile.worn(slot);
            if (piece != null) level = Math.max(level, piece.enchant("Bobbin' Time"));
        }
        return Math.clamp(level - 2, 0, 3);
    }

    /** The Fishing level counted on the stat sheet: the player's choice, else what the game's bonus list says, else the highest */
    public int fishingLevel() {
        if (build.fishingLevel > 0) return Math.min(50, build.fishingLevel);
        for (Profile.Bonus bonus : profile.bonuses("Fishing Speed")) {
            if (bonus.name().startsWith("Fishing") && (bonus.name().contains("Skill") || bonus.name().contains("Level"))) return (int) Math.min(50, bonus.value());
        }
        return 50;
    }

    /**
     * The stat sheet of the inventory view: base, Fishing level (+1 Fishing Speed each), the gear and the shards that count everywhere.
     * Nothing that depends on a place, a creature or a buff.
     */
    public Total sheet() {
        return sheet(true);
    }

    /** @param shards false leaves the shards out */
    Total sheet(boolean shards) {
        Total total = new Total();
        Predicate<String> holds = only -> holds(only, null);
        total.add("Base", Stat.SCC, place().tags().contains("home") ? 5 : 20, true, false);
        total.add("Fishing level " + fishingLevel(), Stat.FS, fishingLevel(), true, false);
        addGear(total, holds);
        if (build.beacon >= 0 && build.beacon < Stat.COUNT) {
            total.add("Beacon", build.beacon, build.beacon == Stat.SCC ? build.beaconLevel : 0.5 * build.beaconLevel, true, false);
        }
        for (Source source : all()) {
            boolean shard = source.section == Source.SHARD;
            // Shards that only count somewhere stay out. Accessories of the bag always count, other ticks only with the switch;
            // Beacon and bait are picked elsewhere
            boolean accessory = !shard && source.note.startsWith("accessory"), mush = source.name.equals("Glowing Mush Mixin");
            // All the player has counts wherever its condition holds; only mayor perks come and go and need the switch
            if (shard ? !shards || java.util.Arrays.stream(source.effects).noneMatch(e -> holds.test(e.only()))
                    : mush ? !build.mixin
                    : build.mixin && source.one.equals("mush") ? true
                    : (source.note.startsWith("mayor perk") || source.name.equals(TEMPLE)) && !build.countTicks || source.one.equals("beacon") || source.one.equals("bait") || source.name.equals(CHUMCAP)) continue;
            int level = mush ? source.max : level(source);
            if (level == 0) continue;
            String name = source.nameAt(level) + (accessory ? " (Accessory)" : source.attribute.isEmpty() ? "" : " (" + source.note + ")");
            for (Effect e : source.effects) {
                if (holds.test(e.only())) total.add(name, e.stat(), value(source, e, level, null), true, false);
            }
        }
        // Bobbin' Time raises the fishing stats; Magic Find and Tracking get it on the creatures
        double pieces = ARMOR_SLOTS.stream().filter(slot -> !nameIn(slot).isEmpty()).count();
        total.bobbinPercent = BOBBIN_VALUE[bobbin()] * pieces * Math.clamp(build.bobbers, 0, 5);
        for (Part part : total.parts) total.value[part.stat()] += part.value() * (Stat.percent(part.stat()) ? 1 + total.bobbinPercent / 100 : 1);
        return total;
    }

    /** What a wiki piece brings as it is, short: "FS 14, SCC 1"; a * marks what only counts under a condition */
    public static String brief(String slot, String name) {
        Item item = find(slot, name);
        if (item == null) return "";
        StringBuilder text = new StringBuilder();
        for (Effect e : item.effects()) {
            String value = e.values()[0] == Math.rint(e.values()[0]) ? String.valueOf((long) e.values()[0]) : String.valueOf(e.values()[0]);
            text.append(text.isEmpty() ? "" : ", ").append(Stat.SHORT.get(e.stat())).append(' ').append(value).append(e.only().isEmpty() ? "" : "*");
        }
        return text.toString();
    }

    public Total sum(Creature creature) {
        Total total = new Total();
        Place place = place();
        Predicate<String> holds = only -> holds(only, creature);

        total.add("Base", Stat.SCC, place.tags().contains("home") ? 5 : 20, true, true);
        addGear(total, holds);

        for (Source source : all()) {
            int level = level(source);
            if (level == 0) continue;
            String name = source.nameAt(level) + (source.attribute.isEmpty() ? "" : " (" + source.note + ")");
            for (Effect e : source.effects) {
                if (holds.test(e.only())) {
                    total.add(name, e.stat(), value(source, e, level, creature), !source.outside && inMenu(e.only()), !source.outside && !e.only().equals("hotspot"));
                }
            }
        }

        if (build.hotspot >= 0 && build.hotspot < HOTSPOT_VALUE.length) {
            boolean twice = nameIn("sinker").equals("Hotspot Sinker");
            total.add("Hotspot" + (twice ? " with Hotspot Sinker" : ""), build.hotspot, HOTSPOT_VALUE[build.hotspot] * (twice ? 2 : 1), false, false);
        }

        long pieces = ARMOR_SLOTS.stream().filter(slot -> !nameIn(slot).isEmpty()).count();
        double bobbin = BOBBIN_VALUE[bobbin()] * pieces * Math.clamp(build.bobbers, 0, 5);
        total.bobbinPercent = bobbin;
        total.percent = bobbin;
        if (nameIn("pet").contains("Baby Yeti") && place.tags().contains("jerry")) total.percent += 20;
        if (creature != null) {
            total.add("Bobbin' Time on sea creatures", Stat.MF, bobbin, false, false);
            total.add("Bobbin' Time on sea creatures", Stat.TRACK, bobbin, false, false);
        }

        // Marina's perk looks at the whole points of the finished Sea Creature Chance
        if (levelOf("Marina: Double Trouble") > 0) {
            double chance = total.parts.stream().filter(p -> p.stat() == Stat.SCC && p.menu()).mapToDouble(Part::value).sum() * (1 + total.percent / 100);
            total.add("Marina: Double Trouble", Stat.DHC, Math.floor(chance + 1e-6) * 0.1, true, true);
        }

        for (int stat = 0; stat < Stat.COUNT; stat++) {
            double factor = Stat.percent(stat) ? 1 + total.percent / 100 : 1;
            total.cap[stat] = switch (stat) {
                case Stat.FS -> place.cap();
                case Stat.DHC, Stat.TRC -> 100;
                case Stat.TPC -> 150;
                case Stat.MF -> 500;
                default -> Double.POSITIVE_INFINITY;
            };
            double menu = 0;
            for (Part part : total.parts) {
                if (part.stat() != stat) continue;
                double value = part.value() * (part.boosted() ? factor : 1);
                total.raw[stat] += value;
                if (part.menu()) menu += value;
            }
            total.value[stat] = Math.min(total.cap[stat], total.raw[stat]);
            total.menu[stat] = Math.min(total.cap[stat], menu);
        }
        return total;
    }

    private static double relicFactor(String held) {
        return held.equals("Hephaestus Relic") ? 1.5 : held.equals("Minos Relic") ? 4 / 3.0 : 1;
    }

    private void addGear(Total total, Predicate<String> holds) {
        for (String slot : SLOTS) {
            String chosen = choice(slot);
            if (chosen.equals("-")) continue;
            boolean rodPart = slot.equals("line") || slot.equals("sinker");
            boolean petItem = slot.equals("petitem");
            // Without a rod there is no line, without a pet nothing to hold
            if (rodPart && nameIn("rod").isEmpty() || petItem && nameIn("pet").isEmpty()) continue;
            if (chosen.isEmpty() && (rodPart || petItem)) {
                // Already inside the numbers of rod or pet, except what only counts in one place
                Item part = find(slot, nameIn(slot));
                if (part == null) continue;
                String owner = choice(petItem ? "pet" : "rod");
                boolean otherOwner = !owner.isEmpty() && !owner.startsWith(OWN);
                for (Effect e : part.effects()) {
                    // A pet lists what its item adds, not what it takes away: Burnt Texts' -50 Fishing Speed stands only in the text
                    boolean unlisted = petItem && e.values()[0] < 0;
                    if ((!e.only().isEmpty() || otherOwner || unlisted) && holds.test(e.only())) total.add(part.name(), e.stat(), e.values()[0], inMenu(e.only()), true);
                }
                continue;
            }
            if (chosen.isEmpty() || chosen.startsWith(OWN)) {
                addWorn(total, slot);
                if (slot.equals("pet")) addAbility(total);
                continue;
            }
            Item item = find(slot, chosen);
            if (item != null) addPicked(total, slot, item, holds);
        }
        addSets(total, holds);
    }

    /** The Ammonite's Fishing Speed comes from an ability, which its stat lines do not hold; taken from the table (Mining 60, Fishing 50) */
    private void addAbility(Total total) {
        String name = nameIn("pet");
        if (!name.contains("Ammonite")) return;
        Item table = find("pet", "Ammonite (Legendary, HotM 10)");
        if (table == null) return;
        for (Effect e : table.effects()) {
            if (e.stat() == Stat.FS) total.add(name, Stat.FS, e.values()[0], false, true);
        }
    }

    /** The piece as the game described it */
    private void addWorn(Total total, String slot) {
        Gear piece = piece(slot);
        if (piece == null) return;
        double[] stats = worn(piece);
        // Another line or pet item than in the game: take the old one out first
        if (slot.equals("rod")) without(stats, choice("line"), "line", piece.line);
        if (slot.equals("pet")) {
            without(stats, choice("petitem"), "petitem", piece.held);
            double relic = relicFactor(nameIn("petitem")) / relicFactor(piece.held);
            for (int stat = 0; stat < Stat.COUNT; stat++) stats[stat] *= relic;
        }
        for (int stat = 0; stat < Stat.COUNT; stat++) total.add(piece.name, stat, stats[stat], true, true);
    }

    /** A piece from the wiki's table: counts as recombobulated and with every star, a rod with its highest enchants */
    private void addPicked(Total total, String slot, Item item, Predicate<String> holds) {
        String kind = kindOf(slot);
        int rarity = Math.min(5, item.rarity() + 1);
        double factor = !kind.isEmpty() ? 1 + 0.02 * item.stars() : slot.equals("pet") ? relicFactor(nameIn("petitem")) : 1;
        for (Effect e : item.effects()) {
            // The Ammonite's Fishing Speed is its "Gift of the Ammonite": levels, not a pet stat, so the Relic does not raise it
            boolean ability = e.stat() == Stat.FS && item.name().startsWith("Ammonite");
            if (holds.test(e.only())) total.add(item.name(), e.stat(), e.values()[0] * (ability ? 1 : factor), inMenu(e.only()), true);
        }
        if (item.gems() > 0) total.add(item.name() + ": Perfect Aquamarine", Stat.FS, item.gems() * GEM[rarity], true, true);
        String name = build.reforge.getOrDefault(slot, "");
        for (Reforge reforge : SourceTable.REFORGES) {
            if (!reforge.kind().equals(kind) || !reforge.name().equals(name)) continue;
            double twice = !reforge.doubledIn().isEmpty() && holds.test(reforge.doubledIn()) ? 2 : 1;
            for (Effect e : reforge.values()) total.add(item.name() + ": " + name, e.stat(), e.values()[rarity] * twice, true, true);
            if (name.equals("Trashy") && holds.test("bayou")) total.add(item.name() + ": Trashy", Stat.TRC, 1, true, true);
        }
        if (slot.equals("rod")) {
            total.add("Angler VI", Stat.SCC, 6, true, true);
            total.add("Expertise X", Stat.SCC, 6, true, true);
            total.add("Piscary VII", Stat.FS, 7, true, true);
            total.add("5 Wet Books", Stat.FS, 5, true, true);
            total.add("Looting VII", Stat.MF, 25, true, true);
        }
    }

    private void addSets(Total total, Predicate<String> holds) {
        List<String> names = SLOTS.stream().map(this::nameIn).toList();
        int lord = count(names, "Magma Lord");
        if (lord >= 2) {
            String name = "Lord's Blessing (" + lord + " pieces)";
            total.add(name, Stat.SCC, 0.5 * (lord - 1), true, true);
            if (holds.test("lava")) total.add(name, Stat.MF, 2.5 * (lord - 1), false, false);
        }
        if (nameIn("helmet").contains("Tiki Mask") && holds.test("hotspot")) {
            String name = "Tiki Mask in a hotspot";
            total.add(name, Stat.FS, 10, false, false);
            total.add(name, Stat.SCC, 4, false, false);
            total.add(name, Stat.DHC, 2, false, false);
            total.add(name, Stat.TRC, 2, false, false);
        }
        Map<String, double[]> trophy = Map.of("Diamond Hunter", new double[] {20, 25, 30}, "Gold Hunter", new double[] {10, 15, 20},
                "Silver Hunter", new double[] {5, 7.5, 10}, "Bronze Hunter", new double[] {3, 4, 5});
        trophy.forEach((set, values) -> {
            int count = count(names, set);
            if (count >= 2) total.add(set + " (" + count + " pieces)", Stat.TPC, values[Math.min(4, count) - 2], true, true);
        });
    }

    private static int count(List<String> names, String set) {
        return (int) names.stream().filter(n -> n.contains(set)).count();
    }

    /** Takes the part the game's piece holds out of its numbers when the player picked another one */
    private static void without(double[] stats, String chosen, String slot, String now) {
        Item part = chosen.isEmpty() ? null : find(slot, now);
        if (part == null) return;
        Arrays.stream(part.effects()).filter(e -> e.only().isEmpty()).forEach(e -> stats[e.stat()] -= e.values()[0]);
    }
}
