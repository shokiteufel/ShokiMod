package com.shokiteufel.shokimod.fishingprofit;

import com.shokiteufel.shokimod.handler.HeartPerks;
import com.shokiteufel.shokimod.scanner.CalcExport;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the player's own menus say, read from the slots {@link CalcExport} wrote down: stats, worn gear, attribute levels, Bestiary tiers and accessories.
 * Nothing here asks the game; the same menus always give the same profile.
 */
public final class Profile {

    /** One block of the stat menu ("Fishing Stats") with its values as shown ("100.8%") */
    public record StatGroup(String title, List<String> names, List<String> values) {
    }

    /** How much of a menu with several pages was read */
    public record Pages(int read, int total, long time) {
        public boolean complete() {
            return total > 0 && read >= total;
        }
    }

    /** One line of "Tracking ➜ Flat Bonuses": "Brain Food", "Consumable", 5 */
    public record Bonus(String name, String category, double value) {
    }

    /** How the game adds a stat up: "Flat: +31.6", "Additive: +20%"; and which item was held and when */
    public record Sum(double flat, double additive, String held, long time) {
    }

    /** A perk in the tree of /hotm or /hotf: its level, 0 if it is locked or switched off, and what it says it gives to each stat */
    public record Perk(int level, double[] gives) {
    }

    /** One line of "Tasks ➜ Event": "✔ Elusive Hunter (2/2)"; a task without levels has 0 of 0 */
    public record Task(boolean done, int level, int max) {
    }

    /** Attribute, the shard it comes from (menus may list either name), the first letter of its rarity, and Hypixel's ID where it is not simply the name */
    public static final List<String[]> SHARDS = List.of(new String[][] {
            {"Tracking", "Dodo", "L", "rare_bird"}, {"Echo of Tracking", "Doomspiral", "L"}, {"Echo of Echoes", "Tiamat", "L"},
            {"Underwater Tracker", "Nozzlenose", "R"}, {"Foraging Tracker", "Fluffling", "R"}, {"Cavernous Tracker", "Rockmite", "R"},
            {"Battle Tracker", "Badger", "R"}, {"Titanoboa Tracker", "Water Snake", "U"}, {"Yeti Tracker", "Shuddersquid", "U"},
            {"Tiki Tracker", "Sneaky Tiki", "U"}, {"Magic Find", "Cinderbat", "L"}, {"Fisher's Fortune", "Giant Isopod", "E"},
            {"Forager's Fortune", "Silkbreeze", "E"}, {"Blazing Fortune", "Lava Flame", "R"}, {"Frozen Fortune", "Billygoat", "R"},
            {"Animal Fortune", "Wild Hog", "R"}, {"Arthropod Fortune", "Black Widow", "R"}, {"Subterranean Fortune", "Chuckwalla", "R"},
            {"Undead Fortune", "Drowned", "R", "humanoid_ruler"}, {"Aquatic Fortune", "Giant Water Bug", "R"}, {"Critter Fortune", "Hewver", "R"},
            {"Woodland Fortune", "Hideonfloor", "R"}, {"Arcane Fortune", "Hideonwall", "R"}, {"Elusive Fortune", "Hideyho", "R"},
            {"Cubic Fortune", "Hivethief", "R"}, {"Flying Fortune", "Parakeet", "R"}, {"Construct Fortune", "Wiki Tiki", "R"},
            {"Mythological Fortune", "Minotaur", "R"}, {"Decent Karma", "Newt", "C"}, {"Good Karma", "Salamander", "U"},
            {"Great Karma", "Lizard King", "R"}, {"Excellent Karma", "Leviathan", "E"}, {"Hunter's Karma", "Megalith", "L", "hunter_karma"},
            {"Fisherman", "Inkling", "C"}, {"Bucket Lover", "Coralot", "C"}, {"Creature Fisher", "Bogged", "C", "hunter"},
            {"Fishing Speed", "Water Hydra", "E"}, {"Lake Fishing", "Tepid", "C"}, {"Forest Fishing", "Verdant", "C"},
            {"Cave Fishing", "Cavernfish", "C"}, {"Bayou Hook", "Titanoboa", "L", "bayou_biter"}, {"Loch Hook", "Nessie", "L"},
            {"Crimson Hook", "Lord Jawbus", "L", "double_hook"}, {"Trophy Hunter", "Fire Eel", "E"}, {"Lotus Trophy", "Lotusfish", "C"},
            {"Treasure Fisher", "Ghost Crab", "L"}, {"Bayou Treasure", "Cheeky Tiki", "U"}, {"Great Treasure", "Mantis Shrimp", "R"},
            {"Outstanding Fisher", "Blue Crab", "E"}, {"Buckle Fisher", "Litterbug", "U"}, {"Boot Fisher", "Maggot", "R"}, {"Flexible Fisher", "Osedax", "U"},
            {"Echo of Hunter", "Sea Serpent", "E"}
    });

