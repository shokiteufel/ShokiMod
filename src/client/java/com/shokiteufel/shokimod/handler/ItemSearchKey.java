package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.mixin.AbstractContainerScreenAccessor;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Inventory > Item search: the key that opens the search in the Bazaar or in the Auction House for the item under the pointer ({@link ItemSearch}).
 *
 * <p>Request of the user (28.11.): "a BZ/AH search connected to a hotkey - on the item one is currently hovering over, the BZ or AH search for it should open". It is meant to
 * apply in every window with slots (own inventory, chests, Bazaar, Auction House, recipe window ...), for every slot with something in it - the pointer slot comes from the
 * window itself ({@code AbstractContainerScreenAccessor#shokimod$hoveredSlot}), as with the key "Copy underbid key" ({@link AuctionUnderbid}). It is checked in every tick; a
 * search only starts when the key changes from up to down (once per press, not as long as it is held). Without a chosen key ({@link FeatureGate#itemSearch}) the tick costs
 * one check.
 */
public final class ItemSearchKey {

    private static boolean keyWasDown = false;

    private ItemSearchKey() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(ItemSearchKey::tick);
    }

    /** Pure: has someone only just pressed the key? Only the change from up to down counts, not holding it */
    static boolean pressed(boolean down, boolean wasDown) {
        return down && !wasDown;
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.itemSearch() || client.player == null || !GameState.Server.isSkyblock()
                || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            keyWasDown = false;
            return;
        }
        boolean down = ShortcutHandler.isDown(ModConfig.INSTANCE.inventory.bazaarAuction.itemSearch.searchKey);
        boolean press = pressed(down, keyWasDown);
        keyWasDown = down;
        if (!press) return;

        Slot slot = ((AbstractContainerScreenAccessor) screen).shokimod$hoveredSlot();
        if (slot == null) return;
        ItemStack stack = slot.getItem();
        if (stack.isEmpty()) return;
        ItemSearch.start(SkyBlockItems.idOf(stack), stack.getHoverName().getString());
    }
}
