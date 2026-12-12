package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.FloorDropHandler;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A Floor Drop is made of overlapping ItemDisplays rather than a block, so it cannot be found from the terrain.
 * The HAPPY_VILLAGER particle emitted on spawn is the only clue, so its coordinates are picked up here.
 *
 * This method is called on the network thread. Touching the world or entities there breaks things,
 * so it only records the coordinates; the actual matching is done on the tick side (FloorDropHandler).
 */
@Mixin(ClientPacketListener.class)
public class FloorDropParticleMixin {

    @Inject(method = "handleParticleEvent", at = @At("HEAD"))
    private void shokimod$onHappyVillagerParticle(ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
        if (!ModConfig.INSTANCE.safari.enableFloorDrops) return;
        if (!GameState.Server.isSafari()) return;
        if (packet.particle().getType() != ParticleTypes.HAPPY_VILLAGER) return;

        FloorDropHandler.onFloorDropParticle(packet.x(), packet.y(), packet.z());
    }
}
