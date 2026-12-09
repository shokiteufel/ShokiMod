package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.util.TextCodes;
import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.SkyBlockItems;
import com.shokiteufel.shokimod.util.TextCache;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Stats tuning (Inventory > Stats tuning, seit 2.10.16): Im Fenster "Stats Tuning" steht bei jedem Wert eine kleine Zahl mit den Punkten, die man darin hat, und bei dem Gegenstand, der die
 * freien Punkte nennt, deren Zahl.
 *
 * <p>Wunsch des Users (5.12.): "in SH ist ein Tuning Overlay, der zeigt an, wie viele Punkte man pro Stat verteilt hat und wie viele man noch frei hat; einmal gucken, wie das bei SH heißt und
 * kopieren". <b>SkyHanni</b> hat es als "Stats Tuning" mit der Einstellung "Tuning Points" ({@code features/inventory/StatsTuning.kt}, {@code points}): die Punkte je Wert, aus der Zeile
 * "Stat has: N points" der Beschreibung. <b>Skyblocker</b> zeigt dasselbe und dazu die <b>freien</b> Punkte ({@code StatsTuningAdder}, Slot-Text "Stats Tuning": "Displays your assigned and
 * unassigned tuning points"), aus der Zeile "Unassigned Points: N!!!". Übernommen ist beides; SkyHannis drei weitere Einstellungen (die Werte im Thaumaturgy-Fenster, die gewählte Vorlage
 * hervorheben, die Werte der Vorlagen) fehlen.
 *
 * <p><b>Erkennung:</b> Das Fenster ist das, dessen Titel mit "Stats Tuning" anfängt (SkyHanni: gleich, Skyblocker: beginnt mit). Ein Platz mit einer Zeile "Stat has: N point(s)" ist ein Wert,
 * einer mit "Unassigned Points: N" nennt die freien Punkte; die Zeilen stehen ohne Farbcodes da ({@link SkyBlockItems#loreOf}). Gerechnet wird je Platz nur, wenn dort ein anderes Stück liegt
 * als beim letzten Mal. Eine Null steht nur mit der Einstellung "Show zero" da (Skyblocker blendet sie aus, SkyHanni zeigt sie).
 *
 * <p>Eigene Funktion, keine der 26.3-Umstellung ({@link FeatureGate#statsTuning()}), von Haus aus aus.
 */
public final class StatsTuning {

    static final String TITLE = "Stats Tuning";
    /** Beschreibungszeile eines Wertes ohne Farbcodes: "Stat has: 3 points", bei einem Punkt "Stat has: 1 point" (SkyHanni und Skyblocker) */
    private static final Pattern ASSIGNED = Pattern.compile("^Stat has:\\s*(\\d+)\\s*points?\\b.*$");
    /** Beschreibungszeile mit den freien Punkten ohne Farbcodes: "Unassigned Points: 5!!!" (Skyblocker; die Ausrufezeichen sind nicht nötig) */
    private static final Pattern FREE = Pattern.compile("^Unassigned Points:\\s*(\\d+)\\b.*$");

    /** Die Punkte im Wert: weiß wie die Menge eines Stapels (SkyHanni); die freien in Gold, damit man sie von denen im Wert unterscheidet */
    static final int COLOUR_ASSIGNED = 0xFFFFFFFF;
    static final int COLOUR_FREE = 0xFFFFAA00;

    /** Mehr Plätze hat kein Fenster samt Inventar */
    private static final int MAX_SLOTS = 256;
    /** Die fertigen Texte "0" bis "999", damit beim Zeichnen kein Text entsteht; größer wird eine Zahl hier nicht */
    private static final String[] TEXT = buildText();
    /** Dieselbe Lage und Größe wie bei Heart perks, Book level und Pet level number */
    private static final float SCALE = 0.75f;
    private static final float RIGHT_EDGE = 17.0f;
    private static final float TOP = 10.5f;
    /** Wie viele gelesene Plätze je Öffnen des Fensters ins Log kommen: genug, um das Muster der Beschreibung zu sehen */
    private static final int LOG_READS = 4;

    /** Das Ergebnis für einen Platz: die Punkte im Wert und die freien (je -1, wenn die Zeile fehlt) */
    record Read(int assigned, int free) {
        static final Read NONE = new Read(-1, -1);
    }

    /** Was in den Platz geschrieben wird: der Text und seine Farbe (ARGB) */
    record Shown(String text, int colour) {
    }

    private static volatile boolean active = false;
    private static int loggedReads = 0;
    private static final ItemStack[] stackAt = new ItemStack[MAX_SLOTS];
    private static final Read[] readAt = new Read[MAX_SLOTS];

    private StatsTuning() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(StatsTuning::tick);
    }

    private static ModConfig.StatsTuningCategory cfg() {
        return ModConfig.INSTANCE.inventory.statsTuning;
    }

    private static String[] buildText() {
        String[] out = new String[1000];
        for (int i = 0; i < out.length; i++) out[i] = Integer.toString(i);
        return out;
    }

    // ------------------------------------------------------------------ rein

    /** Rein: Ist das der Titel des Fensters? (ohne Farbcodes, er darf mit "Stats Tuning" anfangen) */
    static boolean isTuningTitle(String title) {
        if (title == null) return false;
        return TextCodes.strip(title).trim().startsWith(TITLE);
    }

    /** Rein: Die Punkte aus den Zeilen einer Beschreibung (ohne Farbcodes); je -1, wenn die Zeile fehlt. Eine Zahl, die kein int ist, zählt als fehlend */
    static Read read(List<String> lore) {
        if (lore == null || lore.isEmpty()) return Read.NONE;
        int assigned = -1;
        int free = -1;
        for (String raw : lore) {
            if (raw == null) continue;
            String line = raw.trim();
            if (assigned < 0) {
                Matcher m = ASSIGNED.matcher(line);
                if (m.matches()) {
                    assigned = number(m.group(1));
                    continue;
                }
            }
            if (free < 0) {
                Matcher m = FREE.matcher(line);
                if (m.matches()) free = number(m.group(1));
            }
        }
        return assigned < 0 && free < 0 ? Read.NONE : new Read(assigned, free);
    }

    private static int number(String digits) {
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Rein: Der Text zu einer Punktzahl, oder null: bei einer fehlenden Zahl (unter null) und bei einer Null, solange {@code showZero} nicht an ist */
    static String textOf(int value, boolean showZero) {
        if (value < 0 || (value == 0 && !showZero)) return null;
        return value < TEXT.length ? TEXT[value] : Integer.toString(value);
    }

    /**
     * Rein: Was in den Platz kommt, oder null. Die Punkte im Wert gehen vor den freien (ein Platz sagt in der Regel nur eines von beiden); jedes hat seine eigene Einstellung.
     */
    static Shown shown(Read read, boolean showAssigned, boolean showFree, boolean showZero) {
        if (read == null) return null;
        if (showAssigned) {
            String text = textOf(read.assigned(), showZero);
            if (text != null) return new Shown(text, COLOUR_ASSIGNED);
        }
        if (showFree) {
            String text = textOf(read.free(), showZero);
            if (text != null) return new Shown(text, COLOUR_FREE);
        }
        return null;
    }

    // ------------------------------------------------------------------ Tick

    private static void tick(Minecraft client) {
        boolean now = FeatureGate.statsTuning() && client.player != null && GameState.Server.isSkyblock()
                && client.gui.screen() instanceof AbstractContainerScreen<?> screen && isTuningTitle(screen.getTitle().getString());
        if (now && !active) {
            loggedReads = 0;
            ShokiMod.LOGGER.info("[StatsTuning] window opened");
        }
        active = now;
    }

    // ------------------------------------------------------------------ Zeichnen

    /** Das Ergebnis für das Stück in diesem Platz, aus dem Zwischenspeicher, solange es dasselbe Stück ist */
    private static Read readOf(Slot slot) {
        int index = slot.index;
        if (index < 0 || index >= MAX_SLOTS) return Read.NONE;
        ItemStack stack = slot.getItem();
        if (stack.isEmpty()) return Read.NONE;
        if (stackAt[index] != stack) {
            stackAt[index] = stack;
            Read read = read(SkyBlockItems.loreOf(stack));
            readAt[index] = read;
            // Die ersten gelesenen Plätze je Öffnen ins Log: So sieht man, ob und wie die Zeilen der Beschreibung ankommen
            if (read != Read.NONE && loggedReads < LOG_READS) {
                loggedReads++;
                ShokiMod.LOGGER.info("[StatsTuning] slot {} '{}': assigned {}, free {}", index, stack.getHoverName().getString(), read.assigned(), read.free());
            }
        }
        return readAt[index] == null ? Read.NONE : readAt[index];
    }

    /** Vom Einsprung gerufen, nachdem das Stück gezeichnet ist ({@code SlotBackgroundMixin}): die Punkte unten rechts im Platz. Außerhalb des Fensters kostet der Aufruf eine Abfrage. */
    public static void onSlotDrawn(GuiGraphicsExtractor graphics, Slot slot) {
        if (!active || slot.container instanceof Inventory) return;
        ModConfig.StatsTuningCategory c = cfg();
        Shown shown = shown(readOf(slot), c.assigned, c.free, c.showZero);
        if (shown == null) return;
        Font font = Minecraft.getInstance().font;
        graphics.pose().pushMatrix();
        graphics.pose().translate(slot.x + RIGHT_EDGE - TextCache.breite(font, shown.text()) * SCALE, slot.y + TOP);
        graphics.pose().scale(SCALE, SCALE);
        graphics.text(font, shown.text(), 0, 0, shown.colour(), true);
        graphics.pose().popMatrix();
    }
}