    /** How many shards each level costs, by the rarity of the shard */
    private static final Map<String, int[]> SYPHON = Map.of("C", new int[] {1, 3, 5, 6, 7, 8, 10, 14, 18, 24}, "U", new int[] {1, 2, 3, 4, 5, 6, 7, 8, 12, 16},
            "R", new int[] {1, 2, 3, 3, 4, 4, 5, 6, 8, 12}, "E", new int[] {1, 1, 2, 2, 3, 3, 4, 4, 5, 7}, "L", new int[] {1, 1, 1, 2, 2, 2, 3, 3, 4, 5});

    private static final Map<String, String> ATTRIBUTE_BY_NAME = new HashMap<>();

    static {
        for (String[] pair : SHARDS) ATTRIBUTE_BY_NAME.put(key(pair[1]), lower(pair[0]));
        // An attribute's own name wins over a shard that is called the same
        for (String[] pair : SHARDS) ATTRIBUTE_BY_NAME.put(key(pair[0]), lower(pair[0]));
    }

    private static final Pattern PAGE = Pattern.compile("^\\((\\d+)/(\\d+)\\)\\s*(.+)$");
    private static final Pattern NUMERAL = Pattern.compile("^(.+?)\\s+([IVXLCDM]+)$");
    private static final Pattern LEVEL_LINE = Pattern.compile("^(?:Level|Lvl|Tier)\\s*:?\\s*(\\d+|[IVXLCDM]+)\\b", Pattern.CASE_INSENSITIVE);
    /** "Magic Find 215.3", "Tracking: 12", "Hunting Fortune +181", each with or without Hypixel's sign in front */
    private static final Pattern STAT_LINE = Pattern.compile("^[^A-Za-z]*([A-Za-z][A-Za-z' ]*?)\\s*:?\\s+\\+?([\\d,]+(?:\\.\\d+)?)\\s*%?$");
    /** "Flat: +31.6", "Additive: +20%" below a stat in "Your Stats Breakdown" */
    private static final Pattern SUM_PART = Pattern.compile("^(Flat|Additive): \\+([\\d,]+(?:\\.\\d+)?)\\D*$");
    private static final Pattern GROUP_LINE = Pattern.compile("^[^A-Za-z]*([A-Za-z][A-Za-z' ]*?)\\s+([\\d,]+(?:\\.\\d+)?\\s*%?)$");
    /** Hunting Box: "Underwater Tracker X (Hunting)" */
    private static final Pattern ABILITY_LINE = Pattern.compile("^([A-Z][A-Za-z' ]*?)(?: ([IVXLCDM]+))? \\([A-Za-z ]+\\)$");
    /** Attribute Menu: an attribute switched off gives nothing */
    private static final Pattern SWITCHED_OFF = Pattern.compile("^Enabled: No\\b.*", Pattern.CASE_INSENSITIVE);
    /** "Grants +25.5 Fishing Speed and +5.1 Sea Creature Chance", sometimes with the stat's sign in between */
    private static final Pattern GIVES = Pattern.compile("\\+([\\d,]+(?:\\.\\d+)?)%?[^A-Za-z\\d+]*(" + String.join("|", Stat.NAMES) + ")");
    private static final Pattern PAGE_BEHIND = Pattern.compile("^(.+?)\\s*\\((\\d+)/(\\d+)\\)$");
    private static final String FLAT_BONUSES = " ➜ Flat Bonuses";
    private static final Pattern BONUS_TOTAL = Pattern.compile("^Value: \\+([\\d,]+(?:\\.\\d+)?).*");
    /** Several sources grouped in one slot: "+5✯ Brain Food" */
    private static final Pattern BONUS_PART = Pattern.compile("^\\+([\\d,]+(?:\\.\\d+)?)\\S*\\s+(.+)$");
    private static final Pattern TASK_LINE = Pattern.compile("^([✔✓✖✗])\\s*(.+?)(?:\\s+\\((\\d+)/(\\d+)\\))?$");
    /** Signs of Hypixel's own font; without its resource pack they are empty boxes */
    private static final Pattern PRIVATE_SIGNS = Pattern.compile("[\\uE000-\\uF8FF]");

