package com.shokiteufel.shokimod.mixin;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.handler.SoundMute;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.resources.Identifier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Swallows the sounds that are muted in the settings under Fishing > Mute.
 *
 * The same spot as in Feesh, {@code SoundEngine.play}: all sounds pass through here, including those
 * the server sends. Instead of returning nothing, the mixin reports "not started" - that is a valid value
 * that every caller must expect. Checked in the bytecode of 26.1.2, 26.2 and 26.3: method and
 * return value are the same in all three.
 */
@Mixin(SoundEngine.class)
public class SoundMuteMixin {

    @Inject(method = "play(Lnet/minecraft/client/resources/sounds/SoundInstance;)Lnet/minecraft/client/sounds/SoundEngine$PlayResult;",
            at = @At("HEAD"), cancellable = true)
    private void shokimod$mute(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
        if (!FeatureGate.mute()) return;
        try {
            Identifier id = sound.getIdentifier();
            // getVolume() calculates with the not yet resolved sound and throws here; the field itself is fixed
            float volume = sound instanceof AbstractSoundInstance && sound instanceof AbstractSoundInstanceAccessor accessor
                    ? accessor.shokimod$volume() : 1.0f;
            if (SoundMute.shouldCancel(id, volume)) cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
        } catch (RuntimeException ignored) {
            // A sound that we cannot read is simply played
        }
    }
}
