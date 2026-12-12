package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.sprung.SprungMenue;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The Leap Menu replaces the Spirit Leap window: it draws instead of the window and takes the click and the key. In NoammAddons these are the
 * events {@code ScreenEvent.PreRender}, {@code ContainerEvent.MouseClick} and {@code ContainerEvent.Keyboard}.
 *
 * <p>All three methods are in {@code AbstractContainerScreen} itself and have the same signature on 26.1, 26.2 and 26.3 (checked in the jars).
 * The signature is given in full in the target; if it is missing in a different game version, the injection is skipped ({@code require = 0}), and
 * this file is in the mixin configuration that is not required: then only the Leap Menu is missing.
 *
 * <p>Without the Leap Menu (or in a different window), every injection only asks {@link SprungMenue#uebernimmt} and does nothing.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class SprungMenueMixin {

    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void shokimod$zeichnen(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) (Object) this;
        if (SprungMenue.uebernimmt(screen)) {
            // An error in the menu should never end the game: then from now on the server's window applies again
            try {
                SprungMenue.zeichnen(graphics, screen, mouseX, mouseY);
                ci.cancel();
            } catch (RuntimeException e) {
                SprungMenue.gestoert("drawing", e);
            }
        }
    }

    @Inject(method = "mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void shokimod$klick(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        try {
            if (SprungMenue.klick((AbstractContainerScreen<?>) (Object) this, event.button(), event.x(), event.y())) cir.setReturnValue(true);
        } catch (RuntimeException e) {
            SprungMenue.gestoert("click", e);
        }
    }

    @Inject(method = "keyPressed(Lnet/minecraft/client/input/KeyEvent;)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void shokimod$taste(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        try {
            if (SprungMenue.taste((AbstractContainerScreen<?>) (Object) this, event.key())) cir.setReturnValue(true);
        } catch (RuntimeException e) {
            SprungMenue.gestoert("key", e);
        }
    }
}
