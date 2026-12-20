package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.util.ItemNames;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Future;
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
    /** The mod's ID for the hint "/pv > Sacks for a full scan"; BetterPV is the other one that is read (see {@link PvFeed}) */
    static final String MOD_ID = "skyblockpv";
    /** How often (in ticks) the open window is read */
    private static final int SCAN_TICKS = 10;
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

    /** The way there and back by key: when it began (0 = none is under way), and whether the window was open already */
    private static long visitSince;
    private static boolean visitOpened;
    private static long visitClosedAt;
    private static final long OPENS_MILLIS = 5_000L, CLOSED_MILLIS = 400L, LOADS_MILLIS = 30_000L;

    /**
     * Opens /pv over the Bazaar; {@link #tick} goes back to the Bazaar once the sacks are read (the user's request, 16.12.). The Bazaar is not closed first: BetterPV opens its
     * window two ticks after the command, and in that gap without a window the key that is still held ran whatever else is bound to it (the user, 20.12.: "when I press P over
     * Sell Sacks my pet menu opens"). The viewer's window replaces the Bazaar by itself.
     */
    static void visit(Minecraft client) {
        if (client.player == null || client.getConnection() == null) return;
        visitSince = System.currentTimeMillis();
        visitOpened = false;
        visitClosedAt = 0L;
        ticks = 0;
        client.getConnection().sendCommand("pv");
    }

    private static void tell(Minecraft client, String text) {
        client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA).append(Component.literal(text).withStyle(ChatFormatting.GRAY)));
    }

    /** Is the visit over without a result? The player closed the window, went on to another one, or it never came */
    private static void watchVisit(Minecraft client, boolean viewer, boolean nothingOpen) {
        long now = System.currentTimeMillis();
        if (viewer) {
            visitOpened = true;
            visitClosedAt = 0L;
            if (now - visitSince < LOADS_MILLIS) return;
            tell(client, "/pv has not loaded your profile yet. It is read once it has, as long as the window stays open.");
        } else if (!visitOpened) {
            // The Bazaar stays open until the viewer's window replaces it
            if (now - visitSince < OPENS_MILLIS) return;
            tell(client, "/pv did not open.");
        } else if (nothingOpen) {
            if (visitClosedAt == 0L) visitClosedAt = now;
            if (now - visitClosedAt < CLOSED_MILLIS) return;
        }
        visitSince = 0L;
    }

    /**
     * The sacks out of any window of SkyBlockPv, not only "Sacks": {@code getProfile().getInventory().getSacks()}, the same amounts {@link #read} gets. Null as long as the profile is
     * loading or the window has none; without amounts the player does not share the inventory.
     */
    static Scan readAny(Object window, UUID self) {
        Object profile = callOrNull(window, "getProfile");
        if (profile == null || Boolean.TRUE.equals(callOrNull(profile, "isEmpty"))) return null;
        // Asking for a part that is not there yet would make the game wait for it
        if (!(callOrNull(profile, "getDataFuture") instanceof Future<?> loading) || !loading.isDone()) return null;
        Object user = callOrNull(profile, "getUserId"), id = callOrNull(profile, "getId");
        Map<String, Long> counts = new LinkedHashMap<>();
        Object inventory = callOrNull(profile, "getInventory");
        if (inventory != null && callOrNull(inventory, "getSacks") instanceof Map<?, ?> sacks) {
            for (Map.Entry<?, ?> e : sacks.entrySet()) {
                if (e.getKey() instanceof String item && e.getValue() instanceof Number n && n.longValue() > 0) counts.merge(item, n.longValue(), Long::sum);
            }
        }
        return new Scan(id == null ? null : uuidIn(String.valueOf(id)), self.equals(user), counts);
    }

    /** If a window of SkyBlockPv is open, it is read every ten ticks and, if it shows one's own profile and something has changed, passed to {@link SackOverview} */
    public static void tick(Minecraft client) {
        if (client.player == null || !FeatureGate.sackOverview()) {
            visitSince = 0L;
            return;
        }
        Screen screen = client.gui.screen();
        boolean viewer = PvProfile.isWindow(screen);
        if (visitSince > 0L) watchVisit(client, viewer, screen == null);
        // BetterPV hands the profile over (PvFeed) instead of showing it in a window that can be read: each one is taken once, whatever is open
        PvFeed.Received got = PvFeed.latest();
        if (got != null && got.at() != feedSeen) {
            feedSeen = got.at();
            Scan handed = PvFeed.scan(got.profile(), client.player.getUUID());
            if (handed != null) apply(client, handed);
            return;
        }
        if (!PvProfile.isSkyBlockPv(screen)) {
            ticks = 0;
            return;
        }
        if (ticks > 0) {
            ticks--;
            return;
        }
        ticks = SCAN_TICKS;
        Scan scan = isSacksScreen(screen) ? read(screen, client.player.getUUID()) : readAny(screen, client.player.getUUID());
        if (scan == null || !scan.own()) return;
        apply(client, scan);
    }

    /** The profile of {@link PvFeed} that was taken last (its time of arrival) */
    private static long feedSeen;

    /** Passes the sacks of the own profile to {@link SackOverview}; during a visit by key it then goes back to the Bazaar */
    private static void apply(Minecraft client, Scan scan) {
        boolean visit = visitSince > 0L;
        if (scan.counts().isEmpty()) {
            if (visit) {
                tell(client, "/pv shows no sacks. The inventory may be switched off in your API settings.");
                backToBazaar(client);
            }
            return;
        }
        int hash = scan.counts().hashCode();
        if (!visit && hash == lastHash && SackOverview.scanAgeMillis(System.currentTimeMillis()) >= 0) return;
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
        if (visit) backToBazaar(client);
    }

    private static void backToBazaar(Minecraft client) {
        visitSince = 0L;
        client.setScreenAndShow(null);
        if (client.getConnection() != null) client.getConnection().sendCommand("bz");
    }
}
