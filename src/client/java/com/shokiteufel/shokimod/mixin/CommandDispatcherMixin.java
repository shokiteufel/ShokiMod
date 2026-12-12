package com.shokiteufel.shokimod.mixin;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.suggestion.Suggestions;
import com.shokiteufel.shokimod.chat.TabCompleteCommands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;

/**
 * For "Chat > Tab Complete": before every suggestion list from Brigadier, the mod asks whether it has something for it.
 *
 * The approach is that of SkyHanni ({@code MixinCommandDispatcher}): the chat input calls {@code getCompletionSuggestions(parse, cursor)}; if
 * {@link TabCompleteCommands#complete} has suggestions for the input, they replace those of the server, otherwise everything runs as usual. Unlike in SkyHanni there are
 * no events and no intermediate lists - the mod calculates the suggestions itself and needs neither MixinExtras nor parameters from inside the method for that
 * (only {@code parse} and {@code cursor}, the two parameters).
 *
 * <p>This file is listed in {@code shokimod-tab.mixins.json}, a configuration that is not required: if the method does not exist like this in some version, nothing
 * happens ({@code require = 0}), and only this feature is missing - game startup stays intact. {@code remap = false}, because Brigadier is not Minecraft code and no
 * names get rewritten.
 */
@Mixin(value = CommandDispatcher.class, remap = false)
public abstract class CommandDispatcherMixin<S> {

    @Inject(method = "getCompletionSuggestions(Lcom/mojang/brigadier/ParseResults;I)Ljava/util/concurrent/CompletableFuture;",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void shokimod$tabComplete(ParseResults<S> parse, int cursor, CallbackInfoReturnable<CompletableFuture<Suggestions>> cir) {
        Suggestions own = TabCompleteCommands.complete(parse.getReader().getString(), cursor);
        if (own != null) cir.setReturnValue(CompletableFuture.completedFuture(own));
    }

    /** For the command word itself, the short forms of "Shorten /warp" are added to the server's list, they do not replace it */
    @Inject(method = "getCompletionSuggestions(Lcom/mojang/brigadier/ParseResults;I)Ljava/util/concurrent/CompletableFuture;",
            at = @At("RETURN"), cancellable = true, require = 0)
    private void shokimod$shortWarps(ParseResults<S> parse, int cursor, CallbackInfoReturnable<CompletableFuture<Suggestions>> cir) {
        CompletableFuture<Suggestions> server = cir.getReturnValue();
        CompletableFuture<Suggestions> merged = TabCompleteCommands.withShortWarps(parse.getReader().getString(), cursor, server);
        if (merged != server) cir.setReturnValue(merged);
    }
}
