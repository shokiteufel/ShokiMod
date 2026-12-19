package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.util.TextCodes;
import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import com.mojang.blaze3d.platform.InputConstants;
import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.mixin.AbstractContainerScreenAccessor;
import com.shokiteufel.shokimod.scanner.PetState;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.ModPaths;
import com.shokiteufel.shokimod.util.ShopPrices;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.ToDoubleBiFunction;
import java.util.function.ToDoubleFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sack overview (Inventory > Sack overview, since 2.9.15): in the tooltip of "Sell Sacks Now" in the Bazaar, all further entries ("Other items") are listed below Hypixel's ten best ones, ten
 * per page, to be paged through with arrow keys and switched between Insta Sell and Sell Order.
 *
 * <p>The user's wish (4.12., picture of the tooltip: ten lines and "5,499,365x Other items for 5,178,250,806 coins"): "show all items from Other, so that there are 10 per page and you go
 * to page 2 with arrow keys to show the next items by value, and also switch from Insta Sell to Sell Order". For "Other items" Hypixel's tooltip only gives the sum; the
 * individual entries are not available anywhere except in the windows of the sacks themselves.
 *
 * <p><b>Where the entries come from:</b> from the sacks you have opened. Sack value reads every sack window ({@link SackValue}); with this feature the mod remembers the contents
 * per sack (and per page of a sack) in {@code config/shokimod/sack-cache.json}, per profile. Skysoft does it the same way ({@code SkyBlockSackContents}: the windows read are those whose title
 * ends in "Sack", except "Sack of Sacks"); Skysoft's "Used Software" lists nothing that provides sack contents (only data repositories and libraries). So the list is as
 * complete as the sacks you have opened, and as current as the last opening; the tooltip says how many sacks have been read.
 *
 * <p><b>What the list shows:</b> all entries with a price, sorted by value (the prices as in Sack value: {@link ShopPrices}, gemstones from the Fine price). The first ten are the ones that
 * Hypixel itself names at the top; from the eleventh on the list continues in Hypixel's format ("N x Name for W coins", same indentation), directly before Hypixel's "Other items" line - the way
 * the user wanted it: "as if the first list were simply continued". Below are the page, the keys, "Total: Insta Sell" and "Total: Sell Order" (all remembered
 * sacks together, in both price modes) and how many sacks have been read.
 *
 * <p><b>Which sacks are missing (since 2.9.17, the user's question: "which sack inventories are missing? maybe marked red?"):</b> the "Sack of Sacks" menu ({@code /sacks}) holds one button for each sack
 * that exists for you (name ends in " Sack"; SkyHanni, {@code ItemUtils.isSack}, and Skysoft, {@code SACK_OF_SACKS_MENU}, recognise it that way too). The mod remembers the names per profile;
 * whatever is listed there but has never been read as a window is missing: it is highlighted red in the menu ({@link #onSlot}) and named in the tooltip. Whether that is right depends on the name
 * of the button matching the title of the sack window. Unless there were something better, you would have to open every sack. Since 2.9.20 there is the way through the mod SkyBlockPv: the "Sacks" window
 * of {@code /pv} shows all sacks at once, and {@link PvSacks} reads them from there (reflection, without a reference to the mod). The scan counts as a sack with the name {@link #PV_KEY};
 * for each item the newer state applies, the scan or a sack opened afterwards ({@link #mergeSources}).
 *
 * <p><b>One list (since 2.9.20, the user's wish: "the base top items should belong to the list just like the lower ones"):</b> Hypixel's own ten entries in the tooltip are read
 * ({@link #parseItemLine}), merged with the entries from the sacks and removed from the tooltip; the whole list is shown, sorted by value, in pages of ten lines in the format of
 * Hypixel's list. So page 1 shows (almost) the same ten as before, and the arrow keys page through all of them. The ranking is the mod's - it may differ from Hypixel's by one place. A feature of its own, not one of the
 * 26.3 transition ({@link FeatureGate#sackOverview()}), off by default.
 */
public final class SackOverview {

    /** This many entries are on one page by default (adjustable from {@link #MIN_PAGE_SIZE} to {@link #MAX_PAGE_SIZE}) */
    static final int PAGE_SIZE = 10;
    static final int MIN_PAGE_SIZE = 5;
    static final int MAX_PAGE_SIZE = 20;
    /** A computed ranking is valid this long before it is computed again (the prices do not change every second) */
    private static final long RANK_MILLIS = 3_000L;
    /** The cache is written at most this often */
    private static final long SAVE_MILLIS = 5_000L;
    private static final String UNKNOWN_PROFILE = "unknown";
    /** The name under which the scan of /pv is stored in the cache (like a sack); not a real window title */
    static final String PV_KEY = "PV scan";
    /** Sources of an entry: a sack window, the scan of /pv, Hypixel's own line in the tooltip */
    static final int WINDOW = 0;
    static final int SCAN = 1;
    static final int HYPIXEL = 2;
    /** Tier words before the name of a sack that the title of its window does not carry ("Large Mining Sack" opens "Mining Sack") */
    private static final Pattern TIER_WORDS = Pattern.compile("^(?:(?:small|medium|large) )+");
    /** A line with an entry in Hypixel's tooltip: "20,040x Fine Aquamarine Gemstone for 751,504,319 coins" */
    private static final Pattern ITEM_LINE = Pattern.compile("^([\\d,]+)x (.+) for ([\\d,]+) coins$");
    /** Gemstones that used to be remembered as Rough or Flawed (up to 2.9.18): they are re-read as Fine the next time the sack is opened and do not count until then */
    private static final Pattern LEGACY_GEM = Pattern.compile("^(ROUGH|FLAWED)_[A-Z]+_GEM$");
    /** The menu from which you choose a sack (SkyHanni checks with startsWith, Skysoft takes the whole title) */
    private static final String MENU_TITLE = "Sack of Sacks";
    /** This often (in ticks) the menu is re-read */
    private static final int MENU_TICKS = 5;
    /** The tooltip names this many missing sacks, the rest is given as a number */
    static final int MISSING_LINES = 6;
    /** Red, opaque, the field filled evenly - like the markings of the other helpers */
    private static final int MISSING_FILL = 0xFFFF5555;
    /** "(Page 1/2)" or "(1/2)" at the end of a title */
    private static final Pattern PAGE_SUFFIX = Pattern.compile("\\s*\\((?:Page\\s*)?\\d+/\\d+\\)\\s*$", Pattern.CASE_INSENSITIVE);
    /** The line in Hypixel's tooltip: "5,499,365x Other items for 5,178,250,806 coins" */
    private static final Pattern OTHER_LINE = Pattern.compile("^[\\d,]+x Other items for [\\d,]+ coins$");

    /** An entry in a sack: name, colour code of the name, amount and the IDs under which its price is looked up */
    public record Entry(String name, String colour, long amount, List<String> ids, long fixedValue) {
        /** An entry without a fixed value (read from a sack) */
        public Entry(String name, String colour, long amount, List<String> ids) {
            this(name, colour, amount, ids, -1L);
        }
    }

    /** An entry with a price: the value of the whole entry */
    public record Row(Entry entry, double unit, long value) {
    }

    /** The file: the entries per profile per sack (per page) */
    static final class Store {
        Map<String, Map<String, List<Stored>>> profiles = new LinkedHashMap<>();
        /** Per profile, the names of the sacks that the "Sack of Sacks" menu has shown */
        Map<String, List<String>> owned = new LinkedHashMap<>();
        /** Per profile, when the scan of /pv was last seen (milliseconds) */
        Map<String, Long> scanAt = new LinkedHashMap<>();
    }

    static final class Stored {
        String name;
        String colour;
        long amount;
        List<String> ids;
        /** When the entry was read (milliseconds); 0 in files from before 2.9.20 */
        long at;
    }

    private static final Gson GSON = new Gson();
    private static Store store = null;
    private static boolean dirty = false;
    private static long savedAt = 0L;

    private static int page = 0;
    /** The whole list in both price modes and the sums; recomputed every few seconds */
    private static List<Row> listInsta = List.of();
    private static List<Row> listOrder = List.of();
    private static long totalInsta = 0L;
    private static long totalOrder = 0L;
    private static long rankedAt = 0L;
    private static int rankedKey = 0;
    private static String rankedProfile = "";

    /** The slots in the "Sack of Sacks" menu whose sack has not been opened yet (red) */
    private static volatile Set<Integer> redSlots = Set.of();
    private static int menuTicks = 0;
    private static String lastMenuLog = "";

    /** The arrow keys that are down right now: the game repeats a held key, but only the press counts */
    private static final Set<Integer> HELD = new HashSet<>();

    private SackOverview() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(SackOverview::tick);
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> onTooltip(stack.getHoverName().getString(), lines));
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (screen instanceof AbstractContainerScreen<?>) ScreenKeyboardEvents.allowKeyPress(screen).register((open, key) -> allowKey(key.key()));
        });
    }

    /**
     * An arrow key with the pointer on "Sell Sacks Now" belongs to the list. It must not get to the window as well: the game walks from button to button with the arrow keys, marks one
     * (a quick search for example) and shows its description instead of the list (the user's report, 16.12.).
     */
    private static boolean allowKey(int key) {
        if (cfg().hasRefreshKey() && key == cfg().refreshKey && FeatureGate.sackOverview() && pvModLoaded() && overSellSacks(Minecraft.getInstance())) {
            PvSacks.visit(Minecraft.getInstance());
            return false;
        }
        boolean side = key == InputConstants.KEY_LEFT || key == InputConstants.KEY_RIGHT, price = key == InputConstants.KEY_UP || key == InputConstants.KEY_DOWN;
        if (!side && !price) return true;
        boolean fresh = pressed(true, !HELD.add(key));
        if (!FeatureGate.sackOverview() || !overSellSacks(Minecraft.getInstance())) return true;
        if (!fresh) return false;
        if (key == InputConstants.KEY_LEFT) page = Math.max(0, page - 1);
        else if (key == InputConstants.KEY_RIGHT) page = page + 1;
        else {
            cfg().mode = cfg().mode.other();
            ModConfig.INSTANCE.saveNow();
            rankedAt = 0L;
        }
        return false;
    }

    private static ModConfig.SackOverviewCategory cfg() {
        return ModConfig.INSTANCE.inventory.sacks.sackOverview;
    }

    // ------------------------------------------------------------------ pure

    /** Pure: the name of a sack (with page) as stored in the cache - without colour codes and surrounding whitespace */
    static String sackKey(String title) {
        return title == null ? "" : TextCodes.strip(title).trim();
    }

    /** Pure: the title without the page ("Fishing Sack (Page 1/2)" -> "Fishing Sack"), for the number of sacks read */
    static String sackName(String title) {
        return PAGE_SUFFIX.matcher(sackKey(title)).replaceFirst("").trim();
    }

    /** Pure: how many different sacks are in the cache (the pages of a sack count as one) */
    static int sacksRead(Map<String, List<Stored>> sacks) {
        java.util.Set<String> names = new java.util.HashSet<>();
        for (String key : sacks.keySet()) {
            if (!PV_KEY.equals(key)) names.add(sackName(key));
        }
        return names.size();
    }

    /** Pure: is this the name of the "Sell Sacks Now" button in the Bazaar? */
    static boolean isSellSacks(String hoverName) {
        return hoverName != null && TextCodes.strip(hoverName).trim().equalsIgnoreCase("Sell Sacks Now");
    }

    /** Pure: the entries from the items of a sack window (amount greater than zero) */
    static List<Entry> entriesOf(List<SackValue.Stack> stacks) {
        List<Entry> out = new ArrayList<>(stacks.size());
        for (SackValue.Stack stack : stacks) {
            if (stack.amount() <= 0) continue;
            out.add(new Entry(stack.name(), stack.colour(), stack.amount(), stack.ids()));
        }
        return out;
    }

    /**
     * Pure: like {@link #entriesOf}, but with the empty entries (amount 0). An empty entry says that the sack no longer has this item now: an older scan of /pv that still names an
     * amount must then no longer apply (the user's report 7.12., picture: Red Gift 19.319x in the list, in the Events Sack "Stored: 0/155.2k - Empty sack!").
     */
    static List<Entry> entriesWithEmpty(List<SackValue.Stack> stacks) {
        List<Entry> out = new ArrayList<>(stacks.size());
        for (SackValue.Stack stack : stacks) {
            if (stack.amount() < 0) continue;
            out.add(new Entry(stack.name(), stack.colour(), stack.amount(), stack.ids()));
        }
        return out;
    }

    /**
     * Pure: all entries with a price, sorted by value, the largest first (for equal value by name). Entries without a price are not included. {@code price} gives the price per piece
     * for the IDs of an entry, or null/0/negative if there is none.
     */
    static List<Row> rank(List<Entry> entries, ToDoubleFunction<List<String>> price) {
        return rank(entries, price, true);
    }

    /**
     * Pure: as above; {@code useFixed} says whether the fixed value of an entry ({@link Entry#fixedValue}: Hypixel's own value from the tooltip, for instant selling) takes precedence over our own price.
     * Without fixed values both are the same. In Sell Order ({@code useFixed} false) our own price applies, and only if there is none, the fixed value.
     */
    static List<Row> rank(List<Entry> entries, ToDoubleFunction<List<String>> price, boolean useFixed) {
        return rankByAmount(entries, (ids, amount) -> price.applyAsDouble(ids), useFixed);
    }

    /** Pure: like {@link #rank(List, ToDoubleFunction, boolean)}, the price per piece may depend on the amount of the entry (instant selling through the orders) */
    static List<Row> rankByAmount(List<Entry> entries, ToDoubleBiFunction<List<String>, Long> price, boolean useFixed) {
        List<Row> rows = new ArrayList<>(entries.size());
        for (Entry entry : entries) {
            if (entry.amount() <= 0) continue;
            boolean fixed = entry.fixedValue() >= 0;
            double unit = price.applyAsDouble(entry.ids(), entry.amount());
            if (fixed && (useFixed || !(unit > 0))) {
                rows.add(new Row(entry, entry.fixedValue() / (double) entry.amount(), entry.fixedValue()));
                continue;
            }
            if (!(unit > 0)) continue;
            rows.add(new Row(entry, unit, Math.round(unit * entry.amount())));
        }
        rows.sort(Comparator.comparingLong(Row::value).reversed().thenComparing(row -> row.entry().name()));
        return rows;
    }

    /** Pure: bring the number of entries per page into the allowed range (5 to 20) */
    static int clampPageSize(int size) {
        return Math.max(MIN_PAGE_SIZE, Math.min(MAX_PAGE_SIZE, size));
    }

    /** Pure: how many pages there are for {@code n} entries (at least one), with ten per page */
    static int pageCount(int n) {
        return pageCount(n, PAGE_SIZE);
    }

    /** Pure: how many pages there are for {@code n} entries and {@code size} per page (at least one) */
    static int pageCount(int n, int size) {
        int s = clampPageSize(size);
        return Math.max(1, (Math.max(n, 0) + s - 1) / s);
    }

    /** Pure: bring the page into range: 0 to last (ten per page) */
    static int clampPage(int page, int n) {
        return clampPage(page, n, PAGE_SIZE);
    }

    static int clampPage(int page, int n, int size) {
        return Math.max(0, Math.min(page, pageCount(n, size) - 1));
    }

    /** Pure: the entries of a page (zero-based), ten per page */
    static List<Row> slice(List<Row> rows, int page) {
        return slice(rows, page, PAGE_SIZE);
    }

    /** Pure: the entries of a page (zero-based) with {@code size} entries per page (5 to 20) */
    static List<Row> slice(List<Row> rows, int page, int size) {
        int s = clampPageSize(size);
        int from = clampPage(page, rows.size(), s) * s;
        int to = Math.min(rows.size(), from + s);
        return from >= to ? List.of() : rows.subList(from, to);
    }

    /** Pure: the position of Hypixel's line "N x Other items for ... coins" (the entries come before it, the footer after it), or -1 if the tooltip does not have it */
    static int otherLineIndex(List<String> plain) {
        for (int i = 0; i < plain.size(); i++) {
            if (OTHER_LINE.matcher(TextCodes.strip(plain.get(i)).trim()).matches()) return i;
        }
        return -1;
    }

    /** Pure: the spaces at the start of a line (without colour codes) - the entries are indented just like Hypixel's */
    static String indentOf(String line) {
        if (line == null) return "";
        String plain = TextCodes.strip(line);
        int n = 0;
        while (n < plain.length() && plain.charAt(n) == ' ') n++;
        return plain.substring(0, n);
    }

    /** Pure: an amount with thousands separator */
    static String amount(long amount) {
        return String.format(Locale.ROOT, "%,d", amount);
    }

    /** Pure: the value of all entries together */
    static long total(List<Row> rows) {
        long sum = 0L;
        for (Row row : rows) sum += row.value();
        return sum;
    }

    /**
     * Pure: the lines with the entries of a page, in the format of Hypixel's own list ("2,021x Precursor Apparatus for 482,817,010 coins": amount green, name in the colour of the entry,
     * value in gold with all digits), so that they look like the continuation of that list.
     *
     * @param pageRows the entries of this page
     * @param indent   the indentation of Hypixel's lines
     */
    static List<String> rowLines(List<Row> pageRows, String indent) {
        List<String> out = new ArrayList<>(pageRows.size());
        for (Row row : pageRows) {
            String colour = row.entry().colour() == null || row.entry().colour().isBlank() ? "§f" : row.entry().colour();
            out.add(indent + "§a" + amount(row.entry().amount()) + "§7x " + colour + row.entry().name() + " §7for §6" + amount(row.value()) + " coins");
        }
        return out;
    }

    /** Pure: the name on a button in the "Sack of Sacks" menu if it is a sack (without colour codes, name ends in " Sack"), otherwise null */
    static String sackButtonName(String hoverName) {
        if (hoverName == null) return null;
        String name = TextCodes.strip(hoverName).trim();
        if (name.length() <= " Sack".length() || !name.endsWith(" Sack") || name.equalsIgnoreCase(MENU_TITLE)) return null;
        return name;
    }

    /** Pure: is this the title of the "Sack of Sacks" menu? */
    static boolean isMenuTitle(String title) {
        return title != null && TextCodes.strip(title).trim().startsWith(MENU_TITLE);
    }

    /** Pure: a sack name for comparison: without colour codes, without surrounding whitespace, lower case */
    static String normalize(String name) {
        if (name == null) return "";
        return TIER_WORDS.matcher(TextCodes.strip(name).trim().toLowerCase(Locale.ROOT)).replaceFirst("");
    }

    /** Pure: the remembered names and the ones just seen together, without duplicates (ignoring upper and lower case), in order of appearance */
    static List<String> mergeOwned(List<String> existing, List<String> seen) {
        List<String> out = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        if (existing != null) {
            for (String name : existing) {
                if (name != null && !normalize(name).isEmpty() && keys.add(normalize(name))) out.add(name);
            }
        }
        if (seen != null) {
            for (String name : seen) {
                if (name != null && !normalize(name).isEmpty() && keys.add(normalize(name))) out.add(name);
            }
        }
        return out;
    }

    /** Pure: which of the owned sacks have not been read yet; {@code readNames} are the ones read, already passed through {@link #normalize} */
    static List<String> missingSacks(Collection<String> owned, Collection<String> readNames) {
        List<String> out = new ArrayList<>();
        if (owned == null) return out;
        for (String name : owned) {
            if (name != null && !readNames.contains(normalize(name))) out.add(name);
        }
        return out;
    }

    /** Pure: the lines for the missing sacks: heading with the number, the first names in red, the rest as a number; none missing: one green line */
    static List<String> missingLines(List<String> missing) {
        List<String> out = new ArrayList<>();
        if (missing == null || missing.isEmpty()) {
            out.add("§aAll sacks opened");
            return out;
        }
        out.add("§cNot opened yet (" + missing.size() + "):");
        int shown = Math.min(missing.size(), MISSING_LINES);
        for (int i = 0; i < shown; i++) out.add("§c- " + missing.get(i));
        if (missing.size() > shown) out.add("§c… and " + (missing.size() - shown) + " more");
        return out;
    }

    /** The hint about the full scan when SkyBlockPv is present */
    static final String PV_HINT = "§8Open /pv for a full scan";

    /** Pure: how old a scan is, in words: "just now", "3 min ago", "2 h ago" */
    static String ageText(long millis) {
        if (millis < 60_000L) return "just now";
        if (millis < 3_600_000L) return (millis / 60_000L) + " min ago";
        return (millis / 3_600_000L) + " h ago";
    }

    /**
     * Pure: the lines after Hypixel's "Other items" line: a blank line, the page and the keys, the state of the data (scan of /pv, or which sacks are missing), "Total: Insta Sell" and
     * "Total: Sell Order" and the source. Without data (no sack read, no scan) there is only a hint on how to fill the list.
     *
     * @param page          the page (zero-based)
     * @param total         how many entries the list has (all, including Hypixel's ten)
     * @param sellOrder     whether the entries are currently computed in Sell Order
     * @param sacksRead     how many sacks have been read
     * @param insta         the value of all entries when instant selling
     * @param order         the value of all entries via sell order
     * @param missing       the sacks that the menu shows and that have not been read yet
     * @param sacksOwned    how many sacks the menu has shown; 0 if the menu has never been read
     * @param scanAgeMillis how old the scan of /pv is; negative if there is none
     * @param pvMod         whether SkyBlockPv is loaded (then the hint about {@code /pv} is shown)
     */
    static List<String> footerLines(int page, int total, boolean sellOrder, int sacksRead, long insta, long order, List<String> missing, int sacksOwned, long scanAgeMillis, boolean pvMod) {
        return footerLines(page, total, sellOrder, sacksRead, insta, order, missing, sacksOwned, scanAgeMillis, pvMod, PAGE_SIZE);
    }

    /** As above, with the number of entries per page (for "page 3/58" with five per page) */
    static List<String> footerLines(int page, int total, boolean sellOrder, int sacksRead, long insta, long order, List<String> missing, int sacksOwned, long scanAgeMillis, boolean pvMod,
                                    int pageSize) {
        List<String> out = new ArrayList<>(12);
        out.add(" ");
        boolean scan = scanAgeMillis >= 0;
        if (sacksRead <= 0 && !scan) {
            out.add("§8Open your sacks once, then every item is listed here");
            if (sacksOwned > 0) out.addAll(missingLines(missing));
            if (pvMod) out.add(PV_HINT);
            return out;
        }
        if (total > 0) {
            out.add("§8← → page §e" + (page + 1) + "§8/§e" + pageCount(total, pageSize) + " §8(" + total + " items)");
            out.add("§8↑ ↓ price: " + (sellOrder ? "§7Insta Sell §8/ §aSell Order" : "§aInsta Sell §8/ §7Sell Order"));
        }
        if (scan) {
            out.add("§aFull scan from /pv (" + ageText(scanAgeMillis) + ")");
        } else {
            if (sacksOwned > 0) out.addAll(missingLines(missing));
            else out.add("§8Open /sacks once to see which sacks are missing");
            if (pvMod) out.add(PV_HINT);
        }
        out.add("§7Total: Insta Sell §6" + amount(insta) + " coins");
        out.add("§7Total: Sell Order §6" + amount(order) + " coins");
        if (scan) {
            out.add("§8Sacks you open later replace the scan's items");
        } else {
            int of = Math.max(sacksOwned, sacksRead);
            out.add("§8From " + sacksRead + (sacksOwned > 0 ? " of " + of : "") + " sack" + ((sacksOwned > 0 ? of : sacksRead) == 1 ? "" : "s") + " you opened");
        }
        return out;
    }

    // ------------------------------------------------------------------ pure: Hypixel's entries and merging

    /** An entry the way Hypixel names it in the tooltip: amount, name (with the symbol before it, if there is one), value */
    record Parsed(long amount, String name, long value) {
    }

    /** Pure: the line "20,040x Fine Aquamarine Gemstone for 751,504,319 coins" as an entry; null for everything else, including the "Other items" line */
    static Parsed parseItemLine(String plain) {
        if (plain == null) return null;
        Matcher m = ITEM_LINE.matcher(TextCodes.strip(plain).trim());
        if (!m.matches()) return null;
        String name = m.group(2).trim();
        if (name.equalsIgnoreCase("Other items")) return null;
        try {
            long amount = Long.parseLong(m.group(1).replace(",", ""));
            long value = Long.parseLong(m.group(3).replace(",", ""));
            return amount > 0 ? new Parsed(amount, name, value) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Pure: where Hypixel's entries begin: the lines immediately before "Other items" that are an entry (as far back as there are any); if there are none, it is {@code otherAt} itself */
    static int firstItemLine(List<String> plain, int otherAt) {
        int first = otherAt;
        while (first > 0 && parseItemLine(plain.get(first - 1)) != null) first--;
        return first;
    }

    /** The sixteen colours of the game in the order of their codes 0 to f (RGB); in 26.3 ChatFormatting no longer has getters for them */
    private static final int[] LEGACY_RGB = {
        0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
        0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF,
    };

    /** Pure: the colour code for a colour (RGB) if it is one of the game's sixteen; otherwise white */
    static String legacyCodeOfRgb(int rgb) {
        for (int i = 0; i < LEGACY_RGB.length; i++) {
            if (LEGACY_RGB[i] == (rgb & 0xFFFFFF)) return "§" + "0123456789abcdef".charAt(i);
        }
        return "§f";
    }

    /** The colour of the name in a line from Hypixel: the colour of the segment containing its last character (a symbol in another colour may come before it); white if it has none */
    static String nameColourOf(Component line, String name) {
        StringBuilder text = new StringBuilder();
        List<Object[]> parts = new ArrayList<>();
        line.visit((style, content) -> {
            parts.add(new Object[] {text.length(), style});
            text.append(content);
            return Optional.empty();
        }, Style.EMPTY);
        int at = text.indexOf(name);
        if (at < 0 || name.isEmpty()) return "§f";
        int last = at + name.length() - 1;
        Style found = Style.EMPTY;
        for (Object[] part : parts) {
            if ((Integer) part[0] <= last) found = (Style) part[1];
        }
        TextColor colour = found.getColor();
        return colour == null ? "§f" : legacyCodeOfRgb(colour.getValue());
    }

    /** Pure: the name without colour codes and without the symbols before it ("⛁ Fine Ruby Gemstone" -> "Fine Ruby Gemstone") */
    static String plainName(String name) {
        return name == null ? "" : TextCodes.strip(name).replaceAll("^[^A-Za-z0-9]+", "").trim();
    }

    /** The IDs under which the price of an entry with this name is looked up: for a gemstone the Fine ID, otherwise whatever the name yields */
    static List<String> idsOfName(String name) {
        String plain = plainName(name);
        String gem = ItemValue.fineGemId(null, plain);
        return gem != null ? List.of(gem) : com.shokiteufel.shokimod.util.BazaarIds.candidates(plain);
    }

    /** Pure: Hypixel's entries from lines {@code first} to {@code otherAt} (without the "Other items" line), with colour, fixed value (instant sell) and the IDs that {@code idsOf} finds */
    static List<Entry> hypixelEntries(List<Component> lines, int first, int otherAt, java.util.function.Function<String, List<String>> idsOf) {
        List<Entry> out = new ArrayList<>();
        for (int i = first; i < otherAt && i < lines.size(); i++) {
            Parsed p = parseItemLine(lines.get(i).getString());
            if (p == null) continue;
            out.add(new Entry(p.name(), nameColourOf(lines.get(i), p.name()), p.amount(), idsOf.apply(p.name()), p.value()));
        }
        return out;
    }

    /** Pure: a name for comparing entries across all sources: without colour codes, only letters and digits, lower case ("⛁ Fine Ruby Gemstone" = "Fine Ruby Gemstone") */
    static String itemKey(String name) {
        return name == null ? "" : TextCodes.strip(name).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /** An entry with its source ({@link #WINDOW}, {@link #SCAN}, {@link #HYPIXEL}) and the time at which it was read */
    record Tagged(Entry entry, long at, int source) {
    }

    private static final class Group {
        Entry window;
        long windowAmount;
        long windowAt;
        Entry scan;
        long scanAmount;
        long scanAt;
        Entry hypixel;
    }

    private static Entry withAmount(Entry entry, long amount) {
        return new Entry(entry.name(), entry.colour(), amount, entry.ids(), entry.fixedValue());
    }

    /**
     * Pure: the entries of all sources into one list, one entry per name ({@link #itemKey}). Hypixel's own line always applies (it has just been read). Otherwise the newer state applies per name: the
     * scan of /pv if it is not older than the most recently read sack window with this item, otherwise that window.
     *
     * <p>An item has only one stock, even if several sacks show it (Hunk of Blue Ice is in the Events Sack and in the Winter Sack, Netherrack in the Mining, Lava Fishing and Nether Sack, each time
     * with the same number). Up to 2.13.14 the windows were added together: Blue Ice counted 1.926 + 1.921 = 3.847 (the user's report 8.12., sack-cache.json). Now only the most recently read window counts; for
     * the same time, the larger amount.
     *
     * <p>An empty entry (amount 0) from a sack window counts too: if it is the newest window and newer than the scan, the item is not in the list. If an item is missing from the scan
     * and all windows that know it are older than the scan, it is gone (the scan names all sacks; Red Gift 19.319x from the Winter Sack of 4.12. would otherwise have stayed forever). Empty entries
     * from other sources are skipped.
     */
    static List<Entry> mergeSources(List<Tagged> all) {
        Map<String, Group> groups = new LinkedHashMap<>();
        long scanTime = 0L;
        for (Tagged t : all) {
            Entry entry = t.entry();
            if (entry == null || entry.amount() < 0 || (entry.amount() == 0 && t.source() != WINDOW)) continue;
            String key = itemKey(entry.name());
            if (key.isEmpty()) continue;
            Group g = groups.computeIfAbsent(key, k -> new Group());
            switch (t.source()) {
                case HYPIXEL -> {
                    if (g.hypixel == null) g.hypixel = entry;
                }
                case SCAN -> {
                    if (g.scan == null) g.scan = entry;
                    g.scanAmount += entry.amount();
                    g.scanAt = Math.max(g.scanAt, t.at());
                    scanTime = Math.max(scanTime, t.at());
                }
                default -> {
                    // One item, one stock: the most recently read window applies, the other sacks with the same item are not added
                    if (g.window == null || t.at() > g.windowAt || (t.at() == g.windowAt && entry.amount() > g.windowAmount)) {
                        g.window = entry;
                        g.windowAmount = entry.amount();
                        g.windowAt = t.at();
                    }
                }
            }
        }
        List<Entry> out = new ArrayList<>(groups.size());
        for (Group g : groups.values()) {
            Entry pick;
            if (g.hypixel != null) pick = g.hypixel;
            else if (g.scan != null && (g.window == null || g.scanAt >= g.windowAt)) pick = withAmount(g.scan, g.scanAmount);
            else if (g.scan == null && g.windowAt < scanTime) continue;
            else pick = withAmount(g.window, g.windowAmount);
            if (pick.amount() > 0) out.add(pick);
        }
        return out;
    }

    /** Pure: the cache as text and back (Gson); a broken text gives an empty cache */
    static String toJson(Store data) {
        return GSON.toJson(data);
    }

    static Store fromJson(String text) {
        try {
            Store data = text == null || text.isBlank() ? null : GSON.fromJson(text, Store.class);
            if (data == null || data.profiles == null) return new Store();
            if (data.owned == null) data.owned = new LinkedHashMap<>();
            if (data.scanAt == null) data.scanAt = new LinkedHashMap<>();
            return data;
        } catch (JsonSyntaxException | IllegalStateException e) {
            return new Store();
        }
    }

    // ------------------------------------------------------------------ Cache

    private static Path file() {
        return ModPaths.resolve("sack-cache.json");
    }

    private static synchronized Store data() {
        if (store == null) {
            try {
                Path path = file();
                store = Files.isRegularFile(path) ? fromJson(Files.readString(path, StandardCharsets.UTF_8)) : new Store();
            } catch (IOException | RuntimeException e) {
                ShokiMod.LOGGER.warn("[SackOverview] could not read the sack cache: {}", e.toString());
                store = new Store();
            }
        }
        return store;
    }

    private static String profile() {
        String id = PetState.profileId();
        return id == null || id.isBlank() ? UNKNOWN_PROFILE : id.toLowerCase(Locale.ROOT);
    }

    private static synchronized Map<String, List<Stored>> current() {
        return data().profiles.computeIfAbsent(profile(), key -> new LinkedHashMap<>());
    }

    /** Called by Sack value when a sack window has been read: remembers the contents of this sack (this page) */
    static void update(String title, List<SackValue.Stack> stacks) {
        if (!FeatureGate.sackOverview()) return;
        String key = sackKey(title);
        if (key.isEmpty()) return;
        List<Stored> now = new ArrayList<>();
        for (Entry entry : entriesWithEmpty(stacks)) {
            Stored stored = new Stored();
            stored.name = entry.name();
            stored.colour = entry.colour();
            stored.amount = entry.amount();
            stored.ids = new ArrayList<>(entry.ids());
            stored.at = System.currentTimeMillis();
            now.add(stored);
        }
        synchronized (SackOverview.class) {
            Map<String, List<Stored>> sacks = current();
            if (sameContents(sacks.get(key), now)) {
                // The same contents, but read now: the time counts against an older scan of /pv
                for (Stored old : sacks.get(key)) old.at = System.currentTimeMillis();
                dirty = true;
                return;
            }
            sacks.put(key, now);
            dirty = true;
            rankedAt = 0L;
        }
    }

    private static boolean sameContents(List<Stored> a, List<Stored> b) {
        if (a == null || a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            Stored x = a.get(i);
            Stored y = b.get(i);
            if (x.amount != y.amount || !java.util.Objects.equals(x.name, y.name)) return false;
        }
        return true;
    }

    /** Pure: was this entry remembered as Rough or Flawed up to 2.9.18? Then it is re-read as Fine the next time the sack is opened and does not count until then */
    static boolean isLegacyGem(Stored stored) {
        return stored.ids != null && !stored.ids.isEmpty() && stored.ids.get(0) != null && LEGACY_GEM.matcher(stored.ids.get(0)).matches();
    }

    /** All remembered entries of this profile with source and time, plus Hypixel's own lines from the tooltip */
    private static synchronized List<Tagged> tagged(List<Entry> hypixel, long now) {
        List<Tagged> out = new ArrayList<>();
        for (Map.Entry<String, List<Stored>> sack : current().entrySet()) {
            int source = PV_KEY.equals(sack.getKey()) ? SCAN : WINDOW;
            for (Stored stored : sack.getValue()) {
                if (stored.name == null || stored.amount < 0 || isLegacyGem(stored)) continue;
                out.add(new Tagged(new Entry(stored.name, stored.colour == null ? "§f" : stored.colour, stored.amount, stored.ids == null ? List.of() : List.copyOf(stored.ids)), stored.at, source));
            }
        }
        for (Entry entry : hypixel) out.add(new Tagged(entry, now, HYPIXEL));
        return out;
    }

    private static Stored toStored(Entry entry, long at) {
        Stored stored = new Stored();
        stored.name = entry.name();
        stored.colour = entry.colour();
        stored.amount = entry.amount();
        stored.ids = new ArrayList<>(entry.ids());
        stored.at = at;
        return stored;
    }

    private static String lastScanLog = "";

    /**
     * Called by {@link PvSacks}: the scan from the "Sacks" window of SkyBlockPv replaces the previous scan of this profile (as a sack with the name {@link #PV_KEY}) and remembers when it was
     * seen. {@code profileKey} is the ID of the profile as the window names it; without it the current profile applies.
     */
    static void importScan(String profileKey, List<Entry> entries, long now) {
        if (!FeatureGate.sackOverview()) return;
        String key = profileKey == null || profileKey.isBlank() ? profile() : profileKey.toLowerCase(Locale.ROOT);
        List<Stored> list = new ArrayList<>(entries.size());
        for (Entry entry : entries) {
            if (entry.amount() > 0) list.add(toStored(entry, now));
        }
        synchronized (SackOverview.class) {
            data().profiles.computeIfAbsent(key, k -> new LinkedHashMap<>()).put(PV_KEY, list);
            data().scanAt.put(key, now);
            dirty = true;
            rankedAt = 0L;
        }
        String summary = list.size() + " items for profile " + key;
        if (!summary.equals(lastScanLog)) {
            lastScanLog = summary;
            ShokiMod.LOGGER.info("[SackOverview] scan from the /pv window: {}", summary);
        }
    }

    /** How old the scan of /pv for the current profile is, or -1 if there is none */
    static synchronized long scanAgeMillis(long now) {
        Long at = data().scanAt.get(profile());
        return at == null ? -1L : Math.max(0L, now - at);
    }

    private static boolean pvModLoaded() {
        try {
            return FabricLoader.getInstance().isModLoaded(PvSacks.MOD_ID) || PvFeed.installed();
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static synchronized int sacksNow() {
        return sacksRead(current());
    }

    /** The sacks of this profile that have been read, prepared for comparison (without page, without colour codes, lower case) */
    private static synchronized Set<String> readNames() {
        Set<String> names = new HashSet<>();
        for (String key : current().keySet()) {
            if (!PV_KEY.equals(key)) names.add(normalize(sackName(key)));
        }
        return names;
    }

    /** The sacks of this profile that the menu has shown (empty if it has never been read) */
    private static synchronized List<String> ownedNow() {
        List<String> owned = data().owned.get(profile());
        return owned == null ? List.of() : List.copyOf(owned);
    }

    /** The sacks that are missing: none if there is a scan of /pv (it knows all sacks) */
    private static synchronized List<String> missingNow() {
        return scanAgeMillis(System.currentTimeMillis()) >= 0 ? List.of() : missingSacks(ownedNow(), readNames());
    }

    private static void saveIfDue(long now) {
        synchronized (SackOverview.class) {
            if (!dirty || now - savedAt < SAVE_MILLIS || store == null) return;
            dirty = false;
            savedAt = now;
        }
        try {
            Path path = file();
            Files.createDirectories(path.getParent());
            Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
            Files.writeString(tmp, toJson(store), StandardCharsets.UTF_8);
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) {
            ShokiMod.LOGGER.warn("[SackOverview] could not save the sack cache: {}", e.toString());
        }
    }

    /**
     * The whole list in both price modes, recomputed every few seconds (and again when Hypixel's lines change): instant sell with Hypixel's own values for its lines,
     * Sell Order with our own prices (Hypixel's value only where there is none). Plus the sums of both modes.
     */
    private static void refresh(long now, List<Entry> hypixel, int key) {
        String profile = profile();
        if (now - rankedAt < RANK_MILLIS && key == rankedKey && profile.equals(rankedProfile)) return;
        List<Entry> entries = mergeSources(tagged(hypixel, now));
        listInsta = rankByAmount(entries, ShopPrices.forSacks(false)::valueOfStack, true);
        listOrder = rankByAmount(entries, ShopPrices.forSacks(true)::valueOfStack, false);
        totalInsta = total(listInsta);
        totalOrder = total(listOrder);
        rankedAt = now;
        rankedKey = key;
        rankedProfile = profile;
    }

    // ------------------------------------------------------------------ Tooltip and keys

    private static void onTooltip(String hoverName, List<Component> lines) {
        if (lines == null || !FeatureGate.sackOverview() || !GameState.Server.isSkyblock() || !isSellSacks(hoverName)) return;
        List<String> plain = new ArrayList<>(lines.size());
        for (Component line : lines) plain.add(line.getString());
        int other = otherLineIndex(plain);
        if (other < 0) return;
        // Hypixel's own entries at the top of the tooltip belong to the list like all others: read, merged with those from the sacks, removed from the tooltip
        int first = firstItemLine(plain, other);
        List<Entry> hypixel = hypixelEntries(lines, first, other, SackOverview::idsOfName);
        long now = System.currentTimeMillis();
        refresh(now, hypixel, plain.subList(first, other).hashCode());
        boolean sellOrder = cfg().mode == ModConfig.SackValueMode.SELL_ORDER;
        List<Row> list = sellOrder ? listOrder : listInsta;
        int size = clampPageSize(cfg().pageSize);
        page = clampPage(page, list.size(), size);
        List<String> rows = rowLines(slice(list, page, size), indentOf(plain.get(other)));
        List<String> owned = ownedNow();
        List<String> foot = footerLines(page, list.size(), sellOrder, sacksNow(), totalInsta, totalOrder, missingNow(), owned.size(), scanAgeMillis(now), pvModLoaded(), size);
        if (cfg().hasRefreshKey() && pvModLoaded()) foot.add("§8[§e" + ShortcutHandler.keyName(cfg().refreshKey) + "§8] read the sacks again from /pv");
        lines.subList(first, other).clear();
        // Hypixel's "Other items" line is now at position first: the footer after it, then the entries before it
        lines.addAll(Math.min(first + 1, lines.size()), components(foot));
        lines.addAll(Math.min(first, lines.size()), components(rows));
    }

    private static List<Component> components(List<String> texts) {
        List<Component> out = new ArrayList<>(texts.size());
        for (String text : texts) out.add(Component.literal(text));
        return out;
    }

    /**
     * In the "Sack of Sacks" menu: read the sack buttons (which sacks exist), remember them per profile and highlight in red those that have never been read as a window. Every five
     * ticks; outside the menu the markings are cleared. A menu without a single sack button (not filled yet) changes nothing.
     */
    private static void readMenu(Minecraft client) {
        if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen) || !isMenuTitle(screen.getTitle().getString())) {
            if (!redSlots.isEmpty()) redSlots = Set.of();
            menuTicks = 0;
            return;
        }
        if (menuTicks > 0) {
            menuTicks--;
            return;
        }
        menuTicks = MENU_TICKS;
        Map<Integer, String> buttons = new LinkedHashMap<>();
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container instanceof Inventory || slot.getItem().isEmpty()) continue;
            String name = sackButtonName(slot.getItem().getHoverName().getString());
            if (name != null) buttons.put(slot.index, name);
        }
        if (buttons.isEmpty()) return;
        List<String> missing;
        synchronized (SackOverview.class) {
            List<String> before = data().owned.get(profile());
            List<String> merged = mergeOwned(before, new ArrayList<>(buttons.values()));
            if (!merged.equals(before)) {
                data().owned.put(profile(), merged);
                dirty = true;
            }
            missing = scanAgeMillis(System.currentTimeMillis()) >= 0 ? List.of() : missingSacks(merged, readNames());
        }
        Set<String> missingKeys = new HashSet<>();
        for (String name : missing) missingKeys.add(normalize(name));
        Set<Integer> red = new HashSet<>();
        if (cfg().markMissing) {
            for (Map.Entry<Integer, String> button : buttons.entrySet()) {
                if (missingKeys.contains(normalize(button.getValue()))) red.add(button.getKey());
            }
        }
        redSlots = red;
        // Into the log once per change: what the menu shows and what is missing from it. If something is wrong here (everything "missing"), the names of the buttons do not match the titles of the windows
        String summary = buttons.size() + " sacks in the menu, " + missing.size() + " not opened: " + missing;
        if (!summary.equals(lastMenuLog)) {
            lastMenuLog = summary;
            ShokiMod.LOGGER.info("[SackOverview] {} (read: {})", summary, readNames());
        }
    }

    /**
     * Called from the injection in {@code extractSlot}, just before the item in the slot is drawn ({@code SlotBackgroundMixin}): the button of a sack that exists and has never been
     * opened gets a red field behind it. Without a marking the call costs one comparison per slot. Only slots of the menu, not those of your own inventory.
     */
    public static void onSlot(GuiGraphicsExtractor graphics, Slot slot) {
        Set<Integer> red = redSlots;
        if (red.isEmpty() || slot.container instanceof Inventory || !red.contains(slot.index)) return;
        graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, MISSING_FILL);
    }

    /** Is the pointer on the "Sell Sacks Now" button? */
    private static boolean overSellSacks(Minecraft client) {
        if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) return false;
        Slot slot = ((AbstractContainerScreenAccessor) screen).shokimod$hoveredSlot();
        return slot != null && !slot.getItem().isEmpty() && isSellSacks(slot.getItem().getHoverName().getString());
    }

    /** Pure: has someone only just pressed the key? Only the change from up to down counts, not holding it */
    static boolean pressed(boolean down, boolean wasDown) {
        return down && !wasDown;
    }

    private static void tick(Minecraft client) {
        if (!HELD.isEmpty()) HELD.removeIf(key -> !ShortcutHandler.isDown(key));
        if (!FeatureGate.sackOverview() || client.player == null) {
            if (!redSlots.isEmpty()) redSlots = Set.of();
            return;
        }
        saveIfDue(System.currentTimeMillis());
        readMenu(client);
        PvSacks.tick(client);
    }

    /** Only for checks: forget everything remembered */
    static synchronized void resetForTest() {
        store = null;
        dirty = false;
        page = 0;
        listInsta = List.of();
        listOrder = List.of();
        rankedAt = 0L;
    }

    static Set<Integer> redSlotsForTest() {
        return redSlots;
    }

    static int pageForTest() {
        return page;
    }
}
