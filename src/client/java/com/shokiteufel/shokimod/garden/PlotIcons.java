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
 * Die Symbole der Plots - die, die man im Fenster "Configure Plots" jedem Plot gegeben hat (Melone, Holz, Smaragd ...).
 *
 * <p>Wunsch des Users (28.11.): Die Karte des Garden Plots Widget soll "eher wie das Fenster Configure Plots aussehen" (Bild des Fensters: ein Raster aus fuenf mal fuenf
 * Feldern, in jedem das Symbol des Plots). Skyblocker macht es ebenso: Das Widget zeigt die eigenen Symbole aus diesem Fenster. Hier werden sie gelesen, wenn man das Fenster
 * oeffnet, und gemerkt: im Speicher als ganzer Stapel (so bleibt auch ein Kopf mit eigener Textur richtig), in der Einstellungsdatei als Kennung des Gegenstands
 * ({@code minecraft:melon_slice}), damit die Karte nach einem Neustart nicht wieder leer ist. Wer sein Symbol aendert, oeffnet das Fenster neu.
 *
 * <p>Das Fenster hat sechs Reihen; das Raster liegt in den ersten fuenf Reihen und den Spalten 2 bis 6 (Plaetze 2-6, 11-15, 20-24, 29-33, 38-42), in der Anordnung der Plots
 * ({@link PlotGrid#MAP}): oben links Plot 21, in der Mitte die Scheune. Die Plaetze sind aus dem Bild des Users abgeleitet, im Spiel nicht geprueft.
 */
public final class PlotIcons {

    /** Der Titel des Fensters */
    public static final String WINDOW_TITLE = "Configure Plots";
    /** Das Raster beginnt in der dritten Spalte des Fensters (Spalte 2, von null gezaehlt) */
    static final int FIRST_COLUMN = 2;
    static final int WINDOW_COLUMNS = 9;
    /** Ein Fenster mit sechs Reihen: die Plaetze 0-53 gehoeren ihm, der Rest dem Inventar */
    static final int WINDOW_SLOTS = 54;
    /** So viele Plots (mit der Scheune) gibt es */
    public static final int PLOTS = PlotGrid.SIZE * PlotGrid.SIZE;
    /** Erst ab so vielen belegten Feldern gilt das Fenster als gefuellt (nach dem Oeffnen kommen die Stapel auf einmal, aber nicht im selben Tick wie das Fenster) */
    static final int MIN_FILLED = 10;
    private static final int TICKS_BETWEEN_READS = 20;

    /** Die ganzen Stapel dieser Sitzung, je Plot (0 = Scheune); null, wo keiner bekannt ist */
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

    // ------------------------------------------------------------------ rein

    /** Der Platz im Fenster zu einer Zeile (0-4) und Spalte (0-4) des Rasters */
    static int slotOf(int row, int column) {
        return row * WINDOW_COLUMNS + FIRST_COLUMN + column;
    }

    /** Die Nummer des Plots auf einem Platz des Fensters, oder -1, wenn der Platz nicht zum Raster gehoert */
    static int plotOfSlot(int slot) {
        if (slot < 0) return -1;
        int row = slot / WINDOW_COLUMNS;
        int column = slot % WINDOW_COLUMNS - FIRST_COLUMN;
        return PlotGrid.plotInCell(row, column);
    }

    /** Ist das das Fenster "Configure Plots"? */
    static boolean isWindow(String title) {
        return title != null && WINDOW_TITLE.equals(title.trim());
    }

    /**
     * Die Kennungen der Gegenstaende, die im Raster des Fensters liegen, je Plot (0 = Scheune); null, wo der Platz leer ist.
     *
     * @param idAtSlot die Kennung des Gegenstands auf einem Platz des Fensters, oder null, wenn er leer ist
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

    /** Wie viele Plots in {@code ids} ein Symbol haben */
    static int filled(String[] ids) {
        int n = 0;
        for (String id : ids) {
            if (id != null) n++;
        }
        return n;
    }

    /**
     * Rein: Die gelesenen Kennungen in die gespeicherten schreiben. Was nicht gelesen wurde (leerer Platz), laesst den gespeicherten Wert stehen.
     *
     * @return ob sich ein gespeicherter Wert geaendert hat (dann ist zu speichern)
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

    // ------------------------------------------------------------------ Fragen der Karte

    /**
     * Das Symbol eines Plots: der ganze Stapel dieser Sitzung, sonst - nach einem Neustart - ein Stapel nach der gespeicherten Kennung; null, wenn keines bekannt ist.
     *
     * @param plot die Nummer des Plots, 0 fuer die Scheune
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

    /** Ist fuer irgendeinen Plot ein Symbol bekannt? Sonst zeigt die Karte Nummern und sagt, wie man die Symbole holt */
    public static boolean anyKnown() {
        for (int plot = 0; plot < PLOTS; plot++) {
            if (of(plot) != null) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ Lesen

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
