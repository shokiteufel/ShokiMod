package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.handler.HidePlayers;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * For "Hide Players" (tab Odin): a figure that is supposed to be hidden is not drawn.
 *
 * Like Odin, it hooks onto the end of {@code EntityRenderer.shouldRender} and turns "yes" into "no". The method does not have
 * the same parameters in every version (26.1: five; Odin's newer state: six, with the partial ticks), and an injection whose
 * parameters are wrong aborts startup. That is why both forms are here, each with its exact descriptor: if the
 * form does not exist in this version, nothing happens ({@code require = 0}), and this file is in its own
 * mixin configuration that is not required - if something fails there, it remains a warning in the log, and only this
 * feature is missing.
 */
@Mixin(EntityRenderer.class)
public abstract class HidePlayersMixin {

    @Inject(method = "shouldRender(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDD)Z",
            at = @At("RETURN"), cancellable = true, require = 0)
    private void shokimod$hidePlayers(Entity entity, Frustum frustum, double x, double y, double z,
                                      CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && !HidePlayers.shouldRender(entity)) cir.setReturnValue(false);
    }

    @Inject(method = "shouldRender(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDDF)Z",
            at = @At("RETURN"), cancellable = true, require = 0)
    private void shokimod$hidePlayersWithPartialTick(Entity entity, Frustum frustum, double x, double y, double z, float partialTick,
                                                     CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && !HidePlayers.shouldRender(entity)) cir.setReturnValue(false);
    }
}
