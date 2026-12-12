package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.scanner.PetState;
import com.shokiteufel.shokimod.util.PetIcons;

import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The active pet: image, name, level and whatever goes beyond that.
 *
 * Which parts appear, in which order and whether side by side or one below the other
 * is set by the builder (/shoki pet). The order comes from the setting and
 * not from the source code - whoever wants to move the name before the level should be able
 * to do so without someone rebuilding the mod.
 *
 * The progress is only known to the pet menu (see {@link PetState}); if it has never been
 * open, only what the swap message in chat yielded is shown here. The image is
 * remembered beyond the end of the game ({@link PetIcons}).
 */
public final class PetHud {

    private static final int LABEL_COLOUR = HudColours.GOLD;
    private static final int VALUE_COLOUR = HudColours.WHITE;
    /** The star after the overflow levels, as the mods put it in the game */
    private static final String STAR = "⭐";

    /** The parts the panel is made of */
    public enum Part {
        ICON("Icon"),
        LEVEL("Level"),
        OVERFLOW_LEVEL("Overflow level"),
        NAME("Name"),
        OVERFLOW_XP("Overflow XP"),
        HELD_ITEM("Held item"),
        PROGRESS("Progress");

        public final String label;

        Part(String label) {
            this.label = label;
        }

        public boolean enabled(ModConfig.PetHudCategory c) {
            return switch (this) {
                case ICON -> c.showIcon;
                case LEVEL -> c.showLevel;
                case OVERFLOW_LEVEL -> c.showOverflowLevel;
                case NAME -> c.showName;
                case OVERFLOW_XP -> c.showOverflowXp;
                case HELD_ITEM -> c.showHeldItem;
                case PROGRESS -> c.showProgress;
            };
        }

        public void toggle(ModConfig.PetHudCategory c) {
            switch (this) {
                case ICON -> c.showIcon = !c.showIcon;
                case LEVEL -> c.showLevel = !c.showLevel;
                case OVERFLOW_LEVEL -> c.showOverflowLevel = !c.showOverflowLevel;
                case NAME -> c.showName = !c.showName;
                case OVERFLOW_XP -> c.showOverflowXp = !c.showOverflowXp;
                case HELD_ITEM -> c.showHeldItem = !c.showHeldItem;
                case PROGRESS -> c.showProgress = !c.showProgress;
            }
        }
    }

    private PetHud() {
    }

    /** The label in front of a value - empty if it is switched off */
    private static String label(ModConfig.PetHudCategory c, String text) {
        return c.showLabels ? text : "";
    }

    private static ModConfig.PetHudCategory cfg() {
        return ModConfig.INSTANCE.inventory.pets.petHud;
    }

    /**
     * The parts in the configured order.
     *
     * Whatever is missing from the setting is added at the end: otherwise a part that a
     * later version brings along would be invisible to everyone who has already sorted once.
     */
    public static List<Part> order(ModConfig.PetHudCategory c) {
        List<Part> out = new ArrayList<>();
        if (c.order != null) {
            for (String name : c.order) {
                try {
                    Part part = Part.valueOf(name);
                    if (!out.contains(part)) out.add(part);
                } catch (IllegalArgumentException ignored) {
                    // a part that no longer exists - silently leave it out
                }
            }
        }
        for (Part part : Part.values()) {
            if (!out.contains(part)) out.add(part);
        }
        return out;
    }

    /** Save the order as it stands in the builder */
    public static void saveOrder(ModConfig.PetHudCategory c, List<Part> parts) {
        List<String> names = new ArrayList<>(parts.size());
        for (Part part : parts) names.add(part.name());
        c.order = names;
    }

