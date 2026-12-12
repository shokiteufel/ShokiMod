package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.render.EntityHighlightManager;
import net.minecraft.client.renderer.entity.ArmorStandRenderer;
import net.minecraft.client.renderer.entity.state.ArmorStandRenderState;
import net.minecraft.world.entity.decoration.ArmorStand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hypixel mobs often get their looks from an armor stand wearing a skull on its head.
 * If that armor stand is not a marker, the Glowing outline also appears on the body (arms, torso, legs),
 * giving an outline larger than what is visible.
 *
 * A marker armor stand has no body model rendered, only its equipment,
 * so highlighted ones are treated as markers during rendering only, limiting the outline to the head.
 * Only the render state is changed, so hitboxes and click detection are unaffected.
 */
@Mixin(ArmorStandRenderer.class)
public class ArmorStandHeadOnlyGlowMixin {

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/decoration/ArmorStand;Lnet/minecraft/client/renderer/entity/state/ArmorStandRenderState;F)V",
            at = @At("TAIL"))
    private void shokimod$hideBodyForHighlight(ArmorStand entity, ArmorStandRenderState renderState, float partialTicks, CallbackInfo ci) {
        if (EntityHighlightManager.headOnlyGlowEntities.isEmpty()) return;
        if (EntityHighlightManager.headOnlyGlowEntities.contains(entity)) renderState.isMarker = true;
    }
}
