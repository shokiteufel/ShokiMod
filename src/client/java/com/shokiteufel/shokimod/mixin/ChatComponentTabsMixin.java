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
 * Chat > Chat Tabs: die Einspruenge am Verlauf des Chats ({@code ChatComponent}). Am Bytecode von 26.3 nachgesehen:
 *
 * <ul>
 *   <li>{@code addMessage} baut die Zeile, fragt den Filter ({@code visibleMessageFilter.test}) und schreibt sie NUR bei "ja" in die Anzeige und in den Verlauf; eine abgelehnte Zeile ist
 *       fuer immer weg. Mit einem Reiter als Filter fehlte sie dann im Reiter All. Der erste Einsprung ersetzt die Frage: Solange ein Reiter gilt, kommt die Zeile in jedem Fall in den
 *       Verlauf; der zweite zeigt sie nur dann in der Anzeige, wenn der Filter sie wollte.</li>
 *   <li>{@code addMessageToQueue} (der Verlauf) und {@code addMessageToDisplayQueue} (die Anzeige) schneiden bei hundert ab; mit Reitern bleibt mehr stehen ({@link ChatTabs#historyLimit()}).</li>
 * </ul>
 *
 * <p>Vorbild: Skysofts {@code ChatComponentMixin} (am Klon gelesen); dort ist es mit {@code WrapOperation} geschrieben, hier mit {@code Redirect} und einem Merker, damit es ohne MixinExtras
 * geht. Die Zeile wird auf dem Haupt-Thread hinzugefuegt, ein Merker je Chat genuegt.
 *
 * <p>Eigene, nicht zwingende Konfiguration ({@code shokimod-chattabs.mixins.json}, in {@code fabric.mod.json} eingetragen): Passt eine Stelle in einer Version nicht, fehlen nur die Reiter
 * - der Start bricht nicht ab. Wichtiger: {@link ChatTabs} setzt den Filter erst, wenn der erste Einsprung gerufen hat ({@link ChatTabs#noteStorageHook()}); greift er nicht, geht keine
 * Zeile verloren.
 */
@Mixin(ChatComponent.class)
public abstract class ChatComponentTabsMixin {

    @Shadow
    protected abstract void addMessageToDisplayQueue(GuiMessage message);

    /** Wollte der Filter die Zeile, die gerade hinzugefuegt wird? */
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
