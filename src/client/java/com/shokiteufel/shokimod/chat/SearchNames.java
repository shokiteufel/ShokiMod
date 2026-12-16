package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.util.BazaarFlips;
import com.shokiteufel.shokimod.util.ItemNames;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.SkillLevels;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The names behind {@code /ahs} and {@code /bz} (Chat > Tab Complete > Item Search): When you type {@code /ahs glo}, the list should name the items that are called that -
 * not just players, as the server does (user report, 28 November).
 *
 * <p>Two lists, both from data the mod loads anyway - no separate request, no separate file:
 * <ul>
 *   <li>{@link #auction()}: every item of Hypixel's item list ({@link ItemNames}), under its display name ("Glowstone Dust"), <b>except what the Bazaar
 *       carries</b> - Bazaar goods do not exist in the Auction House (user report, 6 December: "in the BZ you should only find BZ and in AH just only AH"); this is how {@code /ahs} searches. Soulbound items
 *       and those Hypixel blocks there are missing too (user request, 16 December: "Black Belt"). Plus the
 *       potions that only the auction list (lowest BIN) knows ({@link #potionNamesOf}).</li>
 *   <li>{@link #bazaar()}: every Bazaar product ({@link ItemValue#BAZAAR}), under the name that {@code /bz} understands ({@link BazaarFlips#searchName}) - for books with
 *       a Roman numeral ("Sunset V"), the same name that {@code ItemSearch} searches with.</li>
 * </ul>
 * Both are alphabetical (case does not matter), without duplicates and without characters that cannot be typed. A list is rebuilt when the number of entries in
 * its sources changes (the lists keep loading after startup) - otherwise the last one built applies, because the suggestions are requested on every key press. As long as the
 * source is empty, so is the list; the command then gets no suggestions from the mod, and the server's appear as usual.
 */
public final class SearchNames {

    /** A built list and how to tell that it is still correct (the size of the sources) */
    private record Built(long basis, List<String> names) {
    }

    private static volatile Built auction = new Built(-1, List.of());
    private static volatile Built bazaar = new Built(-1, List.of());

    private SearchNames() {
    }

    // ------------------------------------------------------------------ pure

    /** A name as you type it: without color codes, ASCII only (Hypixel puts a character in front of some names), single spaces, trimmed */
    static String clean(String name) {
        if (name == null) return "";
        return name.replaceAll("§.", "").replaceAll("[^\\x20-\\x7E]", "").replaceAll(" {2,}", " ").trim();
    }

    /**
     * The names for these IDs: cleaned, without empty ones, without duplicates (case does not matter - the first spelling stays), alphabetical (case does not matter).
     *
     * @param nameOf the name for an ID, or null where there is none (the ID is then skipped)
     */
    static List<String> namesOf(Collection<String> ids, UnaryOperator<String> nameOf) {
        TreeMap<String, String> byKey = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String id : ids) {
            String name = clean(nameOf.apply(id));
            if (!name.isEmpty()) byKey.putIfAbsent(name, name);
        }
        return new ArrayList<>(byKey.values());
    }

    // ------------------------------------------------------------------ now

    /**
     * The IDs that belong in the Auction House: all of the item list except those the Bazaar carries. Hypixel's item list knows both, Bazaar goods
     * (Enchanted Bone, books, shards ...) are listed there next to the auction items; they cannot be sold in the Auction House.
     */
    static List<String> auctionIdsOf(Collection<String> ids, Collection<String> bazaarIds) {
        Set<String> sold = new HashSet<>(bazaarIds);
        List<String> out = new ArrayList<>(ids.size());
        for (String id : ids) {
            if (!sold.contains(id)) out.add(id);
        }
        return out;
    }

    /** The IDs that may be sold there. A name that a tradable item carries as well stays in the list, because only IDs are dropped */
    static List<String> sellable(Collection<String> ids, Predicate<String> auctionable) {
        return ids.stream().filter(auctionable).toList();
    }

    /**
     * The names behind {@code /ahs}: those of the items the Bazaar does not carry, without the names the Bazaar knows under its search name (case does not matter) -
     * so that a product whose ID is different in the item list than in the Bazaar does not slip through either.
     *
     * @param bazaarIds   the Bazaar's IDs; empty as long as its list is not loaded (then nothing can be subtracted)
     * @param bazaarNames the names behind {@code /bz}
     */
    static List<String> auctionNamesOf(Collection<String> ids, Collection<String> bazaarIds, UnaryOperator<String> nameOf, Collection<String> bazaarNames) {
        Set<String> bazaarSet = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        bazaarSet.addAll(bazaarNames);
        List<String> out = new ArrayList<>();
        for (String name : namesOf(auctionIdsOf(ids, bazaarIds), nameOf)) {
            if (!bazaarSet.contains(name)) out.add(name);
        }
        return out;
    }

    /** A key of the auction list (lowest BIN) for a potion: HARVEST_HARBINGER_POTION_5, with suffixes HARVEST_HARBINGER_POTION_5_ENHANCED_SPLASH */
    private static final Pattern POTION_KEY = Pattern.compile("^([A-Z0-9_]+)_POTION_(\\d+)(?:_ENHANCED|_EXTENDED|_SPLASH)*$");

    /** HARVEST_HARBINGER becomes "Harvest Harbinger" */
    private static String titleCase(String raw) {
        StringBuilder out = new StringBuilder(raw.length());
        for (String part : raw.toLowerCase(java.util.Locale.ROOT).split("_")) {
            if (part.isEmpty()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.append(Character.toUpperCase(part.charAt(0))).append(part, 1, part.length());
        }
        return out.toString();
    }

    /**
     * Pure: The names of the potions that the auction list knows, the way the game writes them ("Harvest Harbinger V Potion"): name, level as a Roman numeral, "Potion". Hypixel's
     * item list carries no potions, but they are in the Auction House (user report, 10 December: the suggestions of /ahs were missing). The suffixes (enhanced, extended, splash)
     * are left out: The name is the same, the search finds them too. Alphabetical (case does not matter), without duplicates; keys that do not mean a potion with a level are dropped.
     */
    static List<String> potionNamesOf(Collection<String> auctionKeys) {
        TreeMap<String, String> byKey = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String key : auctionKeys) {
            Matcher m = POTION_KEY.matcher(key);
            if (!m.matches()) continue;
            int level;
            try {
                level = Integer.parseInt(m.group(2));
            } catch (NumberFormatException e) {
                continue;
            }
            if (level <= 0) continue;
            String name = titleCase(m.group(1)) + " " + SkillLevels.toRoman(level) + " Potion";
            byKey.putIfAbsent(name, name);
        }
        return new ArrayList<>(byKey.values());
    }

    /** Two name lists into one: alphabetical (case does not matter), without duplicates, for equal names the spelling of the first applies */
    static List<String> mergeNames(List<String> first, List<String> second) {
        TreeMap<String, String> byKey = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String name : first) byKey.putIfAbsent(name, name);
        for (String name : second) byKey.putIfAbsent(name, name);
        return new ArrayList<>(byKey.values());
    }

    /**
     * The names behind {@code /ahs}: all items of Hypixel's item list that the Bazaar does not carry and that can be auctioned, plus the potions of the auction list ({@link #potionNamesOf}); empty as long as
     * the item list is not loaded. If the Bazaar's list is not there yet, nothing can be subtracted: then the whole list is shown until it arrives (the number of its entries
     * is part of the check whether to rebuild).
     */
    public static List<String> auction() {
        // The Bazaar's list fetches itself later; here it is only requested
        ItemValue.prefetch();
        Collection<String> ids = ItemNames.allIds();
        Collection<String> bazaarIds = ItemValue.BAZAAR.keys();
        Collection<String> auctionKeys = ItemValue.LOWEST_BIN.keys();
        long basis = ids.size() * 1_000_003L + bazaarIds.size() + auctionKeys.size() * 1_000_000_007L;
        Built built = auction;
        if (built.basis() == basis) return built.names();
        // An empty list is remembered too: As long as the source is empty, there is nothing new to build
        Built fresh = new Built(basis, List.copyOf(mergeNames(auctionNamesOf(sellable(ids, ItemNames::auctionable), bazaarIds, ItemNames::displayName, bazaar()), potionNamesOf(auctionKeys))));
        auction = fresh;
        return fresh.names();
    }

    /** The names behind {@code /bz}: all Bazaar products, under their search name; empty as long as the Bazaar's list is not loaded */
    public static List<String> bazaar() {
        // The Bazaar's list fetches itself later; here it is only requested
        ItemValue.prefetch();
        Collection<String> ids = ItemValue.BAZAAR.keys();
        // The search name also depends on the item list (without it, it builds the name from the ID): If its size changes, the names may change
        long basis = ids.size() * 1_000_003L + ItemNames.allIds().size();
        Built built = bazaar;
        if (built.basis() == basis) return built.names();
        Built fresh = new Built(basis, List.copyOf(namesOf(ids, BazaarFlips::searchName)));
        bazaar = fresh;
        return fresh.names();
    }
}
