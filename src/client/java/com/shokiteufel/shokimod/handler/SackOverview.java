package com.shokiteufel.shokimod.handler;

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
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleFunction;
import java.util.regex.Pattern;

/**
 * Sack overview (Inventory > Sack overview, seit 2.9.15): Im Tooltip von "Sell Sacks Now" im Basar stehen unter Hypixels zehn besten Posten alle weiteren ("Other items"), je zehn
 * auf einer Seite, mit Pfeiltasten zu blaettern und zwischen Insta Sell und Sell Order umzustellen.
 *
 * <p>Wunsch des Users (4.12., Bild des Tooltips: zehn Zeilen und "5,499,365x Other items for 5,178,250,806 coins"): "alle Items von Other anzeigen, so dass man 10 pro Seite hat und mit
 * Pfeiltasten auf Seite 2 geht, um die naechsten Items im Wert anzuzeigen, und auch von Insta Sell auf Sell Order stellen". Hypixels Tooltip nennt fuer "Other items" nur die Summe; die
 * Einzelposten gibt es nirgends ausser in den Fenstern der Saecke selbst.
 *
 * <p><b>Woher die Posten kommen:</b> aus den Saecken, die du geoeffnet hast. Sack value liest jedes Sack-Fenster ({@link SackValue}); mit dieser Funktion merkt sich die Mod den Inhalt
 * je Sack (und je Seite eines Sacks) in {@code config/shokimod/sack-cache.json}, je Profil. Skysoft macht es genauso ({@code SkyBlockSackContents}: gelesen werden die Fenster, deren Titel
 * auf "Sack" endet, ausser "Sack of Sacks"); in "Used Software" von Skysoft steht nichts, was Sack-Inhalte liefert (nur Daten-Repositories und Bibliotheken). Die Liste ist also so
 * vollstaendig wie die Saecke, die du geoeffnet hast, und so aktuell wie das letzte Oeffnen; der Tooltip sagt, wie viele Saecke gelesen sind.
 *
 * <p><b>Was die Liste zeigt:</b> alle Posten mit Preis, nach Wert sortiert (die Preise wie bei Sack value: {@link ShopPrices}, Edelsteine aus dem Fine-Preis). Die ersten zehn sind die, die
 * Hypixel selbst oben nennt; ab dem elften laeuft die Liste in Hypixels Format weiter ("N x Name for W coins", gleiche Einrueckung), direkt vor Hypixels Zeile "Other items" - so wie
 * der User es wollte: "so als wuerde die erste Liste einfach weitergefuehrt". Darunter stehen die Seite, die Tasten, "Total: Insta Sell" und "Total: Sell Order" (alle gemerkten
 * Saecke zusammen, in beiden Preisarten) und wie viele Saecke gelesen sind. Die Rangfolge ist die der Mod - sie kann von Hypixels um eine Stelle abweichen. Eigene Funktion, keine der
 * 26.3-Umstellung ({@link FeatureGate#sackOverview()}), von Haus aus aus.
 */
public final class SackOverview {

    /** So viele Posten stehen auf einer Seite */
    static final int PAGE_SIZE = 10;
    /** So viele nennt Hypixel selbst oben: Ab dem elften beginnt die Liste */
    static final int HYPIXEL_TOP = 10;
    /** So lange gilt eine gerechnete Rangfolge, bevor sie neu gerechnet wird (die Preise aendern sich nicht im Sekundentakt) */
    private static final long RANK_MILLIS = 3_000L;
    /** So selten wird der Cache hoechstens geschrieben */
    private static final long SAVE_MILLIS = 5_000L;
    private static final String UNKNOWN_PROFILE = "unknown";
    /** "(Page 1/2)" oder "(1/2)" am Ende eines Titels */
    private static final Pattern PAGE_SUFFIX = Pattern.compile("\\s*\\((?:Page\\s*)?\\d+/\\d+\\)\\s*$", Pattern.CASE_INSENSITIVE);
    /** Die Zeile in Hypixels Tooltip: "5,499,365x Other items for 5,178,250,806 coins" */
    private static final Pattern OTHER_LINE = Pattern.compile("^[\\d,]+x Other items for [\\d,]+ coins$");

