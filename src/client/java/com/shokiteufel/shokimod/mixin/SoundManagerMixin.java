package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.handler.SoundTracer;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Every sound the game plays passes by here. The sound tracer ({@link SoundTracer})
 * checks who is just triggering it - and does nothing as long as it is off in the settings.
 *
 * With {@code require = 0}: if the method changes in a later version, only this
 * tool is lost, and the game starts anyway.
 */
@Mixin(SoundManager.class)
public class SoundManagerMixin {

    @Inject(method = "play(Lnet/minecraft/client/resources/sounds/SoundInstance;)Lnet/minecraft/client/sounds/SoundEngine$PlayResult;",
            at = @At("HEAD"), require = 0)
    private void shokimod$trace(SoundInstance sound, CallbackInfoReturnable<?> cir) {
        SoundTracer.onPlay(sound);
        // The Fishing log, the alarm from the bite sound and the volume while fishing have been sitting in SoundEngine.play (HookSoundMixin) since 2.6.20: sounds that
        // are farther away than ten blocks go through SoundManager.playDelayed and never passed by here
    }
}
