package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.chat.ChatTabs;

import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.function.Predicate;

/**
 * Chat > Chat Tabs: the injections into the history of the chat ({@code ChatComponent}). Checked in the 26.3 bytecode:
 *
 * <ul>
 *   <li>{@code addMessage} builds the line, asks the filter ({@code visibleMessageFilter.test}) and writes it ONLY on "yes" into the display and into the history; a rejected line is
 *       gone for good. With a tab as filter it would then be missing in the All tab. The first injection replaces the question: as long as a tab applies, the line goes into the
 *       history in any case; the second one only shows it in the display if the filter wanted it.</li>
 *   <li>{@code addMessageToQueue} (the history) and {@code addMessageToDisplayQueue} (the display) cut off at one hundred; with tabs more remains ({@link ChatTabs#historyLimit()}).</li>
 * </ul>
 *
 * <p>Model: Skysoft's {@code ChatComponentMixin} (read in the clone); there it is written with {@code WrapOperation}, here with {@code Redirect} and a flag, so that it works without
 * MixinExtras. The line is added on the main thread, one flag per chat is enough.
 *
 * <p>Own, non-required configuration ({@code shokimod-chattabs.mixins.json}, registered in {@code fabric.mod.json}): if a spot does not match in some version, only the tabs are missing
 * - startup does not abort. More important: {@link ChatTabs} only sets the filter once the first injection has been called ({@link ChatTabs#noteStorageHook()}); if it does not apply, no
 * line is lost.
 */
@Mixin(ChatComponent.class)
public abstract class ChatComponentTabsMixin {

    @Shadow
    protected abstract void addMessageToDisplayQueue(GuiMessage message);

    /** Did the filter want the line that is currently being added? */
    @Unique
    private boolean shokimod$lastWanted = true;

    @Redirect(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V",
            at = @At(value = "INVOKE", target = "Ljava/util/function/Predicate;test(Ljava/lang/Object;)Z"), require = 0)
    @SuppressWarnings("unchecked")
    private boolean shokimod$storeEvenIfHidden(Predicate<?> filter, Object message) {
        ChatTabs.noteStorageHook();
        boolean wanted = ((Predicate<Object>) filter).test(message);
        shokimod$lastWanted = wanted;
        return wanted || ChatTabs.filterApplied();
    }

    @Redirect(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;addMessageToDisplayQueue(Lnet/minecraft/client/multiplayer/chat/GuiMessage;)V"), require = 0)
    private void shokimod$showOnlyWhatTheFilterWants(ChatComponent chat, GuiMessage message) {
        if (shokimod$lastWanted) addMessageToDisplayQueue(message);
    }

    @ModifyConstant(method = "addMessageToQueue", constant = @Constant(intValue = 100), require = 0)
    private int shokimod$longerHistory(int vanilla) {
        return ChatTabs.historyLimit();
    }

    @ModifyConstant(method = "addMessageToDisplayQueue", constant = @Constant(intValue = 100), require = 0)
    private int shokimod$longerDisplay(int vanilla) {
        return ChatTabs.historyLimit();
    }
}
