package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.util.SkyBlockItems;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * {@code /shoki dyecheck}: opens /dyes, reads "You've dropped" from every page of the Dye Guide and puts a code into the chat.
 *
 * <p>The player does all the clicking; the button to click lights up. Only the window is closed by the mod, once every page is read.
 */
public final class DyeCheck {

    private static final Pattern PAGE = Pattern.compile("^(?:\\((?<page>\\d+)/(?<pages>\\d+)\\) )?Dye Guide$");
    private static final String MENU_TITLE = "Dyes";
    /** A menu that has not opened by then will not open any more */
    private static final long PATIENCE_MILLIS = 5_000L;
    /** Between two pages the menu can be gone for a moment */
    private static final long CLOSED_MILLIS = 1_000L;
    /** The server fills the slots after opening: a page counts once its dyes stopped changing for this many ticks */
    private static final int STILL_TICKS = 10;

    private static boolean running, opened;
    private static long since, closedAt;
    private static final Map<String, Integer> drops = new LinkedHashMap<>();
    private static final Set<Integer> read = new HashSet<>();
    /** Listed dyes already reported as having no count line */
    private static final Set<String> silent = new HashSet<>();
    private static int pages, still, marked = -1;
    private static String last = "", hint = "";

    private DyeCheck() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(DyeCheck::tick);
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (running && screen instanceof AbstractContainerScreen<?>) ScreenEvents.afterExtract(screen).register(DyeCheck::drawHint);
        });
    }

    public static void start() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        if (!GameState.Server.isSkyblock()) {
            say(client, Component.literal("Your dyes can only be read on Hypixel SkyBlock.").withStyle(ChatFormatting.RED));
            return;
        }
        reset();
        running = true;
        since = System.currentTimeMillis();
        client.player.connection.sendCommand("dyes");
    }

    private static void reset() {
        running = false;
        opened = false;
        closedAt = 0;
        drops.clear();
        read.clear();
        silent.clear();
        pages = 0;
        still = 0;
        marked = -1;
        last = "";
        hint = "";
    }

    private static void tick(Minecraft client) {
        if (!running) return;
        if (client.player == null) {
            reset();
            return;
        }
        long now = System.currentTimeMillis();
        Screen screen = client.gui.screen();
        if (screen instanceof AbstractContainerScreen<?> open) {
            String title = open.getTitle().getString().trim();
            Matcher page = PAGE.matcher(title);
            if (page.matches()) {
                opened = true;
                closedAt = 0;
                int here = page.group("page") == null ? 1 : Integer.parseInt(page.group("page"));
                pages = page.group("pages") == null ? 1 : Integer.parseInt(page.group("pages"));
                readPage(client, open, here);
            } else if (title.equals(MENU_TITLE)) {
                opened = true;
                closedAt = 0;
                marked = slotNamed(open, "Dye Guide");
                hint = "Click the Dye Guide";
            } else if (opened) {
                stop(client, "another window was opened");
            }
        } else if (screen != null) {
            if (opened) stop(client, "the Dye Guide was left");
        } else if (!opened) {
            if (now - since >= PATIENCE_MILLIS) stop(client, "/dyes did not open a menu");
        } else if (closedAt == 0) {
            closedAt = now;
        } else if (now - closedAt >= CLOSED_MILLIS) {
            stop(client, "the window was closed");
        }
    }

    private static void readPage(Minecraft client, AbstractContainerScreen<?> open, int here) {
        Map<String, Integer> found = new LinkedHashMap<>();
        int dyes = 0;
        for (Slot slot : open.getMenu().slots) {
            if (slot.container instanceof Inventory) continue;
            ItemStack stack = slot.getItem();
            if (stack == null || stack.isEmpty()) continue;
            String name = stack.getHoverName().getString().replaceAll("\u00a7.", "").trim();
            if (!name.endsWith(" Dye")) continue;
            dyes++;
            String dye = DyeCode.listed(name);
            if (dye == null) continue;
            int count = DyeCode.droppedIn(SkyBlockItems.loreOf(stack));
            if (count > 0) found.put(dye, count);
            // A listed dye without a count: its wording belongs into the log, not into a guess
            else if (count < 0 && silent.add(dye)) {
                ShokiMod.LOGGER.info("[DyeCheck] no count line for {}: {}", dye, String.join(" | ", SkyBlockItems.loreOf(stack)));
            }
        }

        String state = here + ":" + dyes + found;
        still = state.equals(last) ? still + 1 : 0;
        last = state;
        if (dyes > 0 && still >= STILL_TICKS) {
            drops.putAll(found);
            read.add(here);
        }

        if (read.size() >= pages) {
            finish(client);
            return;
        }
        if (!read.contains(here)) {
            marked = -1;
            hint = "Reading page " + here + " of " + pages + "...";
            return;
        }
        boolean forward = false;
        for (int i = here + 1; i <= pages; i++) forward |= !read.contains(i);
        marked = slotNamed(open, forward ? "Next Page" : "Previous Page");
        hint = (forward ? "Click Next Page" : "Click Previous Page") + " (" + read.size() + " of " + pages + " pages read)";
    }

    private static int slotNamed(AbstractContainerScreen<?> open, String part) {
        for (Slot slot : open.getMenu().slots) {
            if (slot.container instanceof Inventory || slot.getItem().isEmpty()) continue;
            if (slot.getItem().getHoverName().getString().contains(part)) return slot.index;
        }
        return -1;
    }

    private static void finish(Minecraft client) {
        String code = DyeCode.encode(client.player.getName().getString(), client.player.getUUID().toString(),
                System.currentTimeMillis() / 1000L, drops);
        int total = drops.values().stream().mapToInt(Integer::intValue).sum(), kinds = drops.size();
        reset();
        client.player.closeContainer();
        ShokiMod.LOGGER.info("[DyeCheck] code made: {} dyes, {} drops", kinds, total);
        say(client, Component.literal("Your dye code is ready (" + total + " drops of " + kinds + " dyes). ").withStyle(ChatFormatting.GREEN)
                .append(Component.literal("[Click to copy]").withStyle(style -> style.withColor(ChatFormatting.AQUA).withBold(true)
                        .withClickEvent(new ClickEvent.CopyToClipboard(code))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal("Then use /shoki dyedrops in Discord"))))));
    }

    private static void stop(Minecraft client, String why) {
        reset();
        say(client, Component.literal("Dye check stopped: " + why + ". Start it again with /shoki dyecheck.").withStyle(ChatFormatting.RED));
    }

    private static void say(Minecraft client, Component text) {
        if (client.player != null) client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.GOLD).append(text));
    }

    private static boolean isMarked(Slot slot) {
        return running && slot.index == marked && !(slot.container instanceof Inventory);
    }

    /** Behind the item: gold = click here */
    public static void onSlot(GuiGraphicsExtractor graphics, Slot slot) {
        if (isMarked(slot)) graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0xFFFFC400);
    }

    /** Over the item: a frame, because other mods and texture packs paint over the field behind it */
    public static void onSlotDrawn(GuiGraphicsExtractor graphics, Slot slot) {
        if (!isMarked(slot)) return;
        int colour = 0xFFFFD83D, x = slot.x, y = slot.y;
        graphics.fill(x - 1, y - 1, x + 17, y, colour);
        graphics.fill(x - 1, y + 16, x + 17, y + 17, colour);
        graphics.fill(x - 1, y, x, y + 16, colour);
        graphics.fill(x + 16, y, x + 17, y + 16, colour);
    }

    private static void drawHint(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (!running || hint.isEmpty()) return;
        Minecraft client = Minecraft.getInstance();
        int width = client.font.width(hint), x = Math.max(4, (screen.width - width) / 2);
        graphics.fill(x - 4, 2, x + width + 4, 15, 0xE011141A);
        graphics.fill(x - 4, 14, x + width + 4, 15, 0xFF38BDF8);
        graphics.text(client.font, hint, x, 4, 0xFFE6EAF0, false);
    }
}
