package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.ChatSoundResponseCategory;
import com.shokiteufel.shokimod.util.AlertVolume;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/**
 * Chat > Sound Responses: if someone says "meow" or "moo" in chat, the mod plays the animal's sound.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code ChatSoundResponse}). The rule comes from there (kind, word, sound: see {@link SoundResponseType}); it only applies in
 * SkyBlock. The implementation is our own work: Java; the sound is played via its identifier in {@code sounds.json}, because the sounds of cats, wolves, cows,
 * pigs and chickens no longer exist as single constants in {@code SoundEvents} in this Minecraft version (several variants per animal). The volume
 * is the slider for all alert sounds ({@link AlertVolume}), so that "Alerts > Alert volume" applies here too - SkyHanni always plays at full volume.
 */
public final class ChatSoundResponse {

    private ChatSoundResponse() {
    }

    /** A chat line (plain text): does an enabled sound play for it? */
    public static void onChatMessage(String plain) {
        ChatSoundResponseCategory c = ModConfig.INSTANCE.chatTab.soundResponse;
        if (c == null || !c.enabled || !GameState.Server.isSkyblock()) return;
        SoundResponseType type = SoundResponseType.match(plain, t -> isOn(c, t));
        if (type != null) play(type);
    }

    /** Is the kind enabled in the setting? It only takes effect if "Enabled" is on - the caller checks that */
    static boolean isOn(ChatSoundResponseCategory c, SoundResponseType type) {
        return switch (type) {
            case CAT -> c.cat;
            case CATPURR -> c.catPurr;
            case CATPURREOW -> c.catPurreow;
            case CATHISS -> c.catHiss;
            case DOG -> c.dog;
            case DOGGROWL -> c.dogGrowl;
            case DOGHOWL -> c.dogHowl;
            case SHEEP -> c.sheep;
            case COW -> c.cow;
            case PIG -> c.pig;
            case CHICKEN -> c.chicken;
            case FROG -> c.frog;
            case HORSE -> c.horse;
            case GOAT -> c.goat;
            case FOX -> c.fox;
        };
    }

    private static void play(SoundResponseType type) {
        try {
            float volume = AlertVolume.factor();
            if (volume <= 0.0f) return;
            Minecraft client = Minecraft.getInstance();
            if (client == null) return;
            SoundEvent event = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace(type.soundId()));
            com.shokiteufel.shokimod.util.ModSound.playUi(event, 1.0f, volume);
        } catch (RuntimeException e) {
            // A sound that cannot be played must never disturb the chat
            ShokiMod.LOGGER.warn("[Chat] could not play the sound {}: {}", type.soundId(), e.toString());
        }
    }
}
