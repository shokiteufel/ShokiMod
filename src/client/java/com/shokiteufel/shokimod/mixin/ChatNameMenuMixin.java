package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.render.hud.ChatNameMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Guild / Party > Party > Chat name menu ({@link ChatNameMenu}): the left click on a player's name in the chat opens a menu.
 *
 * ChatScreen.mouseClicked (26.3, checked via javap) finds the piece of text under the pointer for the left button and passes its style to the private
 * {@code handleComponentClicked(Style, boolean)} - the boolean is "shift is held" (insert instead of run). That is where the menu opens instead. The menu's own clicks are taken at the
 * start of mouseClicked, and it is drawn at the end of extractRenderState, above the chat lines.
 *
 * In the mixin configuration that is not required, each injection with {@code require = 0}: if a target is missing in a version, only this feature is missing.
 */
@Mixin(ChatScreen.class)
public abstract class ChatNameMenuMixin {

    @Inject(method = "handleComponentClicked(Lnet/minecraft/network/chat/Style;Z)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void shokimod$openNameMenu(Style style, boolean insertionMode, CallbackInfoReturnable<Boolean> cir) {
        if (ChatNameMenu.openFor(style, insertionMode)) cir.setReturnValue(true);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, require = 0)
    private void shokimod$nameMenuClick(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (ChatNameMenu.handleClick((ChatScreen) (Object) this, event.x(), event.y(), event.button())) cir.setReturnValue(true);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"), require = 0)
    private void shokimod$drawNameMenu(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        ChatNameMenu.draw(graphics, (ChatScreen) (Object) this, mouseX, mouseY);
    }
}
