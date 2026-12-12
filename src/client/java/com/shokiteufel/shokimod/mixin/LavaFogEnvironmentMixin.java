package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.handler.LavaFishing;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.environment.LavaFogEnvironment;

import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * ikohS > Lava to Water (see-through): the fog and the color of the view while the head is in lava (see {@link LavaFishing}).
 *
 * <p>As in NoammAddons ({@code MixinLavaFogEnvironment}), two injections at the start of {@code LavaFogEnvironment}: {@code setupFog} removes the fog with "Hide fog", {@code getBaseColor}
 * returns the color of water or the custom hue instead of the lava red. Unlike Noamm, on 26.3: {@code getBaseColor} returns a {@code Vector3fc} (Noamm's 26.1.2 still
 * an {@code int}). The class is only chosen when the camera is in lava ({@code FogType.LAVA}) - outside of that nobody calls it.
 *
 * <p>Like {@link FluidStateModelSetMixin}, it is in the non-required configuration {@code shokimod-lava.mixins.json}; with {@code require = 0} a changed method does not abort startup.
 */
@Mixin(LavaFogEnvironment.class)
public abstract class LavaFogEnvironmentMixin {

    @Inject(method = "setupFog(Lnet/minecraft/client/renderer/fog/FogData;Lnet/minecraft/client/Camera;Lnet/minecraft/client/multiplayer/ClientLevel;FLnet/minecraft/client/DeltaTracker;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void shokimod$hideFog(FogData fog, Camera camera, ClientLevel level, float renderDistance, DeltaTracker deltaTracker, CallbackInfo ci) {
        if (!FeatureGate.lavaToWaterHideFog()) return;
        LavaFishing.hideFog(fog, renderDistance);
        ci.cancel();
    }

    @Inject(method = "getBaseColor(Lnet/minecraft/client/multiplayer/ClientLevel;Lnet/minecraft/client/Camera;IF)Lorg/joml/Vector3fc;",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void shokimod$baseColor(ClientLevel level, Camera camera, int renderDistance, float partialTicks, CallbackInfoReturnable<Vector3fc> cir) {
        if (!FeatureGate.lavaToWater()) return;
        cir.setReturnValue(LavaFishing.baseColor(level, camera, renderDistance, partialTicks));
    }
}
