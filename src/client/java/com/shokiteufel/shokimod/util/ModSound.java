package com.shokiteufel.shokimod.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/**
 * Every sound the mod plays through Minecraft's sound system goes through here - and is thereby marked as "from ShokiMod".
 *
 * Reason (28.11.2026): the fishing log showed that Hypixel's bite sound is a note block pling ({@code minecraft:block.note_block.pling}, pitch 1.00, volume
 * 1.00). The mod itself plays note block plings (cocoon warnings with exactly these values, reminders with others), and all sounds - including the mod's - run through
 * the same place ({@code SoundManager.play}). A feature that detects sounds or turns them down must be able to tell its own apart: the alert from the
 * bite sound must not be triggered by a pling of our own, and the volume setting must never change our own sounds ("the sounds that come from
 * ShokiMod should continue to be played").
 *
 * The marking is a mark on the thread that only applies during playback - the sound is started in the same call, so the injection into
 * {@code SoundManager.play} sees it ({@link #active()}). Our own audio files ({@link CustomSoundPlayer}) run through Java's audio and not through Minecraft's sound system;
 * they need no mark.
 *
 * Whoever wants to play a new sound uses {@link #play} or {@link #playUi}; a test ({@code ModSoundSourceTest}) fails if something is played directly
 * anywhere in the source code.
 */
public final class ModSound {

    private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    private ModSound() {
    }

    /** Is the mod currently playing a sound (on this thread)? For the injection into {@code SoundManager.play} */
    public static boolean active() {
        return DEPTH.get()[0] > 0;
    }

    /** Runs the action while everything that sounds during it counts as a sound of the mod. Nestable, and the mark is also removed again on an error */
    public static void run(Runnable action) {
        int[] depth = DEPTH.get();
        depth[0]++;
        try {
            action.run();
        } finally {
            depth[0]--;
        }
    }

    /** A sound at the player, like {@code player.playSound(event, volume, pitch)} */
    public static void play(LocalPlayer player, SoundEvent event, float volume, float pitch) {
        run(() -> player.playSound(event, volume, pitch));
    }

    /** A UI sound (without a location), like {@code SimpleSoundInstance.forUI(event, pitch, volume)} */
    public static void playUi(SoundEvent event, float pitch, float volume) {
        run(() -> Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume)));
    }

    /**
     * Additional copies of a sound, at the same moment and the same location, with the same pitch - to make it louder (Fishing > Pling louder by). Minecraft
     * limits a single sound to 100 % (in {@code SoundEngine.calculateVolume} the volume of the sound is clamped to 0 to 1 before the category), so a
     * higher number in the sound achieves nothing; several simultaneous sounds, however, add up.
     *
     * @param original  the sound that is currently being played (location, source and attenuation are taken from it)
     * @param volume    its volume
     * @param pitch     its pitch
     * @param fractions per copy, the fraction of the volume (1.0 = just as loud as the original)
     */
    public static void playCopies(SoundInstance original, float volume, float pitch, float[] fractions) {
        if (original == null || fractions == null || fractions.length == 0) return;
        Identifier id = original.getIdentifier();
        if (id == null) return;
        Minecraft client = Minecraft.getInstance();
        run(() -> {
            for (float fraction : fractions) {
                if (!(fraction > 0.0f)) continue;
                client.getSoundManager().play(new SimpleSoundInstance(id, original.getSource(), volume * fraction, pitch, SoundInstance.createUnseededRandom(), false, 0,
                        original.getAttenuation(), original.getX(), original.getY(), original.getZ(), original.isRelative()));
            }
        });
    }
}
