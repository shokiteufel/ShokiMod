package com.shokiteufel.shokimod.paket.mixin;

import com.shokiteufel.shokimod.handler.FixDoubleClicks;

import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Misc > Fix item double clicks: the block packet of a right click with a Blaze dagger or a fishing rod is not sent.
 *
 * The same injection as in {@code ConnectionMixin} ({@code sendPacket}, the one spot that every sent packet passes through), except that this one
 * can prevent the sending. Not required ({@code shokimod-pakete.mixins.json}, require 0): if the spot does not match in another version,
 * the mod keeps running without this omission.
 */
@Mixin(Connection.class)
public abstract class DoppelklickMixin {

    @Inject(method = "sendPacket(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;Z)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void shokimod$doppelklick(Packet<?> packet, ChannelFutureListener listener, boolean flush, CallbackInfo ci) {
        if (packet instanceof ServerboundUseItemOnPacket use && FixDoubleClicks.shouldCancel(use)) {
            ci.cancel();
        }
    }
}
