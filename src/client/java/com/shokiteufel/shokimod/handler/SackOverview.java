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
 * Sack overview (Inventory > Sack overview, seit 2.9.15): Im Tooltip von "Sell Sacks Now" im Basar stehen unter Hypixels zehn besten Posten alle weiteren ("Other items"), je zehn
 * auf einer Seite, mit Pfeiltasten zu blättern und zwischen Insta Sell und Sell Order umzustellen.
 *
 * <p>Wunsch des Users (4.12., Bild des Tooltips: zehn Zeilen und "5,499,365x Other items for 5,178,250,806 coins"): "alle Items von Other anzeigen, so dass man 10 pro Seite hat und mit
 * Pfeiltasten auf Seite 2 geht, um die nächsten Items im Wert anzuzeigen, und auch von Insta Sell auf Sell Order stellen". Hypixels Tooltip nennt für "Other items" nur die Summe; die
 * Einzelposten gibt es nirgends außer in den Fenstern der Säcke selbst.
 *
 * <p><b>Woher die Posten kommen:</b> aus den Säcken, die du geöffnet hast. Sack value liest jedes Sack-Fenster ({@link SackValue}); mit dieser Funktion merkt sich die Mod den Inhalt
 * je Sack (und je Seite eines Sacks) in {@code config/shokimod/sack-cache.json}, je Profil. Skysoft macht es genauso ({@code SkyBlockSackContents}: gelesen werden die Fenster, deren Titel
 * auf "Sack" endet, außer "Sack of Sacks"); in "Used Software" von Skysoft steht nichts, was Sack-Inhalte liefert (nur Daten-Repositories und Bibliotheken). Die Liste ist also so
 * vollständig wie die Säcke, die du geöffnet hast, und so aktuell wie das letzte Öffnen; der Tooltip sagt, wie viele Säcke gelesen sind.
 *
 * <p><b>Was die Liste zeigt:</b> alle Posten mit Preis, nach Wert sortiert (die Preise wie bei Sack value: {@link ShopPrices}, Edelsteine aus dem Fine-Preis). Die ersten zehn sind die, die
 * Hypixel selbst oben nennt; ab dem elften läuft die Liste in Hypixels Format weiter ("N x Name for W coins", gleiche Einrückung), direkt vor Hypixels Zeile "Other items" - so wie
 * der User es wollte: "so als würde die erste Liste einfach weitergeführt". Darunter stehen die Seite, die Tasten, "Total: Insta Sell" und "Total: Sell Order" (alle gemerkten
 * Säcke zusammen, in beiden Preisarten) und wie viele Säcke gelesen sind.
 *
 * <p><b>Welche Säcke fehlen (seit 2.9.17, Frage des Users: "welche Sack-Inventare fehlen? vielleicht rot markiert?"):</b> Im Menü "Sack of Sacks" ({@code /sacks}) liegt ein Knopf je Sack,
 * den es für dich gibt (Name endet auf " Sack"; so erkennen es auch SkyHanni, {@code ItemUtils.isSack}, und Skysoft, {@code SACK_OF_SACKS_MENU}). Die Mod merkt sich die Namen je Profil;
 * was dort steht, aber noch nie als Fenster gelesen wurde, fehlt: Es wird im Menü rot hinterlegt ({@link #onSlot}) und im Tooltip mit Namen genannt. Ob das stimmt, hängt daran, dass der Name
 * des Knopfes dem Titel des Sack-Fensters entspricht. Gäbe es dazu nichts Besseres, müsste man jeden Sack öffnen. Seit 2.9.20 gibt es den Weg über die Mod SkyBlockPv: Im Fenster "Sacks"
 * von {@code /pv} stehen alle Säcke auf einmal, und {@link PvSacks} liest sie von dort (Reflexion, ohne Verweis auf die Mod). Der Scan zählt als ein Sack mit dem Namen {@link #PV_KEY};
 * je Gegenstand gilt der neuere Stand, der Scan oder ein danach geöffneter Sack ({@link #mergeSources}).
 *
 * <p><b>Eine Liste (seit 2.9.20, Wunsch des Users: "die Base-Top-Items sollen genau so zur Liste gehören wie die unteren"):</b> Hypixels eigene zehn Posten im Tooltip werden gelesen
 * ({@link #parseItemLine}), mit den Posten aus den Säcken zusammengeführt und aus dem Tooltip genommen; die ganze Liste steht, nach Wert sortiert, in Seiten zu zehn Zeilen im Format von
 * Hypixels Liste. Auf Seite 1 stehen also (fast) dieselben zehn wie vorher, und die Pfeiltasten blättern durch alle. Die Rangfolge ist die der Mod - sie kann von Hypixels um eine Stelle abweichen. Eigene Funktion, keine der
 * 26.3-Umstellung ({@link FeatureGate#sackOverview()}), von Haus aus aus.
 */
public final class SackOverview {

    /** So viele Posten stehen von Haus aus auf einer Seite (einstellbar von {@link #MIN_PAGE_SIZE} bis {@link #MAX_PAGE_SIZE}) */
    static final int PAGE_SIZE = 10;
    static final int MIN_PAGE_SIZE = 5;
    static final int MAX_PAGE_SIZE = 20;
    /** So lange gilt eine gerechnete Rangfolge, bevor sie neu gerechnet wird (die Preise ändern sich nicht im Sekundentakt) */
    private static final long RANK_MILLIS = 3_000L;
    /** So selten wird der Cache höchstens geschrieben */
    private static final long SAVE_MILLIS = 5_000L;
    private static final String UNKNOWN_PROFILE = "unknown";
    /** Der Name, unter dem der Scan von /pv im Cache steht (wie ein Sack); kein echter Fenstertitel */
    static final String PV_KEY = "PV scan";
    /** Quellen eines Postens: ein Sack-Fenster, der Scan von /pv, Hypixels eigene Zeile im Tooltip */
    static final int WINDOW = 0;
    static final int SCAN = 1;
    static final int HYPIXEL = 2;
    /** Stufenwörter vor dem Namen eines Sacks, die der Titel seines Fensters nicht trägt ("Large Mining Sack" öffnet "Mining Sack") */
    private static final Pattern TIER_WORDS = Pattern.compile("^(?:(?:small|medium|large) )+");
    /** Eine Zeile mit einem Posten in Hypixels Tooltip: "20,040x Fine Aquamarine Gemstone for 751,504,319 coins" */
    private static final Pattern ITEM_LINE = Pattern.compile("^([\\d,]+)x (.+) for ([\\d,]+) coins$");
    /** Edelsteine, die früher in Rough oder Flawed gemerkt wurden (bis 2.9.18): Sie werden beim nächsten Öffnen des Sacks in Fine neu gelesen und zählen bis dahin nicht */
    private static final Pattern LEGACY_GEM = Pattern.compile("^(ROUGH|FLAWED)_[A-Z]+_GEM$");
    /** Das Menü, aus dem man einen Sack wählt (SkyHanni prüft mit startsWith, Skysoft nimmt den Titel ganz) */
    private static final String MENU_TITLE = "Sack of Sacks";
    /** So oft (in Ticks) wird das Menü neu gelesen */
    private static final int MENU_TICKS = 5;
    /** So viele fehlende Säcke nennt der Tooltip mit Namen, der Rest steht als Zahl */
    static final int MISSING_LINES = 6;
    /** Rot, deckend, das Feld gleichmäßig gefüllt - wie die Markierungen der anderen Hilfen */
    private static final int MISSING_FILL = 0xFFFF5555;
    /** "(Page 1/2)" oder "(1/2)" am Ende eines Titels */
    private static final Pattern PAGE_SUFFIX = Pattern.compile("\\s*\\((?:Page\\s*)?\\d+/\\d+\\)\\s*$", Pattern.CASE_INSENSITIVE);
    /** Die Zeile in Hypixels Tooltip: "5,499,365x Other items for 5,178,250,806 coins" */
    private static final Pattern OTHER_LINE = Pattern.compile("^[\\d,]+x Other items for [\\d,]+ coins$");

    /** Ein Posten in einem Sack: Name, Farbcode des Namens, Menge und die Kennungen, unter denen sein Preis gesucht wird */
    public record Entry(String name, String colour, long amount, List<String> ids, long fixedValue) {
        /** Ein Posten ohne festen Wert (aus einem Sack gelesen) */
        public Entry(String name, String colour, long amount, List<String> ids) {
            this(name, colour, amount, ids, -1L);
        }
    }

    /** Ein Posten mit Preis: der Wert des ganzen Postens */
    public record Row(Entry entry, double unit, long value) {
    }

    /** Die Datei: je Profil je Sack (je Seite) die Posten */
    static final class Store {
        Map<String, Map<String, List<Stored>>> profiles = new LinkedHashMap<>();
        /** Je Profil die Namen der Säcke, die das Menü "Sack of Sacks" gezeigt hat */
        Map<String, List<String>> owned = new LinkedHashMap<>();
        /** Je Profil, wann der Scan von /pv zuletzt gesehen wurde (Millisekunden) */
        Map<String, Long> scanAt = new LinkedHashMap<>();
    }

    static final class Stored {
        String name;
        String colour;
        long amount;
        List<String> ids;
        /** Wann der Posten gelesen wurde (Millisekunden); 0 bei Dateien vor 2.9.20 */
        long at;
    }

    private static final Gson GSON = new Gson();
    private static Store store = null;
    private static boolean dirty = false;
    private static long savedAt = 0L;

    private static int page = 0;
    /** Die ganze Liste in beiden Preisarten und die Summen; alle paar Sekunden neu gerechnet */
    private static List<Row> listInsta = List.of();
    private static List<Row> listOrder = List.of();
    private static long totalInsta = 0L;
    private static long totalOrder = 0L;
    private static long rankedAt = 0L;
    private static int rankedKey = 0;
    private static String rankedProfile = "";

    /** Die Plätze im Menü "Sack of Sacks", deren Sack noch nicht geöffnet wurde (rot) */
    private static volatile Set<Integer> redSlots = Set.of();
    private static int menuTicks = 0;
    private static String lastMenuLog = "";

    private static boolean leftWasDown = false;
    private static boolean rightWasDown = false;
    private static boolean upWasDown = false;
    private static boolean downWasDown = false;

    private SackOverview() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(SackOverview::tick);
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> onTooltip(stack.getHoverName().getString(), lines));
    }

    private static ModConfig.SackOverviewCategory cfg() {
        return ModConfig.INSTANCE.inventory.sacks.sackOverview;
    }

    // ------------------------------------------------------------------ rein

    /** Rein: Der Name eines Sacks (mit Seite), wie er im Cache steht - ohne Farbcodes und Leerraum am Rand */
    static String sackKey(String title) {
        return title == null ? "" : TextCodes.strip(title).trim();
    }

    /** Rein: Der Titel ohne die Seite ("Fishing Sack (Page 1/2)" -> "Fishing Sack"), für die Zahl der gelesenen Säcke */
    static String sackName(String title) {
        return PAGE_SUFFIX.matcher(sackKey(title)).replaceFirst("").trim();
    }

    /** Rein: Wie viele verschiedene Säcke im Cache stehen (die Seiten eines Sacks zählen als einer) */
    static int sacksRead(Map<String, List<Stored>> sacks) {
        java.util.Set<String> names = new java.util.HashSet<>();
        for (String key : sacks.keySet()) {
            if (!PV_KEY.equals(key)) names.add(sackName(key));
        }
        return names.size();
    }

    /** Rein: Ist das der Name des Knopfes "Sell Sacks Now" im Basar? */
    static boolean isSellSacks(String hoverName) {
        return hoverName != null && TextCodes.strip(hoverName).trim().equalsIgnoreCase("Sell Sacks Now");
    }

    /** Rein: Die Posten aus den Stücken eines Sack-Fensters (Menge größer null) */
    static List<Entry> entriesOf(List<SackValue.Stack> stacks) {
        List<Entry> out = new ArrayList<>(stacks.size());
        for (SackValue.Stack stack : stacks) {
            if (stack.amount() <= 0) continue;
            out.add(new Entry(stack.name(), stack.colour(), stack.amount(), stack.ids()));
        }
        return out;
    }

    /**
     * Rein: Wie {@link #entriesOf}, aber mit den leeren Posten (Menge 0). Ein leerer Posten sagt, dass der Sack diesen Gegenstand jetzt nicht mehr hat: ein älterer Scan von /pv, der noch eine
     * Menge nennt, darf dann nicht mehr gelten (Meldung des Users 7.12., Bild: Red Gift 19.319x in der Liste, im Events Sack "Stored: 0/155.2k - Empty sack!").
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
     * Rein: Alle Posten mit Preis, nach Wert sortiert, der größte zuerst (bei gleichem Wert nach dem Namen). Posten ohne Preis stehen nicht darin. {@code price} nennt den Preis je Stück
     * zu den Kennungen eines Postens, oder null/0/negativ, wenn es keinen gibt.
     */
    static List<Row> rank(List<Entry> entries, ToDoubleFunction<List<String>> price) {
        return rank(entries, price, true);
    }

    /**
     * Rein: Wie oben; {@code useFixed} sagt, ob der feste Wert eines Postens ({@link Entry#fixedValue}: Hypixels eigener Wert aus dem Tooltip, im Sofortverkauf) vor dem eigenen Preis gilt.
     * Ohne feste Werte sind beide gleich. In Sell Order ({@code useFixed} falsch) gilt der eigene Preis, und nur wenn es keinen gibt, der feste Wert.
     */
    static List<Row> rank(List<Entry> entries, ToDoubleFunction<List<String>> price, boolean useFixed) {
        return rankByAmount(entries, (ids, amount) -> price.applyAsDouble(ids), useFixed);
    }

    /** Rein: Wie {@link #rank(List, ToDoubleFunction, boolean)}, der Preis je Stück darf von der Menge des Postens abhängen (Sofortverkauf durch die Aufträge) */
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

    /** Rein: Die Zahl der Posten je Seite in den erlaubten Bereich bringen (5 bis 20) */
    static int clampPageSize(int size) {
        return Math.max(MIN_PAGE_SIZE, Math.min(MAX_PAGE_SIZE, size));
    }

    /** Rein: Wie viele Seiten es bei {@code n} Posten gibt (mindestens eine), mit zehn je Seite */
    static int pageCount(int n) {
        return pageCount(n, PAGE_SIZE);
    }

    /** Rein: Wie viele Seiten es bei {@code n} Posten und {@code size} je Seite gibt (mindestens eine) */
    static int pageCount(int n, int size) {
        int s = clampPageSize(size);
        return Math.max(1, (Math.max(n, 0) + s - 1) / s);
    }

    /** Rein: Die Seite in den Bereich bringen: 0 bis letzte (zehn je Seite) */
    static int clampPage(int page, int n) {
        return clampPage(page, n, PAGE_SIZE);
    }

    static int clampPage(int page, int n, int size) {
        return Math.max(0, Math.min(page, pageCount(n, size) - 1));
    }

    /** Rein: Die Posten einer Seite (null-basiert), zehn je Seite */
    static List<Row> slice(List<Row> rows, int page) {
        return slice(rows, page, PAGE_SIZE);
    }

    /** Rein: Die Posten einer Seite (null-basiert) mit {@code size} Posten je Seite (5 bis 20) */
    static List<Row> slice(List<Row> rows, int page, int size) {
        int s = clampPageSize(size);
        int from = clampPage(page, rows.size(), s) * s;
        int to = Math.min(rows.size(), from + s);
        return from >= to ? List.of() : rows.subList(from, to);
    }

    /** Rein: Der Platz von Hypixels Zeile "N x Other items for ... coins" (davor kommen die Posten, dahinter der Fuß), oder -1, wenn der Tooltip sie nicht hat */
    static int otherLineIndex(List<String> plain) {
        for (int i = 0; i < plain.size(); i++) {
            if (OTHER_LINE.matcher(TextCodes.strip(plain.get(i)).trim()).matches()) return i;
        }
        return -1;
    }

    /** Rein: Die Leerzeichen am Anfang einer Zeile (ohne Farbcodes) - die Posten stehen genauso eingerückt wie Hypixels */
    static String indentOf(String line) {
        if (line == null) return "";
        String plain = TextCodes.strip(line);
        int n = 0;
        while (n < plain.length() && plain.charAt(n) == ' ') n++;
        return plain.substring(0, n);
    }

    /** Rein: Eine Menge mit Tausenderkomma */
    static String amount(long amount) {
        return String.format(Locale.ROOT, "%,d", amount);
    }

    /** Rein: Der Wert aller Posten zusammen */
    static long total(List<Row> rows) {
        long sum = 0L;
        for (Row row : rows) sum += row.value();
        return sum;
    }

    /**
     * Rein: Die Zeilen mit den Posten einer Seite, im Format von Hypixels eigener Liste ("2,021x Precursor Apparatus for 482,817,010 coins": Menge grün, Name in der Farbe des Postens,
     * Wert in Gold mit allen Stellen), damit sie aussehen wie die Fortsetzung dieser Liste.
     *
     * @param pageRows die Posten dieser Seite
     * @param indent   die Einrückung von Hypixels Zeilen
     */
    static List<String> rowLines(List<Row> pageRows, String indent) {
        List<String> out = new ArrayList<>(pageRows.size());
        for (Row row : pageRows) {
            String colour = row.entry().colour() == null || row.entry().colour().isBlank() ? "§f" : row.entry().colour();
            out.add(indent + "§a" + amount(row.entry().amount()) + "§7x " + colour + row.entry().name() + " §7for §6" + amount(row.value()) + " coins");
        }
        return out;
    }

    /** Rein: Der Name auf einem Knopf im Menü "Sack of Sacks", wenn es ein Sack ist (ohne Farbcodes, Name endet auf " Sack"), sonst null */
    static String sackButtonName(String hoverName) {
        if (hoverName == null) return null;
        String name = TextCodes.strip(hoverName).trim();
        if (name.length() <= " Sack".length() || !name.endsWith(" Sack") || name.equalsIgnoreCase(MENU_TITLE)) return null;
        return name;
    }

    /** Rein: Ist das der Titel des Menüs "Sack of Sacks"? */
    static boolean isMenuTitle(String title) {
        return title != null && TextCodes.strip(title).trim().startsWith(MENU_TITLE);
    }

    /** Rein: Ein Sackname zum Vergleichen: ohne Farbcodes, ohne Leerraum am Rand, kleingeschrieben */
    static String normalize(String name) {
        if (name == null) return "";
        return TIER_WORDS.matcher(TextCodes.strip(name).trim().toLowerCase(Locale.ROOT)).replaceFirst("");
    }

    /** Rein: Die gemerkten Namen und die eben gesehenen zusammen, ohne Doppelte (ohne Rucksicht auf Groß und Klein), in der Reihenfolge des Erscheinens */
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

    /** Rein: Welche Säcke des Besitzes noch nicht gelesen sind; {@code readNames} sind die gelesenen, schon mit {@link #normalize} gebracht */
    static List<String> missingSacks(Collection<String> owned, Collection<String> readNames) {
        List<String> out = new ArrayList<>();
        if (owned == null) return out;
        for (String name : owned) {
            if (name != null && !readNames.contains(normalize(name))) out.add(name);
        }
        return out;
    }

    /** Rein: Die Zeilen zu den fehlenden Säcken: Überschrift mit der Zahl, die ersten Namen in Rot, der Rest als Zahl; keine fehlenden: eine grüne Zeile */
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

    /** Der Hinweis auf den Voll-Scan, wenn SkyBlockPv da ist */
    static final String PV_HINT = "§8/pv > Sacks for a full scan";

    /** Rein: Wie alt ein Scan ist, in Worten: "just now", "3 min ago", "2 h ago" */
    static String ageText(long millis) {
        if (millis < 60_000L) return "just now";
        if (millis < 3_600_000L) return (millis / 60_000L) + " min ago";
        return (millis / 3_600_000L) + " h ago";
    }

    /**
     * Rein: Die Zeilen hinter Hypixels Zeile "Other items": eine Leerzeile, die Seite und die Tasten, der Stand der Daten (Scan von /pv, oder welche Säcke fehlen), "Total: Insta Sell" und
     * "Total: Sell Order" und die Herkunft. Ohne Daten (kein Sack gelesen, kein Scan) steht nur ein Hinweis, wie man die Liste füllt.
     *
     * @param page          die Seite (null-basiert)
     * @param total         wie viele Posten die Liste hat (alle, auch Hypixels zehn)
     * @param sellOrder     ob die Posten gerade in Sell Order gerechnet sind
     * @param sacksRead     wie viele Säcke gelesen sind
     * @param insta         der Wert aller Posten im Sofortverkauf
     * @param order         der Wert aller Posten per Verkaufsorder
     * @param missing       die Säcke, die das Menü zeigt und die noch nicht gelesen sind
     * @param sacksOwned    wie viele Säcke das Menü gezeigt hat; 0, wenn das Menü noch nie gelesen wurde
     * @param scanAgeMillis wie alt der Scan von /pv ist; negativ, wenn es keinen gibt
     * @param pvMod         ob SkyBlockPv geladen ist (dann steht der Hinweis auf {@code /pv})
     */
    static List<String> footerLines(int page, int total, boolean sellOrder, int sacksRead, long insta, long order, List<String> missing, int sacksOwned, long scanAgeMillis, boolean pvMod) {
        return footerLines(page, total, sellOrder, sacksRead, insta, order, missing, sacksOwned, scanAgeMillis, pvMod, PAGE_SIZE);
    }

    /** Wie oben, mit der Zahl der Posten je Seite (für "page 3/58" bei fünf je Seite) */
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

    // ------------------------------------------------------------------ rein: Hypixels Posten und das Zusammenführen

    /** Ein Posten, so wie Hypixel ihn im Tooltip nennt: Menge, Name (mit dem Zeichen davor, wenn eins da ist), Wert */
    record Parsed(long amount, String name, long value) {
    }

    /** Rein: Die Zeile "20,040x Fine Aquamarine Gemstone for 751,504,319 coins" als Posten; null bei allem anderen, auch bei der Zeile "Other items" */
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

    /** Rein: Wo Hypixels Posten beginnen: die Zeilen unmittelbar vor "Other items", die ein Posten sind (so weit zurück, wie es welche gibt); gibt es keine, ist es {@code otherAt} selbst */
    static int firstItemLine(List<String> plain, int otherAt) {
        int first = otherAt;
        while (first > 0 && parseItemLine(plain.get(first - 1)) != null) first--;
        return first;
    }

    /** Die sechzehn Farben des Spiels in der Reihenfolge ihrer Codes 0 bis f (RGB); in 26.3 hat ChatFormatting keine Getter dafür mehr */
    private static final int[] LEGACY_RGB = {
        0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
        0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF,
    };

    /** Rein: Der Farbcode zu einer Farbe (RGB), wenn sie eine der sechzehn des Spiels ist; sonst weiß */
    static String legacyCodeOfRgb(int rgb) {
        for (int i = 0; i < LEGACY_RGB.length; i++) {
            if (LEGACY_RGB[i] == (rgb & 0xFFFFFF)) return "§" + "0123456789abcdef".charAt(i);
        }
        return "§f";
    }

    /** Die Farbe des Namens in einer Zeile von Hypixel: die Farbe des Stücks, in dem sein letztes Zeichen steht (davor kann ein Zeichen in anderer Farbe stehen); weiß, wenn sie keine hat */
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

    /** Rein: Der Name ohne Farbcodes und ohne die Zeichen davor ("⛁ Fine Ruby Gemstone" -> "Fine Ruby Gemstone") */
    static String plainName(String name) {
        return name == null ? "" : TextCodes.strip(name).replaceAll("^[^A-Za-z0-9]+", "").trim();
    }

    /** Die Kennungen, unter denen der Preis eines Postens mit diesem Namen gesucht wird: bei einem Edelstein die Fine-Kennung, sonst was der Name hergibt */
    static List<String> idsOfName(String name) {
        String plain = plainName(name);
        String gem = ItemValue.fineGemId(null, plain);
        return gem != null ? List.of(gem) : com.shokiteufel.shokimod.util.BazaarIds.candidates(plain);
    }

    /** Rein: Hypixels Posten aus den Zeilen {@code first} bis {@code otherAt} (ohne die Zeile "Other items"), mit Farbe, festem Wert (Sofortverkauf) und den Kennungen, die {@code idsOf} findet */
    static List<Entry> hypixelEntries(List<Component> lines, int first, int otherAt, java.util.function.Function<String, List<String>> idsOf) {
        List<Entry> out = new ArrayList<>();
        for (int i = first; i < otherAt && i < lines.size(); i++) {
            Parsed p = parseItemLine(lines.get(i).getString());
            if (p == null) continue;
            out.add(new Entry(p.name(), nameColourOf(lines.get(i), p.name()), p.amount(), idsOf.apply(p.name()), p.value()));
        }
        return out;
    }

    /** Rein: Ein Name zum Vergleichen der Posten über alle Quellen: ohne Farbcodes, nur Buchstaben und Ziffern, klein ("⛁ Fine Ruby Gemstone" = "Fine Ruby Gemstone") */
    static String itemKey(String name) {
        return name == null ? "" : TextCodes.strip(name).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /** Ein Posten mit seiner Quelle ({@link #WINDOW}, {@link #SCAN}, {@link #HYPIXEL}) und dem Zeitpunkt, an dem er gelesen wurde */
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
     * Rein: Die Posten aller Quellen zu einer Liste, ein Posten je Name ({@link #itemKey}). Hypixels eigene Zeile gilt immer (sie ist gerade gelesen). Sonst gilt je Name der neuere Stand: der
     * Scan von /pv, wenn er nicht älter ist als das zuletzt gelesene Sack-Fenster mit diesem Gegenstand, sonst dieses Fenster.
     *
     * <p>Ein Gegenstand hat nur einen Bestand, auch wenn mehrere Säcke ihn zeigen (Hunk of Blue Ice steht im Events Sack und im Winter Sack, Netherrack im Mining, Lava Fishing und Nether Sack, jedes Mal
     * mit derselben Zahl). Bis 2.13.14 wurden die Fenster addiert: Blue Ice zählte 1.926 + 1.921 = 3.847 (Meldung des Users 8.12., sack-cache.json). Jetzt zählt nur das zuletzt gelesene Fenster; bei
     * gleichem Zeitpunkt die größere Menge.
     *
     * <p>Ein leerer Posten (Menge 0) aus einem Sack-Fenster zählt mit: ist er das neueste Fenster und neuer als der Scan, steht der Gegenstand nicht in der Liste. Fehlt ein Gegenstand im Scan
     * und alle Fenster, die ihn kennen, sind älter als der Scan, ist er weg (der Scan nennt alle Säcke; Red Gift 19.319x aus dem Winter Sack vom 4.12. blieb sonst für immer stehen). Leere Posten
     * aus anderen Quellen werden übergangen.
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
                    // Ein Gegenstand, ein Bestand: das zuletzt gelesene Fenster gilt, die anderen Säcke mit demselben Gegenstand werden nicht dazugezählt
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

    /** Rein: Der Cache als Text und zurück (Gson); ein kaputter Text gibt einen leeren Cache */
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

    /** Von Sack value gerufen, wenn ein Sack-Fenster gelesen wurde: merkt sich den Inhalt dieses Sacks (dieser Seite) */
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
                // Derselbe Inhalt, aber jetzt gelesen: Der Zeitpunkt zählt gegen einen älteren Scan von /pv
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

    /** Rein: Wurde dieser Posten bis 2.9.18 in Rough oder Flawed gemerkt? Dann wird er beim nächsten Öffnen des Sacks in Fine neu gelesen und zählt bis dahin nicht */
    static boolean isLegacyGem(Stored stored) {
        return stored.ids != null && !stored.ids.isEmpty() && stored.ids.get(0) != null && LEGACY_GEM.matcher(stored.ids.get(0)).matches();
    }

    /** Alle gemerkten Posten dieses Profils mit Quelle und Zeitpunkt, dazu Hypixels eigene Zeilen aus dem Tooltip */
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
     * Von {@link PvSacks} gerufen: Der Scan aus dem Fenster "Sacks" von SkyBlockPv ersetzt den vorigen Scan dieses Profils (als Sack mit dem Namen {@link #PV_KEY}) und merkt, wann er gesehen
     * wurde. {@code profileKey} ist die Kennung des Profils, wie das Fenster sie nennt; ohne sie gilt das aktuelle Profil.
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

    /** Wie alt der Scan von /pv für das aktuelle Profil ist, oder -1, wenn es keinen gibt */
    static synchronized long scanAgeMillis(long now) {
        Long at = data().scanAt.get(profile());
        return at == null ? -1L : Math.max(0L, now - at);
    }

    private static boolean pvModLoaded() {
        try {
            return FabricLoader.getInstance().isModLoaded(PvSacks.MOD_ID);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static synchronized int sacksNow() {
        return sacksRead(current());
    }

    /** Die gelesenen Säcke dieses Profils, zum Vergleichen gebracht (ohne Seite, ohne Farbcodes, kleingeschrieben) */
    private static synchronized Set<String> readNames() {
        Set<String> names = new HashSet<>();
        for (String key : current().keySet()) {
            if (!PV_KEY.equals(key)) names.add(normalize(sackName(key)));
        }
        return names;
    }

    /** Die Säcke, die das Menü gezeigt hat, dieses Profils (leer, wenn es noch nie gelesen wurde) */
    private static synchronized List<String> ownedNow() {
        List<String> owned = data().owned.get(profile());
        return owned == null ? List.of() : List.copyOf(owned);
    }

    /** Die Säcke, die fehlen: keine, wenn es einen Scan von /pv gibt (er kennt alle Säcke) */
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
     * Die ganze Liste in beiden Preisarten, alle paar Sekunden neu gerechnet (und neu, wenn sich Hypixels Zeilen ändern): Sofortverkauf mit Hypixels eigenen Werten für seine Zeilen,
     * Sell Order mit den eigenen Preisen (Hypixels Wert nur, wo es keinen gibt). Dazu die Summen beider Arten.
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

    // ------------------------------------------------------------------ Tooltip und Tasten

    private static void onTooltip(String hoverName, List<Component> lines) {
        if (lines == null || !FeatureGate.sackOverview() || !GameState.Server.isSkyblock() || !isSellSacks(hoverName)) return;
        List<String> plain = new ArrayList<>(lines.size());
        for (Component line : lines) plain.add(line.getString());
        int other = otherLineIndex(plain);
        if (other < 0) return;
        // Hypixels eigene Posten oben im Tooltip gehören zur Liste wie alle anderen: gelesen, mit denen aus den Säcken zusammengeführt, aus dem Tooltip genommen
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
        lines.subList(first, other).clear();
        // Hypixels Zeile "Other items" steht jetzt auf dem Platz first: der Fuß dahinter, dann die Posten davor
        lines.addAll(Math.min(first + 1, lines.size()), components(foot));
        lines.addAll(Math.min(first, lines.size()), components(rows));
    }

    private static List<Component> components(List<String> texts) {
        List<Component> out = new ArrayList<>(texts.size());
        for (String text : texts) out.add(Component.literal(text));
        return out;
    }

    /**
     * Im Menü "Sack of Sacks": die Knöpfe der Säcke lesen (welche Säcke es gibt), je Profil merken und die, die noch nie als Fenster gelesen wurden, rot hinterlegen. Alle fünf
     * Ticks; außerhalb des Menüs werden die Markierungen gelöscht. Ein Menü ohne einen einzigen Sack-Knopf (noch nicht gefüllt) ändert nichts.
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
        // Einmal je Änderung ins Log: was das Menü zeigt und was davon fehlt. Stimmt hier etwas nicht (alles "fehlt"), passen die Namen der Knöpfe nicht zu den Titeln der Fenster
        String summary = buttons.size() + " sacks in the menu, " + missing.size() + " not opened: " + missing;
        if (!summary.equals(lastMenuLog)) {
            lastMenuLog = summary;
            ShokiMod.LOGGER.info("[SackOverview] {} (read: {})", summary, readNames());
        }
    }

    /**
     * Vom Einsprung in {@code extractSlot} gerufen, kurz bevor das Stück im Platz gezeichnet wird ({@code SlotBackgroundMixin}): Der Knopf eines Sacks, den es gibt und den man noch nie
     * geöffnet hat, bekommt ein rotes Feld dahinter. Ohne Markierung kostet der Aufruf je Platz einen Vergleich. Nur Plätze des Menüs, nicht die des eigenen Inventars.
     */
    public static void onSlot(GuiGraphicsExtractor graphics, Slot slot) {
        Set<Integer> red = redSlots;
        if (red.isEmpty() || slot.container instanceof Inventory || !red.contains(slot.index)) return;
        graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, MISSING_FILL);
    }

    /** Liegt der Zeiger auf dem Knopf "Sell Sacks Now"? */
    private static boolean overSellSacks(Minecraft client) {
        if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) return false;
        Slot slot = ((AbstractContainerScreenAccessor) screen).shokimod$hoveredSlot();
        return slot != null && !slot.getItem().isEmpty() && isSellSacks(slot.getItem().getHoverName().getString());
    }

    /** Rein: Hat jemand die Taste gerade erst gedrückt? Nur der Wechsel von oben nach unten zählt, nicht das Halten */
    static boolean pressed(boolean down, boolean wasDown) {
        return down && !wasDown;
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.sackOverview() || client.player == null) {
            if (!redSlots.isEmpty()) redSlots = Set.of();
            return;
        }
        saveIfDue(System.currentTimeMillis());
        readMenu(client);
        PvSacks.tick(client);
        if (!overSellSacks(client)) {
            // Auch eine noch gehaltene Taste zählt nicht als Druck, wenn der Zeiger später auf den Knopf kommt
            leftWasDown = ShortcutHandler.isDown(InputConstants.KEY_LEFT);
            rightWasDown = ShortcutHandler.isDown(InputConstants.KEY_RIGHT);
            upWasDown = ShortcutHandler.isDown(InputConstants.KEY_UP);
            downWasDown = ShortcutHandler.isDown(InputConstants.KEY_DOWN);
            return;
        }
        boolean left = ShortcutHandler.isDown(InputConstants.KEY_LEFT);
        boolean right = ShortcutHandler.isDown(InputConstants.KEY_RIGHT);
        boolean up = ShortcutHandler.isDown(InputConstants.KEY_UP);
        boolean down = ShortcutHandler.isDown(InputConstants.KEY_DOWN);
        if (pressed(left, leftWasDown)) page = Math.max(0, page - 1);
        if (pressed(right, rightWasDown)) page = page + 1;
        if (pressed(up, upWasDown) || pressed(down, downWasDown)) {
            cfg().mode = cfg().mode.other();
            ModConfig.INSTANCE.saveNow();
            rankedAt = 0L;
        }
        leftWasDown = left;
        rightWasDown = right;
        upWasDown = up;
        downWasDown = down;
    }

    /** Nur für Prüfungen: alles Gemerkte vergessen */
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
