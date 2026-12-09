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
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Heart perks (Inventory > Heart perks, seit 2.10.1): In den Fenstern Heart of the Mountain ({@code /hotm}) und Heart of the Forest ({@code /hotf}) werden die Perks farbig hinterlegt und tragen
 * ihre Stufe unten rechts im Platz.
 *
 * <p>Wunsch des Users (4.12.): "bei SH oder Skyblocker wurde im /hotm und /hotf die Skills highlightet und die Stufe vom Perk mit angezeigt, bitte auch übernehmen, aber vorher gucken, welche
 * Mod es genau hatte". <b>SkyHanni hat beides</b> ({@code HotxFeatures}: {@code highlightEnabledPerks} und {@code levelStackSize}); <b>Skyblocker hat nur die Stufe</b> ({@code HeartOfTheXAdder}
 * mit {@code HotmPerkLevelAdder} und {@code HotfPerkLevelAdder}); Skysoft hat nichts davon. Übernommen ist SkyHanni:
 * <ul>
 * <li><b>Hervorheben:</b> nicht freigeschaltet dunkelgrau, aktiv grün, aus rot - das Feld gleichmäßig gefüllt wie die Markierungen der anderen Hilfen ({@code WindowHighlights}).</li>
 * <li><b>Stufe:</b> gelb, nur bei einem aktiven Perk und nur, solange er nicht auf der Höchststufe ist (SkyHanni: {@code activeLevel}, leer bei 0 und bei der Höchststufe). Skyblocker zeigt die
 * Stufe immer und in Gold auf der Höchststufe; das gibt es hier als Einstellung ("Show max level", von Haus aus aus).</li>
 * </ul>
 * SkyHanni zeigt außerdem die Tokens auf dem Herzen und eine Anzeige für die wechselnden Perks; das war nicht gewünscht und fehlt.
 *
 * <p><b>Erkennung</b> (die Muster sind die von SkyHanni, {@code HotmData} und {@code HotfData}, ohne deren Liste der Perk-Namen): Ein Perk ist ein Platz, dessen erste Zeile der Beschreibung
 * "Level N/M" ist oder dessen letzte Zeile ihn als gesperrt ausweist ("Requires ...", "... Mountain!", "... Forest!", "Click to unlock!"). Aktiv ist er, wenn eine Zeile "ENABLED" oder "SELECTED"
 * lautet; Core of the Mountain und Center of the Forest haben die nicht, sie sind aktiv ab Stufe 1. Auf der Höchststufe fehlt der Teil "/M" ({@code HeartOfTheXAdder} von Skyblocker nennt das so).
 * Alles andere (das Herz selbst, Glasscheiben, Knöpfe) bekommt nichts. Gerechnet wird je Platz nur, wenn dort ein anderes Stück liegt als beim letzten Mal.
 *
 * <p>Eigene Funktion, keine der 26.3-Umstellung ({@link FeatureGate#heartPerks()}), von Haus aus aus.
 */
public final class HeartPerks {

    static final String MOUNTAIN = "Heart of the Mountain";
    static final String FOREST = "Heart of the Forest";
    /** Die erste Zeile der Beschreibung ohne Farbcodes: "Level 5/50 (123 4%)", auf der Höchststufe nur "Level 50" */
    private static final Pattern LEVEL = Pattern.compile("^Level (\\d+)(?:\\s*/\\s*(\\d+))?.*$");
    /** Die letzte Zeile eines Perks, den man noch nicht hat */
    private static final Pattern LOCKED = Pattern.compile("^(?:Requires.*|.*Mountain!|.*Forest!|Click to unlock!)$");
    private static final Pattern ENABLED = Pattern.compile("^(?:ENABLED|SELECTED)$");

    /** Gesperrt: dunkelgrau; aktiv: grün; aus: rot (SkyHanni: LorenzColor.DARK_GRAY, GREEN, RED) */
    static final int COLOUR_LOCKED = 0xFF555555;
    static final int COLOUR_ENABLED = 0xFF55FF55;
    static final int COLOUR_DISABLED = 0xFFFF5555;
    /** Die Stufe: gelb wie bei SkyHanni (§e), auf der Höchststufe Gold (wie bei Skyblocker) */
    static final int LEVEL_YELLOW = 0xFFFFFF55;
    static final int LEVEL_GOLD = 0xFFFFAA00;

    /** Mehr Plätze hat kein Fenster samt Inventar */
    private static final int MAX_SLOTS = 256;
    /** Dieselbe Lage und Größe wie bei Book level und Pet level number */
    private static final float SCALE = 0.75f;
    private static final float RIGHT_EDGE = 17.0f;
    private static final float TOP = 10.5f;

    /** Was ein Platz im Fenster ist */
    enum State { NONE, LOCKED, ENABLED, DISABLED }

    /** Das Ergebnis für einen Platz: Zustand, Stufe (0, wenn keine gelesen), und ob es die Höchststufe ist */
    record Read(State state, int level, boolean max) {
        static final Read NONE = new Read(State.NONE, 0, false);
    }

    private static volatile boolean active = false;
    private static boolean logged = false;
    private static final ItemStack[] stackAt = new ItemStack[MAX_SLOTS];
    private static final Read[] readAt = new Read[MAX_SLOTS];

    private HeartPerks() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(HeartPerks::tick);
    }

    private static ModConfig.HeartPerksCategory cfg() {
        return ModConfig.INSTANCE.inventory.heartPerks;
    }

    // ------------------------------------------------------------------ rein

    /** Rein: Ist das der Titel eines der beiden Fenster? (ohne Farbcodes) */
    static boolean isTreeTitle(String title) {
        if (title == null) return false;
        String clean = TextCodes.strip(title).trim();
        return clean.equals(MOUNTAIN) || clean.equals(FOREST);
    }

    /** Rein: Ist das der Name eines der beiden Kerne? Sie haben kein "ENABLED" und gelten ab Stufe 1 als aktiv */
    static boolean isCore(String name) {
        if (name == null) return false;
        String clean = TextCodes.strip(name).trim().toLowerCase(Locale.ROOT);
        return clean.equals("core of the mountain") || clean.equals("center of the forest");
    }

    /** Rein: Was der Platz mit diesem Namen und dieser Beschreibung (ohne Farbcodes) ist: gesperrt, aktiv, aus - oder kein Perk */
    static Read read(String name, List<String> lore) {
        if (lore == null || lore.isEmpty()) return Read.NONE;
        // Das Herz selbst und der Knopf zum Zurücksetzen sind keine Perks (bei SkyHanni heartItemPattern und resetItemPattern); ihre letzte Zeile könnte auf "Mountain!" enden
        String clean = name == null ? "" : TextCodes.strip(name).trim();
        if (clean.equals(MOUNTAIN) || clean.equals(FOREST) || clean.startsWith("Reset Heart")) return Read.NONE;
        boolean core = isCore(name);
        String last = lore.get(lore.size() - 1) == null ? "" : lore.get(lore.size() - 1).trim();
        if (!core && LOCKED.matcher(last).matches()) return new Read(State.LOCKED, 0, false);
        String first = lore.get(0) == null ? "" : lore.get(0).trim();
        Matcher m = LEVEL.matcher(first);
        if (!m.matches()) return Read.NONE;
        int level;
        try {
            level = Integer.parseInt(m.group(1));
        } catch (NumberFormatException e) {
            return Read.NONE;
        }
        boolean max = m.group(2) == null;
        boolean enabled;
        if (core) {
            enabled = level > 0;
        } else {
            enabled = false;
            for (String line : lore) {
                if (line != null && ENABLED.matcher(line.trim()).matches()) {
                    enabled = true;
                    break;
                }
            }
        }
        return new Read(enabled ? State.ENABLED : State.DISABLED, level, max);
    }

    /** Rein: Die Farbe des Feldes hinter dem Perk (ARGB), oder 0 für keine */
    static int highlightColour(State state) {
        return switch (state) {
            case LOCKED -> COLOUR_LOCKED;
            case ENABLED -> COLOUR_ENABLED;
            case DISABLED -> COLOUR_DISABLED;
            default -> 0;
        };
    }

    /**
     * Rein: Die Stufe als Text unten rechts, oder null. Nur bei einem aktiven Perk mit einer Stufe über null (SkyHanni: {@code activeLevel}); auf der Höchststufe nur, wenn {@code showMax} es will.
     */
    static String levelText(Read read, boolean showMax) {
        if (read == null || read.state() != State.ENABLED || read.level() <= 0) return null;
        if (read.max() && !showMax) return null;
        return Integer.toString(read.level());
    }

    /** Rein: Die Farbe der Stufe: gelb, auf der Höchststufe Gold */
    static int levelColour(Read read) {
        return read != null && read.max() ? LEVEL_GOLD : LEVEL_YELLOW;
    }

    // ------------------------------------------------------------------ Tick

    private static void tick(Minecraft client) {
        boolean now = FeatureGate.heartPerks() && client.player != null && GameState.Server.isSkyblock()
                && client.gui.screen() instanceof AbstractContainerScreen<?> screen && isTreeTitle(screen.getTitle().getString());
        if (now && !active && !logged) {
            logged = true;
            ShokiMod.LOGGER.info("[HeartPerks] tree window opened");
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
            readAt[index] = read(stack.getHoverName().getString(), SkyBlockItems.loreOf(stack));
        }
        return readAt[index] == null ? Read.NONE : readAt[index];
    }

    /** Vom Einsprung gerufen, kurz bevor das Stück gezeichnet wird ({@code SlotBackgroundMixin}): das Feld hinter dem Perk. Außerhalb der beiden Fenster kostet der Aufruf eine Abfrage. */
    public static void onSlot(GuiGraphicsExtractor graphics, Slot slot) {
        if (!active || slot.container instanceof Inventory || !cfg().highlight) return;
        int colour = highlightColour(readOf(slot).state());
        if (colour != 0) graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, colour);
    }

    /** Vom Einsprung gerufen, nachdem das Stück gezeichnet ist: die Stufe unten rechts im Platz */
    public static void onSlotDrawn(GuiGraphicsExtractor graphics, Slot slot) {
        if (!active || slot.container instanceof Inventory || !cfg().level) return;
        Read read = readOf(slot);
        String text = levelText(read, cfg().maxLevel);
        if (text == null) return;
        Font font = Minecraft.getInstance().font;
        graphics.pose().pushMatrix();
        graphics.pose().translate(slot.x + RIGHT_EDGE - TextCache.breite(font, text) * SCALE, slot.y + TOP);
        graphics.pose().scale(SCALE, SCALE);
        graphics.text(font, text, 0, 0, levelColour(read), true);
        graphics.pose().popMatrix();
    }
}
