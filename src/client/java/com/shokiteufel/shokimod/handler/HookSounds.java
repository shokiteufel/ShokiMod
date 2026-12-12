package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.mixin.AbstractSoundInstanceAccessor;
import com.shokiteufel.shokimod.util.ModSound;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.Items;

/**
 * Turn other sounds down - two settings independent of each other, each with its own percentage:
 * <ul>
 *   <li><b>Fishing > Hook display > Quiet other sounds</b>: while your own hook is out (rod in the main hand).</li>
 *   <li><b>Fishing > Frozen Blaze > Quiet other sounds</b> (since 2.7.2): while the Blazing Aura is active ({@link FrozenBlaze#auraActive()}) - with the whole set, the 30
 *       seconds after the last movement, also between casts and without a hook. The user's request (28.11.): "in the Frozen Blaze category and independent of the
 *       other one".</li>
 * </ul>
 * If both apply, the stronger percentage applies.
 *
 * <p>The user's request (28.11.): "make exactly this sound 100 % louder and everything else 50-100 % quieter". Minecraft limits the volume of a sound to
 * 100 %; the bite sound already comes at 1.00 (Fishing log), so it stays as it is, and everything else is made quieter by the configured percentage. The result is
 * the same: the bite sound is the loud one.
 *
 * <p><b>Pling louder by</b> (since 2.7.10, the user's request, 28.11.: "a fishing pling sound that can be set louder, +100 to +400 %", in both categories, each with its own
 * value): the bite sound itself is never made quieter, but louder on request. A higher volume in the sound achieves nothing - {@code SoundEngine.calculateVolume} clamps it
 * to 0 to 1 before the category (checked in the 26.3 bytecode: {@code Mth.clamp(volume, 0, 1) * clamp(category, 0, 1) * gainBySource}). Several simultaneous
 * sounds, however, add up: +100 % is one additional copy at full volume, +400 % is four, in between the last copy is only partial ({@link #extraCopies}).
 * The copies are played by {@link ModSound#playCopies} (marked as a sound of the mod: they trigger neither the alert from the bite sound nor another round of copies). It applies
 * under the same conditions as the quieting - the setting "Quiet other sounds" of the respective category on, and the hook out or the aura active.
 * A mute ({@link SoundMute#wouldCancel}) takes precedence: what it swallows is not doubled.
 *
 * <p>Never touched: the bite sound itself, every sound the mod plays itself ({@link ModSound}; the user's requirement: "the sounds that come from ShokiMod
 * should still be played"), and every sound that the mute swallows anyway ({@link SoundMute#wouldCancel}; it recognizes the gift by the
 * unchanged volume). The mod's own audio files do not go through Minecraft's sound system and are not affected.
 *
 * <p>The injection is {@code SoundEngine.play} ({@code HookSoundMixin}; every sound exactly once, including the delayed far-away ones), before playback; the
 * volume is set in the sound's field.
 */
public final class HookSounds {

    private HookSounds() {
    }

    /**
     * Is this sound made quieter? Pure - every condition is an exclusion.
     *
     * @param featureOn   whether either of the two settings applies now (hook out, or the aura active)
     * @param own         whether the mod plays the sound itself
     * @param quietTime   whether now is a time in which sounds are quieted (see {@link #percentFor})
     * @param bite        whether it is the bite sound
     * @param wouldCancel whether the mute swallows it anyway
     */
    static boolean shouldQuiet(boolean featureOn, boolean own, boolean quietTime, boolean bite, boolean wouldCancel) {
        return featureOn && quietTime && !own && !bite && !wouldCancel;
    }

    /**
     * By what percentage sounds are made quieter now - the stronger percentage of the settings that currently apply; a number below zero if none applies.
     *
     * @param hookQuiet   whether "Quiet other sounds" for the Hook display is on AND your own hook is out
     * @param hookPercent its percentage
     * @param auraQuiet   whether "Quiet other sounds" for Frozen Blaze is on AND the Blazing Aura is active
     * @param auraPercent its percentage
     */
    static float percentFor(boolean hookQuiet, float hookPercent, boolean auraQuiet, float auraPercent) {
        float best = -1.0f;
        if (hookQuiet && !Float.isNaN(hookPercent)) best = Math.max(best, clamp(hookPercent));
        if (auraQuiet && !Float.isNaN(auraPercent)) best = Math.max(best, clamp(auraPercent));
        return best;
    }

    private static float clamp(float percent) {
        return Math.max(0.0f, Math.min(100.0f, percent));
    }

    /** Maximum of "Pling louder by": 400 % = five times the volume, i.e. four additional copies */
    static final float MAX_LOUDER = 400.0f;
    /** More than four copies are never needed (MAX_LOUDER / 100) */
    private static final int MAX_COPIES = 4;
    private static final float[] NO_COPIES = new float[0];

