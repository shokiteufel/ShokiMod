package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.render.hud.NearbyOverlay;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the Nearby box last, so that it lies over the open window. */
@Mixin(Screen.class)
public class NearbyOverlayMixin {

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void shokimod$drawNearby(GuiGraphicsExtractor graphics, int mouseX, int mouseY,
                                     float partialTick, CallbackInfo ci) {
        if (!NearbyOverlay.anyPanel()) return;
        NearbyOverlay.draw(graphics);
    }
}
