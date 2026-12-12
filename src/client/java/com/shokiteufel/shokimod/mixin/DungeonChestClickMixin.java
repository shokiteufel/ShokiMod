package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.handler.DungeonChestProfit;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Reports every click on a slot in a container window.
 *
 * Needed for the reward chests: loot and price are only in the window, and the
 * moment at which they are handed out is the click on "Open Reward Chest".
 * The mixin only reads and does not interfere.
 *
 * The signature is given in full in the target: on 26.3 there are two methods named slotClicked in AbstractContainerScreen (a private one with
 * MouseButtonEvent instead of the mouse button as int). With the bare name Mixin tries to instrument both and aborts at the second one with
 * "Invalid descriptor" - that crashes the game at startup, even with require = 0. With the signature the mixin only hits the correct
 * method; if it is missing in a different game version, it is skipped (because of require = 0) instead of ending the game.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class DungeonChestClickMixin {

    @Inject(method = "slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V",
            at = @At("HEAD"), require = 0)
    private void shokimod$slotClicked(Slot slot, int slotId, int mouseButton, ContainerInput type, CallbackInfo ci) {
        DungeonChestProfit.onSlotClick((AbstractContainerScreen<?>) (Object) this, slot);
    }
}
