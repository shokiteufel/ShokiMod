package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.handler.ExperimentTable;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Experiments > Block wrong clicks: der Klick auf einen Platz in einem Fenster des Experimentation Table, am Anfang von {@code slotClicked}. Ist es im Chronomatron nicht der
 * naechste Klick der Folge und die Sperre an, wird er nicht an den Server gegeben (eine Verwechslung beendet sonst die Runde).
 *
 * <p>Die Signatur steht vollstaendig im Ziel, aus demselben Grund wie bei {@code DungeonChestClickMixin} und {@code AuctionDurationClickMixin}: Auf 26.3 gibt es zwei Methoden
 * namens {@code slotClicked}, und mit dem blossen Namen bricht Mixin bei der zweiten ab. Fehlt die Methode in einer anderen Spielversion, wird der Mixin (wegen
 * {@code require = 0}) uebersprungen, statt das Spiel zu beenden.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class ExperimentClickMixin {

    @Inject(method = "slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void shokimod$slotClicked(Slot slot, int slotId, int mouseButton, ContainerInput type, CallbackInfo ci) {
        if (ExperimentTable.onSlotClick((AbstractContainerScreen<?>) (Object) this, slot)) ci.cancel();
    }
}
