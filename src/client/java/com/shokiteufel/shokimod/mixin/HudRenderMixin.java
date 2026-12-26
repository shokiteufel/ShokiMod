package com.shokiteufel.shokimod.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.render.HudRenderer;
import net.minecraft.client.DeltaTracker;
// 26.2: extractRenderState(GuiGraphicsExtractor, DeltaTracker) has moved from Gui to Hud
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor; // Replaced GuiGraphics
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public class HudRenderMixin {

    /**
     * Entry point into drawing from 26.2 on (before: Gui#extractRenderState):
     * public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker)
     *
     * At the end, not at the start. Drawn at the front, the boxes lie below everything that the
     * game still puts over the screen afterwards - and that includes the vignette, the
     * dark fringe toward the edges. That is exactly where the boxes sit. It tinted the
     * text dull, and to varying degrees, because its strength depends on the light
     * value: darker in the cave than above ground.
     *
     * With a window open this never stood out - there the NearbyOverlay draws the boxes
     * over the window, so after everything. That is how they looked the way they are
     * supposed to look, and exactly that is now also the case without an open window.
     *
     * Since 2.3.15 the end of the frame only draws banners and nameplates; the boxes come before that, before the chat and the player list
     * (see {@link #beforeChat}) - that too lies behind the vignette, which comes at the very front.
     */
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void onExtractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        // HudRenderer.render has also been updated to accept GuiGraphicsExtractor
        HudRenderer.render(graphics, deltaTracker);
    }

    /**
     * The boxes come before the chat, so that it and the player list (Tab key) lie above them (user 18.11. for the player list, 19.11. for
     * the chat).
     *
     * In extractRenderState the call of the private extractChat(GuiGraphicsExtractor, DeltaTracker) and that of
     * extractTabList follow one after the other; what is extracted before them lies below. The chat also starts a new layer (nextStratum) for this - what precedes it can
     * therefore never paint over it. Banners and nameplates stay at the end of the frame (see above), so that an alarm can be seen even while the key is pressed.
     * (A chat in input state does not draw extractChat; for that there is the ChatScreenPanelsMixin.)
     *
     * The target was checked via javap in the jars of 26.1, 26.2 and 26.3: one call, in 26.1 in Gui, from 26.2 in Hud.
     */
    @Inject(method = "extractRenderState", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Hud;extractChat(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V"))
    private void beforeChat(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        HudRenderer.renderPanelsBeforeChat(graphics);
    }

    /**
     * Safari > "Hide cold overlay": the frost around the screen edge is drawn from the player's frozen ticks, so the drawing is told
     * there are none. Only what is drawn changes - the cold itself stays. Cold exists in the Safari only in the icy biome.
     */
    @ModifyExpressionValue(method = "extractCameraOverlays", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getTicksFrozen()I"))
    private int hideSafariCold(int ticksFrozen) {
        return ModConfig.INSTANCE.safari.hideColdOverlay && GameState.Server.isSafari() ? 0 : ticksFrozen;
    }
}