    /** Stat name in lower case to value, from the stat menus */
    public final Map<String, Double> stats = new HashMap<>();
    /** Where the player stood and what they held when the stats were read: both change what the menu shows */
    public String statsArea = "";
    public String statsHeld = "";
    public long statsTime;
    /** Attribute name in lower case to level 0 to 10 */
    public final Map<String, Integer> attributes = new HashMap<>();
    /** Attributes the player switched off in the Attribute Menu, in lower case */
    public final Set<String> switchedOff = new HashSet<>();
    public Pages attributePages = new Pages(0, 0, 0L);
    public Pages boxPages = new Pages(0, 0, 0L);
    /** Bestiary entry in lower case to tier */
    public final Map<String, Integer> bestiary = new HashMap<>();
    public long bestiaryTime;
    public final List<Gear> gear = new ArrayList<>();
    public final Map<String, StatGroup> groups = new LinkedHashMap<>();
    /** Names in the Accessory Bag */
    public final Set<String> accessories = new HashSet<>();
    public Pages accessoryPages = new Pages(0, 0, 0L);
    /** Stat in lower case to what it is made of */
    /** Rods and pieces of the player that were seen in the inventory or a storage, by name: for the loadouts */
    public Map<String, Gear> owned = new java.util.LinkedHashMap<>();
    /** Trophy Chance of the Kuudra pet's passive perk; 0 = never seen */
    public double trophyBait;
    private final Map<String, List<Bonus>> bonuses = new HashMap<>();
    /** Stats whose list of bonuses was read on every page: what is missing there, the player does not have */
    private final Set<String> bonusesComplete = new HashSet<>();
    /** Stat in lower case to the oldest page of its list, and what was held then */
    private final Map<String, Sum> bonusesRead = new HashMap<>();
    private final Map<String, Sum> sums = new HashMap<>();
    /** A list of bonuses this much older than the stats may come from other gear */
    private static final long SAME_LOOK_MILLIS = 10 * 60_000L;
    /** Event and essence shop perks in lower case; the latter have the level in their name: "drake piper 1" */
    public final Map<String, Task> tasks = new HashMap<>();
    /** Perks of both skill trees in lower case. The fishing perk of the Forest is also there as {@link #FOREST_FISHER} */
    public final Map<String, Perk> tree = new HashMap<>();
    public static final String FOREST_FISHER = "forest fishing perk";
    /** Perks of the mayor and the minister in lower case, filled in from outside. Null = not known */
    public Set<String> mayorPerks;
    /** Hunting Fortune of the Starborn Temple from the tab list, filled in from outside; below zero = not known */
    public double temple = -1;
    /** Running effects and the bait in the hotbar, which no menu of these shows; filled in from outside. Null = not known */
    public Set<String> effects;
    public String bait = "";

