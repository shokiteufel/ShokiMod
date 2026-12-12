package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.util.TextCodes;
import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.mixin.AbstractContainerScreenAccessor;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Auction duration (Inventory > Auction duration, since 2.9.18): In the auction house's "Auction Duration" window, a button for the longest time (14 days) sits next to "Custom Duration".
 *
 * <p>Request from the user (4.12., three screenshots: the window with the buttons up to "2 Days" and the clock for a custom time, the tooltip of "2 Days" and that of "Duration: 14 Days"): "is it
 * possible to place another button here that puts items up on the AH for 14 days (max time)? 2 Days would be the highest normal button, and for max you currently have to press Custom
 * and enter the time on a sign".
 *
 * <p><b>What the click does:</b> The button lies on an empty slot in the window, right next to the clock ("Custom Duration"), so in the screenshot after "2 Days". A click on it passes ONE click
 * on to the server, exactly the one you would make on the clock yourself (the way the Leap Menu passes on a click on a head); the server opens the sign. As soon as it opens,
 * the mod writes "14d" into it - only into the text field, on the client machine. It does not confirm: Enter or "Done" is left to the player, so that one click does not turn into several actions
 * on the server (Hypixel's rules for mods; done this way as a precaution). Skyblocker fills signs with buttons in a similar way ({@code BazaarQuickQuantities}: {@code messages[0] = value}),
 * but there the buttons sit in the sign itself.
 *
 * <p><b>Where the slots come from:</b> The clock is recognised as the slot holding a clock (with the name "Custom" as a fallback), the button lies to the left of it if that slot is empty, otherwise to the right
 * (always in the same row). If both are occupied, there is no button. The title must be "Auction Duration".
 *
 * <p><b>What "empty" means (since 2.11.10):</b> Hypixel fills the free slots of its windows with glass panes without a name. They look empty (with a resource pack or mod not visible
 * at all) but are items - up to 2.11.9 this counted as "no free slot" there, and there was no button (report from the user, 5.12.: "there is no button although the feature is on";
 * "when you press on it, it shows up briefly, but nothing happens": the click briefly picked up the pane on the client, the slot was empty for a moment, the server put it
 * back). Now a glass pane without a name counts as a free slot ({@link #isFiller}); the button is drawn over it, and its tooltip replaces the empty one of the pane. A feature of its own, not one of the 26.3 transition
 * ({@link FeatureGate#auctionDuration()}), off by default; the days are configurable (3 to 14).
 */
public final class AuctionDuration {

    static final String TITLE = "Auction Duration";
    static final int MIN_DAYS = 3;
    static final int MAX_DAYS = 14;
    private static final int COLUMNS = 9;
    /** For this long after the click, a sign that opens counts as the one for the duration */
    private static final long PENDING_MILLIS = 6_000L;
    /** Two clicks closer together than this count as one */
    private static final long CLICK_GAP_MILLIS = 400L;
    private static final int FILL = 0xFF5A3D00;
    private static final int FILL_HOVER = 0xFF8A5E00;
    private static final int BORDER = 0xFFFFAA00;

    /** A slot in the window, as the search for the slots needs it: number, empty?, does it hold a clock?, name, ID of the item (without "minecraft:", "" if empty) */
    record Cell(int index, boolean empty, boolean clock, String name, String item) {
        /** Without the ID of the item (enough for the search for the slots as long as no glass pane is involved) */
        Cell(int index, boolean empty, boolean clock, String name) {
            this(index, empty, clock, name, "");
        }
    }

    private static volatile int customSlot = -1;
    private static volatile int buttonSlot = -1;
    /** Is there a filler pane (instead of nothing) on the button's slot? Read in the tick, only queried while drawing */
    private static volatile boolean buttonOnFiller = false;
    /** The label on the button and the tooltip, built when the days change - not in every frame */
    private static int builtDays = -1;
    private static Component builtLabel = Component.empty();
    private static List<Component> builtTooltip = List.of();
    private static String lastLayoutLog = "";
    private static long pendingUntil = 0L;
    private static String pendingText = "";
    private static long lastClick = 0L;
    private static boolean signLogged = false;

    private AuctionDuration() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(AuctionDuration::tick);
        // The pane under the button has an (empty) tooltip: it is replaced by the button's tooltip
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> onTooltip(stack, lines));
    }

    private static int days() {
        return clampDays(ModConfig.INSTANCE.inventory.bazaarAuction.auctionDuration.days);
    }

    // ------------------------------------------------------------------ pure

    /** Pure: Is this the title of the "Auction Duration" window? (without colour codes, ignoring case) */
    static boolean isDurationTitle(String title) {
        return title != null && TextCodes.strip(title).trim().equalsIgnoreCase(TITLE);
    }

    /** Pure: Bring the days into range: 3 (more than "2 Days") to 14 (the maximum in the auction house) */
    static int clampDays(int days) {
        return Math.max(MIN_DAYS, Math.min(MAX_DAYS, days));
    }

    /** Pure: The text for the sign: "14d" */
    static String durationText(int days) {
        return clampDays(days) + "d";
    }

    /**
     * Pure: Is this a filler pane - a glass pane (any colour, including the clear one) without a name? This is how Hypixel fills the free slots of its windows. A slot with a pane that
     * carries a name, or with something else without a name, does not count.
     *
     * @param item the ID of the item without "minecraft:" ("black_stained_glass_pane"); null or "" for nothing
     * @param name the name in the slot (with colour codes)
     */
    static boolean isFiller(String item, String name) {
        if (item == null || !item.endsWith("glass_pane")) return false;
        return name == null || TextCodes.strip(name).isBlank();
    }

    /** A slot on which the button may sit: empty or a filler pane */
    private static boolean isEmptyCell(Cell cell) {
        return cell != null && (cell.empty() || isFiller(cell.item(), cell.name()));
    }

    /** Pure: The slot for the log: "empty" or "<ID> '<Name>'" (colour codes removed) */
    static String describe(Cell cell) {
        if (cell == null) return "none";
        if (cell.empty()) return "empty";
        return cell.item() + " '" + (cell.name() == null ? "" : TextCodes.strip(cell.name())) + "'";
    }

    /**
     * Pure: Where the clock ("Custom Duration") is and where the button should go: {slot of the clock, slot of the button}. The clock is the first slot holding a clock, failing that one whose name
     * contains "custom". The button lies to the left of it if that slot is empty and in the same row, otherwise to the right; if neither is free, it is -1. Without a clock {-1, -1}.
     */
    static int[] layout(List<Cell> cells) {
        Map<Integer, Cell> byIndex = new HashMap<>();
        for (Cell cell : cells) byIndex.put(cell.index(), cell);
        int custom = -1;
        for (Cell cell : cells) {
            if (cell.clock() && !cell.empty()) {
                custom = cell.index();
                break;
            }
        }
        if (custom < 0) {
            for (Cell cell : cells) {
                if (!cell.empty() && cell.name() != null && cell.name().toLowerCase(Locale.ROOT).contains("custom")) {
                    custom = cell.index();
                    break;
                }
            }
        }
        if (custom < 0) return new int[] {-1, -1};
        int button = -1;
        int left = custom - 1;
        int right = custom + 1;
        if (custom % COLUMNS != 0 && isEmptyCell(byIndex.get(left))) button = left;
        else if (right % COLUMNS != 0 && isEmptyCell(byIndex.get(right))) button = right;
        return new int[] {custom, button};
    }

    /** Pure: Is a pre-noted sign still valid? {@code until} is 0 if none is noted */
    static boolean pendingValid(long until, long now) {
        return until > 0L && now <= until;
    }

    /** Pure: The lines in the button's tooltip (with colour codes) */
    static List<String> tooltipLines(int days) {
        int d = clampDays(days);
        List<String> out = new ArrayList<>();
        out.add("§a" + d + " Days");
        out.add(d == MAX_DAYS ? "§7The longest time an auction can run." : "§7An auction that runs " + d + " days.");
        out.add(" ");
        out.add("§7Opens the custom duration and types §e" + durationText(d) + "§7 for you.");
        out.add("§7Then press Enter to confirm.");
        out.add(" ");
        out.add("§eClick to pick!");
        return out;
    }

    // ------------------------------------------------------------------ Tick

    private static void tick(Minecraft client) {
        if (!FeatureGate.auctionDuration() || client.player == null || !GameState.Server.isSkyblock()
                || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)
                || !isDurationTitle(screen.getTitle().getString())) {
            customSlot = -1;
            buttonSlot = -1;
            buttonOnFiller = false;
            return;
        }
        List<Cell> cells = new ArrayList<>();
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container instanceof Inventory) continue;
            ItemStack stack = slot.getItem();
            String item = stack.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
            cells.add(new Cell(slot.index, stack.isEmpty(), stack.is(Items.CLOCK), stack.isEmpty() ? "" : stack.getHoverName().getString(), item));
        }
        int[] at = layout(cells);
        customSlot = at[0];
        buttonSlot = at[1];
        buttonOnFiller = false;
        for (Cell cell : cells) {
            if (cell.index() == at[1]) buttonOnFiller = !cell.empty();
        }
        logLayout(cells, at);
    }

    /**
     * Once per change into the log: where the clock is and where the button sits. If the button is missing, this says why: no clock found (then the occupied slots with ID and name), or
     * no free slot next to it (then what lies to the left and right of the clock). A window that is still empty is not reported.
     */
    private static void logLayout(List<Cell> cells, int[] at) {
        String summary;
        if (at[0] >= 0) {
            if (at[1] >= 0) {
                summary = "clock slot " + at[0] + ", button slot " + at[1] + (buttonOnFiller ? " (on a filler pane)" : " (empty)");
            } else {
                Cell left = null;
                Cell right = null;
                for (Cell cell : cells) {
                    if (cell.index() == at[0] - 1) left = cell;
                    if (cell.index() == at[0] + 1) right = cell;
                }
                summary = "clock slot " + at[0] + ", no free slot beside it: left " + describe(left) + ", right " + describe(right);
            }
        } else {
            StringBuilder used = new StringBuilder();
            int shown = 0;
            for (Cell cell : cells) {
                if (cell.empty()) continue;
                if (shown++ < 12) used.append(cell.index()).append('=').append(describe(cell)).append("; ");
            }
            if (shown == 0) return;
            summary = "no clock slot found in the window, " + shown + " slots hold an item: " + used;
        }
        if (!summary.equals(lastLayoutLog)) {
            lastLayoutLog = summary;
            ShokiMod.LOGGER.info("[AuctionDuration] {}", summary);
        }
    }

    // ------------------------------------------------------------------ Drawing

    private static List<Component> components(List<String> texts) {
        List<Component> out = new ArrayList<>(texts.size());
        for (String text : texts) out.add(Component.literal(text));
        return out;
    }

    /** Rebuild the label on the button and the tooltip if the days have changed (rare): never in the draw call */
    private static void buildTexts() {
        int days = days();
        if (days == builtDays) return;
        builtLabel = Component.literal(durationText(days)).withStyle(ChatFormatting.BOLD);
        builtTooltip = components(tooltipLines(days));
        builtDays = days;
    }

    /**
     * From the tooltip event: If the pointer is on the button and there is a filler pane underneath, the tooltip gets the button's text instead of the pane's empty one. A list
     * that cannot be modified stays as it is - then the tooltip from drawing is shown.
     */
    private static void onTooltip(ItemStack stack, List<Component> lines) {
        if (!buttonOnFiller || buttonSlot < 0 || stack == null) return;
        try {
            Minecraft client = Minecraft.getInstance();
            if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
            Slot hovered = ((AbstractContainerScreenAccessor) screen).shokimod$hoveredSlot();
            if (hovered == null || hovered.index != buttonSlot || hovered.container instanceof Inventory) return;
            ItemStack under = hovered.getItem();
            if (under != stack && !ItemStack.isSameItemSameComponents(under, stack)) return;
            buildTexts();
            lines.clear();
            lines.addAll(builtTooltip);
        } catch (RuntimeException e) {
            // an unmodifiable list: the tooltip from drawing remains
        }
    }

    private static int[] mouse(Minecraft client) {
        var window = client.getWindow();
        double sx = (double) window.getGuiScaledWidth() / window.getScreenWidth();
        double sy = (double) window.getGuiScaledHeight() / window.getScreenHeight();
        return new int[] {(int) (client.mouseHandler.xpos() * sx), (int) (client.mouseHandler.ypos() * sy)};
    }

    /**
     * Called by the injection after the slot has been drawn ({@code SlotBackgroundMixin}): On the button's slot there is a gold-framed field with "14d"; if the pointer is on it,
     * the tooltip is added. Without a button the call costs one comparison per slot. Only slots of the window, not those of your own inventory.
     */
    public static void onSlotDrawn(GuiGraphicsExtractor graphics, Slot slot) {
        int target = buttonSlot;
        if (target < 0 || slot.index != target || slot.container instanceof Inventory) return;
        // Empty, or a filler pane (read in the tick); anything else gets no button
        if (!slot.getItem().isEmpty() && !buttonOnFiller) return;
        buildTexts();
        Minecraft client = Minecraft.getInstance();
        boolean hover = client.gui.screen() instanceof AbstractContainerScreen<?> screen
                && ((AbstractContainerScreenAccessor) screen).shokimod$hoveredSlot() == slot;
        int x = slot.x;
        int y = slot.y;
        graphics.fill(x, y, x + 16, y + 16, hover ? FILL_HOVER : FILL);
        graphics.fill(x, y, x + 16, y + 1, BORDER);
        graphics.fill(x, y + 15, x + 16, y + 16, BORDER);
        graphics.fill(x, y, x + 1, y + 16, BORDER);
        graphics.fill(x + 15, y, x + 16, y + 16, BORDER);
        Font font = client.font;
        Component text = builtLabel;
        float scale = 0.75f;
        float width = font.width(text) * scale;
        graphics.pose().pushMatrix();
        graphics.pose().translate(x + (16f - width) / 2f, y + (16f - 9f * scale) / 2f);
        graphics.pose().scale(scale, scale);
        graphics.text(font, text, 0, 0, 0xFFFFFFFF, true);
        graphics.pose().popMatrix();
        if (hover) {
            int[] m = mouse(client);
            graphics.setComponentTooltipForNextFrame(font, builtTooltip, m[0], m[1]);
        }
    }

    // ------------------------------------------------------------------ Click and sign

    /**
     * Called by the injection in {@code slotClicked} (at the start, with the option to cancel): If the click is for the button, it is not passed to the server (on an empty slot
     * there would be nothing to do), instead a click on the clock is, and the sign is noted. Other kinds of click on the button (shift, middle) do nothing. Returns true if the
     * click is thereby dealt with.
     */
    public static boolean onSlotClick(AbstractContainerScreen<?> screen, Slot slot, ContainerInput type) {
        if (!FeatureGate.auctionDuration()) return false;
        int target = buttonSlot;
        int custom = customSlot;
        if (target < 0 || custom < 0 || slot == null || slot.index != target || slot.container instanceof Inventory) return false;
        if (type != ContainerInput.PICKUP) return true;
        long now = System.currentTimeMillis();
        Minecraft client = Minecraft.getInstance();
        if (now - lastClick < CLICK_GAP_MILLIS || client.player == null || client.gameMode == null) return true;
        lastClick = now;
        pendingUntil = now + PENDING_MILLIS;
        pendingText = durationText(days());
        com.shokiteufel.shokimod.util.ModSound.playUi(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f, 1.0f);
        client.gameMode.handleContainerInput(screen.getMenu().containerId, custom, 0, ContainerInput.PICKUP, client.player);
        return true;
    }

    /**
     * Called by the injection in {@code AbstractSignEditScreen.init} (at the end): If a sign is noted and the click is not yet six seconds old, "14d" is then in the text field (an
     * existing line is replaced, the cursor is behind it). It does not confirm. The noted sign only applies to the next sign.
     */
    public static void onSignOpened(String[] messages, TextFieldHelper field) {
        long until = pendingUntil;
        if (until == 0L) return;
        pendingUntil = 0L;
        if (!pendingValid(until, System.currentTimeMillis()) || !FeatureGate.auctionDuration() || field == null) return;
        // Once into the log: the four lines of the sign - this shows whether it really was the one for the duration
        if (!signLogged) {
            signLogged = true;
            ShokiMod.LOGGER.info("[AuctionDuration] sign lines: {}", Arrays.toString(messages));
        }
        field.selectAll();
        field.insertText(pendingText);
    }

    /** Only for tests */
    static int buttonSlotForTest() {
        return buttonSlot;
    }
}
