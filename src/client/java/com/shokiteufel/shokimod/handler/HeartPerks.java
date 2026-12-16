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
 * Heart perks (Inventory > Heart perks, since 2.10.1): in the windows Heart of the Mountain ({@code /hotm}) and Heart of the Forest ({@code /hotf}) the perks get a colored background and show
 * their level at the bottom right of the slot.
 *
 * <p>The user's request (4.12.): "in SH or Skyblocker the skills were highlighted in /hotm and /hotf and the level of the perk was shown too, please adopt that as well, but first check which
 * mod exactly had it". <b>SkyHanni has both</b> ({@code HotxFeatures}: {@code highlightEnabledPerks} and {@code levelStackSize}); <b>Skyblocker only has the level</b> ({@code HeartOfTheXAdder}
 * with {@code HotmPerkLevelAdder} and {@code HotfPerkLevelAdder}); Skysoft has none of it. SkyHanni was adopted:
 * <ul>
 * <li><b>Highlighting:</b> not unlocked dark gray, active green, off red - the field evenly filled like the highlights of the other helpers ({@code WindowHighlights}).</li>
 * <li><b>Level:</b> yellow, only for an active perk and only as long as it is not at the maximum level (SkyHanni: {@code activeLevel}, empty at 0 and at the maximum level). Skyblocker always shows the
 * level, and in gold at the maximum level; here that exists as a setting ("Show max level", off by default).</li>
 * </ul>
 * SkyHanni also shows the tokens on the heart and a display for the rotating perks; that was not requested and is missing.
 *
 * <p><b>Detection</b> (the patterns are those of SkyHanni, {@code HotmData} and {@code HotfData}, without their list of perk names): a perk is a slot whose first description line
 * is "Level N/M" or whose last line marks it as locked ("Requires ...", "... Mountain!", "... Forest!", "Click to unlock!"). It is active if a line reads "ENABLED" or "SELECTED";
 * Core of the Mountain and Center of the Forest do not have these, they are active from level 1. At the maximum level the "/M" part is missing (Skyblocker's {@code HeartOfTheXAdder} says so).
 * Everything else (the heart itself, glass panes, buttons) gets nothing. A slot is only computed when a different item is there than the last time.
 *
 * <p>A feature of its own, not part of the 26.3 migration ({@link FeatureGate#heartPerks()}), off by default.
 */
public final class HeartPerks {

    static final String MOUNTAIN = "Heart of the Mountain";
    static final String FOREST = "Heart of the Forest";
    /** The first line of the description without color codes: "Level 5/50 (123 4%)", at the maximum level only "Level 50" */
    private static final Pattern LEVEL = Pattern.compile("^Level (\\d+)(?:\\s*/\\s*(\\d+))?.*$");
    /** The last line of a perk you do not have yet */
    private static final Pattern LOCKED = Pattern.compile("^(?:Requires.*|.*Mountain!|.*Forest!|Click to unlock!)$");
    private static final Pattern ENABLED = Pattern.compile("^(?:ENABLED|SELECTED)$");

    /** Locked: dark gray; active: green; off: red (SkyHanni: LorenzColor.DARK_GRAY, GREEN, RED) */
    static final int COLOUR_LOCKED = 0xFF555555;
    static final int COLOUR_ENABLED = 0xFF55FF55;
    static final int COLOUR_DISABLED = 0xFFFF5555;
    /** The level: yellow as in SkyHanni (§e), gold at the maximum level (as in Skyblocker) */
    static final int LEVEL_YELLOW = 0xFFFFFF55;
    static final int LEVEL_GOLD = 0xFFFFAA00;

    /** No window including the inventory has more slots */
    private static final int MAX_SLOTS = 256;
    /** The same position and size as for Book level and Pet level number */
    private static final float SCALE = 0.75f;
    private static final float RIGHT_EDGE = 17.0f;
    private static final float TOP = 10.5f;

    /** What a slot in the window is */
    public enum State { NONE, LOCKED, ENABLED, DISABLED }

    /** The result for a slot: state, level (0 if none was read), and whether it is the maximum level */
    public record Read(State state, int level, boolean max) {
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

    // ------------------------------------------------------------------ pure

    /** Pure: is this the title of one of the two windows? (without color codes) */
    static boolean isTreeTitle(String title) {
        if (title == null) return false;
        String clean = TextCodes.strip(title).trim();
        return clean.equals(MOUNTAIN) || clean.equals(FOREST);
    }

    /** Pure: is this the name of one of the two cores? They have no "ENABLED" and count as active from level 1 */
    static boolean isCore(String name) {
        if (name == null) return false;
        String clean = TextCodes.strip(name).trim().toLowerCase(Locale.ROOT);
        return clean.equals("core of the mountain") || clean.equals("center of the forest");
    }

    /** Pure: what the slot with this name and this description (without color codes) is: locked, active, off - or not a perk */
    public static Read read(String name, List<String> lore) {
        if (lore == null || lore.isEmpty()) return Read.NONE;
        // The heart itself and the reset button are not perks (in SkyHanni heartItemPattern and resetItemPattern); their last line could end in "Mountain!"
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

    /** Pure: the color of the field behind the perk (ARGB), or 0 for none */
    static int highlightColour(State state) {
        return switch (state) {
            case LOCKED -> COLOUR_LOCKED;
            case ENABLED -> COLOUR_ENABLED;
            case DISABLED -> COLOUR_DISABLED;
            default -> 0;
        };
    }

    /**
     * Pure: the level as text at the bottom right, or null. Only for an active perk with a level above zero (SkyHanni: {@code activeLevel}); at the maximum level only if {@code showMax} wants it.
     */
    static String levelText(Read read, boolean showMax) {
        if (read == null || read.state() != State.ENABLED || read.level() <= 0) return null;
        if (read.max() && !showMax) return null;
        return Integer.toString(read.level());
    }

    /** Pure: the color of the level: yellow, gold at the maximum level */
    static int levelColour(Read read) {
        return read != null && read.max() ? LEVEL_GOLD : LEVEL_YELLOW;
    }

    // ------------------------------------------------------------------ tick

    private static void tick(Minecraft client) {
        boolean now = FeatureGate.heartPerks() && client.player != null && GameState.Server.isSkyblock()
                && client.gui.screen() instanceof AbstractContainerScreen<?> screen && isTreeTitle(screen.getTitle().getString());
        if (now && !active && !logged) {
            logged = true;
            ShokiMod.LOGGER.info("[HeartPerks] tree window opened");
        }
        active = now;
    }

    // ------------------------------------------------------------------ drawing

    /** The result for the item in this slot, from the cache as long as it is the same item */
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

    /** Called from the injection shortly before the item is drawn ({@code SlotBackgroundMixin}): the field behind the perk. Outside the two windows the call costs one check. */
    public static void onSlot(GuiGraphicsExtractor graphics, Slot slot) {
        if (!active || slot.container instanceof Inventory || !cfg().highlight) return;
        int colour = highlightColour(readOf(slot).state());
        if (colour != 0) graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, colour);
    }

    /** Called from the injection after the item has been drawn: the level at the bottom right of the slot */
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