    public double stat(String name) {
        Double value = stats.get(lower(name));
        return value == null ? Double.NaN : value;
    }

    /** What the game lists for a stat, empty if that menu was never open */
    public List<Bonus> bonuses(String stat) {
        return bonuses.getOrDefault(lower(stat), List.of());
    }

    public boolean bonusesComplete(String stat) {
        return bonusesComplete.contains(lower(stat));
    }

    /** Does the list belong to the stats last read: complete, the same item in hand, and not much older? */
    public boolean bonusesFresh(String stat) {
        return bonusesComplete(stat) && sameLook(bonusesRead.get(lower(stat)));
    }

    /** How the game added the stat up when the stats were last read, or null */
    public Sum sum(String stat) {
        Sum sum = sums.get(lower(stat));
        return sameLook(sum) ? sum : null;
    }

    private boolean sameLook(Sum seen) {
        return seen != null && seen.held.equals(statsHeld) && seen.time >= statsTime - SAME_LOOK_MILLIS;
    }

    /** What the Beacon gives to a stat according to the game's list, 0 if a complete list does not name it, -1 if nobody knows */
    public double beacon(String stat) {
        for (Bonus bonus : bonuses(stat)) {
            if (bonus.name().contains("Beacon")) return bonus.value();
        }
        return bonusesComplete(stat) ? 0 : -1;
    }

    public Gear worn(String kind) {
        for (Gear piece : gear) {
            // The rod slot of the menu shows whatever was in the hand
            if (piece.kind.equals(kind) && !(kind.equals("rod") && !piece.name.contains("Rod") && !Loadouts.slotOf(piece.lore).equals("rod"))) return piece;
        }
        return null;
    }

    /**
     * What the player has of an attribute, or -1 if nobody knows: only the complete Attribute Menu lists everything, the Hunting Box just the shards one owns,
     * so a shard missing there (or on a page not opened yet) is unknown and not zero.
     */
    public int levelOf(String attribute) {
        String name = lower(attribute);
        if (switchedOff.contains(name)) return 0;
        Integer level = attributes.get(name);
        if (level != null) return Math.clamp(level, 0, 10);
        return attributePages.complete() ? 0 : -1;
    }

    /** Reads the menus, the oldest first, so that the newest look at a value is the one that stays */
    public static Profile of(CalcExport.Export export, GameData data) {
        Profile profile = new Profile();
        if (export == null || export.screens == null) return profile;
        Set<String> creatures = new HashSet<>();
        for (GameData.Creature c : data.creatures) creatures.add(key(c.label()));

        List<Map.Entry<String, CalcExport.Screen>> screens = new ArrayList<>(export.screens.entrySet());
        screens.sort(Comparator.comparingLong(e -> e.getValue().time));
        for (Map.Entry<String, CalcExport.Screen> entry : screens) profile.read(entry.getKey(), entry.getValue(), creatures);
        if (export.viewer != null) profile.readViewer(export.viewer, creatures);
        // The four sizes of the Mithril Grubber are one family
        Integer grubber = profile.bestiary.get("mithril grubber");
        for (String creature : creatures) {
            if (grubber != null && creature.endsWith(" mithril grubber")) profile.bestiary.putIfAbsent(creature, grubber);
        }
        profile.readBonuses(export);
        profile.attributePages = pages(export, "Attribute Menu");
        profile.boxPages = pages(export, "Hunting Box");
        profile.accessoryPages = pages(export, "Accessory Bag");
        if (export.viewer != null) profile.readViewerMenus(export);
        return profile;
    }

