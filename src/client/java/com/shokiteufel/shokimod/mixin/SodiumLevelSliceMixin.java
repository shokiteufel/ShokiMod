package com.shokiteufel.shokimod.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.shokiteufel.shokimod.handler.IHateDoors;

import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * "I hate doors" with Sodium: Sodium builds the chunk meshes itself and reads the blocks through its {@code LevelSlice}, not through the game's region.
 * As in NoammAddons ({@code MixinSodiumLevelSlice}). Without Sodium the class does not exist: {@code @Pseudo} then lets the mixin rest, and
 * {@code require = 0} ensures that a different version of Sodium (different method) does not crash anything either.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.world.LevelSlice", remap = false)
public abstract class SodiumLevelSliceMixin {

    @ModifyReturnValue(method = "getBlockState(III)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("RETURN"), require = 0)
    private BlockState shokimod$tuerGlas(BlockState original, int x, int y, int z) {
        return IHateDoors.renderState(x, y, z, original);
    }
}
