package com.shokiteufel.shokimod.fishingprofit;

import java.util.ArrayList;
import java.util.List;

/**
 * What the player's gear does for treasure fishing, and what other gear would do. Two things count: Treasure Chance decides how many catches are treasures, and some
 * gear makes great and outstanding catches more likely. Values from the wiki and from the game's own list (16.12.2026).
 */
final class TreasureGear {

    /**
     * Another piece of gear than the one worn.
     *
     * @param chance      Treasure Chance it adds, before Bobbin' Time
     * @param great       how much more likely great catches are, 0.1 = 10 percent
     * @param outstanding the same for outstanding ones
     * @param only        where it works: "bayou", "water", "lava", or empty for everywhere
     */
    record Upgrade(String part, String from, String to, double chance, double great, double outstanding, String only) {
        boolean worksAt(Calc.Spot spot) {
            return switch (only) {
                case "bayou" -> spot.pools().contains("Bayou");
                case "water" -> !spot.lava();
                case "lava" -> spot.lava();
                default -> true;
            };
        }
    }

    static final String REFORGE = "Reforge";
    /** The bonus of the Lucky reforge */
    static final double LUCKY = 0.07;
    private static final String STAT = "Treasure Chance";
    private static final List<String> JUNK = List.of("Junk Talisman", "Junk Ring", "Junk Artifact");
    /** Lines of the game's list that the calculation adds itself, where they count */
    private static final List<String> OF_THE_PLACE = List.of("Junk Sinker", "Junk Talisman", "Junk Ring", "Junk Artifact", "Bayou Treasure", "Crab Rave", "Tomb Floodway",
            "Hotspot", "Smog", "Acid Rain", "Weather", "Golden Bait", "Treasure Bait");
    private static final String OPEN_AIR = "Stereo Pants, rest Backwater";
    private static final double BEST_ARMOR = 2.5, BEST_EQUIPMENT = 2, SNAKE_EYES = 1.1;

    private TreasureGear() {
    }

    private static boolean ofThePlace(Profile.Bonus bonus) {
        return OF_THE_PLACE.stream().anyMatch(bonus.name()::contains) || bonus.category().contains("Weather");
    }

    /** Treasure Chance before Bobbin' Time, without what only counts at one place and without pet and bait; NaN if nobody knows */
    static double base(Profile p) {
        boolean inBayou = p.statsArea.contains("Bayou");
        Gear pet = p.worn("pet"), rod = p.worn("rod");
        String petName = pet == null ? "" : Inputs.plainPet(pet.name);
        double without = petName.equals("Seal") ? 1 : petName.equals("Reindeer") && p.statsArea.contains("Jerry") ? 5 : 0;
        if (inBayou && reforge(rod).equals("Trashy")) without += 1;
        if (p.bonusesFresh(STAT)) {
            return p.bonuses(STAT).stream().filter(bonus -> !ofThePlace(bonus)).mapToDouble(Profile.Bonus::value).sum() - without;
        }
        Profile.Sum sum = p.sum(STAT);
        double all = sum != null ? sum.flat() : p.stat(STAT);
        if (inBayou) without += 0.1 * Calc.level(p, "Bayou Treasure") + junkAccessory(p) + (rod != null && rod.sinker.equals("Junk Sinker") ? Calc.JUNK_CHANCE : 0);
        if (p.statsArea.contains("Tomb Floodway")) without += Calc.TOMB_CHANCE;
        return all - without;
    }

    /** What only works in the Backwater Bayou, without the Junk Sinker */
    static double bayou(Profile p) {
        return 0.1 * Calc.level(p, "Bayou Treasure") + junkAccessory(p) + (reforge(p.worn("rod")).equals("Trashy") ? 1 : 0);
    }

    private static double junkAccessory(Profile p) {
        return 2.5 * junkLevel(p);
    }

    private static int junkLevel(Profile p) {
        for (int i = JUNK.size(); i > 0; i--) {
            String name = JUNK.get(i - 1);
            if (p.accessories.stream().anyMatch(a -> a.endsWith(name))) return i;
        }
        return 0;
    }

    /** The Hermit Crab's perk for every player close by who has one out, the owner included */
    static double crabRave(Profile p) {
        if (p.bonusesFresh(STAT)) {
            for (Profile.Bonus bonus : p.bonuses(STAT)) {
                if (bonus.name().equals("Crab Rave")) return bonus.value();
            }
        }
        return 0.2;
    }

    /** What the armor gives because the player stood under water when the stats were read */
    static double underWater(Profile p) {
        if (!p.bonusesFresh(STAT)) return 0;
        return p.bonuses(STAT).stream().filter(bonus -> bonus.name().contains("Abyssal Armor") || bonus.name().contains("Diver")).mapToDouble(Profile.Bonus::value).sum();
    }

    /** The rod's reforge, "" for none and for those without a say in treasure */
    static String reforge(Gear rod) {
        if (rod == null) return "";
        for (String name : List.of("Lucky", "Trashy", "Treacherous")) {
            if (rod.name.startsWith(name + " ")) return name;
        }
        return "";
    }

    static double lucky(Profile p) {
        return reforge(p.worn("rod")).equals("Lucky") ? LUCKY : 0;
    }

    private static double reforgeChance(String name, int rarity) {
        for (Sources.Reforge reforge : SourceTable.REFORGES) {
            if (!reforge.kind().equals("rod") || !reforge.name().equals(name)) continue;
            for (Sources.Effect e : reforge.values()) {
                if (e.stat() == Stat.TRC) return e.values()[rarity];
            }
        }
        return 0;
    }

