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
 * Stats tuning (Inventory > Stats tuning, since 2.10.16): in the "Stats Tuning" window every stat has a small number with the points you have in it, and on the item that states the
 * free points, their number.
 *
 * <p>User's request (5 Dec): "in SH there is a tuning overlay that shows how many points you have distributed per stat and how many you still have free; have a look at what it is called in SH and
 * copy it". <b>SkyHanni</b> has it as "Stats Tuning" with the setting "Tuning Points" ({@code features/inventory/StatsTuning.kt}, {@code points}): the points per stat, from the line
 * "Stat has: N points" of the description. <b>Skyblocker</b> shows the same and additionally the <b>free</b> points ({@code StatsTuningAdder}, slot text "Stats Tuning": "Displays your assigned and
 * unassigned tuning points"), from the line "Unassigned Points: N!!!". Both are adopted; SkyHanni's three further settings (the values in the Thaumaturgy window, highlighting the
 * selected template, the values of the templates) are missing.
 *
 * <p><b>Detection:</b> the window is the one whose title begins with "Stats Tuning" (SkyHanni: equals, Skyblocker: starts with). A slot with a line "Stat has: N point(s)" is a stat,
 * one with "Unassigned Points: N" states the free points; the lines are there without color codes ({@link SkyBlockItems#loreOf}). A slot is only computed when it holds a different item
 * than last time. A zero is only shown with the setting "Show zero" (Skyblocker hides it, SkyHanni shows it).
 *
 * <p>Its own feature, not one of the 26.3 migration ({@link FeatureGate#statsTuning()}), off by default.
 */
public final class StatsTuning {

    static final String TITLE = "Stats Tuning";
    /** Description line of a stat without color codes: "Stat has: 3 points", with one point "Stat has: 1 point" (SkyHanni and Skyblocker) */
    private static final Pattern ASSIGNED = Pattern.compile("^Stat has:\\s*(\\d+)\\s*points?\\b.*$");
    /** Description line with the free points without color codes: "Unassigned Points: 5!!!" (Skyblocker; the exclamation marks are not required) */
    private static final Pattern FREE = Pattern.compile("^Unassigned Points:\\s*(\\d+)\\b.*$");

    /** The points in the stat: white like the count of a stack (SkyHanni); the free ones in gold, to tell them apart from those in the stat */
    static final int COLOUR_ASSIGNED = 0xFFFFFFFF;
    static final int COLOUR_FREE = 0xFFFFAA00;

    /** No window including the inventory has more slots */
    private static final int MAX_SLOTS = 256;
    /** The ready-made texts "0" to "999", so that no text is created while drawing; a number does not get bigger here */
    private static final String[] TEXT = buildText();
    /** The same position and size as with Heart perks, Book level and Pet level number */
    private static final float SCALE = 0.75f;
    private static final float RIGHT_EDGE = 17.0f;
    private static final float TOP = 10.5f;
    /** How many read slots per opening of the window go into the log: enough to see the pattern of the description */
    private static final int LOG_READS = 4;

    /** The result for a slot: the points in the stat and the free ones (each -1 if the line is missing) */
    record Read(int assigned, int free) {
        static final Read NONE = new Read(-1, -1);
    }

    /** What is written into the slot: the text and its color (ARGB) */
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

    // ------------------------------------------------------------------ pure

    /** Pure: is this the title of the window? (without color codes, it may start with "Stats Tuning") */
    static boolean isTuningTitle(String title) {
        if (title == null) return false;
        return TextCodes.strip(title).trim().startsWith(TITLE);
    }

    /** Pure: the points from the lines of a description (without color codes); each -1 if the line is missing. A number that is not an int counts as missing */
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

    /** Pure: the text for a point count, or null: for a missing number (below zero) and for a zero as long as {@code showZero} is not on */
    static String textOf(int value, boolean showZero) {
        if (value < 0 || (value == 0 && !showZero)) return null;
        return value < TEXT.length ? TEXT[value] : Integer.toString(value);
    }

    /**
     * Pure: what goes into the slot, or null. The points in the stat take precedence over the free ones (a slot usually states only one of the two); each has its own setting.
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

    // ------------------------------------------------------------------ Drawing

    /** The result for the item in this slot, from the cache as long as it is the same item */
    private static Read readOf(Slot slot) {
        int index = slot.index;
        if (index < 0 || index >= MAX_SLOTS) return Read.NONE;
        ItemStack stack = slot.getItem();
        if (stack.isEmpty()) return Read.NONE;
        if (stackAt[index] != stack) {
            stackAt[index] = stack;
            Read read = read(SkyBlockItems.loreOf(stack));
            readAt[index] = read;
            // The first slots read per opening go into the log: that way you can see whether and how the lines of the description arrive
            if (read != Read.NONE && loggedReads < LOG_READS) {
                loggedReads++;
                ShokiMod.LOGGER.info("[StatsTuning] slot {} '{}': assigned {}, free {}", index, stack.getHoverName().getString(), read.assigned(), read.free());
            }
        }
        return readAt[index] == null ? Read.NONE : readAt[index];
    }

    /** Called from the hook after the item has been drawn ({@code SlotBackgroundMixin}): the points at the bottom right of the slot. Outside the window the call costs one check. */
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
