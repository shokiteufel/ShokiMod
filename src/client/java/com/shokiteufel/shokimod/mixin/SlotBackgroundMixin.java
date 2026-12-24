package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.handler.AuctionDuration;
import com.shokiteufel.shokimod.handler.BazaarCustomIcons;
import com.shokiteufel.shokimod.handler.ChocolateFactory;
import com.shokiteufel.shokimod.handler.BookLevels;
import com.shokiteufel.shokimod.handler.FishingProfitReader;
import com.shokiteufel.shokimod.handler.HeartPerks;
import com.shokiteufel.shokimod.handler.HuntingBoxValue;
import com.shokiteufel.shokimod.handler.PetLevelNumbers;
import com.shokiteufel.shokimod.handler.SackOverview;
import com.shokiteufel.shokimod.handler.SackValue;
import com.shokiteufel.shokimod.handler.StatsTuning;
import com.shokiteufel.shokimod.handler.ShopValues;
import com.shokiteufel.shokimod.handler.TrashBooks;
import com.shokiteufel.shokimod.handler.VisitorWindow;
import com.shokiteufel.shokimod.handler.WindowHighlights;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A background behind the item in a slot - before the item is drawn, so that it lies on top.
 *
 * The same spot that Feesh takes: in {@code extractSlot} the call that draws the item. It is the same in
 * 26.1, 26.2 and 26.3 (checked in the bytecode). The mixin only draws and does not interfere.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class SlotBackgroundMixin {

    @Inject(method = "extractSlot(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/inventory/Slot;II)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;item(Lnet/minecraft/world/item/ItemStack;III)V"))
    private void shokimod$beforeItem(GuiGraphicsExtractor graphics, Slot slot, int x, int y, CallbackInfo ci) {
        TrashBooks.onSlot(graphics, slot);
        // Inventory > Bazaar: Purchase helper and Order helper mark slots of the container
        WindowHighlights.onSlot(graphics, slot);
        // Inventory > NPC Shop Values: the item whose line in the list the pointer is on lights up
        ShopValues.onSlot(graphics, slot);
        // Inventory > Sack value: the entry whose line in the list the pointer is on lights up in the sack
        SackValue.onSlot(graphics, slot);
        // Inventory > Sack overview: in the "Sack of Sacks" menu, the button of a sack that has never been opened gets a red background
        SackOverview.onSlot(graphics, slot);
        // Inventory > Hunting Box value: the shard whose line in the list the pointer is on lights up in the box
        HuntingBoxValue.onSlot(graphics, slot);
        // Inventory > Heart perks: the colored field behind the perk in the windows Heart of the Mountain and Heart of the Forest
        HeartPerks.onSlot(graphics, slot);
        // /shoki fishingprofit: the slots to click on the way through a menu
        FishingProfitReader.onSlot(graphics, slot);
        // /shoki dyecheck: the button to click
        com.shokiteufel.shokimod.handler.DyeCheck.onSlot(graphics, slot);
    }

    /**
     * After the item, still before the tooltip: the locked button in a visitor's window is darkened, the better one gets a border. This is here and not
     * after the whole window, because the description (tooltip) is drawn at the end of the window - whatever came after that would lie over its text (up to 2.5.15 a grey
     * square on "Accept Offer"). The same method as above, the same signature (checked in the bytecode in 26.1, 26.2 and 26.3); RETURN exists in every method.
     */
    @Inject(method = "extractSlot(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/inventory/Slot;II)V", at = @At("RETURN"))
    private void shokimod$afterSlot(GuiGraphicsExtractor graphics, Slot slot, int x, int y, CallbackInfo ci) {
        VisitorWindow.onSlotDrawn(graphics, slot);
        // Inventory > Bazaar > Order icons: the small sign at the top left of the slot, above the item
        WindowHighlights.onSlotDrawn(graphics, slot);
        // Inventory > Book level: the level of an enchanted book, at the bottom right of the slot
        BookLevels.onSlotDrawn(graphics, slot);
        // Inventory > Pet level number: the level of a pet that is not yet maxed, at the bottom right of the slot
        PetLevelNumbers.onSlotDrawn(graphics, slot);
        // Inventory > Pet candy number: the Pet Candy used on a pet, at the top left of the slot
        com.shokiteufel.shokimod.handler.PetCandyNumbers.onSlotDrawn(graphics, slot);
        // Inventory > Auction duration: the button for the longest time on the empty slot next to "Custom Duration"
        AuctionDuration.onSlotDrawn(graphics, slot);
        // Inventory > Bazaar > Custom icons: "Buy" or "Sell" on the paper instead of the map
        BazaarCustomIcons.onSlotDrawn(graphics, slot);
        // Inventory > Heart perks: the level of the perk at the bottom right of the slot
        HeartPerks.onSlotDrawn(graphics, slot);
        // Inventory > Stats tuning: the points in the stat and the free points at the bottom right of the slot
        StatsTuning.onSlotDrawn(graphics, slot);
        // Inventory > Chocolate Factory: the level of the employees and upgrades at the bottom right of the slot
        ChocolateFactory.onSlotDrawn(graphics, slot);
        // /shoki fishingprofit: the frame around them
        FishingProfitReader.onSlotDrawn(graphics, slot);
        com.shokiteufel.shokimod.handler.DyeCheck.onSlotDrawn(graphics, slot);
    }
}
