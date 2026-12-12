package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.render.hud.NearbyOverlay;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * With the chat open, the boxes lie below the chat (user 19.11.: "like Tab, the chat should also be above Shoki's windows").
 *
 * ChatScreen.extractRenderState (same in 26.1, 26.2 and 26.3, checked via javap) first draws the input bar, then the chat history
 * and lastly calls Screen.extractRenderState - and that is where the NearbyOverlayMixin attaches the boxes, so above the chat. Here, at the start of the
 * method, they come before all that: what is extracted afterwards lies on top.
 *
 * If the injection does not find its target ({@code require = 0}), the game keeps running, and the NearbyOverlayMixin draws the boxes as before
 * over the chat - they are never missing.
 */
@Mixin(ChatScreen.class)
public class ChatScreenPanelsMixin {

    @Inject(method = "extractRenderState", at = @At("HEAD"), require = 0)
    private void shokimod$panelsUnderChat(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        NearbyOverlay.drawUnderChat(graphics);
    }
}
