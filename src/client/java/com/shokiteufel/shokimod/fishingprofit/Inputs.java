package com.shokiteufel.shokimod.fishingprofit;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Which value counts: what the player typed in, otherwise what the game showed, otherwise the standard */
public final class Inputs {

    static final String AS_WORN = "As worn", AS_IN_STATS = "Not picked";
    static final List<String> BEACON_LEVELS = List.of("I", "II", "III", "IV", "V", "V Scorched");

    public enum Origin { OWN, READ, STANDARD }

    /**
     * What can be seen outside of menus, right now. Hooks below zero, an empty bait or pet and missing effects mean: not known at the moment.
     */
    public record Live(double hooksPerHour, String bait, String petName, String petRarity, Set<String> effects, Temple temple, Set<String> mayorPerks) {
        public static final Live UNKNOWN = new Live(-1, "", "", "", null, null, null);
    }

    private final Map<String, String> own;
    private final Map<Input, String> read = new EnumMap<>(Input.class);

    /** @param own the player's own values by {@link Input#name()}, changed in place */
    public Inputs(Map<String, String> own) {
        this.own = own;
    }

    /** @return whether anything is different now */
    public boolean read(Map<Input, String> values) {
        if (read.equals(values)) return false;
        read.clear();
        read.putAll(values);
        return true;
    }

    public Origin origin(Input input) {
        return own.containsKey(input.name()) ? Origin.OWN : read.containsKey(input) ? Origin.READ : Origin.STANDARD;
    }

    public String text(Input input) {
        String value = own.get(input.name());
        if (value == null) value = read.get(input);
        return value == null ? input.standard : value;
    }

    public double number(Input input) {
        Double value = parse(text(input));
        return value == null ? Double.parseDouble(input.standard) : value;
    }

    public boolean on(Input input) {
        return text(input).equals("true");
    }

