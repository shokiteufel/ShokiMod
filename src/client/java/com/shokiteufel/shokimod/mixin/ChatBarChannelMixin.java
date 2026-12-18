package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.chat.CurrentChatDisplay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Chat > Current Chat Display > In Chat Bar: the chat you are in stands in the input line itself, in front of what you type ("Party: hello"). The input field moves to the right by
 * the width of that word and gets narrower by as much, so the typed text, the cursor and the clicks all stay where the game expects them; nothing of the message is changed.
 *
 * In the mixin configuration that is not required, each injection with {@code require = 0}: if a target is missing in a version, only this feature is missing.
 */
@Mixin(ChatScreen.class)
public abstract class ChatBarChannelMixin {

    /** Where the game puts the input field: four pixels from the left edge */
    private static final int SHOKIMOD_LEFT = 4;

    @Shadow
    protected EditBox input;

    @Inject(method = "extractRenderState", at = @At("HEAD"), require = 0)
    private void shokimod$makeRoom(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (input == null) return;
        String prefix = CurrentChatDisplay.barPrefix(input.getValue());
        ChatScreen self = (ChatScreen) (Object) this;
        int shift = prefix.isEmpty() ? 0 : Minecraft.getInstance().font.width(prefix);
        if (input.getX() != SHOKIMOD_LEFT + shift) {
            input.setX(SHOKIMOD_LEFT + shift);
            input.setWidth(Math.max(40, self.width - SHOKIMOD_LEFT - shift));
        }
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"), require = 0)
    private void shokimod$drawChannel(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (input == null) return;
        String prefix = CurrentChatDisplay.barPrefix(input.getValue());
        if (prefix.isEmpty()) return;
        graphics.text(Minecraft.getInstance().font, prefix, SHOKIMOD_LEFT, input.getY(), 0xFFFFFFFF, true);
    }
}
