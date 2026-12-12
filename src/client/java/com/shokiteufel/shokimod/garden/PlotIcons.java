package com.shokiteufel.shokimod.garden;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.function.IntFunction;

/**
 * The icons of the plots - those that one has given each plot in the "Configure Plots" window (melon, wood, emerald ...).
 *
 * <p>The user's request (28.11.): the map of the Garden Plots Widget should "look more like the Configure Plots window" (picture of the window: a grid of five by five
 * cells, in each the icon of the plot). Skyblocker does the same: the widget shows one's own icons from this window. Here they are read when one opens the window,
 * and remembered: in memory as a whole stack (so that a head with its own texture also stays correct), in the settings file as the id of the item
 * ({@code minecraft:melon_slice}), so that the map is not empty again after a restart. Whoever changes their icon opens the window again.
 *
 * <p>The window has six rows; the grid lies in the first five rows and the columns 2 to 6 (slots 2-6, 11-15, 20-24, 29-33, 38-42), in the arrangement of the plots
 * ({@link PlotGrid#MAP}): Plot 21 at the top left, the barn in the middle. The slots are derived from the user's picture, not checked in game.
 */
public final class PlotIcons {

    /** The title of the window */
    public static final String WINDOW_TITLE = "Configure Plots";
    /** The grid begins in the third column of the window (column 2, counted from zero) */
    static final int FIRST_COLUMN = 2;
    static final int WINDOW_COLUMNS = 9;
    /** A window with six rows: slots 0-53 belong to it, the rest to the inventory */
    static final int WINDOW_SLOTS = 54;
    /** This many plots (including the barn) exist */
    public static final int PLOTS = PlotGrid.SIZE * PlotGrid.SIZE;
    /** The window only counts as filled from this many occupied cells on (after opening, the stacks arrive all at once, but not in the same tick as the window) */
    static final int MIN_FILLED = 10;
    private static final int TICKS_BETWEEN_READS = 20;

    /** The whole stacks of this session, per plot (0 = barn); null where none is known */
    private static final ItemStack[] stacks = new ItemStack[PLOTS];
    private static boolean open = false;
    private static int ticks = TICKS_BETWEEN_READS;
    private static boolean logged = false;
    private static boolean failedOnce = false;