    /** The parts of a profile viewer that stand for a whole menu. What can change in both directions is taken from where it was seen last */
    private void readViewerMenus(CalcExport.Export export) {
        CalcExport.Viewer viewer = export.viewer;
        if (viewer.attributes != null) {
            for (String[] shard : SHARDS) {
                // Levels never go down, so the higher one is the newer one
                attributes.merge(lower(shard[0]), syphoned(shard[2], viewer.attributes.getOrDefault(idOf(shard), 0)), Math::max);
            }
            if (!attributePages.complete() || viewer.time > attributePages.time()) attributePages = new Pages(1, 1, viewer.time);
        }
        if (viewer.accessories != null) {
            boolean newer = viewer.time > accessoryPages.time();
            if (newer) accessories.clear();
            if (newer || !accessoryPages.complete()) {
                for (String name : viewer.accessories) accessories.add(readable(name));
                accessoryPages = new Pages(1, 1, viewer.time);
            }
        }
        viewerPerk(export, "Heart of the Mountain", viewer.mountain, "subterranean_fisher", "subterranean fisher");
        viewerPerk(export, "Heart of the Forest", viewer.forest, "hunters_luck", "hunter's luck");
        viewerPerk(export, "Heart of the Forest", viewer.forest, "forest_fisher", FOREST_FISHER);
    }

    private void viewerPerk(CalcExport.Export export, String menu, Map<String, Integer> perks, String id, String name) {
        if (perks == null) return;
        Integer level = perks.get(id);
        CalcExport.Screen seen = export.screens.get(menu);
        // A perk that is not bought is missing in the list, but that alone does not outdo what the menu showed
        if (tree.containsKey(name) && (level == null || seen != null && seen.time > export.viewer.time)) return;
        tree.put(name, new Perk(level == null ? 0 : level, new double[Stat.COUNT]));
    }

    static String idOf(String[] shard) {
        return shard.length > 3 ? shard[3] : lower(shard[0]).replace("'", "").replace(' ', '_');
    }

    /** Shards in the Hunting Box, and what the Attribute Menu says is still needed for the next level */
    private final Map<String, Integer> boxed = new HashMap<>(), nextLevel = new HashMap<>();
    private static final Pattern BOXED = Pattern.compile("^Owned: ([\\d,]+) Shards?\\b.*");
    private static final Pattern NEXT_LEVEL = Pattern.compile("Syphon ([\\d,]+) (?:more )?(?:shards? )?to\\b");

    /** Shards still to buy for level 10: 0 if the level is not known, or if enough lie in the Hunting Box */
    public int shardsMissing(String[] shard) {
        String name = lower(shard[0]);
        Integer level = attributes.get(name);
        if (level == null || level >= 10) return 0;
        int[] steps = SYPHON.get(shard[2]);
        int needed = 0;
        for (int i = Math.max(0, level); i < steps.length; i++) needed += i == level && nextLevel.containsKey(name) ? nextLevel.get(name) : steps[i];
        return Math.max(0, needed - boxed.getOrDefault(name, 0));
    }

    /** The level that a number of shards is enough for */
    public static int syphoned(String rarity, int shards) {
        int level = 0, needed = 0;
        for (int step : SYPHON.get(rarity)) {
            needed += step;
            if (shards >= needed) level++;
        }
        return level;
    }

    /** Tiers never go down, so of the menu and the profile viewer the higher one is the newer one */
    private void readViewer(CalcExport.Viewer viewer, Set<String> creatures) {
        for (Map.Entry<String, Integer> family : viewer.bestiary.entrySet()) {
            if (creatures.contains(family.getKey())) bestiary.merge(family.getKey(), family.getValue(), Math::max);
        }
        if (!viewer.bestiary.isEmpty()) bestiaryTime = Math.max(bestiaryTime, viewer.time);
        if (viewer.upgrades.getOrDefault("drake_piper", 0) > 0) tasks.put("drake piper 1", new Task(true, 0, 0));
        // What is not bought is missing in the list
        else if (!viewer.upgrades.isEmpty()) tasks.putIfAbsent("drake piper 1", new Task(false, 0, 0));
    }