    private static double worn(Profile p, List<String> slots) {
        return slots.stream().map(p::worn).filter(java.util.Objects::nonNull).mapToDouble(piece -> Sources.worn(piece)[Stat.TRC]).sum();
    }

    /** Everything that could be better than what is worn. Gear nobody has read is left out, so that nothing is suggested the player already has */
    static List<Upgrade> upgrades(Profile p, double blessing) {
        List<Upgrade> list = new ArrayList<>();
        Gear rod = p.worn("rod");
        if (rod != null) {
            double own = -1;
            for (Sources.Item item : SourceTable.ITEMS) {
                if (item.slot().equals("rod") && rod.name.contains(item.name())) own = trc(item);
            }
            if (own < 2) list.add(new Upgrade("Rod", rod.name, "Rod of the Sea", 2 - Math.max(0, own), 0, 0, ""));
            int rarity = Math.max(0, List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC").indexOf(rod.rarity));
            String has = reforge(rod);
            for (String name : List.of("Lucky", "Trashy", "Treacherous")) {
                if (name.equals(has)) continue;
                double luck = (name.equals("Lucky") ? LUCKY : 0) - (has.equals("Lucky") ? LUCKY : 0);
                double more = reforgeChance(name, rarity) - reforgeChance(has, rarity);
                // Away from Trashy the point of the Bayou is gone, towards it it comes on top
                if (has.equals("Trashy")) more -= 1;
                if (name.equals("Trashy")) more += 1;
                list.add(new Upgrade(REFORGE, has.isEmpty() ? "another" : has, name, more, 0, luck, name.equals("Trashy") ? "bayou" : ""));
            }
            int luckOfTheSea = rod.enchant("Luck of the Sea");
            if (luckOfTheSea < 7) list.add(new Upgrade("Enchant", luckOfTheSea == 0 ? "no Luck of the Sea" : "Luck of the Sea " + numeral(luckOfTheSea), "Luck of the Sea VII", 0.5 * (7 - luckOfTheSea), 0, 0, ""));
            if (blessing < 6) {
                double more = 0.02 * (6 - blessing);
                list.add(new Upgrade("Enchant", blessing < 1 ? "no Blessing" : "Blessing " + numeral((int) blessing), "Blessing VI", 0, more, more, ""));
            }
        }
        if (Sources.ARMOR_SLOTS.stream().anyMatch(slot -> p.worn(slot) != null)) {
            double own = worn(p, Sources.ARMOR_SLOTS), diving = underWater(p);
            boolean abyssal = Sources.ARMOR_SLOTS.stream().allMatch(slot -> p.worn(slot) != null && p.worn(slot).name.contains("Abyssal"));
            // Nobody stands under water while fishing in lava
            if (own < BEST_ARMOR) list.add(new Upgrade("Armor", "as worn", OPEN_AIR, BEST_ARMOR - own, 0, 0, "lava"));
            if (own + diving < BEST_ARMOR) {
                list.add(new Upgrade("Armor", abyssal ? "Abyssal, out of the water" : "as worn", abyssal ? "Abyssal, under water" : OPEN_AIR, BEST_ARMOR - own - diving, 0, 0, "water"));
            }
            double equipment = worn(p, List.of("necklace", "cloak", "belt", "gloves"));
            if (equipment < BEST_EQUIPMENT) list.add(new Upgrade("Equipment", "as worn", "Backwater set", BEST_EQUIPMENT - equipment, 0, 0, ""));
        }
        Gear pet = p.worn("pet");
        if (pet != null && !pet.held.contains("Snake Eyes")) list.add(new Upgrade("Pet item", pet.held.isEmpty() ? "none" : pet.held, "Snake Eyes", SNAKE_EYES, 0, 0, ""));
        if (p.accessoryPages.complete()) {
            int junk = junkLevel(p);
            if (junk < JUNK.size()) list.add(new Upgrade("Accessory", junk == 0 ? "none" : JUNK.get(junk - 1), "Junk Artifact", 2.5 * (JUNK.size() - junk), 0, 0, "bayou"));
            double seal = p.accessories.stream().anyMatch(a -> a.endsWith("Seal Ring")) ? 0.2 : p.accessories.stream().anyMatch(a -> a.endsWith("Seal Talisman")) ? 0.1 : 0;
            if (seal < 0.2) list.add(new Upgrade("Accessory", seal == 0 ? "none" : "Seal Talisman", "Seal Ring", 0.2 - seal, 0, 0, ""));
        }
        if (p.bonusesFresh(STAT) && p.bonusesComplete(STAT)) {
            if (missing(p, "Century Cake")) list.add(new Upgrade("Cake", "none", "Seven Seas Century Cake", 1, 0, 0, ""));
            if (missing(p, "Pearl of the Swamp")) list.add(new Upgrade("Pearl", "none", "Pearl of the Swamp", 1, 0, 0, ""));
        }
        return list;
    }

    private static boolean missing(Profile p, String name) {
        return p.bonuses(STAT).stream().noneMatch(bonus -> bonus.name().contains(name));
    }

    private static double trc(Sources.Item item) {
        double sum = 0;
        for (Sources.Effect e : item.effects()) sum += e.stat() == Stat.TRC ? e.values()[0] : 0;
        return sum;
    }

    private static String numeral(int level) {
        return List.of("I", "II", "III", "IV", "V", "VI", "VII").get(Math.clamp(level, 1, 7) - 1);
    }
}
