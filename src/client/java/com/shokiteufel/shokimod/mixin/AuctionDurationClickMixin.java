package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.handler.AuctionDuration;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Inventory > Auction duration: the click on the button in the "Auction Duration" window. At the start of {@code slotClicked}; if the click is meant for the button, it is not passed to the server,
 * but instead a click on the clock ({@link AuctionDuration#onSlotClick}).
 *
 * <p>The descriptor is given in full in the target, for the same reason as in {@code DungeonChestClickMixin}: on 26.3 there are two methods named {@code slotClicked}, and with the bare
 * name Mixin aborts at the second one. Own, non-required configuration ({@code shokimod-dauer.mixins.json}): if the spot does not match in some version, only the button is missing.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class AuctionDurationClickMixin {

    @Inject(method = "slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void shokimod$slotClicked(Slot slot, int slotId, int mouseButton, ContainerInput type, CallbackInfo ci) {
        if (AuctionDuration.onSlotClick((AbstractContainerScreen<?>) (Object) this, slot, type)) ci.cancel();
    }
}
