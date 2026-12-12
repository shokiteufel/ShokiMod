package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.SkyBlockItems;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which dyes drop more often in a SkyBlock year - read from the menu of /dyes.
 *
 * Hypixel favors three dyes every year; which ones is not stated in any
 * interface, only in the chest that Vincent opens. Every head in it carries
 * in its description the line "This dye is 3x as common during SkyBlock Year 517".
 * Nothing more is needed: dye, factor, year.
 *
 * <p>Reading happens on its own as soon as the chest is open - a command would be pointless, because
 * nothing can be typed while a window is open. Instead, this class remembers which
 * menu it saw last and waits until the server has filled the slots; when
 * opening they are still empty.
 *
 * <p>The method comes from DyeAddons by AlexanderMartens (Apache 2.0), which reads the same
 * sentence. Rebuilt, not adopted.
 */
public final class DyeRotation {

    /** "This dye is 3x as common during SkyBlock Year 517" */
    private static final Pattern BOOST = Pattern.compile(
            "This dye is\\s*(\\d+)x as common during SkyBlock Year\\s*(\\d+)");

    /** The window that was read last - so that every menu gets its turn only once */
    private static Screen gelesen = null;
    /** On request the next menu goes into the log in full */
    private static boolean dumpNext = false;

    private DyeRotation() {
    }

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(DyeRotation::tick);
    }

    /**
     * Write everything into the log at the next menu.
     *
     * The command for this can only be typed with no window open, but the menu is
     * closed exactly then. So it is noted in advance and triggered when opening.
     */
    public static void dumpNextMenu() {
        dumpNext = true;
        gelesen = null;
    }

    private static void tick(Minecraft client) {
        if (client == null) return;
        if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            gelesen = null;
            return;
        }
        if (screen == gelesen) return;
        // When opening, the slots are still empty; the server sends the content afterwards
        List<ItemStack> inhalt = contents(screen);
        if (inhalt.isEmpty()) return;

        gelesen = screen;
        String titel = screen.getTitle().getString();
        if (dumpNext) {
            dumpNext = false;
            dump(titel, screen);
        }
        read(titel, inhalt);
    }

    private static List<ItemStack> contents(AbstractContainerScreen<?> screen) {
        List<ItemStack> out = new ArrayList<>();
        for (Slot slot : screen.getMenu().slots) {
            ItemStack stack = slot.getItem();
            if (stack != null && !stack.isEmpty()) out.add(stack);
        }
        return out;
    }

    /**
     * Go through the heads in the menu and take every line that carries the sentence.
     *
     * The title is not checked. "Dyes" is also above a Bazaar page, and
     * conversely the chest is named differently depending on the way there; the sentence itself is the reliable
     * identifier. If none is found, nothing happens.
     */
    /** Factor and year from a description - separate, so that it can be tested without the game */
    record Boost(int factor, int year) {
    }

    /**
     * Factor and year from the description, or null.
     *
     * The whole description is searched in one piece, not line by line.
     * Minecraft wraps long sentences, and "This dye is 3x as common during SkyBlock
     * Year 518" does not fit in one line - whoever checks each one individually never finds anything.
     * That was exactly the problem: the chest was open, nothing was read.
     */
    static Boost boostIn(List<String> lore) {
        if (lore == null || lore.isEmpty()) return null;
        String ganz = String.join(" ", lore).replaceAll("\\s+", " ");
        Matcher treffer = BOOST.matcher(ganz);
        if (!treffer.find()) return null;
        try {
            return new Boost(Integer.parseInt(treffer.group(1)), Integer.parseInt(treffer.group(2)));
        } catch (NumberFormatException ignored) {
            return null;   // a broken number is not a value
        }
    }

    private static void read(String titel, List<ItemStack> inhalt) {
        Map<String, Integer> gefunden = new LinkedHashMap<>();
        int jahr = 0;

        for (ItemStack stack : inhalt) {
            String name = stack.getHoverName().getString().replaceAll("§[0-9a-fk-or]", "").trim();
            Boost boost = boostIn(SkyBlockItems.loreOf(stack));
            if (boost == null || name.isEmpty() || name.equalsIgnoreCase("Bucket of Dye")) continue;
            gefunden.put(name, boost.factor());
            jahr = boost.year();
        }

        if (jahr <= 0 || gefunden.isEmpty()) {
            // If a dye was in the window and still nothing arrived, it is due to the
            // wording - and then it is in the log, instead of having to guess
            for (ItemStack stack : inhalt) {
                String name = stack.getHoverName().getString().replaceAll("§[0-9a-fk-or]", "").trim();
                if (!name.toLowerCase(Locale.ROOT).contains("dye")) continue;
                ShokiMod.LOGGER.warn("[ShokiMod] \"{}\" in \"{}\" has no boost line: {}",
                        name, titel, String.join(" | ", SkyBlockItems.loreOf(stack)));
            }
            return;
        }

        ModConfig.ProfitCategory cfg = ModConfig.INSTANCE.profit;
        Map<String, Integer> bisher = cfg.dyeYears.get(jahr);
        if (gefunden.equals(bisher)) return;

        cfg.dyeYears.put(jahr, gefunden);
        trim(cfg.dyeYears);
        ModConfig.INSTANCE.saveNow();
        ShokiMod.LOGGER.info("[ShokiMod] Boosted dyes in SkyBlock year {}: {} (from \"{}\")",
                jahr, describe(gefunden), titel);
    }

    /** Oldest years drop out - the file should not grow forever */
    private static void trim(Map<Integer, Map<String, Integer>> jahre) {
        while (jahre.size() > ModConfig.ProfitCategory.MAX_DYE_YEARS) {
            int aeltestes = Integer.MAX_VALUE;
            for (Integer jahr : jahre.keySet()) aeltestes = Math.min(aeltestes, jahr);
            jahre.remove(aeltestes);
        }
    }

    /** "Celeste 3x, Flame 2x, Mango 2x" - or "" if nothing is known for the year */
    public static String of(int jahr) {
        Map<String, Integer> gefunden = ModConfig.INSTANCE.profit.dyeYears.get(jahr);
        return gefunden == null ? "" : describe(gefunden);
    }

    static String describe(Map<String, Integer> gefunden) {
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, Integer> e : gefunden.entrySet()) {
            if (!out.isEmpty()) out.append(", ");
            // The menu says "Celeste Dye", "Celeste" is enough in the line
            out.append(e.getKey().replaceAll("(?i)\\s+Dye$", "")).append(' ').append(e.getValue()).append('x');
        }
        return out.toString();
    }

    private static void dump(String titel, AbstractContainerScreen<?> screen) {
        ShokiMod.LOGGER.info("[ShokiMod] Menu \"{}\":", titel);
        List<Slot> slots = screen.getMenu().slots;
        int gezeigt = 0;
        for (int i = 0; i < slots.size(); i++) {
            ItemStack stack = slots.get(i).getItem();
            if (stack == null || stack.isEmpty()) continue;
            gezeigt++;
            ShokiMod.LOGGER.info("[ShokiMod]   {}: {}", i, stack.getHoverName().getString());
            for (String zeile : SkyBlockItems.loreOf(stack)) {
                ShokiMod.LOGGER.info("[ShokiMod]        {}", zeile);
            }
        }
        ShokiMod.LOGGER.info("[ShokiMod] {} items written.", gezeigt);
    }
}
