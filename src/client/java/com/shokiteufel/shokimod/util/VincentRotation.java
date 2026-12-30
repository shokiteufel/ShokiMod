package com.shokiteufel.shokimod.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Which three dyes Vincent boosts in a SkyBlock year - calculated, for years that no menu can show yet.
 *
 * <p>Hypixel draws them with the year as the seed: half of the list (every other dye, by turns) is shuffled, the first and third are 2x, the
 * second is 3x. The calculation was published by a player; it matched what /dyes showed in the years 529 and 531 to 533. A dye that Hypixel
 * adds or a change of the draw moves every later year, so what the menu says ({@code DyeRotation}) always counts more.
 */
public final class VincentRotation {

    /** The order is part of the draw: a dye added anywhere changes every year. The game calls the former Copper Dye "Brass" */
    public static final List<String> DYES = List.of(
            "Celeste", "Periwinkle", "Holly", "Brick Red", "Secret", "Sangria",
            "Celadon", "Pearlescent", "Midnight", "Necron", "Matcha", "Archfiend",
            "Bone", "Pelt", "Nadeshiko", "Frostbitten", "Iceberg", "Brass",
            "Dark Purple", "Treasure", "Flame", "Fossil", "Nyanza", "Wild Strawberry",
            "Livid", "Emerald", "Mythological", "Mocha", "Byzantium", "Jade",
            "Aquamarine", "Tentacle", "Cyclamen", "Dung", "Mango", "Carmine");

    public record Year(int year, String triple, String first, String second) {
        /** 3, 2 or 0: how much more common this dye is in the year */
        public int factor(String dye) {
            if (triple.equals(dye)) return 3;
            return first.equals(dye) || second.equals(dye) ? 2 : 0;
        }
    }

    private VincentRotation() {
    }

    public static Year of(int year) {
        int index = year - 1;
        List<String> pool = new ArrayList<>();
        for (int i = index & 1; i < DYES.size(); i += 2) pool.add(DYES.get(i));
        Collections.shuffle(pool, new Random(index));
        return new Year(year, pool.get(1), pool.get(0), pool.get(2));
    }

    /** The next {@code count} years from {@code from} on (this one included) in which the dye has that factor */
    public static List<Integer> years(String dye, int factor, int from, int count) {
        List<Integer> out = new ArrayList<>();
        // A dye comes up every few dozen years; the limit only stops a name that is not in the list
        for (int year = from; out.size() < count && year < from + 20_000; year++) {
            if (of(year).factor(dye) == factor) out.add(year);
        }
        return out;
    }

    /** The dyes a typed text can mean: those beginning with it first, then those with a word or part that contains it */
    public static List<String> suggestions(String typed) {
        String text = typed.trim().toLowerCase(Locale.ROOT);
        if (text.endsWith(" dye")) text = text.substring(0, text.length() - 4);
        if (text.isEmpty()) return List.of();
        if ("copper".startsWith(text) && text.length() > 2) return List.of("Brass");
        List<String> begins = new ArrayList<>();
        List<String> contains = new ArrayList<>();
        for (String dye : DYES) {
            String name = dye.toLowerCase(Locale.ROOT);
            if (name.startsWith(text)) begins.add(dye);
            else if (name.contains(text)) contains.add(dye);
        }
        Collections.sort(begins);
        Collections.sort(contains);
        begins.addAll(contains);
        return begins;
    }
}
