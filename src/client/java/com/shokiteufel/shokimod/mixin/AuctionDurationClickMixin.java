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
 * Inventory > Auction duration: der Klick auf den Knopf im Fenster "Auction Duration". Am Anfang von {@code slotClicked}; gilt der Klick dem Knopf, wird er nicht an den Server gegeben,
 * sondern ein Klick auf die Uhr ({@link AuctionDuration#onSlotClick}).
 *
 * <p>Die Beschreibung steht vollstaendig im Ziel, aus demselben Grund wie bei {@code DungeonChestClickMixin}: Auf 26.3 gibt es zwei Methoden namens {@code slotClicked}, und mit dem blossen
 * Namen bricht Mixin bei der zweiten ab. Eigene, nicht zwingende Konfiguration ({@code shokimod-dauer.mixins.json}): Passt die Stelle in einer Version nicht, fehlt nur der Knopf.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class AuctionDurationClickMixin {

    @Inject(method = "slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void shokimod$slotClicked(Slot slot, int slotId, int mouseButton, ContainerInput type, CallbackInfo ci) {
        if (AuctionDuration.onSlotClick((AbstractContainerScreen<?>) (Object) this, slot, type)) ci.cancel();
    }
}
