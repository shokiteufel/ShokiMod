package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.data.RunicGhostTarget;
import com.shokiteufel.shokimod.render.EntityHighlightManager;
import com.shokiteufel.shokimod.util.CustomMobDebug;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public class EntityGlowingMixin {

    @Inject(method = "isCurrentlyGlowing", at = @At("HEAD"), cancellable = true)
    private void forceHighlightGlowing(CallbackInfoReturnable<Boolean> cir) {
        // This method runs for every entity in every frame. If nothing is marked,
        // bailing out costs one field access instead of a hash comparison
        if (EntityHighlightManager.highlightedEntities.isEmpty()) return;
        if (EntityHighlightManager.highlightedEntities.contains((Entity) (Object) this)) {
            cir.setReturnValue(true);
            CustomMobDebug.mixinHit((Entity) (Object) this);
        }
    }

    /**
     * Vanilla does not render entities farther than "average hitbox edge length × 64 × render distance multiplier".
     * A Glow outline only appears once the entity is rendered, so beyond this distance
     * the Tracer is shown while the Glow disappears, a mismatch.
     * Distance culling is disabled for tracked mobs only, so that both behave alike.
     * (Frustum culling is a separate step, so off-screen entities are still not rendered, as before)
     */
    @Inject(method = "shouldRenderAtSqrDistance(D)Z", at = @At("HEAD"), cancellable = true)
    private void forceHighlightRenderDistance(double distanceSqr, CallbackInfoReturnable<Boolean> cir) {
        if (EntityHighlightManager.highlightedEntities.isEmpty()) return;
        if (EntityHighlightManager.highlightedEntities.contains((Entity) (Object) this)) {
            cir.setReturnValue(true);
        }
    }

    /**
     * Hypixel makes the Ghosts of the Mist invisible (entity flag 0x20 and invisibility effect, recording 09.11.). With the switch "Show Ghosts"
     * (ikohS > The Mist) they are drawn as the creepers they are. The method runs for every entity in every frame: first the cheap
     * question (is it invisible?), then the switch.
     */
    @Inject(method = "isInvisible()Z", at = @At("RETURN"), cancellable = true)
    private void showGhosts(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ()) return;
        if (RunicGhostTarget.showGhosts(((Entity) (Object) this).getType().getDescriptionId())) cir.setReturnValue(false);
    }

    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void overrideGlowingColor(CallbackInfoReturnable<Integer> cir) {
        if (EntityHighlightManager.highlightedEntities.isEmpty()) return;
        Entity entity = (Entity) (Object) this;
        if (!EntityHighlightManager.highlightedEntities.contains(entity)) return;

        // Color decided during the scan. registerHighlight always sets it, so it is normally not null
        Integer color = EntityHighlightManager.customGlowColors.get(entity);
        cir.setReturnValue(color != null ? color : 0xFFFFFF);
    }
}
