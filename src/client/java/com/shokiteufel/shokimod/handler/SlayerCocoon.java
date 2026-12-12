package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.BannerDesign;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.render.DropBanner;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.CustomSoundPlayer;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import java.util.regex.Pattern;

/**
 * Title and sound when your own slayer boss gets cocooned (The Primordial belt, Blood Shot reforge).
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code SlayerCocoonWarning}, "Slayer Cocoon Title" and "Slayer Cocoon Notification Sound"). The rule from there:
 * Hypixel writes "YOU COCOONED YOUR SLAYER BOSS" - then comes the title "Slayer Boss Cocooned!" and ten sounds in a row (a hundred
 * milliseconds apart). The implementation is own work: the title runs through this mod's banners (design in the sandbox), the sound is selectable
 * (own file or the ten sounds), and both can be switched on individually.
 */
public final class SlayerCocoon {

    private static final Pattern COCOONED = Pattern.compile("^YOU COCOONED YOUR SLAYER BOSS");
    private static final int COLOUR = 0x55FFFF;
    /** Ten sounds, one every two ticks - a hundred milliseconds apart, as with SkyHanni */
    static final int PINGS = 10;
    static final int TICKS_BETWEEN_PINGS = 2;

    private static int pingsLeft = 0;
    private static int pingWait = 0;

    private SlayerCocoon() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(SlayerCocoon::tick);
    }

    /** Is this the cocoon line of the slayer boss? Hypixel indents it with spaces */
    static boolean isCocoonLine(String plain) {
        return plain != null && COCOONED.matcher(plain.trim()).find();
    }

    public static void onChatMessage(String plain) {
        if (!FeatureGate.slayerCocoon() || !GameState.Server.isSkyblock()) return;
        if (!isCocoonLine(plain)) return;
        ModConfig.SlayerCategory c = ModConfig.INSTANCE.slayer;
        announce(Minecraft.getInstance(), c.cocoonTitle, c.cocoonDing);
    }

    private static void announce(Minecraft client, boolean title, boolean sound) {
        if (title) {
            BannerDesign look = ModConfig.INSTANCE.chat.banner.designOrDefault(ModConfig.INSTANCE.slayer.cocoonBannerDesign);
            DropBanner.show(look, "", "Slayer Boss Cocooned!", "", "", COLOUR, ItemStack.EMPTY, 0d);
        }
        if (sound) startSound();
        ShokiMod.LOGGER.info("[Slayer] boss cocooned - title {}, sound {}", title, sound);
    }

    /** The chosen file, otherwise ten sounds in a row (one every two ticks, in the tick event) */
    private static void startSound() {
        String file = ModConfig.INSTANCE.slayer.cocoonSoundFile;
        if (file != null && !file.isBlank() && GardenReminder.soundExists(file.trim())) {
            CustomSoundPlayer.play(file.trim(), AlertVolume.factor(), SlayerCocoon.class);
            return;
        }
        pingsLeft = PINGS;
        pingWait = 0;
    }

    private static void tick(Minecraft client) {
        if (pingsLeft <= 0) return;
        if (client.player == null) {
            pingsLeft = 0;
            return;
        }
        if (pingWait-- > 0) return;
        pingWait = TICKS_BETWEEN_PINGS - 1;
        pingsLeft--;
        com.shokiteufel.shokimod.util.ModSound.play(client.player, SoundEvents.NOTE_BLOCK_PLING.value(), AlertVolume.factor(), 1.0f);
    }

    /** The button in the settings: title and sound once, even if both are off */
    public static void test() {
        Minecraft client = Minecraft.getInstance();
        if (client != null) announce(client, true, true);
    }
}
