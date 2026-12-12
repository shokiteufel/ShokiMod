package com.shokiteufel.shokimod.paket.mixin;

import com.shokiteufel.shokimod.paket.PaketAusgang;
import com.shokiteufel.shokimod.paket.PaketDirekt;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Two spots of the connection, read only:
 * <ul>
 *   <li>{@code channelRead0}: entry of every packet on the network thread. Start and end record whether the game put the packet into the
 *       main thread's queue; if not, {@link PaketDirekt} brings it there as its own entry.</li>
 *   <li>{@code sendPacket}: the one spot that every sent packet passes through. Reports it to {@link PaketAusgang}.</li>
 * </ul>
 * Together with {@code ListenerAndPacketMixin} and {@code PacketProcessorMixin} this belongs to the files that can differ per
 * Minecraft version. Not required ({@code shokimod-pakete.mixins.json}, require 0): if a spot does not match
 * in another version, the mod keeps running without this path and the diagnostics report it.
 */
@Mixin(Connection.class)
public abstract class ConnectionMixin {

    @Shadow
    @Final
    private PacketFlow receiving;

    @Shadow
    private volatile PacketListener packetListener;

    @Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",
            at = @At("HEAD"), require = 0)
    private void shokimod$lesenBeginn(ChannelHandlerContext ctx, Packet<?> packet, CallbackInfo ci) {
        if (this.receiving == PacketFlow.CLIENTBOUND) {
            PaketDirekt.beginn(this.packetListener);
        }
    }

    @Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V",
            at = @At("RETURN"), require = 0)
    private void shokimod$lesenEnde(ChannelHandlerContext ctx, Packet<?> packet, CallbackInfo ci) {
        if (this.receiving == PacketFlow.CLIENTBOUND) {
            PaketDirekt.ende(packet);
        }
    }

    @Inject(method = "sendPacket(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;Z)V",
            at = @At("HEAD"), require = 0)
    private void shokimod$senden(Packet<?> packet, ChannelFutureListener listener, boolean flush, CallbackInfo ci) {
        PaketAusgang.gesendet(packet, this.receiving, this.packetListener);
    }
}
