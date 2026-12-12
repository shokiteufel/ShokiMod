package com.shokiteufel.shokimod.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.shokiteufel.shokimod.handler.IHateDoors;

import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * "I hate doors" (see {@link IHateDoors}): the drawer of a chunk section reads the blocks through this region. The door blocks are
 * swapped for glass here - only for the mesh that is drawn; the world stays as it is. As in NoammAddons ({@code MixinRenderSectionRegion}),
 * with {@code ModifyReturnValue}: this is called for every block read, one return object per call (as with a callback with cancel) would be too expensive.
 */
@Mixin(RenderSectionRegion.class)
public abstract class RenderSectionRegionMixin {

    @ModifyReturnValue(method = "getBlockState", at = @At("RETURN"))
    private BlockState shokimod$tuerGlas(BlockState original, BlockPos pos) {
        return IHateDoors.renderState(pos.getX(), pos.getY(), pos.getZ(), original);
    }
}
