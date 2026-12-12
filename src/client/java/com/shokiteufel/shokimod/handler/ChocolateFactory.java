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
 * Chocolate Factory stats (Inventory > Chocolate Factory, since 2.10.17): in the {@code /cf} window a box with the chocolate, the prestige, the production per second up to per day, the
 * multiplier, the barn, the Time Tower's charges, the leaderboard position and the Rabbit Hitman (eggs to claim, open slots, waiting times).
 *
 * <p>Request from the user (5.12.): "the Chocolate Factory should also show the numbers as in SH: how many Tower Charges you have, how many Hitmans you can collect etc.,
 * everything from SH". That is SkyHanni's "Chocolate Factory Stats" ({@code CFStats}); Skyblocker has nothing of it in this form (its {@code ChocolateFactorySolver} colours the upgrades, the
 * {@code TimeTowerReminder} reminds you of the Time Tower). Reading and calculating is in {@link ChocolateFactoryStats}; here are the window and the slots.
 *
 * <p><b>Read</b> are the windows "Chocolate Factory" (every slot that a pattern matches - no fixed slot numbers) and "Rabbit Hitman" (the eggs); in "Hoppity" and "Chocolate
 * Factory Milestones" the box with the last state remains (SkyHanni: {@code chocolateFactoryPaused}). Each slot is only re-read when a different item is there. The
 * state is not saved: outside the window the box shows nothing, and in the window it is fresh.
 *
 * <p>A feature of its own, not one of the 26.3 transition ({@link FeatureGate#chocolateFactory()}), off by default.
 */
public final class ChocolateFactory {

    /** No window including inventory has more slots */
    private static final int MAX_SLOTS = 256;
    /** How many recognised slots per opening go into the log */
    private static final int LOG_HITS = 6;
    /**
     * How many slots per opening go into the log with their whole description (report from the user, 5.12.: "nothing is shown although 3 Hitman can be collected"): The wording of the
     * lines comes from SkyHanni's patterns, not from a recording of our own - this way it is in the log next time, even if a pattern does not match.
     */
    private static final int LOG_DUMPS = 10;
    /** The same position and size as for Heart perks, Book level and Pet level number */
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
            // In the two windows that only keep showing the state, nothing is read: their slots do not belong to the factory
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
                // On leaving, what was read: this shows whether and which patterns matched
                ShokiMod.LOGGER.info("[ChocolateFactory] window closed, read: {}", DATA.summary());
            }
            window = now;
        }
    }

    private static void scan(AbstractContainerScreen<?> container, Window w, Screen screen) {
        // A new window: the remembered items belong to the old one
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
            // The slots belonging to the factory, with their whole description: once per slot per opening
            if (dumps < LOG_DUMPS && !dumpedAt[i] && DUMP_NAME.matcher(name).matches()) {
                dumpedAt[i] = true;
                dumps++;
                String text = String.join(" | ", lore);
                ShokiMod.LOGGER.info("[ChocolateFactory] dump slot {} '{}' ({}): {}", i, name, hit ? "read" : "NOT read", text.length() > 900 ? text.substring(0, 900) + "..." : text);
            }
        }
    }

    // ------------------------------------------------------------------ For the box

    /** Is the box showing now? In the factory and the two windows that keep showing its state, as soon as something has been read */
    public static boolean showing() {
        Window w = window;
        return (w == Window.FACTORY || w == Window.PAUSED) && DATA.any();
    }

    /** The lines of the box, now; an empty line is a blank line */
    public static List<String> lines() {
        ModConfig.ChocolateFactoryCategory c = cfg();
        return ChocolateFactoryStats.lines(DATA, System.currentTimeMillis(), new Groups(c.production, c.barn, c.timeTower, c.leaderboard, c.hitman));
    }

    // ------------------------------------------------------------------ Numbers on the icons

    /**
     * Called by the injection after the item has been drawn ({@code SlotBackgroundMixin}): the number at the bottom right of the slot - for an employee its level in the colour of its rank, for an
     * upgrade the level, at the highest level a green check mark (SkyHanni: "Show Stack Sizes"). Only in the factory window; each slot is only re-read when a different item is there.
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
