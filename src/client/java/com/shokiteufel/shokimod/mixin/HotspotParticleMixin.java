package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.handler.HotspotTracker;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The pink edge particles of a hotspot: from them the tracker reads the radius, and whoever
 * wants does not get to see them afterwards. Runs on the network thread - the tracker
 * only calculates there and does not touch the world.
 */
@Mixin(ClientPacketListener.class)
public class HotspotParticleMixin {

    @Inject(method = "handleParticleEvent", at = @At("HEAD"), cancellable = true)
    private void shokimod$onHotspotParticle(ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
        if (HotspotTracker.onParticle(packet)) ci.cancel();
    }
}
