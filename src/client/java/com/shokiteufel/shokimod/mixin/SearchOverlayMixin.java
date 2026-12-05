package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.handler.SearchOverlay;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Inventory > Search overlay: der Einsprung, wenn der Server ein Schild zum Bearbeiten oeffnet. Am Anfang von {@code LocalPlayer.openTextEdit(SignBlockEntity, SignTextSlot)} (per javap in den Jars von 26.3 nachgesehen; bei Skyblocker auf 26.2 noch mit einem {@code boolean} fuer die Seite)
 * (Skyblocker springt an derselben Stelle ein): Ist es ein Suchschild im Basar oder im Auktionshaus und das Overlay dafuer an, geht {@link SearchOverlay#open} statt des Schildes
 * auf und das Schild wird nicht geoeffnet ({@code cancellable}). In jedem anderen Fall, auch bei einem Fehler, geschieht hier nichts.
 *
 * <p>Eigene, nicht zwingende Konfiguration ({@code shokimod-suche.mixins.json}, in {@code fabric.mod.json} eingetragen): Passt die Stelle in einer Version nicht, fehlt nur das
 * Overlay - der Start bricht nicht ab. Die volle Beschreibung der Methode steht da, weil Mixin bei mehreren gleichnamigen Methoden sonst abbricht.
 */
@Mixin(LocalPlayer.class)
public abstract class SearchOverlayMixin {

    @Inject(method = "openTextEdit(Lnet/minecraft/world/level/block/entity/SignBlockEntity;Lnet/minecraft/world/level/block/entity/SignTextSlot;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void shokimod$searchOverlay(SignBlockEntity sign, SignTextSlot slot, CallbackInfo ci) {
        if (SearchOverlay.open(sign, slot)) ci.cancel();
    }
}