    public static HudPanel build() {
        HudPanel panel = new HudPanel();
        ModConfig.PetHudCategory c = cfg();
        panel.iconScale(c.iconScale);

        if (!PetState.known()) {
            panel.pair("Pet:", "-", LABEL_COLOUR, HudColours.GRAY);
            return panel;
        }

        ItemStack bild = icon();
        boolean bildAn = c.showIcon && !bild.isEmpty();
        // Side by side means: everything written in one line, the image in front of it
        StringBuilder zeile = c.sameLine ? new StringBuilder() : null;
        boolean bildOffen = bildAn;

        for (Part part : order(c)) {
            if (!part.enabled(c)) continue;
            if (part == Part.ICON) {
                // On its own line - or one below the other, where every line stands for itself
                if (bildOffen && (c.iconPlace == ModConfig.IconPlace.OWN_LINE || !c.sameLine)) {
                    panel.icon(bild, label(c, "Pet:"), "", LABEL_COLOUR, VALUE_COLOUR);
                    bildOffen = false;
                }
                continue;
            }
            if (part == Part.PROGRESS) {
                // The bar fits in no shared line and always stands on its own
                if (zeile != null && zeile.length() > 0) {
                    bildOffen = flush(panel, c, bild, bildOffen, zeile.toString());
                    zeile.setLength(0);
                }
                addProgress(panel, c);
                continue;
            }
            // The pet item can stand below the pet instead of after it, and as an image
            // instead of as a name. Both together give the line that SkyblockAddons
            // shows: "Held Item:" and next to it the image
            if (part == Part.HELD_ITEM && (c.heldItemOwnLine || c.heldItemIcon)
                    && !PetState.heldItem().isEmpty()) {
                if (zeile != null && zeile.length() > 0) {
                    bildOffen = flush(panel, c, bild, bildOffen, zeile.toString());
                    zeile.setLength(0);
                }
                addHeldItem(panel, c);
                continue;
            }
            String text = textOf(part);
            if (text.isEmpty()) continue;
            if (zeile != null) {
                if (zeile.length() > 0) zeile.append(' ');
                zeile.append(text);
            } else {
                panel.pair(label(c, part.label + ":"), text, LABEL_COLOUR, colourOf(part));
            }
        }
        if (zeile != null && zeile.length() > 0) flush(panel, c, bild, bildOffen, zeile.toString());
        // Whoever switches everything off should still see which pet is out
        if (panel.isEmpty()) {
            panel.pair(label(c, "Pet:"), PetState.shownName(), LABEL_COLOUR, colour(PetState.rarity()));
        }
        return panel;
    }

    /**
     * Write the collected line into the panel - with image if one is still pending.
     *
     * @return whether an image is still pending afterwards
     */
    private static boolean flush(HudPanel panel, ModConfig.PetHudCategory c, ItemStack bild,
                                 boolean bildOffen, String text) {
        String vorne = label(c, "Pet:");
        if (bildOffen) {
            // At the back means: the text stands on the left, the image to the right of it
            if (c.iconPlace == ModConfig.IconPlace.RIGHT) {
                panel.icon(bild, vorne.isEmpty() ? text : vorne + " " + text, "",
                           LABEL_COLOUR, colour(PetState.rarity()));
            } else {
                panel.icon(bild, vorne, text, LABEL_COLOUR, colour(PetState.rarity()));
            }
            return false;
        }
        panel.pair(vorne, text, LABEL_COLOUR, colour(PetState.rarity()));
        return false;
    }

    /**
     * The pet item in a line of its own - optionally as an image.
     *
     * The image does not come from the pet menu: there the item only appears as a line in the
     * description, not as a slot that could be grabbed. So it is searched for
     * by its name in the item list. If nothing is found for it - or the image is
     * switched off -, the name is shown, and that is no loss either.
     */
    private static void addHeldItem(HudPanel panel, ModConfig.PetHudCategory c) {
        String name = PetState.heldItem();
        if (name.isEmpty()) return;
        String vorne = label(c, "Held Item:");

        if (c.heldItemIcon) {
            ItemStack stack = heldItemStack(name);
            if (!stack.isEmpty()) {
                // Smaller than the image of the pet, centred below it; optionally with the name next to it, flush with the name of the pet
                panel.subIcon(stack, c.heldItemIconScale, vorne, c.heldItemIconWithName ? name : "", LABEL_COLOUR, VALUE_COLOUR);
                return;
            }
        }
        // Flush with the name of the pet, not at the right edge - ShokiTeufel: "the item should be flush like the pet name"
        panel.aligned(vorne, name, LABEL_COLOUR, VALUE_COLOUR);
    }

