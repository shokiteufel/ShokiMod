package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.mixin.AbstractContainerScreenAccessor;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Take an item from the inventory into the Profit Tracker: "Add" in the heading of the box, then click a stack.
 *
 * The tracker counts what comes into the inventory - but not what comes in through a window (chest, NPC, craft, Auction House), and
 * the selection list only shows what has arrived since the reset. So what the tracker did not get can be added here by hand
 * without guessing the amount: after all, one sees what is in the inventory.
 *
 * The way is that of Skysoft's Profit Tracker ("Add Item", mode "Inventory": click an item in one's own inventory,
 * ProfitTrackerHudControls.wasInventoryItemAdded, LGPL-3.0, Akinsoft). The booking is different: Skysoft adds the item to a fixed
 * list, here everything counts anyway - so the stack goes into the box as a find and is made visible (see
 * {@link ProfitTracker#takeIn}).
 *
 * The mode applies only to the inventory in which it was switched on. Whoever closes it is rid of it - without any
 * checkmark remaining somewhere that swallows the first click at the next opening.
 */
public final class InventoryPick {

    /** The inventory in which the mode was switched on - null if it is off */
    private static Screen screen;

    private InventoryPick() {
    }

    /** Is the mode on - and in the same inventory that is currently open? */
    public static boolean active() {
        Minecraft client = Minecraft.getInstance();
        return screen != null && client.gui.screen() == screen && ProfitTracker.enabled();
    }

    /** The button in the heading: on if it was off, off if it was on */
    public static void toggle() {
        screen = active() ? null : Minecraft.getInstance().gui.screen();
    }

    /**
     * A click in the inventory. Takes the stack under the mouse into the tracker if the mode is on.
     *
     * @param onePiece with the shift key held: only one piece instead of the whole stack
     * @return true if the click is consumed - then the game does not pick up a stack
     */
    public static boolean handleClick(boolean onePiece) {
        if (!active()) return false;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !(client.gui.screen() instanceof AbstractContainerScreen<?> container)) return false;

        Slot slot = ((AbstractContainerScreenAccessor) container).shokimod$hoveredSlot();
        // Only one's own inventory: what lies in a chest or in the crafting grid does not belong to the player yet
        if (slot == null || slot.container != client.player.getInventory() || !slot.hasItem()) return false;

        ItemStack stack = slot.getItem();
        String itemId = SkyBlockItems.idOf(stack);
        if (itemId == null) {
            say(Component.literal("That item has no SkyBlock id - the tracker cannot take it.").withStyle(ChatFormatting.RED));
            return true;
        }

        int amount = onePiece ? 1 : stack.getCount();
        ProfitTracker.takeIn(itemId, amount);
        say(Component.literal("Added ").withStyle(ChatFormatting.YELLOW)
                .append(Component.literal(ProfitTracker.nameOf(itemId) + " x" + amount).withStyle(ChatFormatting.WHITE))
                .append(Component.literal(" to the Profit tracker").withStyle(ChatFormatting.YELLOW)));
        return true;
    }

    private static void say(Component text) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA).append(text));
    }
}
