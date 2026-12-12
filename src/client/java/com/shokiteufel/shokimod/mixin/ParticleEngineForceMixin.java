package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.handler.ParticleForce;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * For "Show always": creates a particle itself before a filter (Sodium Extra) can cancel it.
 *
 * The priority 500 is below the default 1000: the smaller the number, the earlier the injection runs. Sodium Extra
 * hooks onto the same point with the default ({@code createParticle}, start, cancellable) - whoever sets a
 * return value here first and cancels, after that the other injections of this point no longer run.
 *
 * Only if {@link ParticleForce#armed()} is set - so while a packet is being processed that belongs to an item set to "Show always".
 * Otherwise the call costs one field access. {@code require = 0}: if the method is named differently on some version, only
 * this feature is lost, the game starts anyway.
 */
@Mixin(value = ParticleEngine.class, priority = 500)
public class ParticleEngineForceMixin {

    @Inject(method = "createParticle", at = @At("HEAD"), cancellable = true, require = 0)
    private void shokimod$forceShow(ParticleOptions options, double x, double y, double z, double xd, double yd, double zd,
                                    CallbackInfoReturnable<Particle> cir) {
        if (!ParticleForce.armed()) return;
        Particle particle = ParticleForce.create((ParticleEngine) (Object) this, options, x, y, z, xd, yd, zd);
        if (particle != null) cir.setReturnValue(particle);
    }
}
