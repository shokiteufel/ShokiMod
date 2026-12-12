package com.shokiteufel.shokimod.paket.mixin;

import com.shokiteufel.shokimod.handler.ChatPeek;

import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Chat > Peek Chat, second part: while the key is held, the chat calculates with the height of the open chat instead of that of the closed one.
 *
 * {@code ChatComponent.getHeight()} (private, {@code ()I}) returns the height according to {@code isChatFocused()}: when open the configured height of the open chat, otherwise that
 * of the closed one (fewer lines). Without this injection the foreground mode would only show as many lines as the closed chat. There is also a
 * static {@code getHeight(double)}; the target therefore names the whole descriptor. Looked up with javap in the 26.3 jars.
 *
 * <p>Not required ({@code shokimod-pakete.mixins.json}, {@code require = 0}): if the spot does not match, only the height is missing, and Peek Chat shows fewer lines.
 */
@Mixin(ChatComponent.class)
public abstract class ChatPeekHeightMixin {

    @Inject(method = "getHeight()I", at = @At("HEAD"), cancellable = true, require = 0)
    private void shokimod$peekHeight(CallbackInfoReturnable<Integer> cir) {
        if (ChatPeek.peek()) cir.setReturnValue(ChatPeek.focusedHeight());
    }
}