    /** Ein Posten in einem Sack: Name, Farbcode des Namens, Menge und die Kennungen, unter denen sein Preis gesucht wird */
    public record Entry(String name, String colour, long amount, List<String> ids) {
    }

    /** Ein Posten mit Preis: der Wert des ganzen Postens */
    public record Row(Entry entry, double unit, long value) {
    }

    /** Die Datei: je Profil je Sack (je Seite) die Posten */
    static final class Store {
        Map<String, Map<String, List<Stored>>> profiles = new LinkedHashMap<>();
    }

    static final class Stored {
        String name;
        String colour;
        long amount;
        List<String> ids;
    }

    private static final Gson GSON = new Gson();
    private static Store store = null;
    private static boolean dirty = false;
    private static long savedAt = 0L;

    private static int page = 0;
    private static List<Row> ranked = List.of();
    private static long totalInsta = 0L;
    private static long totalOrder = 0L;
    private static long rankedAt = 0L;
    private static boolean rankedSellOrder = false;
    private static String rankedProfile = "";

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
        return ModConfig.INSTANCE.inventory.sackOverview;
    }

    // ------------------------------------------------------------------ rein

    /** Rein: Der Name eines Sacks (mit Seite), wie er im Cache steht - ohne Farbcodes und Leerraum am Rand */
    static String sackKey(String title) {
        return title == null ? "" : title.replaceAll("§.", "").trim();
    }

    /** Rein: Der Titel ohne die Seite ("Fishing Sack (Page 1/2)" -> "Fishing Sack"), fuer die Zahl der gelesenen Saecke */
    static String sackName(String title) {
        return PAGE_SUFFIX.matcher(sackKey(title)).replaceFirst("").trim();
    }

    /** Rein: Wie viele verschiedene Saecke im Cache stehen (die Seiten eines Sacks zaehlen als einer) */
    static int sacksRead(Map<String, List<Stored>> sacks) {
        java.util.Set<String> names = new java.util.HashSet<>();
        for (String key : sacks.keySet()) names.add(sackName(key));
        return names.size();
    }

    /** Rein: Ist das der Name des Knopfes "Sell Sacks Now" im Basar? */
    static boolean isSellSacks(String hoverName) {
        return hoverName != null && hoverName.replaceAll("§.", "").trim().equalsIgnoreCase("Sell Sacks Now");
    }

    /** Rein: Die Posten aus den Stuecken eines Sack-Fensters (Menge groesser null) */
    static List<Entry> entriesOf(List<SackValue.Stack> stacks) {
        List<Entry> out = new ArrayList<>(stacks.size());
        for (SackValue.Stack stack : stacks) {
            if (stack.amount() <= 0) continue;
            out.add(new Entry(stack.name(), stack.colour(), stack.amount(), stack.ids()));
        }
        return out;
    }

    /**
     * Rein: Alle Posten mit Preis, nach Wert sortiert, der groesste zuerst (bei gleichem Wert nach dem Namen). Posten ohne Preis stehen nicht darin. {@code price} nennt den Preis je Stueck
     * zu den Kennungen eines Postens, oder null/0/negativ, wenn es keinen gibt.
     */
    static List<Row> rank(List<Entry> entries, ToDoubleFunction<List<String>> price) {
        List<Row> rows = new ArrayList<>(entries.size());
        for (Entry entry : entries) {
            if (entry.amount() <= 0) continue;
            double unit = price.applyAsDouble(entry.ids());
            if (!(unit > 0)) continue;
            rows.add(new Row(entry, unit, Math.round(unit * entry.amount())));
        }
        rows.sort(Comparator.comparingLong(Row::value).reversed().thenComparing(row -> row.entry().name()));
        return rows;
    }

    /** Rein: Die Posten ab dem elften - was Hypixel unter "Other items" zusammenfasst */
    static List<Row> others(List<Row> ranked) {
        return ranked.size() <= HYPIXEL_TOP ? List.of() : ranked.subList(HYPIXEL_TOP, ranked.size());
    }

    /** Rein: Wie viele Seiten es bei {@code n} Posten gibt (mindestens eine) */
    static int pageCount(int n) {
        return Math.max(1, (Math.max(n, 0) + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    /** Rein: Die Seite in den Bereich bringen: 0 bis letzte */
    static int clampPage(int page, int n) {
        return Math.max(0, Math.min(page, pageCount(n) - 1));
    }

    /** Rein: Die Posten einer Seite (null-basiert) */
    static List<Row> slice(List<Row> rows, int page) {
        int from = clampPage(page, rows.size()) * PAGE_SIZE;
        int to = Math.min(rows.size(), from + PAGE_SIZE);
        return from >= to ? List.of() : rows.subList(from, to);
    }

    /** Rein: Der Platz von Hypixels Zeile "N x Other items for ... coins" (davor kommen die Posten, dahinter der Fuss), oder -1, wenn der Tooltip sie nicht hat */
    static int otherLineIndex(List<String> plain) {
        for (int i = 0; i < plain.size(); i++) {
            if (OTHER_LINE.matcher(plain.get(i).replaceAll("§.", "").trim()).matches()) return i;
        }
        return -1;
    }

    /** Rein: Die Leerzeichen am Anfang einer Zeile (ohne Farbcodes) - die Posten stehen genauso eingerueckt wie Hypixels */
    static String indentOf(String line) {
        if (line == null) return "";
        String plain = line.replaceAll("§.", "");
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
     * Rein: Die Zeilen mit den Posten einer Seite, im Format von Hypixels eigener Liste ("2,021x Precursor Apparatus for 482,817,010 coins": Menge gruen, Name in der Farbe des Postens,
     * Wert in Gold mit allen Stellen), damit sie aussehen wie die Fortsetzung dieser Liste.
     *
     * @param pageRows die Posten dieser Seite
     * @param indent   die Einrueckung von Hypixels Zeilen
     */
    static List<String> rowLines(List<Row> pageRows, String indent) {
        List<String> out = new ArrayList<>(pageRows.size());
        for (Row row : pageRows) {
            String colour = row.entry().colour() == null || row.entry().colour().isBlank() ? "§f" : row.entry().colour();
            out.add(indent + "§a" + amount(row.entry().amount()) + "§7x " + colour + row.entry().name() + " §7for §6" + amount(row.value()) + " coins");
        }
        return out;
    }

    /**
     * Rein: Die Zeilen hinter Hypixels Zeile "Other items": eine Leerzeile, die Seite und die Tasten, "Total: Insta Sell" und "Total: Sell Order" (alle gemerkten Saecke zusammen) und
     * wie viele Saecke gelesen sind. Ohne gelesenen Sack steht nur ein Hinweis, wie man die Liste fuellt.
     *
     * @param page      die Seite (null-basiert)
     * @param total     wie viele Posten die Liste hat (ab dem elften)
     * @param sellOrder ob die Posten gerade in Sell Order gerechnet sind
     * @param sacksRead wie viele Saecke gelesen sind
     * @param insta     der Wert aller gemerkten Posten im Sofortverkauf
     * @param order     der Wert aller gemerkten Posten per Verkaufsorder
     */
    static List<String> footerLines(int page, int total, boolean sellOrder, int sacksRead, long insta, long order) {
        List<String> out = new ArrayList<>(6);
        out.add(" ");
        if (sacksRead <= 0) {
            out.add("§8Open your sacks once, then every item is listed here");
            return out;
        }
        if (total > 0) {
            out.add("§8← → page §e" + (page + 1) + "§8/§e" + pageCount(total) + " §8(" + total + " more items)");
            out.add("§8↑ ↓ price: " + (sellOrder ? "§7Insta Sell §8/ §aSell Order" : "§aInsta Sell §8/ §7Sell Order"));
        } else {
            out.add("§8Nothing beyond the best " + HYPIXEL_TOP + " in the sacks read");
        }
        out.add("§7Total: Insta Sell §6" + amount(insta) + " coins");
        out.add("§7Total: Sell Order §6" + amount(order) + " coins");
        out.add("§8From " + sacksRead + " sack" + (sacksRead == 1 ? "" : "s") + " you opened");
        return out;
    }

    /** Rein: Der Cache als Text und zurueck (Gson); ein kaputter Text gibt einen leeren Cache */
    static String toJson(Store data) {
        return GSON.toJson(data);
    }

    static Store fromJson(String text) {
        try {
            Store data = text == null || text.isBlank() ? null : GSON.fromJson(text, Store.class);
            if (data == null || data.profiles == null) return new Store();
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
        return id == null || id.isBlank() ? UNKNOWN_PROFILE : id;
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
        for (Entry entry : entriesOf(stacks)) {
            Stored stored = new Stored();
            stored.name = entry.name();
            stored.colour = entry.colour();
            stored.amount = entry.amount();
            stored.ids = new ArrayList<>(entry.ids());
            now.add(stored);
        }
        synchronized (SackOverview.class) {
            Map<String, List<Stored>> sacks = current();
            if (sameContents(sacks.get(key), now)) return;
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

    private static synchronized List<Entry> allEntries() {
        List<Entry> out = new ArrayList<>();
        for (List<Stored> sack : current().values()) {
            for (Stored stored : sack) {
                if (stored.name == null || stored.amount <= 0) continue;
                out.add(new Entry(stored.name, stored.colour == null ? "§f" : stored.colour, stored.amount, stored.ids == null ? List.of() : List.copyOf(stored.ids)));
            }
        }
        return out;
    }

    private static synchronized int sacksNow() {
        return sacksRead(current());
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

    /** Die Rangfolge in der gewaehlten Preisart, alle paar Sekunden neu gerechnet */
    private static List<Row> rankedNow(boolean sellOrder, long now) {
        String profile = profile();
        if (now - rankedAt < RANK_MILLIS && sellOrder == rankedSellOrder && profile.equals(rankedProfile)) return ranked;
        List<Entry> entries = allEntries();
        ranked = rank(entries, new ShopPrices(sellOrder)::valueOfItem);
        long chosen = total(ranked);
        long other = total(rank(entries, new ShopPrices(!sellOrder)::valueOfItem));
        totalInsta = sellOrder ? other : chosen;
        totalOrder = sellOrder ? chosen : other;
        rankedAt = now;
        rankedSellOrder = sellOrder;
        rankedProfile = profile;
        return ranked;
    }

    // ------------------------------------------------------------------ Tooltip und Tasten

    private static void onTooltip(String hoverName, List<Component> lines) {
        if (lines == null || !FeatureGate.sackOverview() || !GameState.Server.isSkyblock() || !isSellSacks(hoverName)) return;
        List<String> plain = new ArrayList<>(lines.size());
        for (Component line : lines) plain.add(line.getString());
        int at = otherLineIndex(plain);
        if (at < 0) return;
        boolean sellOrder = cfg().mode == ModConfig.SackValueMode.SELL_ORDER;
        List<Row> others = others(rankedNow(sellOrder, System.currentTimeMillis()));
        page = clampPage(page, others.size());
        List<String> rows = rowLines(slice(others, page), indentOf(plain.get(at)));
        List<String> foot = footerLines(page, others.size(), sellOrder, sacksNow(), totalInsta, totalOrder);
        // Erst der Fuss hinter Hypixels Zeile, dann die Posten davor: So bleiben die Plaetze richtig
        lines.addAll(Math.min(at + 1, lines.size()), components(foot));
        lines.addAll(Math.min(at, lines.size()), components(rows));
    }

    private static List<Component> components(List<String> texts) {
        List<Component> out = new ArrayList<>(texts.size());
        for (String text : texts) out.add(Component.literal(text));
        return out;
    }

    /** Liegt der Zeiger auf dem Knopf "Sell Sacks Now"? */
    private static boolean overSellSacks(Minecraft client) {
        if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) return false;
        Slot slot = ((AbstractContainerScreenAccessor) screen).shokimod$hoveredSlot();
        return slot != null && !slot.getItem().isEmpty() && isSellSacks(slot.getItem().getHoverName().getString());
    }

    /** Rein: Hat jemand die Taste gerade erst gedrueckt? Nur der Wechsel von oben nach unten zaehlt, nicht das Halten */
    static boolean pressed(boolean down, boolean wasDown) {
        return down && !wasDown;
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.sackOverview() || client.player == null) return;
        saveIfDue(System.currentTimeMillis());
        if (!overSellSacks(client)) {
            // Auch eine noch gehaltene Taste zaehlt nicht als Druck, wenn der Zeiger spaeter auf den Knopf kommt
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

    /** Nur fuer Pruefungen: alles Gemerkte vergessen */
    static synchronized void resetForTest() {
        store = null;
        dirty = false;
        page = 0;
        ranked = List.of();
        rankedAt = 0L;
    }

    static int pageForTest() {
        return page;
    }
}
