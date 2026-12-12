package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.handler.LavaFishing;

import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.FluidStateModelSet;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * ikohS > Lava to Water (see-through) and Fishing > Lava to Water (SkyHanni): returns the model of water for lava - transparent or opaque (see {@link LavaFishing}).
 *
 * <p>The same spot that NoammAddons takes for "Lava to Water": {@code FluidStateModelSet#get(FluidState)} returns the {@code FluidModel} - the textures, the layer and the tinting -
 * with which a fluid block is drawn. The mixin hooks onto the return value; without the feature the call costs one query of the switch, and it runs while the
 * sections are being built, not in every frame. Checked in the 26.3 bytecode: method and return value (public FluidModel get(FluidState)) are there like that. The mixin fetches the model of water with
 * the same call; it does not interfere for water, so there is no loop.
 *
 * <p>The mixin is in its own, non-required configuration ({@code shokimod-lava.mixins.json}), like that of Tab Complete: it intervenes in the drawing of the world, and if the
 * method does not match in some version, only this feature is missing - game startup does not abort ({@code require = 0}).
 */
@Mixin(FluidStateModelSet.class)
public abstract class FluidStateModelSetMixin {

    @Inject(method = "get(Lnet/minecraft/world/level/material/FluidState;)Lnet/minecraft/client/renderer/block/FluidModel;",
            at = @At("RETURN"), cancellable = true, require = 0)
    private void shokimod$lavaToWater(FluidState state, CallbackInfoReturnable<FluidModel> cir) {
        boolean lava = LavaFishing.isLava(state.getType());
        // The transparent version (ikohS) wins if both are on
        boolean seeThrough = LavaFishing.shouldReplace(FeatureGate.lavaToWater(), lava);
        boolean opaque = !seeThrough && LavaFishing.shouldReplace(LavaFishing.opaqueActive(), lava);
        if (!seeThrough && !opaque) return;
        FluidModel water = ((FluidStateModelSet) (Object) this).get(Fluids.WATER.defaultFluidState());
        cir.setReturnValue(seeThrough ? LavaFishing.tinted(water) : LavaFishing.opaque(water));
    }
}
