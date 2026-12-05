package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.ChocolateFactoryStats.Data;
import com.shokiteufel.shokimod.handler.ChocolateFactoryStats.Groups;
import com.shokiteufel.shokimod.handler.ChocolateFactoryStats.Window;
import com.shokiteufel.shokimod.util.SkyBlockItems;
import com.shokiteufel.shokimod.util.TextCache;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Chocolate Factory stats (Inventory > Chocolate Factory, seit 2.10.17): im Fenster {@code /cf} ein Kasten mit der Schokolade, dem Prestige, der Produktion je Sekunde bis Tag, dem
 * Multiplikator, dem Barn, den Ladungen des Time Towers, dem Platz im Leaderboard und dem Rabbit Hitman (Eier zum Abholen, offene Plaetze, Wartezeiten).
 *
 * <p>Wunsch des Users (5.12.): "in der Chocolate Factory sollen auch die Zahlen angezeigt werden wie bei SH: wie viel Tower Charges man hat, wie viele Hitmans man aufsammeln kann etc.,
 * alles von SH". Das ist SkyHannis "Chocolate Factory Stats" ({@code CFStats}); Skyblocker hat nichts davon in dieser Form (sein {@code ChocolateFactorySolver} faerbt die Upgrades, der
 * {@code TimeTowerReminder} erinnert an den Time Tower). Das Lesen und Rechnen steht in {@link ChocolateFactoryStats}; hier das Fenster und die Plaetze.
 *
 * <p><b>Gelesen</b> wird in den Fenstern "Chocolate Factory" (jeder Platz, den ein Muster trifft - keine festen Platznummern) und "Rabbit Hitman" (die Eier); in "Hoppity" und "Chocolate
 * Factory Milestones" bleibt der Kasten mit dem letzten Stand stehen (SkyHanni: {@code chocolateFactoryPaused}). Je Platz wird nur neu gelesen, wenn dort ein anderes Stueck liegt. Der
 * Stand wird nicht gespeichert: Ausser im Fenster zeigt der Kasten nichts, und im Fenster ist er frisch.
 *
 * <p>Eigene Funktion, keine der 26.3-Umstellung ({@link FeatureGate#chocolateFactory()}), von Haus aus aus.
 */
public final class ChocolateFactory {

    /** Mehr Plaetze hat kein Fenster samt Inventar */
    private static final int MAX_SLOTS = 256;
    /** Wie viele erkannte Plaetze je Oeffnen ins Log kommen */
    private static final int LOG_HITS = 6;
    /**
     * Wie viele Plaetze je Oeffnen mit ihrer ganzen Beschreibung ins Log kommen (Meldung des Users, 5.12.: "wird nichts angezeigt, obwohl 3 Hitman eingesammelt werden koennen"): Der Wortlaut der
     * Zeilen stammt aus den Mustern von SkyHanni, nicht aus einem eigenen Mitschnitt - so steht er beim naechsten Mal im Log, auch wenn ein Muster nicht trifft.
     */
    private static final int LOG_DUMPS = 10;
    /** Dieselbe Lage und Groesse wie bei Heart perks, Book level und Pet level number */
    private static final float SCALE = 0.75f;
    private static final float RIGHT_EDGE = 17.0f;
    private static final float TOP = 10.5f;
    private static final Pattern DUMP_NAME = Pattern.compile("(?i).*(chocolate|hitman|time tower|barn|leaderboard|production|prestige).*");

    private static final Data DATA = new Data();
    private static volatile Window window = Window.NONE;
    private static Screen lastScreen;
    private static int loggedHits = 0;
    private static int dumps = 0;
    private static final boolean[] dumpedAt = new boolean[MAX_SLOTS];
    private static final ItemStack[] stackAt = new ItemStack[MAX_SLOTS];
    private static final ItemStack[] tipStackAt = new ItemStack[MAX_SLOTS];
    private static final ChocolateFactoryStats.Tip[] tipAt = new ChocolateFactoryStats.Tip[MAX_SLOTS];

    private ChocolateFactory() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(ChocolateFactory::tick);
    }

    private static ModConfig.ChocolateFactoryCategory cfg() {
        return ModConfig.INSTANCE.inventory.chocolateFactory;
    }

    // ------------------------------------------------------------------ Tick

    private static void tick(Minecraft client) {
        Window now = Window.NONE;
        Screen screen = client.gui.screen();
        if (FeatureGate.chocolateFactory() && client.player != null && GameState.Server.isSkyblock() && screen instanceof AbstractContainerScreen<?> container) {
            now = ChocolateFactoryStats.windowOf(container.getTitle().getString());
            // In den beiden Fenstern, die den Stand nur weiterzeigen, wird nicht gelesen: Ihre Plaetze gehoeren nicht zur Fabrik
            if (now == Window.FACTORY || now == Window.HITMAN) scan(container, now, screen);
        }
        if (client.player == null && DATA.any()) DATA.reset();
        if (now != window) {
            if (now == Window.FACTORY || now == Window.HITMAN) {
                loggedHits = 0;
                dumps = 0;
                Arrays.fill(dumpedAt, false);
                ShokiMod.LOGGER.info("[ChocolateFactory] window opened: {}", now);
            }
            if (window == Window.FACTORY && now != Window.FACTORY) {
                // Beim Verlassen, was gelesen wurde: So sieht man, ob und welche Muster getroffen haben
                ShokiMod.LOGGER.info("[ChocolateFactory] window closed, read: {}", DATA.summary());
            }
            window = now;
        }
    }

    private static void scan(AbstractContainerScreen<?> container, Window w, Screen screen) {
        // Ein neues Fenster: Die gemerkten Stuecke gehoeren zum alten
        if (screen != lastScreen) {
            Arrays.fill(stackAt, null);
            lastScreen = screen;
        }
        long now = System.currentTimeMillis();
        List<Slot> slots = container.getMenu().slots;
        for (int i = 0; i < slots.size() && i < MAX_SLOTS; i++) {
            Slot slot = slots.get(i);
            if (slot.container instanceof Inventory) continue;
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) {
                stackAt[i] = null;
                continue;
            }
            if (stackAt[i] == stack) continue;
            stackAt[i] = stack;
            String name = stack.getHoverName().getString();
            List<String> lore = SkyBlockItems.loreOf(stack);
            boolean hit = ChocolateFactoryStats.apply(DATA, w, name, lore, now);
            if (hit && loggedHits < LOG_HITS) {
                loggedHits++;
                ShokiMod.LOGGER.info("[ChocolateFactory] slot {} '{}' read", i, name);
            }
            // Die Plaetze, die zur Fabrik gehoeren, mit ihrer ganzen Beschreibung: je Platz einmal je Oeffnen
            if (dumps < LOG_DUMPS && !dumpedAt[i] && DUMP_NAME.matcher(name).matches()) {
                dumpedAt[i] = true;
                dumps++;
                String text = String.join(" | ", lore);
                ShokiMod.LOGGER.info("[ChocolateFactory] dump slot {} '{}' ({}): {}", i, name, hit ? "read" : "NOT read", text.length() > 900 ? text.substring(0, 900) + "..." : text);
            }
        }
    }

    // ------------------------------------------------------------------ Fuer den Kasten

    /** Steht der Kasten jetzt? In der Fabrik und den beiden Fenstern, die ihren Stand weiterzeigen, sobald etwas gelesen ist */
    public static boolean showing() {
        Window w = window;
        return (w == Window.FACTORY || w == Window.PAUSED) && DATA.any();
    }

    /** Die Zeilen des Kastens, jetzt; eine leere Zeile ist eine Leerzeile */
    public static List<String> lines() {
        ModConfig.ChocolateFactoryCategory c = cfg();
        return ChocolateFactoryStats.lines(DATA, System.currentTimeMillis(), new Groups(c.production, c.barn, c.timeTower, c.leaderboard, c.hitman));
    }

    // ------------------------------------------------------------------ Zahlen auf den Icons

    /**
     * Vom Einsprung gerufen, nachdem das Stueck gezeichnet ist ({@code SlotBackgroundMixin}): die Zahl unten rechts im Platz - bei einem Mitarbeiter seine Stufe in der Farbe seines Ranges, bei einem
     * Upgrade die Stufe, auf der hoechsten Stufe ein gruenes Haekchen (SkyHanni: "Show Stack Sizes"). Nur im Fenster der Fabrik; je Platz wird nur neu gelesen, wenn dort ein anderes Stueck liegt.
     */
    public static void onSlotDrawn(GuiGraphicsExtractor graphics, Slot slot) {
        if (window != Window.FACTORY || slot.container instanceof Inventory || !cfg().iconNumbers) return;
        int index = slot.index;
        if (index < 0 || index >= MAX_SLOTS) return;
        ItemStack stack = slot.getItem();
        if (stack.isEmpty()) return;
        if (tipStackAt[index] != stack) {
            tipStackAt[index] = stack;
            tipAt[index] = ChocolateFactoryStats.stackTip(stack.getHoverName().getString(), SkyBlockItems.loreOf(stack));
        }
        ChocolateFactoryStats.Tip tip = tipAt[index];
        if (tip == null) return;
        Font font = Minecraft.getInstance().font;
        graphics.pose().pushMatrix();
        graphics.pose().translate(slot.x + RIGHT_EDGE - TextCache.breite(font, tip.text()) * SCALE, slot.y + TOP);
        graphics.pose().scale(SCALE, SCALE);
        graphics.text(font, tip.text(), 0, 0, tip.colour(), true);
        graphics.pose().popMatrix();
    }
}
