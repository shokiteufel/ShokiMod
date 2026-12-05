package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.EivCalculator;
import com.shokiteufel.shokimod.util.EivLive;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Chest value: liest die Seite einer Enderchest (oder eines Rucksacks), die gerade offen ist, und rechnet aus, was darin liegt - die wertvollsten Gegenstaende und die Summe
 * dieser einen Seite; den Kasten links neben dem Fenster zeichnet {@code ChestValueHud}.
 *
 * <p>Wunsch des Users (3.12.): "wenn man eine Enderchest aufhat, soll man die Total Value der Chest sehen, so dass nur die aktive Chest-Seite angezeigt wird, links an der Seite
 * vom Chest-Overlay". SkyHanni kennt das als "Chest Value" (zeigt die Gegenstaende des offenen Behaelters mit ihrem geschaetzten Wert und die Summe; gilt dort auch fuer die Seiten
 * der Enderchest und der Rucksaecke). Gerechnet wird mit dem Rechner von Estimated Item Value ({@link EivCalculator}): Er kennt auch, was Verzauberungen, Umschmieden, Sterne und
 * Aufwertungen kosten, nicht nur den Preis des Grundgegenstands. Eine Seite ist ein eigenes Fenster - die Summe gilt fuer das, was man gerade sieht, nicht fuer alle Seiten.
 *
 * <p>Welches Fenster zaehlt: der Titel "Ender Chest (3/9)" und die Rucksaecke ("... Backpack (Slot #3)") - wie bei SkyHanni; es gibt keine Liste bestimmter Gegenstaende. Gegenstaende,
 * die kein SkyBlock-Item sind (Glasscheiben, Knoepfe), zaehlen nicht; einer mit Kennung, aber ohne Preis kommt nicht in die Liste und nicht in die Summe, wird aber gezaehlt - der
 * Kasten sagt es, damit eine zu kleine Summe nicht als die ganze gilt. Gleiche Gegenstaende zum gleichen Wert in mehreren Plaetzen stehen als eine Zeile mit der Gesamtmenge.
 *
 * <p>Eigene Funktion, keine der 26.3-Umstellung: gefragt wird nur der eigene Schalter ({@link FeatureGate#chestValue()}). Gelesen wird beim Oeffnen jeden Tick, bis die Plaetze
 * gefuellt sind, danach alle zehn Ticks; den Wert eines Stuecks rechnet der Rechner nur neu, wenn im Platz ein anderes Stueck liegt oder die Preise alt sind (zehn Sekunden, ohne
 * Preis zwei) - so kostet ein Lesen bei gleichem Inhalt kaum etwas.
 */
public final class ChestValue {

    private static final int TICKS_BETWEEN_READS = 10;
    private static final int TICKS_BETWEEN_PRICE_LOADS = 200;
    /** So lange gilt der gerechnete Wert eines Stuecks; ohne Preis kuerzer, denn dann fehlen vielleicht nur die Listen, die gerade laden */
    private static final long PRICED_MILLIS = 10_000L;
    private static final long UNPRICED_MILLIS = 2_000L;
    /** Mehr Plaetze hat kein Behaelter-Fenster; was darueber liegt, wird nicht gelesen */
    private static final int MAX_SLOTS = 128;
    /**
     * "Ender Chest (3/9)" - und "Ender Chest ✦ (3/9)": Hypixel setzt bei manchen Spielern ein Zeichen vor die Klammer (so liest es Skysofts Lager-Uebersicht, {@code enderChestTitlePattern}).
     * Bis 2.9.9 verlangte die Mod "Ender Chest (" ohne etwas dazwischen und erkannte solche Seiten nie. Wie bei Skyblocker ({@code BackpackPreview}) darf zwischen dem Namen und der
     * Klammer etwas stehen, die Gross- und Kleinschreibung gilt nicht.
     */
    private static final Pattern ENDER_TITLE = Pattern.compile("^Ender Chest.*\\(\\d+/\\d+\\)", Pattern.CASE_INSENSITIVE);
    /** "Greater Backpack (Slot #3)" und "Greater Backpack ✦ (Slot #3)" */
    private static final Pattern BACKPACK_TITLE = Pattern.compile("Backpack.*\\(Slot #\\d+\\)", Pattern.CASE_INSENSITIVE);

    /** Ein Gegenstand in einem Platz: Name, Farbcode des Namens, Menge und Wert je Stueck (0 oder weniger: kein Preis) */
    record Item(int slot, String name, String colour, long amount, double unit) {
    }

    private static Object openScreen = null;
    private static String openTitle = null;
    private static boolean storage = false;
    private static volatile List<Item> items = List.of();
    private static volatile String pageTitle = "";
    private static int ticks = TICKS_BETWEEN_READS;
    private static int priceTicks = 0;
    private static boolean sawItems = false;
    private static boolean logged = false;
    private static boolean failedOnce = false;

    private static final ItemStack[] cachedStack = new ItemStack[MAX_SLOTS];
    private static final double[] cachedUnit = new double[MAX_SLOTS];
    private static final long[] cachedAt = new long[MAX_SLOTS];

    private ChestValue() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(ChestValue::tick);
    }

    // ------------------------------------------------------------------ Fragen an den Zustand

    /** Ist gerade die Seite einer Enderchest oder eines Rucksacks mit mindestens einem Gegenstand offen? */
    public static boolean active() {
        return storage && !items.isEmpty();
    }

    /** Der Titel der offenen Seite ("Ender Chest (3/9)"); leer ohne Fenster */
    public static String pageTitle() {
        return pageTitle;
    }

    // ------------------------------------------------------------------ Rechnen

    /**
     * Rein: Ist das der Titel einer Seite der Enderchest oder eines Rucksacks? Die Enderchest heisst "Ender Chest (3/9)", ein Rucksack "... Backpack (Slot #3)" - die Muster von
     * Skyblocker ({@code BackpackPreview.getStorageIndexFromTitle}); SkyHanni prueft dasselbe etwas enger. Das Fenster "Storage" mit allen Seiten zur Auswahl und "Ender Chest" ohne
     * Klammer sind keine Seite.
     */
    static boolean isStorageTitle(String title) {
        if (title == null) return false;
        String trimmed = title.trim();
        return ENDER_TITLE.matcher(trimmed).find() || BACKPACK_TITLE.matcher(trimmed).find();
    }

    /** Rein: Koennte dieser Titel zu einem Lager gehoeren, auch wenn er keine Seite ist? Dann steht beim Oeffnen eine Zeile im Log, damit man sieht, wie das Spiel ihn schreibt */
    static boolean looksLikeStorage(String title) {
        if (title == null) return false;
        String lower = title.toLowerCase(Locale.ROOT);
        return lower.contains("ender") || lower.contains("backpack") || lower.contains("storage");
    }

    /**
     * Rein: Die Liste und die Summe. Gleiche Gegenstaende (derselbe Name zum selben Wert) in mehreren Plaetzen werden zu einer Zeile mit der Gesamtmenge. Ohne Preis: nicht in der
     * Liste und nicht in der Summe, aber gezaehlt ({@code unpriced}). Sortiert nach dem Wert der Zeile, der groesste zuerst, bei gleichem Wert nach dem Namen; die Liste hat hoechstens
     * {@code limit} Zeilen, die Summe zaehlt alle.
     */
    static SackValue.Result rank(List<Item> items, int limit) {
        Map<String, Item> grouped = new LinkedHashMap<>();
        for (Item item : items) {
            if (item.amount() <= 0) continue;
            String key = item.name() + "|" + Math.round(item.unit() * 100.0);
            grouped.merge(key, item, (a, b) -> new Item(a.slot(), a.name(), a.colour(), a.amount() + b.amount(), a.unit()));
        }
        List<SackValue.Row> priced = new ArrayList<>(grouped.size());
        long total = 0L;
        int unpriced = 0;
        for (Item item : grouped.values()) {
            if (item.unit() <= 0) {
                unpriced++;
                continue;
            }
            long value = Math.round(item.unit() * item.amount());
            total += value;
            priced.add(new SackValue.Row(new SackValue.Stack(item.slot(), item.name(), item.colour(), item.amount(), List.of()), item.unit(), value));
        }
        priced.sort(Comparator.comparingLong(SackValue.Row::value).reversed().thenComparing(row -> row.stack().name()));
        int shown = Math.min(Math.max(limit, 0), priced.size());
        return new SackValue.Result(List.copyOf(priced.subList(0, shown)), total, unpriced, grouped.size());
    }

    /** Die Rechnung zur offenen Seite, oder null ohne Fenster */
    public static SackValue.Result result() {
        if (!active()) return null;
        return rank(items, ModConfig.INSTANCE.inventory.sacks.chestValue.entries);
    }

    // ------------------------------------------------------------------ Tick

    private static void tick(Minecraft client) {
        if (!FeatureGate.chestValue() || client.player == null || !GameState.Server.isSkyblock()
                || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            leave();
            return;
        }
        String title = screen.getTitle().getString().replaceAll("§.", "").trim();
        if (screen != openScreen || !title.equals(openTitle)) {
            openScreen = screen;
            openTitle = title;
            storage = isStorageTitle(title);
            pageTitle = storage ? title : "";
            // Ein Fenster, das nach Lager aussieht, aber keine Seite ist: einmal ins Log mit dem Titel und der Klasse des Fensters (Fremdfenster wie die Uebersicht von Skyblocker heissen anders)
            if (!storage && looksLikeStorage(title)) {
                ShokiMod.LOGGER.info("[ChestValue] no storage page: \"{}\" ({}) - a page is titled like \"Ender Chest (3/9)\" or \"... Backpack (Slot #3)\"", title, screen.getClass().getName());
            }
            items = List.of();
            sawItems = false;
            logged = false;
            ticks = TICKS_BETWEEN_READS;
            Arrays.fill(cachedStack, null);
            if (storage) {
                ItemValue.prefetch();
                priceTicks = 0;
            }
        }
        if (!storage) return;
        // Die Preislisten holen sich selbst nach, wenn sie alt sind; hier wird nur dafuer gesorgt, dass sie angefragt werden
        if (++priceTicks >= TICKS_BETWEEN_PRICE_LOADS) {
            priceTicks = 0;
            ItemValue.prefetch();
        }
        if (sawItems && ++ticks < TICKS_BETWEEN_READS) return;
        ticks = 0;
        try {
            read(screen);
        } catch (RuntimeException e) {
            if (!failedOnce) {
                failedOnce = true;
                ShokiMod.LOGGER.warn("[ChestValue] reading the window failed: {}", e.toString());
            }
        }
    }

    private static void leave() {
        if (openScreen == null && !storage) return;
        openScreen = null;
        openTitle = null;
        storage = false;
        pageTitle = "";
        items = List.of();
        sawItems = false;
        Arrays.fill(cachedStack, null);
    }

    // ------------------------------------------------------------------ Lesen

    private static void read(AbstractContainerScreen<?> screen) {
        EivCalculator calculator = new EivCalculator(EivLive.INSTANCE, EstimatedItemValue.options(ModConfig.INSTANCE.inventory.itemValue));
        long now = System.currentTimeMillis();
        List<Item> out = new ArrayList<>();
        int seen = 0;
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container instanceof Inventory) continue;
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            seen++;
            Item item = itemOf(calculator, stack, slot.index, now);
            if (item != null) out.add(item);
        }
        // Die Plaetze fuellen sich erst nach dem Oeffnen: noch nichts da, nichts zu lesen
        if (seen == 0) return;
        sawItems = true;
        items = List.copyOf(out);
        // Einmal je Fenster ins Log: wie viel gelesen und wie viel davon ein SkyBlock-Gegenstand war. Steht dort "0 items", passt die Kennung nicht
        if (!logged) {
            logged = true;
            ShokiMod.LOGGER.info("[ChestValue] {}: {} slots with an item, {} of them with an item id", openTitle, seen, out.size());
        }
    }

    /** Der Gegenstand hinter einem Stueck im Platz, oder null, wenn es kein SkyBlock-Gegenstand ist; der Wert wird nur neu gerechnet, wenn er nicht mehr gilt */
    private static Item itemOf(EivCalculator calculator, ItemStack stack, int slotIndex, long now) {
        EivCalculator.Subject subject = EivLive.subjectOf(stack);
        if (subject == null) return null;
        double unit;
        boolean cacheable = slotIndex >= 0 && slotIndex < MAX_SLOTS;
        if (cacheable && cachedStack[slotIndex] == stack
                && now - cachedAt[slotIndex] < (cachedUnit[slotIndex] > 0 ? PRICED_MILLIS : UNPRICED_MILLIS)) {
            unit = cachedUnit[slotIndex];
        } else {
            unit = unitOf(calculator, subject);
            if (cacheable) {
                cachedStack[slotIndex] = stack;
                cachedUnit[slotIndex] = unit;
                cachedAt[slotIndex] = now;
            }
        }
        String name = BazaarHelpers.clean(stack.getHoverName().getString());
        return new Item(slotIndex, name, ShopValues.legacyColour(SkyBlockItems.nameColour(stack)), Math.max(1, stack.getCount()), unit);
    }

    private static double unitOf(EivCalculator calculator, EivCalculator.Subject subject) {
        try {
            return calculator.calculate(subject).total();
        } catch (RuntimeException e) {
            // Ein Gegenstand mit seltsamen Daten darf das Lesen der Seite nicht brechen: er zaehlt dann als ohne Preis
            return 0.0;
        }
    }
}
