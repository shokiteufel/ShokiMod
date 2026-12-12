package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.handler.FishingHookDisplay;
import com.shokiteufel.shokimod.handler.HookSounds;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The injection for everything concerning the sounds while fishing: the Fishing log, the alarm from the bite sound and the volume ("Quiet other sounds").
 *
 * Up to 2.6.19 it sat in {@code SoundManager.play}. That was too early: sounds farther away than ten blocks - those of the sea creatures in combat - are played
 * by {@code ClientLevel} via {@code SoundManager.playDelayed} (sound needs time). They run later, from {@code SoundEngine.tick}, directly into
 * {@code SoundEngine.play} and never pass {@code SoundManager.play}: the user heard sea creature sounds despite "Quiet other sounds" (28.11., checked in the
 * 26.3 bytecode). {@code SoundEngine.play} is the one spot through which every sound passes exactly once - the same one where the muting
 * ({@link SoundMuteMixin}) sits.
 *
 * With {@code require = 0}: if the method changes in a later version, only this tool is lost, and the game starts anyway.
 */
@Mixin(SoundEngine.class)
public class HookSoundMixin {

    @Inject(method = "play(Lnet/minecraft/client/resources/sounds/SoundInstance;)Lnet/minecraft/client/sounds/SoundEngine$PlayResult;",
            at = @At("HEAD"), require = 0)
    private void shokimod$hookSounds(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
        // The Fishing log records which sounds are heard while fishing, and the alarm listens for the bite sound (both only if it is on)
        FishingHookDisplay.onSound(sound);
        // Fishing > Hook display > Quiet other sounds: only after the log and the alarm, which see the sound as it arrived
        HookSounds.onPlay(sound);
    }
}
