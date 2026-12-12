package com.shokiteufel.shokimod.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Where a corpse can be in a Glacite Mineshaft.
 *
 * The mineshafts are not random caves but sixteen fixed layouts with one
 * to three variants each. Within a layout the corpses are always at
 * the same spots - only which of them is occupied changes. Whoever knows the spots
 * walks through them instead of searching the shaft.
 *
 * The list comes from Meowdding's repo (MIT), which SkyOcean also uses for
 * this - 110 points, collected by players. It is fetched once a day
 * and kept on disk between launches; this way newly found spots are added by
 * themselves, without this mod needing an update.
 */
public final class MineshaftCorpses {

    /**
     * The file in the repo.
     *
     * Structure: layout, within it variant, within it the points as "x,y,z".
     * <pre>
     * {"TUNG": {"ONE": ["-114,19,-166", ...]}, ...}
     * </pre>
     */
    public static final RemoteMap<List<BlockPos>> FEED = new RemoteMap<>(
            "mineshaft corpses",
            "https://raw.githubusercontent.com/meowdding/meowdding-repo/master/"
                    + "repo/mining/mineshaft_corpses/mineshaft_corpses.json",
            "mineshaft-corpses.json",
            24 * 60 * 60 * 1000L,
            MineshaftCorpses::parse);

    /**
     * A reference instead of a list.
     *
     * Six shafts share the same three crystal spots; so the repo does not have a
     * point there, but {"@from": "crystal_positions"}. The reference is resolved
     * when the repo is built - whoever reads the source file has to do it themselves, and
     * that is exactly what happens here.
     */
    private static final String INCLUDE_KEY = "@from";
    private static final String INCLUDE_DEFAULT = "@default";
    private static final String CRYSTAL_FILE = "crystal_positions";

    /** The shared crystal spots, the same file as next to it in the repo */
    private static final RemoteMap<List<BlockPos>> CRYSTAL = new RemoteMap<>(
            "mineshaft crystal corpses",
            "https://raw.githubusercontent.com/meowdding/meowdding-repo/master/"
                    + "repo/mining/mineshaft_corpses/crystal_positions.json",
            "mineshaft-corpses-crystal.json",
            24 * 60 * 60 * 1000L,
            MineshaftCorpses::parseInclude);

    private MineshaftCorpses() {
    }

    /**
     * The known spots for this shaft, or an empty list.
     *
     * @param type    the layout, four letters as in the sidebar (TUNG, PERI, ...)
     * @param variant the variant as shown in the sidebar: 1, 2 or C
     */
    public static List<BlockPos> forShaft(String type, String variant) {
        if (type == null || variant == null) return List.of();
        prefetch();

        List<BlockPos> known = FEED.get(key(type, variant));
        if (known != null && !known.isEmpty()) return known;

        // The crystal variants share a common list. When reading in,
        // it may not be ready yet - the two files arrive separately -
        // so the reference is resolved here once more as well
        if ("CRYSTAL".equals(variantName(variant))) {
            List<BlockPos> shared = CRYSTAL.get(INCLUDE_DEFAULT);
            if (shared != null && !shared.isEmpty()) return shared;
        }
        return List.of();
    }

    public static void prefetch() {
        FEED.prefetch();
        CRYSTAL.prefetch();
    }

    public static boolean ready() {
        return FEED.ready();
    }

    /** "TUNG" + "1" becomes "TUNG_ONE" - the file writes the variant out */
    static String key(String type, String variant) {
        return type.toUpperCase(Locale.ROOT) + "_" + variantName(variant);
    }

    /**
     * The sidebar shortens the variant to one character, the file writes it out.
     *
     * An unknown character stays as it is: if a fourth variant is
     * added, it is found by itself as soon as it is in the file.
     */
    private static String variantName(String variant) {
        return switch (variant.toUpperCase(Locale.ROOT)) {
            case "1" -> "ONE";
            case "2" -> "TWO";
            case "C" -> "CRYSTAL";
            default -> variant.toUpperCase(Locale.ROOT);
        };
    }

    private static Map<String, List<BlockPos>> parse(JsonObject root) {
        Map<String, List<BlockPos>> out = new HashMap<>();
        for (String type : root.keySet()) {
            JsonElement variants = root.get(type);
            if (variants == null || !variants.isJsonObject()) continue;

            JsonObject byVariant = variants.getAsJsonObject();
            for (String variant : byVariant.keySet()) {
                JsonElement value = byVariant.get(variant);
                if (value == null) continue;

                List<BlockPos> points;
                if (value.isJsonArray()) {
                    points = points(value.getAsJsonArray());
                } else if (value.isJsonObject() && value.getAsJsonObject().has(INCLUDE_KEY)) {
                    points = include(value.getAsJsonObject().get(INCLUDE_KEY).getAsString());
                } else {
                    continue;
                }

                if (!points.isEmpty()) {
                    out.put(type.toUpperCase(Locale.ROOT) + "_" + variant.toUpperCase(Locale.ROOT), points);
                }
            }
        }
        return out;
    }

    /**
     * The points behind a reference.
     *
     * So far only the crystal file is known. If a second one is added, the
     * shaft stays empty and the reason is in the log - better than inventing points.
     */
    private static List<BlockPos> include(String name) {
        if (CRYSTAL_FILE.equals(name)) {
            CRYSTAL.prefetch();
            List<BlockPos> shared = CRYSTAL.get(INCLUDE_DEFAULT);
            return shared == null ? List.of() : shared;
        }
        com.shokiteufel.shokimod.ShokiMod.LOGGER.info(
                "[Mineshaft] unknown corpse include \"{}\" - those spots stay empty", name);
        return List.of();
    }

    /** The shared file: one key, with the points under it */
    private static Map<String, List<BlockPos>> parseInclude(JsonObject root) {
        Map<String, List<BlockPos>> out = new HashMap<>();
        for (String key : root.keySet()) {
            JsonElement list = root.get(key);
            if (list != null && list.isJsonArray()) out.put(key, points(list.getAsJsonArray()));
        }
        return out;
    }

    /** Each point is given as "x,y,z"; what cannot be read is dropped */
    private static List<BlockPos> points(JsonArray array) {
        List<BlockPos> out = new ArrayList<>(array.size());
        for (JsonElement element : array) {
            if (element == null || !element.isJsonPrimitive()) continue;
            String[] parts = element.getAsString().split(",");
            if (parts.length != 3) continue;
            try {
                out.add(new BlockPos(Integer.parseInt(parts[0].trim()),
                        Integer.parseInt(parts[1].trim()),
                        Integer.parseInt(parts[2].trim())));
            } catch (NumberFormatException ignored) {
                // One crooked line in the repo should not cost the whole file
            }
        }
        return out;
    }
}