    private PlotIcons() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(PlotIcons::tick);
    }

    // ------------------------------------------------------------------ pure

    /** The slot in the window for a row (0-4) and column (0-4) of the grid */
    static int slotOf(int row, int column) {
        return row * WINDOW_COLUMNS + FIRST_COLUMN + column;
    }

    /** The number of the plot on a slot of the window, or -1 if the slot does not belong to the grid */
    static int plotOfSlot(int slot) {
        if (slot < 0) return -1;
        int row = slot / WINDOW_COLUMNS;
        int column = slot % WINDOW_COLUMNS - FIRST_COLUMN;
        return PlotGrid.plotInCell(row, column);
    }

    /** Is this the "Configure Plots" window? */
    static boolean isWindow(String title) {
        return title != null && WINDOW_TITLE.equals(title.trim());
    }

    /**
     * The ids of the items lying in the grid of the window, per plot (0 = barn); null where the slot is empty.
     *
     * @param idAtSlot the id of the item on a slot of the window, or null if it is empty
     */
    static String[] idsFrom(IntFunction<String> idAtSlot) {
        String[] ids = new String[PLOTS];
        for (int row = 0; row < PlotGrid.SIZE; row++) {
            for (int column = 0; column < PlotGrid.SIZE; column++) {
                int plot = PlotGrid.plotInCell(row, column);
                if (plot >= 0) ids[plot] = idAtSlot.apply(slotOf(row, column));
            }
        }
        return ids;
    }

    /** How many plots in {@code ids} have an icon */
    static int filled(String[] ids) {
        int n = 0;
        for (String id : ids) {
            if (id != null) n++;
        }
        return n;
    }

    /**
     * Pure: write the read ids into the stored ones. What was not read (empty slot) leaves the stored value in place.
     *
     * @return whether a stored value has changed (then it needs to be saved)
     */
    static boolean merge(String[] stored, String[] read) {
        boolean changed = false;
        for (int plot = 0; plot < PLOTS && plot < stored.length && plot < read.length; plot++) {
            if (read[plot] != null && !read[plot].equals(stored[plot])) {
                stored[plot] = read[plot];
                changed = true;
            }
        }
        return changed;
    }

    // ------------------------------------------------------------------ Queries of the map

    /**
     * The icon of a plot: the whole stack of this session, otherwise - after a restart - a stack from the stored id; null if none is known.
     *
     * @param plot the number of the plot, 0 for the barn
     */
    public static ItemStack of(int plot) {
        if (plot < 0 || plot >= PLOTS) return null;
        ItemStack known = stacks[plot];
        if (known != null) return known;
        String[] saved = ModConfig.INSTANCE.garden.plots.icons;
        if (saved == null || plot >= saved.length || saved[plot] == null) return null;
        Identifier id = Identifier.tryParse(saved[plot]);
        if (id == null) return null;
        Item item = BuiltInRegistries.ITEM.getValue(id);
        if (item == null || item == Items.AIR) return null;
        ItemStack made = new ItemStack(item);
        stacks[plot] = made;
        return made;
    }

    /** Is an icon known for any plot? Otherwise the map shows numbers and says how to get the icons */
    public static boolean anyKnown() {
        for (int plot = 0; plot < PLOTS; plot++) {
            if (of(plot) != null) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ Reading

    private static void tick(Minecraft client) {
        if (!FeatureGate.gardenPlots() || client.player == null || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)
                || !isWindow(screen.getTitle().getString())) {
            open = false;
            return;
        }
        if (!open) {
            open = true;
            ticks = TICKS_BETWEEN_READS;
        }
        if (++ticks < TICKS_BETWEEN_READS) return;
        ticks = 0;
        try {
            read(screen.getMenu().slots);
        } catch (RuntimeException e) {
            if (!failedOnce) {
                failedOnce = true;
                ShokiMod.LOGGER.warn("[GardenPlots] reading the Configure Plots window failed: {}", e.toString());
            }
        }
    }

    private static void read(List<Slot> slots) {
        int windowSlots = 0;
        for (Slot slot : slots) {
            if (!(slot.container instanceof Inventory)) windowSlots++;
        }
        if (windowSlots < WINDOW_SLOTS || slots.size() < WINDOW_SLOTS) return;

        ItemStack[] found = new ItemStack[PLOTS];
        String[] ids = idsFrom(slot -> {
            ItemStack stack = slots.get(slot).getItem();
            return stack.isEmpty() ? null : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        });
        if (filled(ids) < MIN_FILLED) return;
        for (int row = 0; row < PlotGrid.SIZE; row++) {
            for (int column = 0; column < PlotGrid.SIZE; column++) {
                int plot = PlotGrid.plotInCell(row, column);
                ItemStack stack = slots.get(slotOf(row, column)).getItem();
                if (plot >= 0 && !stack.isEmpty()) {
                    ItemStack one = stack.copy();
                    one.setCount(1);
                    found[plot] = one;
                }
            }
        }
        for (int plot = 0; plot < PLOTS; plot++) {
            if (found[plot] != null) stacks[plot] = found[plot];
        }
        String[] saved = ModConfig.INSTANCE.garden.plots.icons;
        if (saved == null || saved.length != PLOTS) {
            saved = new String[PLOTS];
            ModConfig.INSTANCE.garden.plots.icons = saved;
        }
        if (merge(saved, ids)) ModConfig.INSTANCE.saveNow();
        if (!logged) {
            logged = true;
            ShokiMod.LOGGER.info("[GardenPlots] icons read from Configure Plots: {} of {}", filled(ids), PLOTS);
        }
    }
}
