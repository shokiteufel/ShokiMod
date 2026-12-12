package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.data.ModConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/**
 * One slider for all alert sounds.
 *
 * Chat rules, rare finds and the contest warning all play their sounds through
 * this factor. If you want to play more quietly at night, you turn it in one place, not on
 * every rule individually. The volume of a single rule is preserved and
 * is only scaled.
 */
public final class AlertVolume {

    private AlertVolume() {
    }

    /** The configured factor, safely between 0 and 1 */
    public static float factor() {
        float value = ModConfig.INSTANCE.chat.alertVolume;
        if (Float.isNaN(value)) return 1.0f;
        return Math.max(0.0f, Math.min(1.0f, value));
    }

    /** A rule volume sent through the slider */
    public static float scale(float volume) {
        return Math.max(0.0f, Math.min(1.0f, volume)) * factor();
    }

    /**
     * The test button: plays one of your own alert sounds at the configured volume.
     *
     * The first file entered for the rare finds or the contest is used
     * - that way you hear what you will also hear later. If none is
     * entered, Minecraft's note block does the job.
     */
    public static void test() {
        ModConfig config = ModConfig.INSTANCE;
        String[] candidates = {
                config.chat.rareLoot.tier1Sound,
                config.chat.rareLoot.tier2Sound,
                config.chat.rareLoot.tier3Sound,
                config.safari.contestWarningSound,
        };
        for (String file : candidates) {
            if (file != null && !file.isBlank() && CustomSoundPlayer.isSupported(file)) {
                CustomSoundPlayer.play(file, factor(), AlertVolume.class);
                return;
            }
        }

        Minecraft client = Minecraft.getInstance();
        ModSound.playUi(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0f, factor());
    }
}
