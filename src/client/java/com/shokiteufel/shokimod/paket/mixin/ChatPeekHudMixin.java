package com.shokiteufel.shokimod.paket.mixin;

import com.shokiteufel.shokimod.handler.ChatPeek;

import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Chat > Peek Chat, first part: the chat on the game screen is drawn in foreground mode while the key is held.
 *
 * {@code Hud.extractChat(GuiGraphicsExtractor, DeltaTracker)} (private, in {@code Hud} since 26.2) draws the chat only when no chat window is open, and for that calls
 * {@code ChatComponent.extractRenderState(GuiGraphicsExtractor, Font, int, int, int, DisplayMode, boolean)} with {@code DisplayMode.BACKGROUND} (only the lines of the
 * last few seconds, fading). Here this sixth argument (index 5) is replaced by {@code FOREGROUND}: all lines, without fading - that is also how the chat
 * draws in the chat window. Target and descriptor were looked up with javap in the 26.3 jars.
 *
 * <p>Not required ({@code shokimod-pakete.mixins.json}, {@code require = 0}): if the spot does not match in another version, the mod keeps running without Peek Chat.
 * The question of whether to show it is {@link ChatPeek#peek()} - without a chosen key a single field access.
 */
@Mixin(Hud.class)
public abstract class ChatPeekHudMixin {

    @ModifyArg(method = "extractChat(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/components/ChatComponent;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V"),
            index = 5, require = 0)
    private ChatComponent.DisplayMode shokimod$peekMode(ChatComponent.DisplayMode mode) {
        return ChatPeek.peek() ? ChatComponent.DisplayMode.FOREGROUND : mode;
    }
}
