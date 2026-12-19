package com.shokiteufel.shokimod.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.shokiteufel.shokimod.render.hud.NearbyOverlay;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The fallback of the fallback (since 2.16.30): Chest value above a storage overview that cancels the whole drawing of the window.
 *
 * <p>{@link ScreenFallbackMixin} draws Chest value at the end of {@code Screen.extractRenderStateWithTooltipAndSubtitles} when a window cancels {@code extractRenderState}
 * (Skysoft). NoammAddons' storage overlay cancels one step earlier: its {@code MixinScreen.onRenderPre} cancels {@code extractRenderStateWithTooltipAndSubtitles} at the
 * start and draws its own picture from there - the end of that method is never reached, and no panel of the mod was drawn (the user, 19.12.: "Storage value must stay in
 * the foreground while the storage is open; with Noamm's overlay you no longer see the value").
 *
 * <p>So the call itself is wrapped, in {@code Gui.extractRenderState} (26.3 jar via javap: the only call of {@code extractRenderStateWithTooltipAndSubtitles}): before it
 * the frame is noted as not drawn yet, after it {@link NearbyOverlay#drawIfMissed} runs if the injection at the end of the window's method did not. Nothing is asked of
 * any particular mod.
 *
 * <p>Listed in {@code shokimod-overlay.mixins.json}, which is not required: if the call does not exist like this, nothing happens and the game starts.
 */
@Mixin(Gui.class)
public class GuiScreenPassMixin {

    private static final String SCREEN_CALL = "Lnet/minecraft/client/gui/screens/Screen;extractRenderStateWithTooltipAndSubtitles(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V";

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = SCREEN_CALL), require = 0)
    private void shokimod$aroundScreen(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, Operation<Void> original) {
        NearbyOverlay.frameStart();
        original.call(screen, graphics, mouseX, mouseY, partialTick);
        NearbyOverlay.drawIfMissed(graphics, screen);
    }
}