    /** A number as people type it: "1,200", "1200", "1.2k"; null if it is none */
    public static Double parse(String text) {
        String clean = text.trim().toLowerCase(java.util.Locale.ROOT).replace(",", "").replace("%", "");
        double factor = 1;
        if (clean.endsWith("k")) factor = 1e3;
        if (clean.endsWith("m")) factor = 1e6;
        if (clean.endsWith("b")) factor = 1e9;
        if (factor > 1) clean = clean.substring(0, clean.length() - 1);
        try {
            double value = Double.parseDouble(clean) * factor;
            return Double.isFinite(value) && value >= 0 ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Takes a value of the player's own; false if it does not fit the field */
    public boolean set(Input input, String value) {
        boolean fits = input.kind == Input.Kind.NUMBER ? parse(value) != null : input.options.contains(value);
        if (fits) own.put(input.name(), input.kind == Input.Kind.NUMBER ? plain(parse(value)) : value);
        return fits;
    }

    /** Back to what the game says */
    public void clear(Input input) {
        own.remove(input.name());
    }

    public Calc.Rig rig() {
        return new Calc.Rig(choice(Input.HOOK), choice(Input.BAIT), choice(Input.PET));
    }

    /** A file edited by hand, or an older list, may hold something that no longer exists */
    private String choice(Input input) {
        String value = text(input);
        return input.options.contains(value) ? value : input.standard;
    }

    public int mates() {
        return (int) Math.clamp((long) number(Input.MATES), 0, 5);
    }

    /** Bobbers close by: one's own and one for every player */
    public int bobbers() {
        return Math.min(5, 1 + mates());
    }

    /** Placed Chumcap Buckets that count: everybody has one, or nobody */
    public int buckets() {
        return on(Input.CHUMCAP) ? Math.min(4, 1 + mates()) : 0;
    }

    /** The picked level of Bobbin' Time as an index into {@link Sources#BOBBIN}, -1 = as on the worn armor */
    public int bobbin() {
        return Sources.BOBBIN.indexOf(choice(Input.BOBBIN_LEVEL));
    }

    /** The stat the picked Beacon effect gives, {@link Stat#COUNT} for none, -1 = as in /stats */
    public int beacon() {
        String picked = choice(Input.BEACON);
        return picked.equals(AS_IN_STATS) ? -1 : picked.equals("None") ? Stat.COUNT : Stat.NAMES.indexOf(picked);
    }

    /** Level of the picked Beacon, 1 to 6 */
    public int beaconLevel() {
        return 1 + BEACON_LEVELS.indexOf(choice(Input.BEACON_LEVEL));
    }

    /** What the picked Beacon changes on a value from /stats: its own effect, without the one that was on when the stats were read */
    private double beacon(int stat, Input value, Input inside) {
        if (beacon() < 0) return 0;
        return (beacon() == stat ? 0.5 * beaconLevel() : 0) - (origin(value) == Origin.READ ? number(inside) : 0);
    }

    /** In the order of {@link Calc#BEACONS}. No constant: {@link Input} needs this class while it loads */
    private static List<Input> insideStats() {
        return List.of(Input.BEACON_SCC, Input.BEACON_MF, Input.BEACON_TRACKING);
    }

    /** The effect that is on: the picked one, otherwise the one in the game's lists; {@link Calc#NONE} if complete lists name none, empty if nobody knows */
    private String activeBeacon() {
        if (beacon() >= 0) return beacon() == Stat.COUNT ? Calc.NONE : Stat.NAMES.get(beacon());
        int known = 0;
        for (Input inside : insideStats()) {
            if (origin(inside) != Origin.READ) continue;
            if (number(inside) > 0) return Calc.BEACONS.get(insideStats().indexOf(inside));
            known++;
        }
        return known == insideStats().size() ? Calc.NONE : "";
    }

    /** The level of that effect; what the game showed counts before the standard */
    private int activeLevel() {
        if (beacon() >= 0) return beaconLevel();
        for (Input inside : insideStats()) {
            double value = origin(inside) == Origin.READ ? number(inside) : 0;
            if (value > 0) return (int) Math.clamp(Math.round(value / (inside == Input.BEACON_SCC ? 1 : 0.5)), 1, 6);
        }
        return beaconLevel();
    }

    /** Sea Creature Chance with the Beacon that is on now. Nobody knows what was on when the stats were read: then it is taken for the same one */
    private double seaCreatureChance(double bobbin) {
        double value = number(Input.SEA_CREATURE_CHANCE);
        if (beacon() < 0 || origin(Input.SEA_CREATURE_CHANCE) != Origin.READ || origin(Input.BEACON_SCC) != Origin.READ) return value;
        return Math.max(0, value + ((beacon() == Stat.SCC ? beaconLevel() : 0) - number(Input.BEACON_SCC)) * (1 + bobbin / 100));
    }

    public Calc.Settings settings() {
        Calc.Settings s = new Calc.Settings();
        s.hooks = number(Input.HOOKS);
        s.doubleHook = number(Input.DOUBLE_HOOK);
        s.magicFind = Math.max(0, number(Input.MAGIC_FIND) + beacon(Stat.MF, Input.MAGIC_FIND, Input.BEACON_MF));
        s.tracking = Math.max(0, number(Input.TRACKING) + beacon(Stat.TRACK, Input.TRACKING, Input.BEACON_TRACKING));
        s.huntingFortune = number(Input.HUNTING_FORTUNE);
        s.charm = number(Input.CHARM);
        s.oceandy = on(Input.OCEANDY);
        s.brineTonic = on(Input.BRINE_TONIC);
        s.bobbin = (bobbin() < 0 ? Math.min(4, number(Input.BOBBIN)) : 4 * Sources.BOBBIN_VALUE[bobbin()]) * bobbers();
        s.beacon = activeBeacon();
        s.beaconLevel = activeLevel();
        s.seaCreatureChance = seaCreatureChance(s.bobbin);
        s.rig = rig();
        s.squidHat = on(Input.SQUID_HAT);
        s.sharkScale = on(Input.SHARK_SCALE);
        s.drakePiper = on(Input.DRAKE_PIPER);
        s.spookySavant = Math.min(5, number(Input.SPOOKY_SAVANT));
        s.sharkSonar = Math.min(5, number(Input.SHARK_SONAR));
        s.sharkAffinity = Math.min(2, number(Input.SHARK_AFFINITY));
        s.elusiveHunter = Math.min(2, number(Input.ELUSIVE_HUNTER));
        s.hotspotTonic = on(Input.HOTSPOT_TONIC);
        s.ownBucket = on(Input.CHUMCAP);
        s.buckets = buckets();
        s.baitAccessory = choice(Input.BAIT_ACCESSORY);
        s.caster = number(Input.CASTER);
        s.stingySinker = on(Input.STINGY_SINKER);
        s.pufferfishMask = on(Input.PUFFERFISH_MASK);
        s.baitCost = on(Input.BAIT_COST);
        s.mfOnDyes = on(Input.MF_ON_DYES);
        s.spooky = on(Input.SPOOKY);
        s.shark = on(Input.SHARK);
        s.hotspot = on(Input.HOTSPOT);
        s.mates = mates();
        s.forDyes = on(Input.FOR_DYES);
        s.treasure = on(Input.TREASURE);
        s.treasureChance = number(Input.TREASURE_CHANCE);
        s.bayouTreasure = number(Input.BAYOU_TREASURE);
        s.blessing = number(Input.BLESSING);
        // Players with you bring bobbers that were not there yet when the stats were read
        double percent = number(Input.TREASURE_PERCENT);
        s.treasurePercent = origin(Input.TREASURE_PERCENT) == Origin.OWN ? percent : Math.max(percent, percent == 0 || s.mates > 0 ? s.bobbin : 0);
        return s;
    }

    // ------------------------------------------------------------------ reading

    /** Everything the menus and the game say about the inputs; what they do not say is missing in the map */
    public static Map<Input, String> readings(Profile profile, Live live) {
        Map<Input, String> out = new EnumMap<>(Input.class);
        if (live.hooksPerHour > 0) out.put(Input.HOOKS, plain(Math.round(live.hooksPerHour)));
        // In the Crystal Hollows the menu has the Ammonite's bonus in it; the calculation adds it itself
        Gear swimming = profile.worn("pet");
        boolean cave = swimming != null && plainPet(swimming.name).equals("Ammonite") && tagsOf(profile.statsArea).contains("hollows");
        stat(out, Input.DOUBLE_HOOK, profile.stat("Double Hook Chance"), cave ? Calc.AMMONITE_DOUBLE_HOOK : 0);
        stat(out, Input.SEA_CREATURE_CHANCE, profile.stat("Sea Creature Chance"), 0);
        stat(out, Input.HUNTING_FORTUNE, profile.stat("Hunting Fortune"), 0);
        stat(out, Input.CHARM, profile.stat("Charm Chance"), 0);
        // The menu shows the stats with the shards already in them that count where the player stands; the calculation adds those itself
        List<String> tags = tagsOf(profile.statsArea);
        boolean fishing = tags.contains("fishing"), foraging = tags.contains("foraging");
        stat(out, Input.MAGIC_FIND, profile.stat("Magic Find"), Calc.menuShards(profile, fishing, foraging));
        stat(out, Input.TRACKING, profile.stat("Tracking"), Calc.menuTrackers(profile, fishing, foraging, tags.contains("mining"), tags.contains("combat")));

        out.put(Input.BAYOU_TREASURE, plain(TreasureGear.bayou(profile)));
        // The calculation adds the place and the pet itself
        stat(out, Input.TREASURE_CHANCE, TreasureGear.base(profile), 0);
        Profile.Sum treasure = profile.sum("Treasure Chance");
        if (treasure != null) out.put(Input.TREASURE_PERCENT, plain(treasure.additive()));

        double beaconMf = profile.beacon("Magic Find"), beaconTracking = profile.beacon("Tracking");
        double beaconScc = profile.beacon("Sea Creature Chance");
        if (beaconScc >= 0) out.put(Input.BEACON_SCC, plain(beaconScc));
        if (beaconMf >= 0) out.put(Input.BEACON_MF, plain(beaconMf));
        if (beaconTracking >= 0) out.put(Input.BEACON_TRACKING, plain(beaconTracking));
        Profile.Task piper = profile.tasks.get("drake piper 1");
        if (piper != null) out.put(Input.DRAKE_PIPER, String.valueOf(piper.done()));
        perk(out, Input.SPOOKY_SAVANT, profile.tasks.get("spooky savant"), 5);
        perk(out, Input.SHARK_SONAR, profile.tasks.get("shark sonar"), 5);
        perk(out, Input.SHARK_AFFINITY, profile.tasks.get("elasmobranchii affinity"), 2);
        perk(out, Input.ELUSIVE_HUNTER, profile.tasks.get("elusive hunter"), 2);

        Gear rod = profile.worn("rod");
        if (rod != null) {
            out.put(Input.HOOK, Calc.HOOKS.contains(rod.hook) ? rod.hook : Calc.NONE);
            out.put(Input.BLESSING, String.valueOf(rod.enchant("Blessing")));
            out.put(Input.CASTER, String.valueOf(rod.enchant("Caster")));
            out.put(Input.STINGY_SINKER, String.valueOf(rod.sinker.equals("Stingy Sinker")));
        }
        double bobbin = 0;
        int armor = 0, sharkScale = 0;
        for (String slot : Sources.ARMOR_SLOTS) {
            Gear piece = profile.worn(slot);
            if (piece == null) continue;
            armor++;
            bobbin += Sources.BOBBIN_VALUE[Math.clamp(piece.enchant("Bobbin' Time") - 2, 0, 3)];
            if (piece.name.contains("Shark Scale")) sharkScale++;
        }
        if (armor > 0) {
            out.put(Input.BOBBIN, plain(bobbin));
            out.put(Input.SHARK_SCALE, String.valueOf(sharkScale == 4));
            Gear helmet = profile.worn("helmet");
            out.put(Input.SQUID_HAT, String.valueOf(helmet != null && helmet.name.contains("Squid Hat")));
            out.put(Input.PUFFERFISH_MASK, String.valueOf(helmet != null && helmet.name.contains("Pufferfish Mask")));
        }

        // A bait that only gives Fishing Speed changes nothing here
        if (!live.bait.isEmpty()) out.put(Input.BAIT, Calc.BAITS.contains(live.bait) ? live.bait : Calc.NONE);
        Gear worn = profile.worn("pet");
        String name = live.petName.isEmpty() && worn != null ? worn.name : live.petName;
        if (!name.isEmpty()) {
            String plain = plainPet(name);
            boolean same = worn != null && plainPet(worn.name).equals(plain);
            // Only the pet's description tells which mod a Drone carries
            boolean contraband = same && worn.lore.stream().anyMatch(line -> line.contains("Contraband"));
            String rarity = live.petRarity.isEmpty() && same ? worn.rarity : live.petRarity;
            String full = plain.contains("Drone") && contraband ? Calc.DRONE : plain + " (" + Sources.capital(rarity.toUpperCase(java.util.Locale.ROOT)) + ")";
            // Without its rarity nobody knows which of the two Baby Yetis it is
            if (!rarity.isEmpty()) out.put(Input.PET, Calc.PETS.contains(full) ? full : Calc.NONE);
        }
        if (live.effects != null) out.put(Input.HOTSPOT_TONIC, String.valueOf(live.effects.contains("Hotspot Tonic")));
        if (live.effects != null) out.put(Input.BRINE_TONIC, String.valueOf(live.effects.contains("Brine Tonic")));
        // The effect list does not know this salt for sure: only its presence says something
        if (live.effects != null && live.effects.contains("Oceandy")) out.put(Input.OCEANDY, "true");

        for (int i = 1; i < Calc.BAIT_ACCESSORIES.size(); i++) {
            String accessory = Calc.BAIT_ACCESSORIES.get(i);
            if (profile.accessories.stream().anyMatch(a -> a.endsWith(accessory))) out.put(Input.BAIT_ACCESSORY, accessory);
        }
        if (profile.accessoryPages.complete()) out.putIfAbsent(Input.BAIT_ACCESSORY, Calc.NONE);
        return out;
    }

    private static void perk(Map<Input, String> out, Input input, Profile.Task task, int most) {
        if (task != null) out.put(input, String.valueOf(task.max() == 0 && task.done() ? most : Math.min(most, task.level())));
    }

    private static void stat(Map<Input, String> out, Input input, double value, double without) {
        if (!Double.isNaN(value)) out.put(input, plain(Math.max(0, Math.round((value - without) * 100) / 100.0)));
    }

    /** "[Lvl 100] Hermit Crab ✦" is a Hermit Crab */
    static String plainPet(String name) {
        return name.replaceAll("^\\[Lvl \\d+]\\s*", "").replaceAll("[^A-Za-z' ]", "").trim();
    }

    /** What kind of island an area is, as the shards count it */
    static List<String> tagsOf(String area) {
        for (Sources.Place place : Sources.places()) {
            if (place.name().equals(area)) return place.tags();
        }
        // Names Hypixel uses for the whole island
        if (area.contains("Galatea") || area.contains("Park") || area.contains("Moonglade") || area.contains("Torrhus")) return List.of("foraging");
        if (area.contains("Gold Mine") || area.contains("Deep Caverns") || area.contains("Glacite")) return List.of("mining");
        if (area.contains("Spider") || area.contains("The End") || area.contains("Crimson")) return List.of("combat");
        return List.of();
    }

    /** 12.0 becomes "12", 12.50 becomes "12.5" */
    public static String plain(double value) {
        String text = String.format(java.util.Locale.ROOT, "%.2f", value);
        return text.replaceAll("\\.?0+$", "");
    }
}
