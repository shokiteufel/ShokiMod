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

    /** Each entry is an upgrade of the ones before it */
    private static final List<List<String>> UPGRADES = List.of(
            List.of("Fishing Rod", "Challenging Rod", "Rod of Champions", "Rod of Legends", "Rod of the Sea"),
            List.of("Magma Rod", "Inferno Rod", "Hellfire Rod"),
            List.of("Taurus Helmet", "Thunder Helmet", "Magma Lord Helmet"),
            List.of("Flaming Chestplate", "Thunder Chestplate", "Magma Lord Chestplate"),
            List.of("Moogma Leggings", "Thunder Leggings", "Magma Lord Leggings"),
            List.of("Slug Boots", "Thunder Boots", "Magma Lord Boots"),
            List.of("Thunderbolt Necklace", "Magma Lord Necklace"),
            List.of("Bronze Hunter Helmet", "Silver Hunter Helmet", "Gold Hunter Helmet", "Diamond Hunter Helmet"),
            List.of("Bronze Hunter Chestplate", "Silver Hunter Chestplate", "Gold Hunter Chestplate", "Diamond Hunter Chestplate"),
            List.of("Bronze Hunter Leggings", "Silver Hunter Leggings", "Gold Hunter Leggings", "Diamond Hunter Leggings"),
            List.of("Bronze Hunter Boots", "Silver Hunter Boots", "Gold Hunter Boots", "Diamond Hunter Boots"),
            List.of("Ichthyic Cloak", "Finwave Cloak", "Gillsplash Cloak"),
            List.of("Ichthyic Belt", "Finwave Belt", "Gillsplash Belt"),
            List.of("Ichthyic Gloves", "Finwave Gloves", "Gillsplash Gloves"));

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

    /** Which piece of the table an item of the player's is: its name carries reforge and stars around it. "" = none */
    static String tableName(String slot, String own) {
        String found = "";
        for (String name : Sources.itemsFor(slot)) {
            if (own.contains(name) && name.length() > found.length()) found = name;
        }
        return found;
    }

    /** Whether something the player has makes this piece of the table pointless to pick: the same one, or an upgrade of it */
    static boolean outgrown(String name, java.util.Collection<String> have) {
        return have.contains(name) || upgraded(name, have);
    }

    /** Whether the player has an upgrade of this piece */
    static boolean upgraded(String name, java.util.Collection<String> have) {
        for (List<String> line : UPGRADES) {
            int at = line.indexOf(name);
            if (at >= 0) return line.subList(at + 1, line.size()).stream().anyMatch(have::contains);
        }
        return false;
    }

    /** The pet of the calculation for a pet of the builder's table; the calculation only knows those that change something */
    static String calcPet(String name) {
        if (name.equals("-")) return Calc.NONE;
        if (name.contains("Drone")) return Calc.DRONE;
        if (name.startsWith("Ammonite")) return Calc.AMMONITE;
        return Calc.PETS.contains(name) ? name : Calc.NONE;
    }

    /** Which island a spot is on: its shards and perks count there */
    static String placeOf(Calc.Spot spot) {
        String name = spot.name();
        if (name.startsWith("Plhlegblast")) return "Crimson Isle";
        if (name.startsWith("Tomb")) return "Moonglade Marsh";
        for (Sources.Place place : Sources.places()) {
            if (name.startsWith(place.name())) return place.name();
        }
        // The Oasis belongs to the Farming Islands, plain water to any island without a bonus of its own
        return name.equals("Oasis") ? "The Farming Islands" : "Hub";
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
        copy.mixin = build.mixin;
        return copy;
    }

    /** A loadout as it is calculated: the build's general choices, with the loadout's own Beacon effect over them */
    static Sources.Build full(Sources.Build build, int index, Inputs inputs) {
        Sources.Build view = view(build, index);
        view.take(inputs);
        String beacon = build.loadout(index).beacon;
        if (!beacon.isEmpty()) view.beacon = beacon.equals(Calc.NONE) ? Stat.COUNT : Stat.NAMES.indexOf(beacon);
        return view;
    }

    /** Puts the stats, pet, hook, bait and hooks per hour of a loadout in place of what was read */
    static Calc.Settings apply(Calc.Settings s, Inputs inputs, Profile profile, Sources.Build build, int index, String place) {
        Sources.Loadout loadout = build.loadout(index);
        Sources.Build view = full(build, index, inputs);
        view.place = place;
        Sources sources = new Sources(view, profile);
        Sources.Total sheet = sources.sheet();
        // The calculation knows what the Bayou adds to Treasure Chance itself
        Sources.Build elsewhere = full(build, index, inputs);
        elsewhere.place = "Hub";
        Sources.Total treasure = new Sources(elsewhere, profile).sheet();

        String pet = sources.choice("pet").isEmpty() ? s.rig.pet() : calcPet(sources.choice("pet"));
        String hook = loadout.hook.isEmpty() ? sources.rodHook(s.rig.hook()) : loadout.hook;
        String bait = loadout.bait.isEmpty() ? s.rig.bait() : loadout.bait;
        s.rig = new Calc.Rig(hook, bait, pet);
        if (loadout.hooks > 0) s.hooks = loadout.hooks;

        // The calculation adds the shards that depend on the creature itself: these two come without them
        Sources.Total plain = sources.sheet(false);
        s.beacon = view.beacon < 0 || view.beacon >= Stat.COUNT ? Calc.NONE : Stat.NAMES.get(view.beacon);
        s.beaconLevel = inputs.beaconLevel();

        s.bobbin = sheet.bobbinPercent;
        s.doubleHook = sheet.value[Stat.DHC];
        // What the Ammonite adds in the Crystal Hollows is added by the calculation itself
        String swimming = sources.nameIn("pet");
        if (swimming.contains("Ammonite")) {
            for (Sources.Part part : sheet.parts) {
                if (part.stat() == Stat.DHC && part.name().equals(swimming)) s.doubleHook -= part.value();
            }
            s.doubleHook = Math.max(0, s.doubleHook);
        }
        s.seaCreatureChance = sheet.value[Stat.SCC];
        s.magicFind = Math.max(0, plain.value[Stat.MF]);
        s.tracking = Math.max(0, plain.value[Stat.TRACK]);
        s.huntingFortune = sheet.value[Stat.HF];
        // The calculation adds the pet's part of the Treasure Chance itself
        double petTreasure = 0;
        String petName = sources.nameIn("pet");
        for (Sources.Part part : treasure.parts) {
            if (part.stat() == Stat.TRC && !petName.isEmpty() && part.name().equals(petName)) petTreasure += part.value();
        }
        s.treasureChance = Math.max(0, treasure.value[Stat.TRC] - petTreasure);
        s.treasurePercent = s.bobbin;

        String helmet = sources.nameIn("helmet");
        s.squidHat = helmet.contains("Squid Hat");
        s.pufferfishMask = helmet.contains("Pufferfish Mask");
        s.sharkScale = Sources.ARMOR_SLOTS.stream().allMatch(slot -> sources.nameIn(slot).contains("Shark Scale"));
        String sinker = sources.choice("sinker");
        if (!sinker.isEmpty()) s.stingySinker = sinker.equals("Stingy Sinker");
        s.sinker = sources.nameIn("sinker");
        return s;
    }

    /** What one loadout brings at every spot */
    static Map<String, Double> atSpots(List<Calc.SpotRow> rows) {
        Map<String, Double> out = new HashMap<>();
        for (Calc.SpotRow row : rows) out.put(row.worn().spot.name(), row.worn().total());
        return out;
    }
}