    private void readBonuses(CalcExport.Export export) {
        for (String stat : Stat.NAMES) {
            Pages pages = pages(export, stat + FLAT_BONUSES);
            if (pages.total() == 0) continue;
            List<Bonus> found = new ArrayList<>();
            Sum read = null;
            for (Map.Entry<String, CalcExport.Screen> entry : export.screens.entrySet()) {
                Matcher m = PAGE.matcher(entry.getKey());
                boolean paged = m.matches();
                if (!(paged ? m.group(3) : entry.getKey()).trim().equalsIgnoreCase(stat + FLAT_BONUSES)) continue;
                // Left over from a time when the list was longer, or still fitted on one page
                if (paged ? Integer.parseInt(m.group(2)) != pages.total() : pages.total() > 1) continue;
                CalcExport.Screen screen = entry.getValue();
                if (read == null || screen.time < read.time) read = new Sum(0, 0, screen.held == null ? "" : readable(screen.held), screen.time);
                for (CalcExport.Entry slot : screen.slots) readBonus(slot, found);
            }
            bonuses.put(lower(stat), List.copyOf(found));
            if (read != null) bonusesRead.put(lower(stat), read);
            if (pages.complete()) bonusesComplete.add(lower(stat));
        }
    }

    private static void readBonus(CalcExport.Entry slot, List<Bonus> found) {
        List<Bonus> parts = new ArrayList<>();
        String category = "", before = "";
        double value = Double.NaN;
        for (String raw : slot.lore) {
            String line = readable(raw);
            Matcher total = BONUS_TOTAL.matcher(line), part = BONUS_PART.matcher(line);
            if (total.matches() && Double.isNaN(value)) {
                value = number(total.group(1));
                category = before;
            } else if (part.matches()) {
                parts.add(new Bonus(readable(part.group(2)), "", number(part.group(1))));
            }
            if (!line.isEmpty()) before = line;
        }
        // Other slots are buttons
        if (Double.isNaN(value)) return;
        if (parts.isEmpty()) found.add(new Bonus(readable(slot.name), category, value));
        else found.addAll(parts);
    }

    private static double number(String text) {
        return Double.parseDouble(text.replace(",", ""));
    }

    private void readTree(boolean forest, CalcExport.Screen screen) {
        for (CalcExport.Entry slot : screen.slots) {
            HeartPerks.Read read = HeartPerks.read(slot.name, slot.lore);
            if (read.state() == HeartPerks.State.NONE) continue;
            double[] gives = new double[Stat.COUNT];
            Matcher m = GIVES.matcher(readable(String.join(" ", slot.lore)));
            while (m.find()) {
                int stat = Stat.NAMES.indexOf(m.group(2));
                // The preview of the next level comes after the one that counts
                if (gives[stat] == 0) gives[stat] = number(m.group(1));
            }
            Perk perk = new Perk(read.state() == HeartPerks.State.ENABLED ? read.level() : 0, gives);
            tree.put(lower(readable(slot.name)), perk);
            if (forest && gives[Stat.FS] > 0 && gives[Stat.SCC] > 0) tree.put(FOREST_FISHER, perk);
        }
    }

    private void readTasks(CalcExport.Screen screen) {
        for (CalcExport.Entry slot : screen.slots) {
            for (String line : slot.lore) {
                Matcher m = TASK_LINE.matcher(line.trim());
                if (!m.matches()) continue;
                boolean done = m.group(1).equals("✔") || m.group(1).equals("✓");
                tasks.put(lower(m.group(2)), new Task(done, m.group(3) == null ? 0 : Integer.parseInt(m.group(3)), m.group(4) == null ? 0 : Integer.parseInt(m.group(4))));
            }
        }
    }

