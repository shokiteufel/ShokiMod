package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.util.TextCodes;
import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.util.BazaarIconRules;
import com.shokiteufel.shokimod.util.BazaarIconRules.Info;
import com.shokiteufel.shokimod.util.BazaarIconRules.Kind;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Inventory > Bazaar > Custom icons: In the bazaar window some buttons get an image you recognise at a glance (request from the user, 5.12.): "Create Buy Order" and "Create
 * Sell Offer" of every product are a slip of paper with "Buy" and a slip with "Sell" instead of the two maps, and the map to the left of the torch in the bottom row is a clock instead
 * of a map (for the history). Which slot is meant is determined by the rules in {@link BazaarIconRules}.
 *
 * <p><b>It only changes what you see.</b> The item in the slot remains the real one: description (tooltip) and click are those of the button, the server notices nothing. Drawing happens in
 * two steps: The injection {@link com.shokiteufel.shokimod.mixin.BazaarIconsMixin} swaps the item for a paper or a clock while the slot is drawn ({@link
 * #replace}, recognised by the item itself - the same instance as in the slot); after that {@link #onSlotDrawn} writes "Buy" or "Sell" on the paper.
 *
 * <p>Reading happens in every tick as long as a bazaar window is open (Hypixel only fills the slots after opening). Labels, widths and paper are ready in fields: nothing
 * is built and nothing is measured in the draw call. The names of a window's maps are in the log once per change ({@code [BazaarIcons]}) - so it also shows there what the
 * map next to the torch is really called.
 *
 * <p>Part of the Bazaar folder (Inventory > Bazaar / Auction House) and therefore a feature of the 26.3 transition: dormant when the 26.3 switch is off; off by default.
 */
public final class BazaarCustomIcons {

    private static final int BUY_COLOUR = 0xFF1B7F1B;
    private static final int SELL_COLOUR = 0xFFB01818;
    private static final float LABEL_SCALE = 0.6f;
    private static final Component BUY_LABEL = Component.literal("Buy").withStyle(ChatFormatting.BOLD);
    private static final Component SELL_LABEL = Component.literal("Sell").withStyle(ChatFormatting.BOLD);

    /** The item in the slot (the same instance) -> image. Rebuilt in the tick, only read while drawing */
    private static volatile Map<ItemStack, Kind> byStack = new IdentityHashMap<>();
    /** Slot number -> image; null where nothing is replaced */
    private static volatile Kind[] bySlot = new Kind[0];
    private static ItemStack paper;
    private static ItemStack clock;
    /** The width of the labels at {@link #LABEL_SCALE}: measured in the tick (the font does not change), only read while drawing */
    private static volatile float buyWidth;
    private static volatile float sellWidth;
    private static String lastLog = "";

    private BazaarCustomIcons() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(BazaarCustomIcons::tick);
    }

    private static void clear() {
        if (!byStack.isEmpty()) byStack = new IdentityHashMap<>();
        if (bySlot.length != 0) bySlot = new Kind[0];
        lastLog = "";
    }

    // ------------------------------------------------------------------ Reading

    private static void tick(Minecraft client) {
        if (!FeatureGate.bazaarCustomIcons() || client.player == null || !GameState.Server.isSkyblock()
                || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)
                || !BazaarIconRules.isBazaarTitle(screen.getTitle().getString())) {
            clear();
            return;
        }
        if (buyWidth == 0f) {
            Font font = client.font;
            buyWidth = font.width(BUY_LABEL) * LABEL_SCALE;
            sellWidth = font.width(SELL_LABEL) * LABEL_SCALE;
        }
        List<Slot> slots = screen.getMenu().slots;
        List<Info> infos = new ArrayList<>(slots.size());
        int highest = -1;
        for (Slot slot : slots) {
            if (slot.container instanceof Inventory) continue;
            highest = Math.max(highest, slot.index);
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) continue;
            boolean map = stack.is(Items.FILLED_MAP) || stack.is(Items.MAP);
            boolean torch = stack.is(Items.TORCH) || stack.is(Items.REDSTONE_TORCH);
            infos.add(new Info(slot.index, map, torch, stack.getHoverName().getString()));
        }
        Map<Integer, Kind> found = BazaarIconRules.kinds(infos);
        IdentityHashMap<ItemStack, Kind> stacks = new IdentityHashMap<>();
        Kind[] kinds = new Kind[highest + 1];
        for (Slot slot : slots) {
            if (slot.container instanceof Inventory) continue;
            Kind kind = found.get(slot.index);
            if (kind == null) continue;
            kinds[slot.index] = kind;
            stacks.put(slot.getItem(), kind);
        }
        byStack = stacks;
        bySlot = kinds;
        log(screen.getTitle().getString(), infos, found);
    }

    /**
     * Once per change into the log: how many slips and which slot is the history - and all maps of the window with number and name, so that you can see what the map next to the
     * torch is really called (six at most). A window that is still empty is not reported.
     */
    private static void log(String title, List<Info> infos, Map<Integer, Kind> found) {
        if (infos.isEmpty()) return;
        int buy = 0;
        int sell = 0;
        String history = "none";
        for (Map.Entry<Integer, Kind> entry : found.entrySet()) {
            if (entry.getValue() == Kind.BUY) buy++;
            else if (entry.getValue() == Kind.SELL) sell++;
            else if (entry.getValue() == Kind.HISTORY) history = String.valueOf(entry.getKey());
        }
        StringBuilder maps = new StringBuilder();
        int shown = 0;
        for (Info info : infos) {
            if (!info.map() || shown++ >= 6) continue;
            maps.append(info.index()).append("='").append(TextCodes.strip(info.name())).append("' ");
        }
        String summary = "window \"" + TextCodes.strip(title) + "\": buy " + buy + ", sell " + sell + ", history slot " + history + "; maps: " + maps;
        if (!summary.equals(lastLog)) {
            lastLog = summary;
            ShokiMod.LOGGER.info("[BazaarIcons] {}", summary);
        }
    }

    // ------------------------------------------------------------------ Drawing

    /**
     * From the injection while a slot is drawn: the item that gets drawn. A button that gets a different image returns a paper (Buy, Sell) or a clock (history);
     * everything else is returned unchanged. One lookup in a table per slot - without an open bazaar window it is empty.
     */
    public static ItemStack replace(ItemStack stack) {
        Map<ItemStack, Kind> table = byStack;
        if (table.isEmpty() || stack == null) return stack;
        Kind kind = table.get(stack);
        if (kind == null) return stack;
        if (kind == Kind.HISTORY) {
            if (clock == null) clock = new ItemStack(Items.CLOCK); // frame-ok: once on the first hit, after that it is in the field
            return clock;
        }
        if (paper == null) paper = new ItemStack(Items.PAPER); // frame-ok: once on the first hit, after that it is in the field
        return paper;
    }

    /** From the injection after a slot has been drawn: "Buy" (green) or "Sell" (red) centred on the paper */
    public static void onSlotDrawn(GuiGraphicsExtractor graphics, Slot slot) {
        Kind[] kinds = bySlot;
        int index = slot.index;
        if (index < 0 || index >= kinds.length) return;
        Kind kind = kinds[index];
        if ((kind != Kind.BUY && kind != Kind.SELL) || slot.container instanceof Inventory) return;
        // The item in the slot must still be the one that was read (it may have changed within one frame)
        if (byStack.get(slot.getItem()) != kind) return;
        boolean buy = kind == Kind.BUY;
        float width = buy ? buyWidth : sellWidth;
        graphics.pose().pushMatrix();
        graphics.pose().translate(slot.x + (16f - width) / 2f, slot.y + 8f - 9f * LABEL_SCALE / 2f + 1f);
        graphics.pose().scale(LABEL_SCALE, LABEL_SCALE);
        graphics.text(Minecraft.getInstance().font, buy ? BUY_LABEL : SELL_LABEL, 0, 0, buy ? BUY_COLOUR : SELL_COLOUR, false);
        graphics.pose().popMatrix();
    }
}
