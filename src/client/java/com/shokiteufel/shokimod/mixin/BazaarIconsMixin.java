package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.handler.BazaarCustomIcons;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Inventory > Bazaar > Custom icons: der Einsprung, der das Bild eines Knopfes im Fenster des Basars tauscht. In {@code extractSlot} der Aufruf, der den Gegenstand zeichnet
 * ({@code GuiGraphicsExtractor.item}) - dieselbe Stelle, an der {@code SlotBackgroundMixin} den Untergrund zeichnet (am Bytecode von 26.3 nachgesehen). Der erste Wert des Aufrufs, der
 * Gegenstand, geht durch {@link BazaarCustomIcons#replace}; der Gegenstand im Platz bleibt der echte, nur das gezeichnete Bild ist ein anderes.
 *
 * <p>Eigene, nicht zwingende Konfiguration ({@code shokimod-symbole.mixins.json}, in {@code fabric.mod.json} eingetragen): Passt die Stelle in einer Version nicht, fehlen nur die neuen
 * Bilder - der Start bricht nicht ab. Die volle Beschreibung der Methode steht da, weil Mixin bei mehreren gleichnamigen Methoden sonst abbricht.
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
