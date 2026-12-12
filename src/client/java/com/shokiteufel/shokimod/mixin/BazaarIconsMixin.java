package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.handler.BazaarCustomIcons;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Inventory > Bazaar > Custom icons: the injection that swaps the image of a button in the Bazaar window. In {@code extractSlot}, the call that draws the item
 * ({@code GuiGraphicsExtractor.item}) - the same spot where {@code SlotBackgroundMixin} draws the background (checked in the 26.3 bytecode). The first value of the call, the
 * item, goes through {@link BazaarCustomIcons#replace}; the item in the slot remains the real one, only the drawn image is a different one.
 *
 * <p>Own, non-required configuration ({@code shokimod-symbole.mixins.json}, registered in {@code fabric.mod.json}): if the spot does not match in some version, only the new
 * images are missing - startup does not abort. The full descriptor of the method is given because Mixin otherwise aborts when there are several methods with the same name.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class BazaarIconsMixin {

    @ModifyArg(method = "extractSlot(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/inventory/Slot;II)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;item(Lnet/minecraft/world/item/ItemStack;III)V"),
            index = 0, require = 0)
    private ItemStack shokimod$customIcon(ItemStack stack) {
        return BazaarCustomIcons.replace(stack);
    }
}
