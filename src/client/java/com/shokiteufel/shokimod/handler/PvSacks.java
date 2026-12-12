package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.util.ItemNames;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.minecraft.client.Minecraft;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sack overview: the full scan via the mod SkyBlockPv ({@code /pv}, tab "Sacks"), since 2.9.20.
 *
 * <p>The user's wish (4.12.): "when I use /pv with the Profile View mod, I see all the sack contents, and everyone uses this mod - can you take the info from it? (without building PV
 * in yourself, just say: /pv for full scan)". SkyBlockPv (Meowdding, {@code me.owdding.skyblockpv}) fetches the profile data from the Hypixel API and shows it in its own windows; the window
 * "Sacks" is {@code SacksScreen} with the public method {@code getRawInventory()}: item ID to amount, all sacks together (checked in the jar of 1.8.9 with
 * javap). In addition {@code BasePvScreen.getProfile()} provides the displayed profile with {@code getId()}, {@code getUserId()} and {@code isOwnProfile()}.
 *
 * <p>The mod does not depend on SkyBlockPv: there is no reference to its classes, only reflection on the names above, and that only when the open window is exactly this class. If the
 * mod is missing or a name no longer matches, nothing happens (one entry in the log, once). Only the profile of one's own account is remembered. The data is as fresh as that of the API (Hypixel keeps
 * it for a few minutes); the mod remembers when it saw the window, and {@link SackOverview} takes the newer state per item: a sack that one opens oneself afterwards, or
 * the scan.
 */
public final class PvSacks {

    /** The window "Sacks" of SkyBlockPv */
    static final String SCREEN = "me.owdding.skyblockpv.screens.windowed.tabs.inventory.SacksScreen";
    /** The mod's ID for the hint "/pv > Sacks for a full scan" */
    static final String MOD_ID = "skyblockpv";
    /** How often (in ticks) the open window is read */
    private static final int SCAN_TICKS = 20;
    private static final Pattern DASHED = Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final Pattern PLAIN = Pattern.compile("(?<![0-9a-fA-F])[0-9a-fA-F]{32}(?![0-9a-fA-F])");

    /** What the window shows: the ID of the profile (or null), whether it is one's own account, and the items with their amounts */
    public record Scan(String profileKey, boolean own, Map<String, Long> counts) {
    }

    private static int ticks = 0;
    private static boolean warned = false;
    private static int lastHash = 0;

    private PvSacks() {
    }

    /** Pure: is this the window "Sacks" of SkyBlockPv? By the class name, without loading the class */
    static boolean isSacksScreen(Object screen) {
        return screen != null && SCREEN.equals(screen.getClass().getName());
    }

    /** Pure: the first UUID in a text ("ProfileId(id=833f3e3c-...)"), in lower case and with dashes; one without dashes (32 characters) is recognized too; otherwise null */
    static String uuidIn(String text) {
        if (text == null) return null;
        Matcher dashed = DASHED.matcher(text);
        if (dashed.find()) return dashed.group().toLowerCase(Locale.ROOT);
        Matcher plain = PLAIN.matcher(text);
        if (plain.find()) {
            String h = plain.group().toLowerCase(Locale.ROOT);
            return h.substring(0, 8) + "-" + h.substring(8, 12) + "-" + h.substring(12, 16) + "-" + h.substring(16, 20) + "-" + h.substring(20);
        }
        return null;
    }

    /** Pure: the colour code for the rarity ("LEGENDARY" -> "§6"); unknown counts as common (white) */
    static String colourOfTier(String tier) {
        if (tier == null) return "§f";
        return switch (tier.toUpperCase(Locale.ROOT)) {
            case "UNCOMMON" -> "§a";
            case "RARE" -> "§9";
            case "EPIC" -> "§5";
            case "LEGENDARY" -> "§6";
            case "MYTHIC" -> "§d";
            case "DIVINE" -> "§b";
            case "SPECIAL", "VERY_SPECIAL" -> "§c";
            default -> "§f";
        };
    }

