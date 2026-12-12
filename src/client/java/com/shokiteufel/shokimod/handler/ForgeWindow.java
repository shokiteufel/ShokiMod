package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Reads the forge window ("The Forge", {@link ForgeWindowParser}) and records what is in windows with "Forge" in the title.
 *
 * Request (25.11.): the time should come from the forge window instead of the tab list, because there it is to the second. Since 2.7.3 it does: as long as the window
 * is open, it is read on every tick ({@link #readSlots}), and {@link ForgeTracker#processWindow} pins the end down to the second. Since 2.15.2 no longer only
 * after one second: whoever closed it again right after inserting was missing the new times. The
 * wording comes from SkyOcean/SkyblockAPI (see {@link ForgeWindowParser}); what a FINISHED slot looks like is not confirmed - the log remains for that: per
 * window title with "Forge", the first openings are recorded ("[Forge] window ..."), one second after opening, when the server has delivered the slots.
 *
 * Only runs with the forge switched on (Mining > Forge > Enabled, off by default) and outside such windows costs one comparison per tick.
 */
public final class ForgeWindow {

    /** This many openings per window title go into the log - enough to see running, finished and empty slots */
    static final int MAX_OPENINGS_PER_TITLE = 4;
    /** And at most this many different titles, in case "Forge" appears in many windows */
    static final int MAX_TITLES = 6;
    /** Ticks between opening and recording: the server delivers the slots shortly after the window */
    static final int WAIT_TICKS = 20;

    private static final Pattern COLOUR_CODE = Pattern.compile("§.");

    private static final Map<String, Integer> openings = new HashMap<>();
    private static String openTitle = null;
    private static int ticksOpen = 0;

    private ForgeWindow() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(ForgeWindow::tick);
    }

    /**
     * A window has to be open for this many ticks before a slot without an item counts as empty: the server delivers the slots shortly after the window. Running and
     * finished slots count immediately - an item that is there is there.
     */
    static final int EMPTY_AFTER_TICKS = 10;

    private static boolean reading = false;
    private static int readTicks = 0;
    private static Object readScreen = null;

    private static void tick(Minecraft client) {
        if (!FeatureGate.forge() || client == null || client.player == null
                || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            openTitle = null;
            closeReading();
            return;
        }
        String title = clean(screen.getTitle().getString());
        if (!title.toLowerCase(Locale.ROOT).contains("forge")) {
            openTitle = null;
            closeReading();
            return;
        }
        // The time of the slots comes from this window (exact, to the second) - wherever you open it
        if (ForgeWindowParser.isForgeTitle(title)) readSlots(client, screen);
        else closeReading();
        if (!title.equals(openTitle)) {
            openTitle = title;
            ticksOpen = 0;
        }
        if (ticksOpen < 0 || ++ticksOpen < WAIT_TICKS) return;
        ticksOpen = -1;   // once per opening

        if (!mayLog(title)) return;
        List<String> lines = new ArrayList<>();
        for (Slot slot : screen.getMenu().slots) {
            // Your own backpack at the bottom of the window does not belong to the forge
            if (slot.container == client.player.getInventory()) continue;
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            String name = clean(stack.getHoverName().getString());
            if (name.isEmpty()) continue;   // Filler panes have an empty name
            List<String> lore = new ArrayList<>();
            ItemLore component = stack.get(DataComponents.LORE);
            if (component != null) {
                for (Component line : component.lines()) lore.add(clean(line.getString()));
            }
            lines.add(describe(slot.index, String.valueOf(BuiltInRegistries.ITEM.getKey(stack.getItem())), stack.getCount(), name, lore));
        }
        ShokiMod.LOGGER.info("[Forge] window '{}' with {} item(s):", title, lines.size());
        for (String line : lines) ShokiMod.LOGGER.info("[Forge] window slot {}", line);
    }

    /** The window is closed (or no longer a forge window): on the next opening the first read counts as fresh again */
    private static void closeReading() {
        if (!reading) return;
        reading = false;
        readTicks = 0;
        readScreen = null;
        ForgeTracker.windowClosed();
    }

    /** Read the seven slots of the window and hand them to the tracker ({@link ForgeTracker#processWindow}) */
    private static void readSlots(Minecraft client, AbstractContainerScreen<?> screen) {
        // A newly opened window (also one that replaces an old one without a pause) has to fill up again first
        if (!reading || screen != readScreen) {
            reading = true;
            readScreen = screen;
            readTicks = 0;
        }
        readTicks++;

        int filled = 0;
        List<ForgeWindowParser.Entry> entries = new ArrayList<>();
        for (Slot slot : screen.getMenu().slots) {
            // Your own backpack at the bottom of the window does not belong to the forge
            if (slot.container == client.player.getInventory()) continue;
            ItemStack stack = slot.getItem();
            if (!stack.isEmpty()) filled++;
            if (ForgeWindowParser.numberOf(slot.index) == 0) continue;
            boolean hasId = SkyBlockItems.idOf(stack) != null;
            ForgeWindowParser.Entry entry = ForgeWindowParser.read(slot.index, hasId, stack.isEmpty() ? "" : clean(stack.getHoverName().getString()),
                    stack.isEmpty() ? List.of() : SkyBlockItems.loreOf(stack));
            if (entry != null) entries.add(entry);
        }
        ForgeTracker.processWindow(usable(entries, readTicks), ForgeWindowParser.populated(filled), System.currentTimeMillis());
    }

    /** The slots that already count after this many ticks: in the first {@link #EMPTY_AFTER_TICKS} ticks those without an item are dropped */
    static List<ForgeWindowParser.Entry> usable(List<ForgeWindowParser.Entry> entries, int ticks) {
        if (ticks > EMPTY_AFTER_TICKS) return entries;
        return entries.stream().filter(e -> e.kind() != ForgeWindowParser.Kind.NONE).toList();
    }

    /** May this window still go into the log? At most {@link #MAX_OPENINGS_PER_TITLE} times per title, and at most {@link #MAX_TITLES} titles */
    static boolean mayLog(String title) {
        Integer bisher = openings.get(title);
        if (bisher == null) {
            if (openings.size() >= MAX_TITLES) return false;
            bisher = 0;
        }
        if (bisher >= MAX_OPENINGS_PER_TITLE) return false;
        openings.put(title, bisher + 1);
        return true;
    }

    /** A line for the log: slot in the window, item, name and all lines below it, separated by " | " */
    static String describe(int index, String itemId, int count, String name, List<String> lore) {
        StringBuilder out = new StringBuilder();
        out.append(index).append(": ").append(itemId);
        if (count != 1) out.append(" x").append(count);
        out.append(" '").append(name).append('\'');
        for (String line : lore) {
            if (line.isEmpty()) continue;
            out.append(" | ").append(line);
        }
        return out.toString();
    }

    private static String clean(String text) {
        return text == null ? "" : COLOUR_CODE.matcher(text).replaceAll("").trim();
    }

    /** For tests: clear the memory of the openings */
    static void reset() {
        openings.clear();
        openTitle = null;
        ticksOpen = 0;
        reading = false;
        readTicks = 0;
        readScreen = null;
    }
}
