package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.scanner.PerformanceState;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.ping.ClientboundPongResponsePacket;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The answer to one's own ping request.
 *
 * The server sends the accompanying time back unchanged; the span up to now
 * is the round-trip time. The calculation is done in {@link PerformanceState} - here the number
 * is only passed on.
 */
@Mixin(ClientPacketListener.class)
public class PongResponseMixin {

    @Inject(method = "handlePongResponse", at = @At("TAIL"))
    private void onPong(ClientboundPongResponsePacket packet, CallbackInfo ci) {
        PerformanceState.onPong(packet.time());
    }
}
