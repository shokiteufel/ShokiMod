package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.scanner.PerformanceState;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The only way to learn the server's tick rate.
 *
 * It sends its time every twenty ticks - so once per second at full tick rate.
 * If it arrives later, the server is running slower. The calculation is done in
 * {@link PerformanceState}; here it is only counted when it arrives.
 */
@Mixin(ClientPacketListener.class)
public class ServerTimeMixin {

    @Inject(method = "handleSetTime", at = @At("TAIL"))
    private void onSetTime(ClientboundSetTimePacket packet, CallbackInfo ci) {
        PerformanceState.onTimeUpdate();
    }
}
