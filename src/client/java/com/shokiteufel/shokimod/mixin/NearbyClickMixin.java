package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.render.hud.NearbyOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Intercepts the click on the Nearby box before the open window gets it.
 *
 * Here instead of in the Screen: Screen does not declare mouseClicked itself, it is a
 * default method of the interface - and the inventory of all things overrides
 * it. Every click, however, goes through onButton.
 */
@Mixin(MouseHandler.class)
public class NearbyClickMixin {

    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void shokimod$onButton(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        // Only with a window open and only on press, not on release
        if (client.gui.screen() == null || action != 1 || client.getWindow() == null) return;
        // If the box is off, nothing is converted here either
        if (!NearbyOverlay.anyClickable()) return;

        double scaleX = (double) client.getWindow().getGuiScaledWidth()
                / client.getWindow().getScreenWidth();
        double scaleY = (double) client.getWindow().getGuiScaledHeight()
                / client.getWindow().getScreenHeight();

        if (NearbyOverlay.handleClick(client.mouseHandler.xpos() * scaleX,
                client.mouseHandler.ypos() * scaleY, info.button())) {
            ci.cancel();
        }
    }
}
