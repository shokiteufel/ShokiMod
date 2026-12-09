package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.util.TextCodes;
import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.BazaarIds;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.ShardProfitData;
import com.shokiteufel.shokimod.util.ShopPrices;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Hunting Box value: liest die Hunting Box und rechnet aus, was die Shards darin wert sind - eine Liste aller Shards der Seite, die Summe der Seite und der gelesenen Seiten
 * zusammen, und beim Zeigen auf einen Shard sein Preis in der Beschreibung. Den Kasten links neben dem Fenster zeichnet {@code HuntingBoxValueHud}.
 *
 * <p>Wunsch des Users (28.11., mit Bild der Box und der Beschreibung des Strongarm): "in der Hunting Box soll der Preis der Shards auf dem Item angezeigt werden, als Insta Sell und
 * Sell Order; dazu links vom Fenster eine Hunting Box Value von der Seite, diesmal von allen Shards, und ein Total Price, mit einem Knopf für Insta Sell oder Sell Order, und wieder
 * ein Leuchten, wenn man in der Anzeige über den Shard zeigt". Das Muster ist {@link SackValue} (Liste, Summe, Knopf, Aufleuchten); anders sind der Titel, die Mengenzeile und dass die
 * Liste nicht gekürzt wird.
 *
 * <p>Gelesen wird, was im Fenster steht: Jeder Shard hat in seiner Beschreibung die Zeile "Owned: 567 Shards" - die Zahl ist die Menge. Ein Stück ohne diese Zeile (Knöpfe, Pfeile,
 * Glas, die Ausrüstung, die dort auch liegt) ist kein Shard. Der Name ist der des Stücks ohne die Stufe dahinter ("Abyssal Miner IV" -> "Abyssal Miner"); der Basar führt den Shard
 * unter {@code SHARD_<NAME>} ({@link BazaarIds}: "Sprawl Shard" ist SHARD_SPRAWL), dazu kommen die Kennungen des Stücks selbst, wo es eine mitbringt. Die Preise kommen wie bei
 * {@link SackValue} aus {@link ShopPrices}. Die Box hat mehrere Seiten ("(1/5) Hunting Box"); gelesen wird nur, was man aufgeschlagen hat - Klicks in Menüs, die niemand ausgelöst hat,
 * gelten bei Hypixel als Makro, darum blättert die Mod nicht von selbst. Die Summe der Seite gilt für das, was man sieht; dazu merkt sich die Mod jede gelesene Seite zehn Minuten und
 * nennt die Summe über alle gelesenen, mit "page on", solange Seiten fehlen.
 *
 * <p>Eigene Funktion, keine der 26.3-Umstellung ({@link FeatureGate#huntingBoxValue()}), von Haus aus aus.
 */
public final class HuntingBoxValue {

    private static final int TICKS_BETWEEN_READS = 10;
    private static final int TICKS_BETWEEN_PRICE_LOADS = 200;
    /** So lange gilt eine gelesene Seite für die Summe über alle Seiten; danach kann sich der Bestand geändert haben */
    static final long PAGE_KEEP_MILLIS = 10 * 60 * 1000L;
    /** Die Zeilen der Beschreibung werden beim Zeigen in jedem Bild gefragt: Sie gelten eine Sekunde */
    private static final long TOOLTIP_MILLIS = 1000L;

    /** "(2/5) Hunting Box" - die Seitenangabe davor kann fehlen */
    private static final Pattern TITLE = Pattern.compile("^(?:\\((\\d+)/(\\d+)\\)\\s*)?Hunting Box\\s*$", Pattern.CASE_INSENSITIVE);
    /** "Owned: 567 Shards" */
    private static final Pattern OWNED = Pattern.compile("Owned:\\s*([\\d,]+)\\s*Shards?", Pattern.CASE_INSENSITIVE);
    /** "COMMON WATER SHARD (ID C14)": der Code des Shards, unter dem die Daten ihn kennen */
    private static final Pattern CODE = Pattern.compile("\\(ID\\s+([A-Za-z]\\d+)\\)");
    /** "Abyssal Miner IV": der Name und dahinter die Stufe als römische Zahl */
    private static final Pattern TIER = Pattern.compile("^(.+?)\\s+[IVXL]+$");

    /** Eine gelesene Seite: die Shards darauf und wann sie gelesen wurde */
    record Page(List<SackValue.Stack> stacks, long readAt) {
    }

    /**
     * Das Ergebnis: die Shards der Seite (alle, der größte Wert zuerst) samt Summe, dazu die Summe über alle gelesenen Seiten, wie viele Shards darin ohne Preis blieben, wie viele
     * Seiten gelesen sind und wie viele die Box hat (0: unbekannt).
     */
    public record Report(SackValue.Result page, long allTotal, int allUnpriced, int pagesRead, int pagesTotal) {
    }

    private static Object openScreen = null;
    private static String openTitle = null;
    private static boolean inBox = false;
    private static volatile List<SackValue.Stack> stacks = List.of();
    private static final Map<Integer, Page> pages = new TreeMap<>();
    private static volatile int totalPages = 0;
    private static int ticks = TICKS_BETWEEN_READS;
    private static int priceTicks = 0;
    private static boolean sawItems = false;
    private static boolean logged = false;
    /** Ob für dieses Fenster schon im Log steht, welche Shards keinen Preis hatten (erst, wenn die Basar-Liste da ist) */
    private static boolean pricesLogged = false;
    private static boolean failedOnce = false;

    private static ItemStack tipStack = ItemStack.EMPTY;
    private static long tipAt = 0L;
    private static List<Component> tipLines = List.of();

    private HuntingBoxValue() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(HuntingBoxValue::tick);
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> onTooltip(stack, lines));
    }

    // ------------------------------------------------------------------ Fragen an den Zustand

    /** Ist gerade die Hunting Box mit mindestens einem Shard offen? */
    public static boolean active() {
        return inBox && !stacks.isEmpty();
    }

    /** Die Shards der offenen Seite, wie sie zuletzt gelesen wurden; leer, solange noch nicht gelesen wurde */
    public static List<SackValue.Stack> stacks() {
        return stacks;
    }

    // ------------------------------------------------------------------ rein

    /** Ist das der Titel der Hunting Box? ("Hunting Box", "(2/5) Hunting Box"; "Attribute Menu" und "Fusion Box" sind andere Fenster) */
    static boolean isBoxTitle(String title) {
        return title != null && TITLE.matcher(title.trim()).matches();
    }

    /** Die Seite und die Zahl der Seiten aus dem Titel ({@code {2, 5}}), {@code {1, 0}} ohne Angabe (eine Seite, Zahl unbekannt); null, wenn es nicht die Hunting Box ist */
    static int[] pagesOf(String title) {
        if (title == null) return null;
        Matcher m = TITLE.matcher(title.trim());
        if (!m.matches()) return null;
        if (m.group(1) == null) return new int[] {1, 0};
        try {
            return new int[] {Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))};
        } catch (NumberFormatException e) {
            return new int[] {1, 0};
        }
    }

    /** Die Menge aus den Zeilen der Beschreibung ("Owned: 567 Shards" -> 567), oder -1, wenn keine Zeile "Owned:" da ist */
    static long ownedOf(List<String> lore) {
        if (lore == null) return -1;
        for (String line : lore) {
            Matcher m = OWNED.matcher(line);
            if (!m.find()) continue;
            try {
                return Long.parseLong(m.group(1).replace(",", ""));
            } catch (NumberFormatException e) {
                return -1;
            }
        }
        return -1;
    }

    /** Der Code des Shards aus den Zeilen der Beschreibung ("COMMON WATER SHARD (ID C14)" -> "C14"), oder null */
    static String codeOf(List<String> lore) {
        if (lore == null) return null;
        for (String line : lore) {
            Matcher m = CODE.matcher(line);
            if (m.find()) return m.group(1).toUpperCase(Locale.ROOT);
        }
        return null;
    }

    /**
     * Rein: Alle Kennungen, unter denen der Basar den Shard führen kann, die wahrscheinlichste zuerst, ohne Doppelte: erst die aus den Shard-Daten (nach Code oder Namen - sie weiß, dass
     * Bogged im Basar SHARD_SEA_ARCHER heißt), dann die des Stücks selbst, dann die aus dem Namen geratenen (SHARD_BOGGED). Ein Preis gilt von der ersten, die der Basar führt.
     */
    static List<String> shardIds(String dataId, List<String> ofStack, List<String> ofName) {
        Set<String> out = new LinkedHashSet<>();
        if (dataId != null && !dataId.isBlank()) out.add(dataId);
        if (ofStack != null) out.addAll(ofStack);
        if (ofName != null) out.addAll(ofName);
        return List.copyOf(out);
    }

    /** Der Name eines Shards ohne Stufe und ohne angehängtes "Shard": "Abyssal Miner IV" -> "Abyssal Miner", "Sprawl Shard" -> "Sprawl" */
    static String shardNameOf(String hoverName) {
        if (hoverName == null) return "";
        String name = hoverName.trim();
        Matcher tier = TIER.matcher(name);
        if (tier.matches()) name = tier.group(1).trim();
        if (name.toLowerCase(Locale.ROOT).endsWith(" shard")) name = name.substring(0, name.length() - " shard".length()).trim();
        return name;
    }

    /**
     * Rein: Das Ergebnis aus den Shards der offenen Seite und den gemerkten Seiten.
     *
     * @param current    die Shards der Seite, die offen ist
     * @param seen       alle gelesenen Seiten (Nummer auf Seite)
     * @param totalPages wie viele Seiten die Box hat, laut Titel; 0: unbekannt
     * @param now        jetzt in Millisekunden - Seiten, die länger als {@link #PAGE_KEEP_MILLIS} her sind, zählen nicht mehr
     */
    static Report report(List<SackValue.Stack> current, Map<Integer, Page> seen, int totalPages, long now, SackValue.Prices prices) {
        SackValue.Result page = SackValue.rank(current, prices, Integer.MAX_VALUE);
        long all = 0L;
        int unpriced = 0;
        int read = 0;
        for (Page p : seen.values()) {
            if (now - p.readAt() > PAGE_KEEP_MILLIS) continue;
            SackValue.Result each = SackValue.rank(p.stacks(), prices, 0);
            all += each.total();
            unpriced += each.unpriced();
            read++;
        }
        return new Report(page, all, unpriced, read, Math.max(totalPages, read));
    }

    /** Eine Zahl mit Tausenderkomma und höchstens einer Nachkommastelle ("5,671.4", "6,741", "4.5") - so schreibt der Basar einen Preis */
    static String exact(double value) {
        String text = String.format(Locale.ROOT, "%,.1f", value);
        return text.endsWith(".0") ? text.substring(0, text.length() - 2) : text;
    }

    /**
     * Rein: Die Zeilen, die unter die Beschreibung eines Shards kommen: der Preis je Stück und für alle, die man hat - als Insta Sell und als Sell Order. Eine leere Zeile davor trennt sie
     * von der Beschreibung. Ohne Preis steht "no price".
     *
     * @param owned   wie viele man hat
     * @param instant der Preis je Stück beim Sofortverkauf, 0 oder weniger: keiner
     * @param order   der Preis je Stück bei der Verkaufsorder, 0 oder weniger: keiner
     */
    static List<String> tooltipLines(long owned, double instant, double order) {
        List<String> out = new ArrayList<>(3);
        out.add("");
        out.add(tooltipLine("Insta Sell", instant, owned));
        out.add(tooltipLine("Sell Order", order, owned));
        return out;
    }

    private static String tooltipLine(String label, double unit, long owned) {
        if (unit <= 0) return "§6" + label + ": §cno price";
        return "§6" + label + ": §e" + exact(unit) + " coins §7each §8(§6" + ItemValue.format(unit * owned) + " §7for "
                + String.format(Locale.ROOT, "%,d", owned) + "§8)";
    }

    // ------------------------------------------------------------------ jetzt

    /** Das Ergebnis zur offenen Seite in der gewählten Preisart, oder null ohne Fenster */
    public static Report report() {
        if (!active()) return null;
        ModConfig.HuntingBoxValueCategory c = ModConfig.INSTANCE.inventory.sacks.huntingBoxValue;
        ShopPrices prices = new ShopPrices(c.mode == ModConfig.SackValueMode.SELL_ORDER);
        synchronized (pages) {
            return report(stacks, pages, totalPages, System.currentTimeMillis(), SackValue.pricesFrom(prices));
        }
    }

    // ------------------------------------------------------------------ Tick

    private static void tick(Minecraft client) {
        if (!FeatureGate.huntingBoxValue() || client.player == null || !GameState.Server.isSkyblock()
                || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            leave();
            return;
        }
        String title = screen.getTitle().getString();
        if (screen != openScreen || !title.equals(openTitle)) {
            openScreen = screen;
            openTitle = title;
            inBox = isBoxTitle(TextCodes.strip(title));
            stacks = List.of();
            sawItems = false;
            logged = false;
            ticks = TICKS_BETWEEN_READS;
            pricesLogged = false;
            if (inBox) {
                ItemValue.prefetch();
                ShardProfitData.prefetch();
                priceTicks = 0;
            }
        }
        if (!inBox) return;
        // Die Preislisten holen sich selbst nach, wenn sie alt sind; hier wird nur dafür gesorgt, dass sie angefragt werden
        if (++priceTicks >= TICKS_BETWEEN_PRICE_LOADS) {
            priceTicks = 0;
            ItemValue.prefetch();
            ShardProfitData.prefetch();
        }
        if (sawItems && ++ticks < TICKS_BETWEEN_READS) return;
        ticks = 0;
        try {
            read(screen, title);
        } catch (RuntimeException e) {
            if (!failedOnce) {
                failedOnce = true;
                ShokiMod.LOGGER.warn("[HuntingBoxValue] reading the Hunting Box failed: {}", e.toString());
            }
        }
    }

    private static void leave() {
        hoverSlot = -1;
        if (openScreen == null && !inBox) return;
        openScreen = null;
        openTitle = null;
        inBox = false;
        stacks = List.of();
        sawItems = false;
    }

    // ------------------------------------------------------------------ Aufleuchten

    /** Die Farbe, in der der Shard aufleuchtet, auf den man in der Liste zeigt: dasselbe Grün wie bei Sack value, das Feld gleichmäßig gefüllt */
    private static final int HIGHLIGHT = 0xFF55FF55;

    /** Der Platz in der Box, auf dessen Zeile in der Liste der Zeiger gerade liegt, oder -1 */
    private static volatile int hoverSlot = -1;

    /** Vom Kasten gesetzt, in jedem Bild: auf welchen Shard die Zeile unter dem Zeiger zeigt (-1: auf keinen) */
    public static void setHoverSlot(int slot) {
        hoverSlot = slot;
    }

    public static int hoverSlot() {
        return hoverSlot;
    }

    /**
     * Vom Einsprung in {@code extractSlot} gerufen, kurz bevor das Stück im Platz gezeichnet wird ({@code SlotBackgroundMixin}): Der Shard, auf dessen Zeile man in der Liste zeigt, bekommt
     * ein gleichmäßig gefülltes Feld dahinter. Ohne Zeiger auf einer Zeile kostet der Aufruf je Platz einen Zahlenvergleich. Nur Plätze der Box, nicht die des eigenen Inventars.
     */
    public static void onSlot(GuiGraphicsExtractor graphics, Slot slot) {
        int wanted = hoverSlot;
        if (wanted < 0 || slot.index != wanted || slot.container instanceof Inventory || !inBox) return;
        graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, HIGHLIGHT);
    }

    // ------------------------------------------------------------------ Lesen

    private static void read(AbstractContainerScreen<?> screen, String title) {
        List<SackValue.Stack> out = new ArrayList<>();
        int items = 0;
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container instanceof Inventory) continue;
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            items++;
            SackValue.Stack read = stackOf(stack, slot.index);
            if (read != null) out.add(read);
        }
        // Die Plätze füllen sich erst nach dem Öffnen: noch nichts da, nichts zu lesen
        if (items == 0) return;
        sawItems = true;
        List<SackValue.Stack> now = List.copyOf(out);
        stacks = now;

        int[] where = pagesOf(TextCodes.strip(title));
        if (where != null && !now.isEmpty()) {
            synchronized (pages) {
                pages.put(where[0], new Page(now, System.currentTimeMillis()));
                if (where[1] > 0) totalPages = where[1];
            }
        }
        // Einmal je Fenster ins Log: wie viel gelesen und wie viel davon eine Zeile "Owned:" hatte. Steht dort "0 with an Owned line", passt der Wortlaut nicht
        if (!logged) {
            logged = true;
            ShokiMod.LOGGER.info("[HuntingBoxValue] {}: {} items, {} with an Owned line", openTitle, items, out.size());
        }
        logUnpriced(now);
    }

    /**
     * Einmal je Fenster, sobald die Basar-Liste da ist: welche Shards keinen Preis hatten, mit den Kennungen, die gefragt wurden. So sieht man, ob eine Kennung fehlt (der Basar führt manche
     * Shards unter ihrem alten Namen) und welche - ohne dass man raten muss.
     */
    private static void logUnpriced(List<SackValue.Stack> read) {
        if (pricesLogged || read.isEmpty() || !ItemValue.BAZAAR.ready()) return;
        pricesLogged = true;
        ShopPrices prices = new ShopPrices(false);
        List<String> missing = new ArrayList<>();
        for (SackValue.Stack stack : read) {
            if (stack.amount() > 0 && prices.valueOfItem(stack.ids()) <= 0 && missing.size() < 8) missing.add(stack.name() + " " + stack.ids());
        }
        if (!missing.isEmpty()) ShokiMod.LOGGER.info("[HuntingBoxValue] {}: no Bazaar price for {} (shard data ready: {})", openTitle, missing, ShardProfitData.ready());
    }

    // ------------------------------------------------------------------ Stück -> Shard

    /** Der Shard hinter einem Stück im Fenster (auf dem Platz mit dieser Nummer), oder null, wenn es keine Zeile "Owned:" hat (Knöpfe, Glas, Ausrüstung) */
    static SackValue.Stack stackOf(ItemStack stack, int slotIndex) {
        List<String> lore = SkyBlockItems.loreOf(stack);
        long owned = ownedOf(lore);
        if (owned < 0) return null;
        String name = shardNameOf(BazaarHelpers.clean(stack.getHoverName().getString()));
        if (name.isEmpty()) return null;
        return new SackValue.Stack(slotIndex, name, ShopValues.legacyColour(SkyBlockItems.nameColour(stack)), owned, idsOf(stack, name, codeOf(lore)));
    }

    /**
     * Alle Kennungen, unter denen der Basar den Shard führen kann ({@link #shardIds}): erst die aus den Shard-Daten - nach dem Code aus der Beschreibung ("ID C14"), sonst nach dem Namen -,
     * dann die des Stücks selbst (wo es eine mitbringt), dann SHARD_<NAME> und was die Namensregeln sonst ergeben.
     */
    private static List<String> idsOf(ItemStack stack, String shardName, String code) {
        String data = code == null ? null : ShardProfitData.bazaarIdOfCode(code);
        if (data == null) data = ShardProfitData.bazaarIdOfName(shardName);
        String id = SkyBlockItems.idOf(stack);
        return shardIds(data, id == null ? List.of() : SkyBlockItems.priceCandidates(id), BazaarIds.candidates(shardName + " Shard"));
    }

    // ------------------------------------------------------------------ Beschreibung

    /** Für den Gegenstand unter dem Zeiger: In der Hunting Box kommen die Preise dazu. Gerufen in jedem Bild, in dem die Beschreibung steht - darum eine Sekunde gemerkt */
    private static void onTooltip(ItemStack stack, List<Component> lines) {
        if (lines == null || stack == null || stack.isEmpty() || !FeatureGate.huntingBoxValue() || !GameState.Server.isSkyblock()) return;
        ModConfig.HuntingBoxValueCategory c = ModConfig.INSTANCE.inventory.sacks.huntingBoxValue;
        if (!c.tooltip) return;
        if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen) || !isBoxTitle(TextCodes.strip(screen.getTitle().getString()))) return;

        long now = System.currentTimeMillis();
        if (stack == tipStack && now - tipAt < TOOLTIP_MILLIS) {
            lines.addAll(tipLines);
            return;
        }
        List<Component> built = List.of();
        try {
            SackValue.Stack shard = stackOf(stack, -1);
            if (shard != null) {
                double instant = new ShopPrices(false).valueOfStack(shard.ids(), shard.amount());
                double order = new ShopPrices(true).valueOfStack(shard.ids(), shard.amount());
                List<Component> text = new ArrayList<>(3);
                for (String line : tooltipLines(shard.amount(), instant, order)) text.add(Component.literal(line));
                built = text;
            }
        } catch (RuntimeException e) {
            built = List.of();
        }
        tipStack = stack;
        tipAt = now;
        tipLines = built;
        lines.addAll(built);
    }
}
