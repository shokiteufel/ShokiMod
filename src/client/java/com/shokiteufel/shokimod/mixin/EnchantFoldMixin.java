package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.handler.EnchantFold;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Inventory > Toggle Enchants ({@link EnchantFold}): folds the enchantments in the description of the item under the pointer.
 *
 * AbstractContainerScreen.getTooltipFromContainerItem (26.3, checked via javap) returns the finished lines of the item: everything that hooks into the item's description itself
 * (Fabric's ItemTooltipCallback, other mods that recolor or rewrite the enchantments) has run by then. Folding earlier, in the callback, left another mod with line numbers that
 * no longer fit: it wrote its own list below the folded line and took the stats away (the user's screenshot, 19 December). The late priority is for the same reason.
 *
 * In a mixin configuration that is not required, with {@code require = 0}: if the target is missing in a version, only this feature is missing.
 */
@Mixin(value = AbstractContainerScreen.class, priority = 1500)
public abstract class EnchantFoldMixin {

    @Inject(method = "getTooltipFromContainerItem", at = @At("RETURN"), cancellable = true, require = 0)
    private void shokimod$foldEnchants(ItemStack stack, CallbackInfoReturnable<List<Component>> cir) {
        List<Component> folded = EnchantFold.fold(stack, cir.getReturnValue());
        if (folded != null) cir.setReturnValue(folded);
    }
}
