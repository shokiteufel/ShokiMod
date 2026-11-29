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
 * Fishing > Lava fishing > Lava to Water: Der Nebel und die Farbe der Sicht, solange der Kopf in Lava steckt (siehe {@link LavaFishing}).
 *
 * <p>Wie bei NoammAddons ({@code MixinLavaFogEnvironment}) zwei Einspruenge am Anfang von {@code LavaFogEnvironment}: {@code setupFog} nimmt mit "Hide fog" den Nebel weg, {@code getBaseColor}
 * liefert statt des Lava-Rots die Farbe von Wasser oder den eigenen Farbton. Anders als bei Noamm auf 26.3: {@code getBaseColor} gibt einen {@code Vector3fc} zurueck (Noamms 26.1.2 noch
 * einen {@code int}). Die Klasse wird nur gewaehlt, wenn die Kamera in Lava steckt ({@code FogType.LAVA}) - ausserhalb ruft sie niemand auf.
 *
 * <p>Steht wie {@link FluidStateModelSetMixin} in der nicht zwingenden Konfiguration {@code shokimod-lava.mixins.json}; mit {@code require = 0} bricht eine geaenderte Methode den Start nicht ab.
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
