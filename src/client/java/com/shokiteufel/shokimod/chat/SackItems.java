package com.shokiteufel.shokimod.chat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.util.ItemNames;
import com.shokiteufel.shokimod.util.RemoteMap;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.UnaryOperator;

/**
 * The items that fit into a sack - the suggestions after {@code /gfs} (Chat > Tab Complete > /gfs Sack).
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code SackApi.sackListNames}, {@code GetFromSacksTabComplete}). SkyHanni reads the sacks from the NEU data
 * ({@code constants/sacks.json}), takes of each item the display name in upper case without special characters and replaces spaces in it with
 * underscores ("ENCHANTED_COAL"), because the chat input suggests word by word. When sending, {@link GfsUnderscores} turns the underscores back into spaces.
 * The implementation is our own work: Java.
 *
 * <p>Two sources, as elsewhere in the mod: the bundled file {@code sack-items.txt} (as of 28 November 2026, 681 items, so that something is there right the first
 * time) and the NEU data from the net, refreshed once a day ({@link RemoteMap}); both together, without duplicates. The display names come from
 * Hypixel's item list ({@link ItemNames}); if it does not know them yet (as long as it is not loaded), the name of the ID is shown ("MITHRIL ORE" instead of
 * "MITHRIL") - Hypixel accepts both.
 *
 * <p>Up to 2.6.6 the mod suggested after {@code /gfs} every one of the 5,655 items that Hypixel knows ("ench" also matched "BEAR_BENCH"), and with a list not yet
 * loaded nothing at all.
 */
public final class SackItems {

    private static final String RESOURCE = "/assets/shokimod/sack-items.txt";
    private static final String NEU_SACKS = "https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/sacks.json";

    /** The IDs from the net (only the keys count); the last state stays on disk */
    static final RemoteMap<Boolean> FEED = new RemoteMap<>("sack items", NEU_SACKS, "sack-items.json", 24 * 60 * 60 * 1000L, SackItems::parse);

    private static volatile List<String> bundled;

    private SackItems() {
    }

    /** From the answer ({@code {"sacks": {"Agronomy": {"contents": ["CACTUS", ...]}, ...}}}) the IDs of all sacks */
    static Map<String, Boolean> parse(JsonObject root) {
        Map<String, Boolean> out = new HashMap<>();
        JsonElement sacks = root.get("sacks");
        if (sacks == null || !sacks.isJsonObject()) return out;
        for (Map.Entry<String, JsonElement> sack : sacks.getAsJsonObject().entrySet()) {
            if (!sack.getValue().isJsonObject()) continue;
            JsonElement contents = sack.getValue().getAsJsonObject().get("contents");
            if (contents == null || !contents.isJsonArray()) continue;
            for (JsonElement id : contents.getAsJsonArray()) {
                if (id.isJsonPrimitive() && !id.getAsString().isBlank()) out.put(id.getAsString().trim(), Boolean.TRUE);
            }
        }
        return out;
    }

    /** The bundled list: one ID per line, lines with # are comments */
    static List<String> bundledIds() {
        List<String> list = bundled;
        if (list != null) return list;
        List<String> out = new ArrayList<>();
        try (InputStream in = SackItems.class.getResourceAsStream(RESOURCE)) {
            if (in != null) {
                for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                    String id = line.trim();
                    if (!id.isEmpty() && !id.startsWith("#")) out.add(id);
                }
            } else {
                ShokiMod.LOGGER.warn("[Chat] {} is missing - /gfs suggestions rely on the download", RESOURCE);
            }
        } catch (IOException e) {
            ShokiMod.LOGGER.warn("[Chat] could not read {}: {}", RESOURCE, e.toString());
        }
        bundled = List.copyOf(out);
        return bundled;
    }

    /**
     * All IDs: the bundled ones and those from the net, sorted, without duplicates.
     *
     * If the net part fails (cache not readable, no folder), the bundled ones apply alone: the suggestions must never depend on what is
     * loaded later.
     */
    static List<String> ids() {
        TreeSet<String> all = new TreeSet<>(bundledIds());
        try {
            FEED.prefetch();
            all.addAll(FEED.keys());
        } catch (RuntimeException e) {
            warnOnce("the downloaded sack list", e);
        }
        return List.copyOf(all);
    }

    private static boolean warned = false;

    private static void warnOnce(String what, RuntimeException e) {
        if (warned) return;
        warned = true;
        ShokiMod.LOGGER.warn("[Chat] /gfs suggestions go on without {}: {}", what, e.toString());
    }

    /** The display name from Hypixel's list, or null - also if the list cannot be read at the moment (then the name of the ID is shown) */
    private static String shownName(String id) {
        try {
            return ItemNames.displayName(id);
        } catch (RuntimeException e) {
            warnOnce("Hypixel's item names", e);
            return null;
        }
    }

    /**
     * The name as it appears in {@code /gfs}: display name, upper case, without special characters, single spaces ("ENCHANTED COAL").
     *
     * @param displayName ID to display name, or null; Hypixel's list writes "INK_SACK:3" where the NEU data have "INK_SACK-3" - both are queried
     */
    static String realName(String id, UnaryOperator<String> displayName) {
        String shown = displayName.apply(id.replace('-', ':'));
        if (shown == null || shown.isBlank()) shown = displayName.apply(id);
        if (shown == null || shown.isBlank()) shown = id.replace('_', ' ').replace('-', ' ');
        return clean(shown);
    }

    /** Only ASCII, single spaces, upper case - like SkyHanni ({@code removeNonAsciiNonColorCode().trim().uppercase()}) */
    static String clean(String text) {
        String ascii = text.replaceAll("[^\\x20-\\x7E]", "");
        return ascii.trim().replaceAll(" {2,}", " ").toUpperCase(Locale.ROOT);
    }

    /** The real names (with spaces) of all items: alphabetical, without duplicates, without empty ones */
    static Set<String> realNames(List<String> ids, UnaryOperator<String> displayName) {
        TreeSet<String> sorted = new TreeSet<>();
        for (String id : ids) {
            String name = realName(id, displayName);
            if (!name.isEmpty()) sorted.add(name);
        }
        return new LinkedHashSet<>(sorted);
    }

    /** The names for the suggestions: spaces replaced by underscores ("ENCHANTED_COAL") */
    static List<String> suggestionNames(Set<String> realNames) {
        List<String> out = new ArrayList<>(realNames.size());
        for (String name : realNames) out.add(name.replace(' ', '_'));
        return out;
    }

    /** The real names now, with the display names that Hypixel's list already knows */
    public static Set<String> realNames() {
        return realNames(ids(), SackItems::shownName);
    }

    /** The suggestions after {@code /gfs} now */
    public static List<String> suggestionNames() {
        return suggestionNames(realNames());
    }
}