    /** Pure: a readable name from the ID if Hypixel's list does not know it: "ENCHANTED_RAW_SALMON" -> "Enchanted Raw Salmon" */
    static String prettify(String id) {
        if (id == null || id.isBlank()) return "";
        StringBuilder out = new StringBuilder();
        for (String word : id.split("_")) {
            if (word.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(word.charAt(0)).append(word.substring(1).toLowerCase(Locale.ROOT));
        }
        return out.toString();
    }

    /**
     * Pure: the entries for the amounts from the window. Gemstones come into one entry per type in whole Fine (Rough divided by 6,400, Flawed by 80, Fine one to one - the amounts of the
     * API are per tier), as Hypixel's "Sell Sacks Now" names them; all others with the name from Hypixel's list ({@code nameOf}, alternatively from the ID), the colour of the rarity
     * ({@code tierOf}) and the IDs for the price ({@code idsOf}). Amounts from zero down are skipped.
     */
    static List<SackOverview.Entry> entriesOf(Map<String, Long> counts, Function<String, String> nameOf, Function<String, String> tierOf, Function<String, List<String>> idsOf) {
        Map<String, Long> gems = new LinkedHashMap<>();
        List<SackOverview.Entry> out = new ArrayList<>();
        for (Map.Entry<String, Long> e : counts.entrySet()) {
            String id = e.getKey();
            long n = e.getValue() == null ? 0L : e.getValue();
            if (id == null || n <= 0) continue;
            String fine = ItemValue.fineGemId(id, null);
            if (fine != null) {
                long unit = id.startsWith("FINE_") ? ItemValue.ROUGH_PER_FINE_COUNT : id.startsWith("FLAWED_") ? 80L : 1L;
                gems.merge(fine, n * unit, Long::sum);
                continue;
            }
            String name = nameOf.apply(id);
            if (name == null || name.isBlank()) name = prettify(id);
            out.add(new SackOverview.Entry(name, colourOfTier(tierOf.apply(id)), n, idsOf.apply(id)));
        }
        for (Map.Entry<String, Long> gem : gems.entrySet()) {
            long fineCount = ItemValue.fineCountOfRough(gem.getValue());
            if (fineCount > 0) out.add(new SackOverview.Entry(ItemValue.fineGemName(gem.getKey()), "§9", fineCount, List.of(gem.getKey())));
        }
        return out;
    }

    // ------------------------------------------------------------------ Reflection

    private static Object call(Object target, String name) throws ReflectiveOperationException {
        Method method = target.getClass().getMethod(name);
        method.setAccessible(true);
        return method.invoke(target);
    }

    private static Object callOrNull(Object target, String name) {
        try {
            return call(target, name);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /**
     * Reads the window "Sacks": the amounts ({@code getRawInventory}), the profile ({@code getProfile}) with ID, owner and "own profile". Null if the amounts cannot be read
     * (the names no longer match, or the data is not loaded yet); owner and ID are optional: if the owner is missing, {@code isOwnProfile} applies, if that is missing too, it is not one's own.
     */
    static Scan read(Object screen, UUID self) {
        try {
            Object raw = call(screen, "getRawInventory");
            if (!(raw instanceof Map<?, ?> map)) return null;
            Map<String, Long> counts = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : map.entrySet()) {
                if (e.getKey() instanceof String id && e.getValue() instanceof Number n && n.longValue() > 0) counts.merge(id, n.longValue(), Long::sum);
            }
            String key = null;
            boolean own = false;
            Object profile = callOrNull(screen, "getProfile");
            if (profile != null) {
                Object id = callOrNull(profile, "getId");
                key = id == null ? null : uuidIn(String.valueOf(id));
                Object user = callOrNull(profile, "getUserId");
                own = user instanceof UUID u ? u.equals(self) : Boolean.TRUE.equals(callOrNull(profile, "isOwnProfile"));
            }
            return new Scan(key, own, counts);
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!warned) {
                warned = true;
                ShokiMod.LOGGER.warn("[SackOverview] could not read the sacks of the /pv window: {}", e.toString());
            }
            return null;
        }
    }

    // ------------------------------------------------------------------ Tick

    /** If the open window is the "Sacks" of SkyBlockPv, it is read every twenty ticks and, if it shows one's own profile and something has changed, passed to {@link SackOverview} */
    public static void tick(Minecraft client) {
        if (client.player == null || !FeatureGate.sackOverview()) return;
        Object screen = client.gui.screen();
        if (!isSacksScreen(screen)) {
            ticks = 0;
            return;
        }
        if (ticks > 0) {
            ticks--;
            return;
        }
        ticks = SCAN_TICKS;
        Scan scan = read(screen, client.player.getUUID());
        if (scan == null || scan.counts().isEmpty() || !scan.own()) return;
        int hash = scan.counts().hashCode();
        if (hash == lastHash && SackOverview.scanAgeMillis(System.currentTimeMillis()) >= 0) return;
        lastHash = hash;
        List<SackOverview.Entry> entries = entriesOf(scan.counts(), id -> {
            try {
                return ItemNames.displayName(id);
            } catch (RuntimeException e) {
                return null;
            }
        }, id -> {
            try {
                return ItemNames.tier(id);
            } catch (RuntimeException e) {
                return null;
            }
        }, SkyBlockItems::priceCandidates);
        SackOverview.importScan(scan.profileKey(), entries, System.currentTimeMillis());
    }
}
