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
 * Inventory > Search overlay: the injection for when the server opens a sign for editing. At the start of {@code LocalPlayer.openTextEdit(SignBlockEntity, SignTextSlot)} (checked via javap in the 26.3 jars; in Skyblocker on 26.2 still with a {@code boolean} for the side)
 * (Skyblocker injects at the same spot): if it is a search sign in the Bazaar or in the Auction House and the overlay for it is on, {@link SearchOverlay#open} opens instead of the sign
 * and the sign is not opened ({@code cancellable}). In every other case, also on an error, nothing happens here.
 *
 * <p>Own, non-required configuration ({@code shokimod-suche.mixins.json}, registered in {@code fabric.mod.json}): if the spot does not match in some version, only the
 * overlay is missing - startup does not abort. The full descriptor of the method is given because Mixin otherwise aborts when there are several methods with the same name.
 */
@Mixin(LocalPlayer.class)
public abstract class SearchOverlayMixin {

    @Inject(method = "openTextEdit(Lnet/minecraft/world/level/block/entity/SignBlockEntity;Lnet/minecraft/world/level/block/entity/SignTextSlot;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void shokimod$searchOverlay(SignBlockEntity sign, SignTextSlot slot, CallbackInfo ci) {
        if (SearchOverlay.open(sign, slot)) ci.cancel();
    }
}