    /** The image for the name of the pet item, or an empty stack */
    private static ItemStack heldItemStack(String name) {
        for (String id : com.shokiteufel.shokimod.util.ItemNames.idsFor(name)) {
            ItemStack stack = com.shokiteufel.shokimod.util.ItemIcons.stackFor(id);
            if (!stack.isEmpty()) return stack;
        }
        return ItemStack.EMPTY;
    }

    private static void addProgress(HudPanel panel, ModConfig.PetHudCategory c) {
        double prozent = PetState.percent();
        // A bar only makes sense as long as there is still a next level
        if (PetState.atMaxLevel() || prozent < 0) return;
        panel.bar(String.format(Locale.US, "%.1f%%", prozent),
                (int) Math.round(prozent * 10), 1000, LABEL_COLOUR, HudColours.GREEN);
        double haben = PetState.xpHave();
        double noetig = PetState.xpNeed();
        if (haben >= 0 && noetig > 0) {
            panel.pair("XP:", compact(haben) + " / " + compact(noetig), LABEL_COLOUR, VALUE_COLOUR).boldValue();
        }
    }

    /** What a part displays, or empty if there is currently nothing for it */
    private static String textOf(Part part) {
        return switch (part) {
            case LEVEL -> PetState.level() > 0 ? "[Lvl " + PetState.level() + "]" : "";
            // Level and overflow together: 200 and 332 above it become 532
            // Also display with zero overflow levels as soon as any experience at all
            // has been collected above it: otherwise it looks as if the calculation had
            // failed, when the experience is just not enough for a level yet
            case OVERFLOW_LEVEL -> PetState.overflowXp() > 0
                    ? "[" + PetState.combinedLevel() + STAR + "]" : "";
            case NAME -> PetState.shownName();
            case OVERFLOW_XP -> PetState.overflowXp() > 0
                    ? "+" + compact(PetState.overflowXp()) + " XP" : "";
            case HELD_ITEM -> PetState.heldItem();
            default -> "";
        };
    }

    private static int colourOf(Part part) {
        return switch (part) {
            case NAME -> colour(PetState.rarity());
            case OVERFLOW_XP, OVERFLOW_LEVEL -> HudColours.AQUA;
            default -> VALUE_COLOUR;
        };
    }

    /** The last seen image, otherwise the one remembered from earlier sessions */
    private static ItemStack icon() {
        ItemStack aktuell = PetState.icon();
        return aktuell.isEmpty() ? PetIcons.iconFor(PetState.key()) : aktuell;
    }

    /** 23200 reads as 23.2k, 1400000 as 1.4M */
    private static String compact(double value) {
        if (value >= 1_000_000_000d) return String.format(Locale.US, "%.1fB", value / 1_000_000_000d);
        if (value >= 1_000_000d) return String.format(Locale.US, "%.1fM", value / 1_000_000d);
        if (value >= 1_000d) return String.format(Locale.US, "%.1fk", value / 1_000d);
        return String.format(Locale.US, "%.0f", value);
    }

    /** The colour of the rarity, as in the game */
    private static int colour(String rarity) {
        ModConfig.NameColour chosen = cfg().nameColour;
        if (chosen != null && chosen != ModConfig.NameColour.AUTO) rarity = chosen.name();
        return switch (rarity.toUpperCase(Locale.ROOT)) {
            case "UNCOMMON" -> HudColours.GREEN;
            case "RARE" -> 0xFF5555FF;
            case "EPIC" -> 0xFFAA00AA;
            case "LEGENDARY" -> HudColours.GOLD;
            case "MYTHIC" -> HudColours.LIGHT_PURPLE;
            default -> HudColours.WHITE;
        };
    }
}
