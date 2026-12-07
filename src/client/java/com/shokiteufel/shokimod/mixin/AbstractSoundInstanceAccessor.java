package com.shokiteufel.shokimod.mixin;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Tonhöhe und Lautstärke eines Tons, wie der Erzeuger sie eingestellt hat.
 *
 * {@code getPitch()} und {@code getVolume()} rechnen mit dem noch nicht aufgelösten Ton und
 * werfen am Eingang von {@code SoundManager.play}; die Felder selbst stehen schon fest. Die
 * Werte verraten den Erzeuger: Wer Töne baut, stellt sie meist auf eigene Werte.
 */
@Mixin(AbstractSoundInstance.class)
public interface AbstractSoundInstanceAccessor {

    @Accessor("pitch")
    float shokimod$pitch();

    @Accessor("volume")
    float shokimod$volume();

    /** Die Lautstärke ändern - vor dem Abspielen (Fishing > Hook display > Quiet other sounds) */
    @Accessor("volume")
    void shokimod$setVolume(float volume);
}
