package com.shokiteufel.shokimod.fishingprofit;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The five loadouts of the stats page and what they mean for the calculation: the stats are base, Fishing level, the shards that count
 * everywhere and the loadout's gear - not what /stats showed. Also which items of the player are worth keeping for the loadouts.
 */
public final class Loadouts {

    public static final int COUNT = 5;

    private static final Pattern TYPE = Pattern.compile("\\b(FISHING ROD|FISHING WEAPON|ROD|HELMET|CHESTPLATE|LEGGINGS|BOOTS|NECKLACE|CLOAK|BELT|GLOVES|BRACELET)$");

    private Loadouts() {
    }

    /** The slot an item's description belongs to, or "" for anything the loadouts have no place for */
    public static String slotOf(List<String> lore) {
        for (int i = lore.size() - 1; i >= 0 && !lore.isEmpty(); i--) {
            String line = lore.get(i).trim();
            // The line with rarity and type is the last one in capitals; a recombobulator puts a letter around it
            if (Gear.rarityOf(List.of(line)).isEmpty()) continue;
            Matcher type = TYPE.matcher(line.replaceAll(" a$", "").trim());
            if (!type.find()) return "";
            return switch (type.group(1)) {
                case "FISHING ROD", "FISHING WEAPON", "ROD" -> "rod";
                case "BRACELET" -> "gloves";
                default -> type.group(1).toLowerCase(java.util.Locale.ROOT);
            };
        }
        return "";
    }

    /** Worth remembering: every rod, and other pieces with a fishing stat or Hunting Fortune, and the Implosion Belt */
    public static boolean useful(String slot, String name, List<String> lore) {
        if (slot.equals("rod")) return true;
        if (slot.isEmpty()) return false;
        if (name.contains("Implosion Belt")) return true;
        double[] stats = Sources.worn(new Gear(slot, name, lore));
        return stats[Stat.FS] > 0 || stats[Stat.SCC] > 0 || stats[Stat.DHC] > 0 || stats[Stat.TPC] > 0 || stats[Stat.TRC] > 0 || stats[Stat.HF] > 0;
    }

    /** The pet of the calculation for a pet of the builder's table; the calculation only knows those that change something */
    static String calcPet(String name) {
        if (name.equals("-")) return Calc.NONE;
        if (name.contains("Drone")) return Calc.DRONE;
        if (name.startsWith("Ammonite")) return Calc.AMMONITE;
        return Calc.PETS.contains(name) ? name : Calc.NONE;
    }

    /** A copy of the build that shows loadout "index"; the active one is the build's own gear */
    static Sources.Build view(Sources.Build build, int index) {
        Sources.Loadout loadout = build.loadout(index);
        Sources.Build copy = new Sources.Build();
        copy.gear = new HashMap<>(loadout.gear);
        copy.reforge = new HashMap<>(loadout.reforge);
        copy.levels = new HashMap<>(build.levels);
        copy.fishingLevel = build.fishingLevel;
        copy.countTicks = build.countTicks;
        return copy;
    }

    /** Puts the stats, pet, hook, bait and hooks per hour of a loadout in place of what was read */
    static Calc.Settings apply(Calc.Settings s, Inputs inputs, Profile profile, Sources.Build build, int index) {
        Sources.Loadout loadout = build.loadout(index);
        Sources.Build view = view(build, index);
        view.take(inputs);
        Sources sources = new Sources(view, profile);
        Sources.Total sheet = sources.sheet();

        String pet = sources.choice("pet").isEmpty() ? s.rig.pet() : calcPet(sources.choice("pet"));
        String hook = loadout.hook.isEmpty() ? s.rig.hook() : loadout.hook;
        String bait = loadout.bait.isEmpty() ? s.rig.bait() : loadout.bait;
        s.rig = new Calc.Rig(hook, bait, pet);
        if (loadout.hooks > 0) s.hooks = loadout.hooks;

        // The calculation adds the shards that depend on the creature itself: these two come from the gear alone
        Sources.Total plain = sources.sheet(false);
        double beaconScc = 0, beaconMf = 0, beaconTracking = 0;
        int beacon = inputs.beacon();
        s.beacon = beacon < 0 || beacon >= Stat.COUNT ? Calc.NONE : Stat.NAMES.get(beacon);
        s.beaconLevel = inputs.beaconLevel();
        if (beacon == Stat.SCC) beaconScc = s.beaconLevel;
        if (beacon == Stat.MF) beaconMf = 0.5 * s.beaconLevel;
        if (beacon == Stat.TRACK) beaconTracking = 0.5 * s.beaconLevel;

        s.bobbin = sheet.bobbinPercent;
        s.doubleHook = sheet.value[Stat.DHC];
        s.seaCreatureChance = sheet.value[Stat.SCC] + beaconScc * (1 + sheet.bobbinPercent / 100);
        s.magicFind = Math.max(0, plain.value[Stat.MF] + beaconMf);
        s.tracking = Math.max(0, plain.value[Stat.TRACK] + beaconTracking);
        s.huntingFortune = sheet.value[Stat.HF];
        // The calculation adds the pet's part of the Treasure Chance itself
        double petTreasure = 0;
        String petName = sources.nameIn("pet");
        for (Sources.Part part : sheet.parts) {
            if (part.stat() == Stat.TRC && !petName.isEmpty() && part.name().equals(petName)) petTreasure += part.value();
        }
        s.treasureChance = Math.max(0, sheet.value[Stat.TRC] - petTreasure);
        s.treasurePercent = s.bobbin;

        String helmet = sources.nameIn("helmet");
        s.squidHat = helmet.contains("Squid Hat");
        s.pufferfishMask = helmet.contains("Pufferfish Mask");
        s.sharkScale = Sources.ARMOR_SLOTS.stream().allMatch(slot -> sources.nameIn(slot).contains("Shark Scale"));
        String sinker = sources.choice("sinker");
        if (!sinker.isEmpty()) s.stingySinker = sinker.equals("Stingy Sinker");
        return s;
    }

    /** What one loadout brings at every spot */
    static Map<String, Double> atSpots(List<Calc.SpotRow> rows) {
        Map<String, Double> out = new HashMap<>();
        for (Calc.SpotRow row : rows) out.put(row.worn().spot.name(), row.worn().total());
        return out;
    }
}
