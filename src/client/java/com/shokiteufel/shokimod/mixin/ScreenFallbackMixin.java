package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.render.hud.NearbyOverlay;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The fallback for the boxes (since 2.9.13): draws them when a window aborts the ordinary path.
 *
 * <p>The boxes are drawn at the end of {@code Screen.extractRenderState} ({@link NearbyOverlayMixin}). Skysoft's storage overview (Storage Overlay) aborts this method
 * at the start ({@code ScreenMixin.skysoftSuppressStorageOverlayWidgets}, {@code ci.cancel()}) and only draws its image later, in its own layer, shortly before the
 * deferred elements. The injection at the end of {@code extractRenderState} never ran there: no box of the mod was above the overview - not even Chest value (report by the
 * user with {@code latest.log}: "[ChestValue] Ender Chest (9/9): 16 slots with an item, 7 of them with an item id" - read, but drawn nowhere).
 *
 * <p>{@code Screen.extractRenderStateWithTooltipAndSubtitles} (in the 26.3 jar via javap: nextStratum, extractBackground, nextStratum, extractRenderState, extractDeferredElements)
 * calls {@code extractRenderState} exactly once in every frame. At the start it is noted that nothing has been drawn in this frame yet ({@link NearbyOverlay#frameStart()}), at the
 * end - above everything, also above Skysoft's layer - {@link NearbyOverlay#drawIfMissed} draws Chest value if the ordinary path drew nothing (and remembers the
 * window). If it ran, nothing happens here.
 *
 * <p>Since 2.11.12 all other boxes lie BEHIND the overview (the user's request, 5.12.: "of the whole HUD, everything should be behind the Storage overlay, only the Chest value in front"):
 * before the call {@code Screen.extractRenderState} - after the background, before Skysoft's layer, which only follows before {@code extractDeferredElements} -
 * {@link NearbyOverlay#drawBehindOverlay} draws them for a window whose ordinary path was aborted in the previous frame. The order is fixed without any ranking of the mods: the two
 * spots are at different calls of the same method.
 *
 * <p>This file is listed in {@code shokimod-overlay.mixins.json}, a configuration that is not required: if the method does not exist like this in some version, nothing happens - the
 * boxes are then only missing where a window aborts the ordinary path -, and the game starts.
 */
@Mixin(Screen.class)
public class ScreenFallbackMixin {

    private static final String TARGET = "extractRenderStateWithTooltipAndSubtitles(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V";
    /** The call of the window itself in this method (via javap: invokevirtual Screen.extractRenderState after the second nextStratum) */
    private static final String BEHIND_TARGET = "Lnet/minecraft/client/gui/screens/Screen;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V";

    @Inject(method = TARGET, at = @At("HEAD"), require = 0)
    private void shokimod$frameStart(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        NearbyOverlay.frameStart();
    }

    @Inject(method = TARGET, at = @At(value = "INVOKE", target = BEHIND_TARGET), require = 0)
    private void shokimod$drawBehindOverlay(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        NearbyOverlay.drawBehindOverlay(graphics, (Screen) (Object) this);
    }

    @Inject(method = TARGET, at = @At("RETURN"), require = 0)
    private void shokimod$drawIfMissed(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        NearbyOverlay.drawIfMissed(graphics, (Screen) (Object) this);
    }
}