    private void read(String title, CalcExport.Screen screen, Set<String> creatures) {
        String lower = lower(title);
        if (lower.contains("flat bonuses")) return;
        if (lower.startsWith("heart of the")) {
            readTree(lower.contains("forest"), screen);
            return;
        }
        if (lower.contains("tasks ➜") || lower.contains("essence shop ➜")) {
            if (lower.contains("event") || lower.contains("ice essence")) readTasks(screen);
            return;
        }
        boolean equipment = lower.contains("equipment");
        boolean statMenu = lower.contains("stats") || lower.contains("skyblock menu");
        boolean attributeMenu = lower.contains("attribute menu");
        boolean attribute = attributeMenu || lower.contains("hunting box");
        boolean bestiaryMenu = lower.contains("bestiary") || title.indexOf('➜') >= 0;
        boolean bag = lower.contains("accessory bag");
        if (equipment) gear.clear();
        for (CalcExport.Entry slot : screen.slots) {
            if (bag && !Gear.rarityOf(slot.lore).isEmpty()) accessories.add(readable(slot.name));
            if (statMenu) readStats(equipment, slot, screen);
            if (attribute && readAttribute(attributeMenu, slot)) continue;
            if (bestiaryMenu) {
                int level = levelIn(slot);
                Matcher numeral = NUMERAL.matcher(slot.name);
                String name = key(numeral.matches() ? numeral.group(1) : slot.name);
                if (level >= 0 && creatures.contains(name)) {
                    bestiary.put(name, level);
                    bestiaryTime = Math.max(bestiaryTime, screen.time);
                }
            }
        }
    }

    private void readStats(boolean equipment, CalcExport.Entry slot, CalcExport.Screen screen) {
        // An item's own bonus ("Magic Find: +25") is not the player's stat
        if (!Gear.rarityOf(slot.lore).isEmpty()) {
            String kind = equipment ? Gear.SLOTS.get(slot.slot) : null;
            if (kind != null) gear.add(new Gear(kind, readable(slot.name), slot.lore.stream().map(Profile::readable).toList()));
            return;
        }
        if (slot.name.endsWith(" Stats")) {
            String title = readable(slot.name.substring(0, slot.name.length() - " Stats".length()));
            List<String> names = new ArrayList<>();
            List<String> values = new ArrayList<>();
            for (String line : slot.lore) {
                Matcher m = GROUP_LINE.matcher(line.trim());
                if (!m.matches()) continue;
                names.add(m.group(1));
                values.add(m.group(2));
            }
            if (!names.isEmpty()) {
                groups.remove(title);
                groups.put(title, new StatGroup(title, List.copyOf(names), List.copyOf(values)));
            }
        }
        Matcher heading = STAT_LINE.matcher(readable(slot.name));
        double flat = Double.NaN, additive = 0;
        for (String line : slot.lore) {
            Matcher part = SUM_PART.matcher(readable(line));
            if (!part.matches()) continue;
            if (part.group(1).equals("Flat")) flat = number(part.group(2));
            else additive = number(part.group(2));
        }
        if (heading.matches() && !Double.isNaN(flat)) sums.put(lower(heading.group(1).trim()), new Sum(flat, additive, screen.held == null ? "" : readable(screen.held), screen.time));
        List<String> lines = new ArrayList<>(slot.lore);
        lines.add(slot.name);
        for (String line : lines) {
            Matcher m = STAT_LINE.matcher(line.trim());
            if (!m.matches()) continue;
            String name = lower(m.group(1).trim());
            stats.put(name, Double.parseDouble(m.group(2).replace(",", "")));
            if (name.equals("magic find")) {
                statsArea = screen.area == null ? "" : screen.area;
                statsHeld = screen.held == null ? "" : readable(screen.held);
                statsTime = screen.time;
            }
        }
    }