    /**
     * By what percentage the bite sound is made louder now - the larger value of the settings that currently apply; 0 if none applies or none wants
     * anything. Nonsense ({@code NaN}) does not count, a value outside 0 to 400 is adjusted.
     *
     * @param hookActive   whether "Quiet other sounds" for the Hook display is on AND your own hook is out
     * @param hookPercent  its "Pling louder by"
     * @param auraActive   whether "Quiet other sounds" for Frozen Blaze is on AND the Blazing Aura is active
     * @param auraPercent  its "Pling louder by"
     */
    static float louderFor(boolean hookActive, float hookPercent, boolean auraActive, float auraPercent) {
        float best = 0.0f;
        if (hookActive && !Float.isNaN(hookPercent)) best = Math.max(best, clampLouder(hookPercent));
        if (auraActive && !Float.isNaN(auraPercent)) best = Math.max(best, clampLouder(auraPercent));
        return best;
    }

    private static float clampLouder(float percent) {
        return Math.max(0.0f, Math.min(MAX_LOUDER, percent));
    }

    /**
     * Is something played along with the bite sound now? Pure - every condition is an exclusion. A sound of the mod itself never gets here ({@link ModSound#active()} excludes it beforehand).
     *
     * @param louder      "Pling louder by" in percent, as {@link #louderFor} states it
     * @param bite        whether it is the bite sound
     * @param wouldCancel whether the mute swallows it anyway
     */
    static boolean shouldBoost(float louder, boolean bite, boolean wouldCancel) {
        return louder > 0.0f && bite && !wouldCancel;
    }

    /**
     * The additional copies for "Pling louder by": per copy the share of the original's volume. Simultaneous sounds add up, so the original
     * and the copies together give {@code 1 + percent / 100} times the volume: 100 gives one full copy (twice as loud), 250 two full ones and a half, 400 four full ones.
     *
     * @param percent by what percentage louder; 0, a negative value and {@code NaN} give no copy, above 400 is adjusted to 400
     */
    static float[] extraCopies(float percent) {
        if (Float.isNaN(percent) || percent <= 0.0f) return NO_COPIES;
        float remaining = Math.min(MAX_LOUDER, percent) / 100.0f;
        float[] copies = new float[MAX_COPIES];
        int n = 0;
        while (remaining > 1.0e-4f && n < MAX_COPIES) {
            float take = Math.min(1.0f, remaining);
            copies[n++] = take;
            remaining -= take;
        }
        return n == MAX_COPIES ? copies : java.util.Arrays.copyOf(copies, n);
    }

    /**
     * The volume, made quieter by the percentage.
     *
     * @param percent by what percentage quieter (0 changes nothing, 100 mutes); outside of that it is adjusted to 0 to 100, nonsense ({@code NaN})
     *                changes nothing
     */
    static float quieter(float volume, float percent) {
        if (Float.isNaN(percent)) return volume;
        return volume * (1.0f - clamp(percent) / 100.0f);
    }

    /** From the mixin on {@code SoundEngine.play}: runs on every sound, so the cheapest exclusion first (both settings off) */
    public static void onPlay(SoundInstance sound) {
        boolean hookFeature = FeatureGate.hookSounds();
        boolean auraFeature = FeatureGate.auraSounds();
        if (sound == null || (!hookFeature && !auraFeature)) return;
        // A tool must never crash the game itself: when in doubt, the sound stays as it is
        try {
            if (ModSound.active()) return;
            if (!(sound instanceof AbstractSoundInstance) || !(sound instanceof AbstractSoundInstanceAccessor accessor)) return;
            Minecraft client = Minecraft.getInstance();
            LocalPlayer player = client.player;
            if (player == null || !GameState.Server.isSkyblock()) return;

            boolean hookOut = false;
            if (hookFeature) {
                // OwnHook: also a hook that player.fishing no longer names after a quick recast
                FishingHook hook = OwnHook.of(player);
                hookOut = hook != null && !hook.isRemoved() && player.getMainHandItem().is(Items.FISHING_ROD);
            }
            boolean auraOn = auraFeature && FrozenBlaze.auraActive();
            ModConfig.HookDisplayCategory hookCfg = ModConfig.INSTANCE.fishing.hookDisplay;
            ModConfig.FrozenBlazeCategory auraCfg = ModConfig.INSTANCE.fishing.frozenBlaze;
            float percent = percentFor(hookOut, hookCfg.quietOthersBy, auraOn, auraCfg.quietSoundsBy);
            float louder = louderFor(hookOut, hookCfg.plingLouderBy, auraOn, auraCfg.plingLouderBy);
            if (percent < 0.0f && louder <= 0.0f) return;

            Identifier id = sound.getIdentifier();
            float volume = accessor.shokimod$volume();
            float pitch = accessor.shokimod$pitch();
            boolean bite = id != null && FishingHookDisplay.isBiteSound(id.getNamespace(), id.getPath(), pitch, volume);
            boolean mute = SoundMute.wouldCancel(id, volume);
            if (bite) {
                // The bite sound itself is never made quieter; louder on request, with additional copies (Minecraft clamps off a higher volume)
                if (shouldBoost(louder, true, mute)) ModSound.playCopies(sound, volume, pitch, extraCopies(louder));
                return;
            }
            if (percent < 0.0f || !shouldQuiet(true, false, true, false, mute)) return;
            accessor.shokimod$setVolume(quieter(volume, percent));
        } catch (RuntimeException | LinkageError e) {
            // Then the sound stays as it is
        }
    }
}
