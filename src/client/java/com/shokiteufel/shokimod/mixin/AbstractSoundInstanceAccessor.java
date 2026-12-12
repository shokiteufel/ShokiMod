package com.shokiteufel.shokimod.mixin;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Pitch and volume of a sound, as the producer set them.
 *
 * {@code getPitch()} and {@code getVolume()} calculate with the not yet resolved sound and
 * throw at the entry of {@code SoundManager.play}; the fields themselves are already fixed. The
 * values give away the producer: whoever builds sounds usually sets them to their own values.
 */
@Mixin(AbstractSoundInstance.class)
public interface AbstractSoundInstanceAccessor {

    @Accessor("pitch")
    float shokimod$pitch();

    @Accessor("volume")
    float shokimod$volume();

    /** Change the volume - before playing (Fishing > Hook display > Quiet other sounds) */
    @Accessor("volume")
    void shokimod$setVolume(float volume);
}
