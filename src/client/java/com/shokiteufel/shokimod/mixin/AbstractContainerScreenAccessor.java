package com.shokiteufel.shokimod.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Der Platz, über dem die Maus gerade steht.
 *
 * Das Feld ist geschützt, und die Methode, die es berechnet, ist privat. Es wird in jedem Bild neu gesetzt, ist also beim Klick der
 * Platz, den man gerade sieht.
 */
@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {

    @Accessor("hoveredSlot")
    Slot shokimod$hoveredSlot();

    /** Der linke Rand des Fensters auf dem Bildschirm: Die Plätze (Slot.x) sind von hier aus gezählt */
    @Accessor("leftPos")
    int shokimod$leftPos();

    /** Der obere Rand des Fensters auf dem Bildschirm: Die Plätze (Slot.y) sind von hier aus gezählt */
    @Accessor("topPos")
    int shokimod$topPos();
}
