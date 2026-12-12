package com.shokiteufel.shokimod.render;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.CustomSoundPlayer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Files;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Overlay for rare critters - and the call to the party.
 *
 * Hypixel names the rare variant "Sparkling <Art>"; what is displayed is "SHINY!".
 * It is drawn through DropBanner, with the design chosen for the critter in the sandbox.
 *
 * Whoever sees a Shiny calls the party: a fixed sentence goes out via /pc. And
 * whoever reads this sentence in chat - from anyone at all - hears a sound. The sentence
 * is deliberately not configurable: only if everyone sends the same one does everyone
 * also hear the others' calls. Your own call coming back from the server does not trigger
 * the sound; you have the find right in front of you anyway.
 */
public final class ShinyAlert {

    private static final String HEADLINE = "SHINY!";

    /** The call. Fixed, so that every mod in the party recognizes the same sentence */
    public static final String CALL = "OMG!! WHO IS THAT SHINY?!";
    private static final String CALL_LOWER = CALL.toLowerCase(Locale.ROOT);

    /**
     * Finds already reported. What is remembered is the UUID of the name bearer, not the
     * position - this way the same critter does not trigger again with every movement.
     */
    private static final Set<UUID> announced = new HashSet<>();

    private ShinyAlert() {
    }

    /** Forget on server change, otherwise a find would stay marked as reported forever */
    public static void reset() {
        announced.clear();
    }

    public static void onSighting(Entity nameTag, String plainName, Entity body) {
        ModConfig.SafariCategory cfg = ModConfig.INSTANCE.safari;
        ModConfig.MobVisualsCategory visuals = ModConfig.INSTANCE.mobVisuals;
        if (!visuals.masterEnabled || !visuals.safari.shinyAlert) return;
        if (!announced.add(nameTag.getUUID())) return;

        BlockPos pos = body != null ? body.blockPosition() : nameTag.blockPosition();
        DropBanner.show(ModConfig.INSTANCE.chat.banner.designOrDefault(visuals.safari.shinyBannerDesign),
                HEADLINE, plainName, pos.getX() + " " + pos.getY() + " " + pos.getZ(),
                DropBanner.parseColour(visuals.safari.shinyColour, 0xFFD700), ItemStack.EMPTY);

        if (cfg.shinyCallParty) callParty();
    }

    private static void callParty() {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null) return;

        ShokiMod.LOGGER.info("[Shiny] calling the party: {}", CALL);
        com.shokiteufel.shokimod.handler.PartyChat.send(connection, CALL);
    }

    /**
     * Another player's call in chat.
     *
     * @param plain the chat line without color codes
     */
    public static void onChatMessage(String plain) {
        if (!ModConfig.INSTANCE.safari.shinyCallSound || plain == null) return;

        String line = plain.trim();
        if (!line.toLowerCase(Locale.ROOT).contains(CALL_LOWER)) return;
        if (isOwnEcho(line)) return;

        ShokiMod.LOGGER.info("[Shiny] party call heard: {}", line);
        playCallSound();
    }

    /**
     * "Party > [MVP+] Name: Text" - if your own name is in front of the colon, it is
     * your own call coming back from the server.
     */
    private static boolean isOwnEcho(String line) {
        Minecraft client = Minecraft.getInstance();
        if (client.getUser() == null) return false;
        String self = client.getUser().getName();
        int colon = line.indexOf(':');
        if (colon < 0) return false;
        return line.substring(0, colon).contains(self);
    }

    /** The test button: the same sound that another player's call triggers */
    public static void testCallSound() {
        playCallSound();
    }

    /**
     * The configured file, otherwise Minecraft's note block.
     *
     * The default file ships with the mod and is placed in
     * config/shokimod/sounds at startup if there is none there yet. A missing
     * file should not silence the alarm, only make it sound different.
     */
    private static void playCallSound() {
        String file = ModConfig.INSTANCE.safari.shinyCallSoundFile;
        if (file != null && !file.isBlank() && CustomSoundPlayer.isSupported(file)
                && Files.exists(CustomSoundPlayer.SOUND_DIRECTORY.resolve(file))) {
            CustomSoundPlayer.play(file, AlertVolume.factor(), ShinyAlert.class);
            return;
        }

        com.shokiteufel.shokimod.util.ModSound.playUi(SoundEvents.NOTE_BLOCK_PLING.value(), 0.8f, AlertVolume.factor());
    }
}
