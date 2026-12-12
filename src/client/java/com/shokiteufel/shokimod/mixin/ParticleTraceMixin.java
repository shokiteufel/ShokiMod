package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.handler.ParticleForce;
import com.shokiteufel.shokimod.handler.ParticleHider;
import com.shokiteufel.shokimod.handler.ParticleTracer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Every particle packet the server sends: first for the particle recorder (settings, tab "Particles"), then
 * for the hiding of individual items. The recorder does not interfere; the hiding only discards packets that match an
 * enabled switch. When turned off, the call costs a few field accesses per packet.
 */
@Mixin(ClientPacketListener.class)
public class ParticleTraceMixin {

    @Inject(method = "handleParticleEvent", at = @At("HEAD"), cancellable = true)
    private void shokimod$traceParticle(ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
        // First record, then decide: the recorder should also show what the server sent and the
        // setting then hides
        ParticleTracer.onPacket(packet);
        ParticleHider.Action action = ParticleHider.decide(packet);
        if (action == ParticleHider.Action.HIDE) {
            ci.cancel();
        } else if (action == ParticleHider.Action.FORCE) {
            // "Show always": while this packet is being processed, ParticleEngineForceMixin creates the particles itself
            ParticleForce.arm();
        }
    }

    /** The marking only applies to this one packet */
    @Inject(method = "handleParticleEvent", at = @At("RETURN"))
    private void shokimod$disarm(ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread()) ParticleForce.disarm();
    }
}
