package com.shokiteufel.shokimod.util;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * From the name of a product in the Bazaar, the IDs under which the Bazaar lists it.
 *
 * Hypixel's item list ({@link ItemNames}) knows most products by name - "Enchanted Brown Mushroom" is
 * ENCHANTED_BROWN_MUSHROOM. Three kinds are not listed there, but the Bazaar carries them: the shards ("Sprawl Shard" is SHARD_SPRAWL), the essences
 * ("Gold Essence" is ESSENCE_GOLD) and the enchanted books ("Sharpness VI" is ENCHANTMENT_SHARPNESS_6, "Wisdom V" is
 * ENCHANTMENT_ULTIMATE_WISDOM_5 - for the ultimates the ULTIMATE is missing in the name). In the order lists of the Bazaar the items carry no ID in themselves;
 * without this derivation, Order helper and price lines found no price there, especially for these three.
 *
 * <p>The derivation guesses: it names all IDs that the name can yield. Which of them really exist in the Bazaar is decided by whoever uses them
 * - they take the first one with a price.
 */
public final class BazaarIds {

    /** A name that ends in a level: "Sharpness VI", "Turbo-Wheat V" (uppercase Roman numeral or up to two digits) */
    private static final Pattern LEVEL = Pattern.compile("^(.+?)\\s+([IVXLC]+|\\d{1,2})$");

    /**
     * Books that are named differently in the game than in the Bazaar: Hypixel changed the name, the ID stayed. "Pyroclasm VI" is in the Bazaar as
     * ENCHANTMENT_MAGMARIZER_6 (Skyblocker also writes "Pyroclasm" for "magmarizer"). Likewise "Looting VII": Hypixel replaced Looting, the Bazaar trades levels 6 and 7
     * as ENCHANTMENT_LOOTING_NEW_6 and _7 (the old ENCHANTMENT_LOOTING_1 to _7 are still in its list, without a price). Key: the name in the game, value: the name in the
     * ID. A level that does not exist under the new name (Looting V) falls back to the old ID during the price search: the derivation names both, the price decides.
     */
    private static final Map<String, String> RENAMED_BOOKS = Map.of("PYROCLASM", "MAGMARIZER", "LOOTING", "LOOTING_NEW");

    private BazaarIds() {
    }

    /** The name that the ID in the Bazaar carries for a book: "PYROCLASM" is MAGMARIZER, everything else stays as it is ({@code key} uppercase, with underscores) */
    public static String idKeyOfBook(String key) {
        if (key == null) return "";
        String id = RENAMED_BOOKS.get(key);
        return id == null ? key : id;
    }

    /** The way back: the in-game name for a name from the ID ("MAGMARIZER" is PYROCLASM), otherwise the same one */
    public static String gameKeyOfBook(String key) {
        if (key == null) return "";
        for (Map.Entry<String, String> entry : RENAMED_BOOKS.entrySet()) {
            if (entry.getValue().equals(key)) return entry.getKey();
        }
        return key;
    }

    /**
     * How the Bazaar writes a name: uppercase, without apostrophe, every sequence of characters that are not letters or digits as one underscore
     * ("Turbo-Wheat" becomes TURBO_WHEAT, "Jerry's Stick" becomes JERRYS_STICK).
     */
    static String key(String name) {
        if (name == null) return "";
        String s = name.replace("'", "").replace("’", "").toUpperCase(Locale.ROOT);
        s = s.replaceAll("[^A-Z0-9]+", "_");
        int from = 0;
        int to = s.length();
        while (from < to && s.charAt(from) == '_') from++;
        while (to > from && s.charAt(to - 1) == '_') to--;
        return s.substring(from, to);
    }

    /** The IDs that result purely from the spelling of the name (without the item list). Without color codes, without duplicates, the most likely first */
    static List<String> derived(String name) {
        if (name == null) return List.of();
        String clean = TextCodes.strip(name).trim();
        if (clean.isEmpty()) return List.of();
        Set<String> out = new LinkedHashSet<>();

        if (clean.endsWith(" Shard")) {
            String base = key(clean.substring(0, clean.length() - " Shard".length()));
            if (!base.isEmpty()) {
                out.add("SHARD_" + base);
                out.add(base + "_SHARD");
            }
        }
        if (clean.endsWith(" Essence")) {
            String base = key(clean.substring(0, clean.length() - " Essence".length()));
            if (!base.isEmpty()) out.add("ESSENCE_" + base);
        }
        Matcher m = LEVEL.matcher(clean);
        if (m.matches()) {
            int level = SkillLevels.romanToDecimal(m.group(2));
            String base = key(m.group(1));
            if (level > 0 && !base.isEmpty()) {
                // If the book is named differently in the Bazaar than in the game, the Bazaar's ID comes first
                String inBazaar = idKeyOfBook(base);
                if (!inBazaar.equals(base)) {
                    out.add("ENCHANTMENT_" + inBazaar + "_" + level);
                    out.add("ENCHANTMENT_ULTIMATE_" + inBazaar + "_" + level);
                }
                out.add("ENCHANTMENT_" + base + "_" + level);
                out.add("ENCHANTMENT_ULTIMATE_" + base + "_" + level);
            }
        }
        String plain = key(clean);
        if (!plain.isEmpty()) out.add(plain);
        return List.copyOf(out);
    }

    /** All IDs for a name: first those of the item list, then the derived ones. Empty only for an empty name */
    public static List<String> candidates(String name) {
        return candidates(name, ShardProfitData::bazaarIdOfName);
    }

    /**
     * Like {@link #candidates(String)}, with the lookup of the shard data from outside (for testing). For a name ending in " Shard", the ID from the shard data is in first
     * place: the Bazaar still lists some shards under their old name ("Bogged Shard" is SHARD_SEA_ARCHER), and no derivation from the name can guess that.
     */
    static List<String> candidates(String name, UnaryOperator<String> shardIdOfName) {
        Set<String> out = new LinkedHashSet<>();
        String known = shardDataId(name, shardIdOfName);
        if (known != null) out.add(known);
        out.addAll(ItemNames.idsFor(name));
        out.addAll(derived(name));
        return List.copyOf(out);
    }

    /** Pure: the ID from the shard data for a name ending in " Shard" ("Bogged Shard" -> SHARD_SEA_ARCHER), or null - for a different name or one the data does not know */
    static String shardDataId(String name, UnaryOperator<String> shardIdOfName) {
        if (name == null) return null;
        String clean = TextCodes.strip(name).trim();
        if (!clean.endsWith(" Shard")) return null;
        String known = shardIdOfName.apply(clean.substring(0, clean.length() - " Shard".length()).trim());
        return known == null || known.isBlank() ? null : known;
    }
}