    /**
     * The level of an attribute from a slot. The Hunting Box names the shard and writes the attribute into the description; the Attribute Menu names the attribute with its
     * level ("Magic Find X"), without a numeral as long as it is not unlocked ("Syphon 1 shard to unlock!").
     */
    private boolean readAttribute(boolean attributeMenu, CalcExport.Entry slot) {
        String known = null;
        int level = 0;
        for (String line : slot.lore) {
            Matcher m = ABILITY_LINE.matcher(line.trim());
            if (!m.matches()) continue;
            known = ATTRIBUTE_BY_NAME.get(key(m.group(1)));
            if (known == null) continue;
            level = m.group(2) == null ? 0 : roman(m.group(2));
            break;
        }
        if (known == null) {
            Matcher numeral = NUMERAL.matcher(slot.name);
            String name = key(numeral.matches() ? numeral.group(1) : slot.name);
            known = ATTRIBUTE_BY_NAME.get(name.endsWith(" shard") ? name.substring(0, name.length() - " shard".length()) : name);
            if (known == null) return false;
            level = Math.max(0, levelIn(slot));
        }
        attributes.put(known, level);
        for (String line : slot.lore) {
            Matcher owned = BOXED.matcher(line.trim()), next = NEXT_LEVEL.matcher(line);
            if (owned.matches()) boxed.put(known, (int) number(owned.group(1)));
            if (next.find()) nextLevel.put(known, (int) number(next.group(1)));
        }
        if (attributeMenu) {
            boolean off = false;
            for (String line : slot.lore) off |= SWITCHED_OFF.matcher(line.trim()).matches();
            if (off) switchedOff.add(known);
            else switchedOff.remove(known);
        }
        return true;
    }

    /** "Squid XV": the level is the numeral behind the name, or a line of its own; -1 without either */
    private static int levelIn(CalcExport.Entry slot) {
        Matcher numeral = NUMERAL.matcher(slot.name);
        if (numeral.matches()) return roman(numeral.group(2));
        for (String line : slot.lore) {
            Matcher m = LEVEL_LINE.matcher(line.trim());
            if (!m.find()) continue;
            String text = m.group(1);
            return Character.isDigit(text.charAt(0)) ? Integer.parseInt(text) : roman(text);
        }
        return -1;
    }

    /** Which pages of a menu are there: "(2/5) Hunting Box" is one of five, a title without numbers is the only page */
    public static Pages pages(CalcExport.Export export, String menu) {
        return pages(export, menu, 0L);
    }

    /** Only what was looked at since a moment */
    public static Pages pages(CalcExport.Export export, String menu, long since) {
        Map<Integer, Long> seen = new TreeMap<>();
        int total = 0;
        long newest = 0L;
        for (Map.Entry<String, CalcExport.Screen> entry : export.screens.entrySet()) {
            Matcher m = PAGE.matcher(PAGE_BEHIND.matcher(entry.getKey()).replaceFirst("($2/$3) $1"));
            boolean paged = m.matches();
            if (!(paged ? m.group(3) : entry.getKey()).trim().equalsIgnoreCase(menu)) continue;
            int page = paged ? Integer.parseInt(m.group(1)) : 1;
            long time = entry.getValue().time;
            if (time < since) continue;
            seen.put(page, time);
            // The number of pages can change; the newest title is right
            if (time >= newest) {
                newest = time;
                total = paged ? Integer.parseInt(m.group(2)) : 1;
            }
        }
        int read = 0;
        for (int page : seen.keySet()) {
            if (page <= total) read++;
        }
        return new Pages(read, total, newest);
    }

    public static String key(String name) {
        String key = lower(name.trim());
        return key.startsWith("the ") ? key.substring(4) : key;
    }

    static String lower(String text) {
        return text.toLowerCase(Locale.ROOT);
    }

    static String readable(String text) {
        return PRIVATE_SIGNS.matcher(text).replaceAll("").replaceAll(" {2,}", " ").trim();
    }

    static int roman(String text) {
        int total = 0;
        for (int i = 0; i < text.length(); i++) {
            int now = digit(text.charAt(i));
            total += i + 1 < text.length() && digit(text.charAt(i + 1)) > now ? -now : now;
        }
        return total;
    }

    private static int digit(char c) {
        return switch (c) {
            case 'I' -> 1;
            case 'V' -> 5;
            case 'X' -> 10;
            case 'L' -> 50;
            case 'C' -> 100;
            case 'D' -> 500;
            case 'M' -> 1000;
            default -> 0;
        };
    }
}
