package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.BazaarIds;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.ShopPrices;
import com.shokiteufel.shokimod.util.ShopValue;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sack value: liest das Fenster eines Sacks (Fishing Sack, Mining Sack ...) und rechnet aus, was darin liegt - eine Liste der wertvollsten Posten und die Summe; den Kasten
 * links neben dem Fenster zeichnet {@code SackValueHud}.
 *
 * <p>Wunsch des Users (28.11.): "wenn man im Sack ist, soll links an der Seite eine Liste stehen mit den Items, die im Sack drin sind, von teuer nach billiger (Top 10), mit
 * einem Knopf, an dem man Insta Sell oder Sell Order einstellt, darunter eine Zeile Total Value - und wenn man über ein Item hovert, soll es im Sack aufleuchten". SkyHanni
 * kennt das als Sack-Anzeige.
 *
 * <p>Gelesen wird, was im Fenster steht: Jeder Posten im Sack hat in seiner Beschreibung eine Zeile "Stored: 31,441/155.2k" - die erste Zahl ist die Menge, die zweite das
 * Fassungsvermögen. Es gibt keine Liste bestimmter Säcke und keine bestimmter Gegenstände; ein Fenster zählt, wenn sein Titel das Wort "Sack" trägt und mindestens ein
 * Platz eine solche Zeile hat. Die Preise kommen wie bei NPC Shop Values aus {@link ShopPrices} (Basar, sonst die niedrigste BIN): beim Sofortverkauf das, was man jetzt
 * bekommt, bei der Verkaufsorder das, was die Order bringt. Eine Seite des Sacks ist ein eigenes Fenster - die Liste gilt für das, was man gerade sieht.
 *
 * <p>Eigene Funktion, keine der 26.3-Umstellung: gefragt wird nur der eigene Schalter ({@link FeatureGate#sackValue()}). Gelesen wird beim Öffnen jeden Tick, bis die Plätze
 * gefüllt sind, danach alle zehn Ticks (die Menge ändert sich, wenn man etwas herausnimmt); gerechnet wird erst, wenn der Kasten gebaut wird, nicht beim Lesen - so gilt ein
 * Wechsel der Preisart sofort.
 */
public final class SackValue {

    private static final int TICKS_BETWEEN_READS = 10;
    private static final int TICKS_BETWEEN_PRICE_LOADS = 200;
    /** "Stored: 31,441/155.2k": die erste Zahl ist die Menge im Sack */
    private static final Pattern STORED = Pattern.compile("Stored:\\s*([\\d,]+)\\s*/");
    /** Das Wort "Sack" im Titel - auch "Enchanted Fishing Sack" und "Fishing Sack (Page 1/2)" */
    private static final Pattern SACK_WORD = Pattern.compile("\\bSack\\b");

    /** Ein Posten im Sack: Platz im Fenster, Name, Farbcode des Namens, Menge und die Kennungen, unter denen man seinen Preis sucht */
    public record Stack(int slot, String name, String colour, long amount, List<String> ids) {
    }

    /** Ein Posten mit Preis: der Preis je Stück und der Wert des ganzen Postens */
    public record Row(Stack stack, double unit, long value) {
    }

    /** Das Ergebnis: die wertvollsten Posten (höchstens so viele, wie gewünscht), die Summe aller bepreisten, wie viele ohne Preis blieben und wie viele Posten etwas enthielten */
    public record Result(List<Row> rows, long total, int unpriced, int stored) {
    }

    /** Woher der Preis je Stück kommt - zum Austauschen im Test; 0 oder weniger: kein Preis */
    @FunctionalInterface
    interface Prices {
        double unit(List<String> ids);

        /** Je Stück im Mittel, wenn man {@code amount} Stück verkauft; ohne eigene Rechnung dasselbe wie für eines */
        default double unit(List<String> ids, long amount) {
            return unit(ids);
        }
    }

    /** Die echten Preise: mit der Menge, denn beim Sofortverkauf reicht der höchste Auftrag nur für seine */
    static Prices pricesFrom(ShopValue.Prices shop) {
        return new Prices() {
            @Override
            public double unit(List<String> ids) {
                return shop.valueOfItem(ids);
            }

            @Override
            public double unit(List<String> ids, long amount) {
                return shop.valueOfStack(ids, amount);
            }
        };
    }

    private static Object openScreen = null;
    private static String openTitle = null;
    private static boolean sack = false;
    private static volatile List<Stack> stacks = List.of();
    private static int ticks = TICKS_BETWEEN_READS;
    private static int priceTicks = 0;
    private static boolean sawItems = false;
    private static boolean logged = false;
    private static boolean failedOnce = false;

    private SackValue() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(SackValue::tick);
    }

    // ------------------------------------------------------------------ Fragen an den Zustand

    /** Ist gerade das Fenster eines Sacks mit mindestens einem Posten offen? */
    public static boolean active() {
        return sack && !stacks.isEmpty();
    }

    /** Die Posten des offenen Sacks, wie sie zuletzt gelesen wurden; leer, solange noch nicht gelesen wurde */
    public static List<Stack> stacks() {
        return stacks;
    }

    // ------------------------------------------------------------------ Rechnen

    /**
     * Rein: Ist das der Titel eines Sack-Fensters? Das Wort "Sack" im Titel; "Sack of Sacks" (das Menü, aus dem man einen Sack wählt) ist keines. Ob wirklich Posten
     * darin liegen, entscheidet erst das Lesen der Plätze.
     */
    static boolean isSackTitle(String title) {
        if (title == null) return false;
        String trimmed = title.trim();
        if (trimmed.isEmpty() || trimmed.toLowerCase(Locale.ROOT).contains("sacks")) return false;
        return SACK_WORD.matcher(trimmed).find();
    }

    /** Rein: Die Menge aus den Zeilen der Beschreibung ("Stored: 31,441/155.2k" -> 31441), oder -1, wenn keine Zeile "Stored:" da ist */
    static long storedOf(List<String> lore) {
        if (lore == null) return -1;
        for (String line : lore) {
            Matcher m = STORED.matcher(line);
            if (!m.find()) continue;
            try {
                return Long.parseLong(m.group(1).replace(",", ""));
            } catch (NumberFormatException e) {
                return -1;
            }
        }
        return -1;
    }

    /**
     * Rein: Die Liste und die Summe. Posten ohne Inhalt (Menge 0) zählen nicht; einer mit Inhalt, aber ohne Preis kommt nicht in die Liste und nicht in die Summe, wird aber
     * gezählt ({@code unpriced}) - der Kasten sagt es, damit eine zu kleine Summe nicht als die ganze gilt. Sortiert nach dem Wert des Postens, der größte zuerst; bei gleichem
     * Wert nach dem Namen, damit die Reihenfolge nicht von Bild zu Bild wechselt. Die Liste hat höchstens {@code limit} Zeilen, die Summe zählt alle.
     */
    static Result rank(List<Stack> stacks, Prices prices, int limit) {
        List<Row> priced = new ArrayList<>(stacks.size());
        long total = 0L;
        int unpriced = 0;
        int stored = 0;
        for (Stack stack : stacks) {
            if (stack.amount() <= 0) continue;
            stored++;
            double unit = prices.unit(stack.ids(), stack.amount());
            if (unit <= 0) {
                unpriced++;
                continue;
            }
            long value = Math.round(unit * stack.amount());
            total += value;
            priced.add(new Row(stack, unit, value));
        }
        priced.sort(Comparator.comparingLong(Row::value).reversed().thenComparing(row -> row.stack().name()));
        int shown = Math.min(Math.max(limit, 0), priced.size());
        return new Result(List.copyOf(priced.subList(0, shown)), total, unpriced, stored);
    }

    /** Die Rechnung zum offenen Sack in der gewählten Preisart, oder null ohne Fenster */
    public static Result result() {
        if (!active()) return null;
        ModConfig.SackValueCategory c = ModConfig.INSTANCE.inventory.sacks.sackValue;
        ShopPrices prices = ShopPrices.forSacks(c.mode == ModConfig.SackValueMode.SELL_ORDER);
        return rank(stacks, pricesFrom(prices), c.entries);
    }

    // ------------------------------------------------------------------ Tick

    private static void tick(Minecraft client) {
        if (!(FeatureGate.sackValue() || FeatureGate.sackOverview()) || client.player == null || !GameState.Server.isSkyblock()
                || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            leave();
            return;
        }
        String title = screen.getTitle().getString();
        if (screen != openScreen || !title.equals(openTitle)) {
            openScreen = screen;
            openTitle = title;
            sack = isSackTitle(title);
            stacks = List.of();
            sawItems = false;
            logged = false;
            ticks = TICKS_BETWEEN_READS;
            if (sack) {
                ItemValue.prefetch();
                priceTicks = 0;
            }
        }
        if (!sack) return;
        // Die Preislisten holen sich selbst nach, wenn sie alt sind; hier wird nur dafür gesorgt, dass sie angefragt werden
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
                ShokiMod.LOGGER.warn("[SackValue] reading the sack window failed: {}", e.toString());
            }
        }
    }

    private static void leave() {
        hoverSlot = -1;
        if (openScreen == null && !sack) return;
        openScreen = null;
        openTitle = null;
        sack = false;
        stacks = List.of();
        sawItems = false;
    }

    // ------------------------------------------------------------------ Aufleuchten

    /** Die Farbe, in der der Posten aufleuchtet, auf den man in der Liste zeigt: dasselbe Grün wie bei NPC Shop Values, das Feld gleichmäßig gefüllt */
    private static final int HIGHLIGHT = 0xFF55FF55;

    /** Der Platz im Sack, auf dessen Zeile in der Liste der Zeiger gerade liegt, oder -1 */
    private static volatile int hoverSlot = -1;

    /** Vom Kasten gesetzt, in jedem Bild: auf welchen Posten die Zeile unter dem Zeiger zeigt (-1: auf keinen) */
    public static void setHoverSlot(int slot) {
        hoverSlot = slot;
    }

    public static int hoverSlot() {
        return hoverSlot;
    }

    /**
     * Vom Einsprung in {@code extractSlot} gerufen, kurz bevor das Stück im Platz gezeichnet wird ({@code SlotBackgroundMixin}): Der Posten, auf dessen Zeile man in der Liste
     * zeigt, bekommt ein gleichmäßig gefülltes Feld dahinter - so findet man ihn im Sack. Ohne Zeiger auf einer Zeile kostet der Aufruf je Platz einen Zahlenvergleich. Nur
     * Plätze des Sacks, nicht die des eigenen Inventars.
     */
    public static void onSlot(GuiGraphicsExtractor graphics, Slot slot) {
        int wanted = hoverSlot;
        if (wanted < 0 || slot.index != wanted || slot.container instanceof Inventory || !sack) return;
        graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, HIGHLIGHT);
    }

    // ------------------------------------------------------------------ Lesen

    private static void read(AbstractContainerScreen<?> screen) {
        List<Stack> out = new ArrayList<>();
        int items = 0;
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container instanceof Inventory) continue;
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            items++;
            Stack read = stackOf(stack, slot.index);
            if (read != null) out.add(read);
        }
        // Die Plätze füllen sich erst nach dem Öffnen: noch nichts da, nichts zu lesen
        if (items == 0) return;
        sawItems = true;
        stacks = List.copyOf(out);
        // Sack overview merkt sich den Inhalt dieses Sacks (dieser Seite) für die Liste im Tooltip von "Sell Sacks Now"
        if (sack) SackOverview.update(openTitle, stacks);
        // Einmal je Fenster ins Log: wie viel gelesen und wie viel davon eine Zeile "Stored:" hatte. Steht dort "0 with a Stored line", passt der Wortlaut nicht
        if (!logged) {
            logged = true;
            ShokiMod.LOGGER.info("[SackValue] {}: {} items, {} with a Stored line", openTitle, items, out.size());
            // Dazu die erste Kennung je Posten, nach der der Preis gesucht wird: Trägt ein Item im Sack die Kennung eines anderen (Whale Bait als COMMON_HOOK), sieht man es hier
            StringBuilder firstIds = new StringBuilder();
            for (Stack s : out) {
                if (firstIds.length() > 0) firstIds.append(", ");
                firstIds.append(s.name()).append('=').append(s.ids().isEmpty() ? "?" : s.ids().get(0));
                if (firstIds.length() > 700) break;
            }
            ShokiMod.LOGGER.info("[SackValue] {}: first price ids: {}", openTitle, firstIds);
        }
    }

    // ------------------------------------------------------------------ Stück -> Posten

    /**
     * Rein: Ein Edelstein im Edelstein-Sack als Posten in Fine, oder null, wenn das Stück keiner der Stufen Rough, Flawed und Fine ist. Die Zeile "Stored:" nennt im Edelstein-Sack die Rough-Gesamtzahl
     * einer Sorte, und zwar für jeden Filter (None, Rough, Flawed, Fine) dieselbe - nur das Symbol wechselt. Bis 2.9.18 wurde die Zahl bei Filter "Fine" mit dem Fine-Preis mal genommen: 128 Millionen
     * "Fine Aquamarine" für 4914 Mrd. (Meldung des Users 4.12.). Jetzt zählt der Posten in ganzen Fine, wie Hypixel ihn beim Verkaufen nennt ("20,040x Fine Aquamarine Gemstone"): Menge durch 6.400,
     * Name und Kennung der Fine-Stufe, Farbe Blau. Weniger als ein Fine ergibt die Menge 0 (der Posten steht dann nicht in der Liste).
     */
    static Stack fineGem(int slotIndex, String itemId, String name, long storedRough) {
        String fineId = ItemValue.fineGemId(itemId, name);
        if (fineId == null) return null;
        return new Stack(slotIndex, ItemValue.fineGemName(fineId), "§9", ItemValue.fineCountOfRough(storedRough), List.of(fineId));
    }

    /** Der Posten hinter einem Stück im Fenster (auf dem Platz mit dieser Nummer), oder null, wenn es keine Zeile "Stored:" hat (Knöpfe, Glasscheiben, Seitenpfeile) */
    static Stack stackOf(ItemStack stack, int slotIndex) {
        long amount = storedOf(SkyBlockItems.loreOf(stack));
        if (amount < 0) return null;
        String name = BazaarHelpers.clean(stack.getHoverName().getString());
        // Im Edelstein-Sack nennt "Stored:" die Rough-Gesamtzahl, welcher Filter auch gewählt ist: Der Posten zählt in ganzen Fine
        Stack gem = fineGem(slotIndex, SkyBlockItems.idOf(stack), name, amount);
        if (gem != null) return gem;
        // Erst die Kennung des Stücks, dann was der Name hergibt: Hat die Kennung keinen Preis, kann es der Name noch haben
        Set<String> ids = new LinkedHashSet<>();
        String id = SkyBlockItems.idOf(stack);
        if (id != null) ids.addAll(SkyBlockItems.priceCandidates(id));
        ids.addAll(BazaarIds.candidates(name));
        return new Stack(slotIndex, name, ShopValues.legacyColour(SkyBlockItems.nameColour(stack)), amount, List.copyOf(ids));
    }
}
