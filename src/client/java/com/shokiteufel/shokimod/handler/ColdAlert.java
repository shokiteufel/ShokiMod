package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ColdWatch;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.ColdAlertCategory;
import com.shokiteufel.shokimod.render.DropBanner;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.CustomSoundPlayer;
import com.shokiteufel.shokimod.util.ScoreboardUtils;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Warns when the cold in the icy areas rises to 90 - shortly before you freeze to death at 100.
 *
 * The "Cold" line in the sidebar is read (as in SkyHanni, whose pattern served as the model
 * for this); the calculation is in {@link ColdWatch}. Checking four times a second is enough: the cold rises
 * slowly, and between 90 and 100 there is enough time for the next campfire.
 *
 * As with the other warnings: only in SkyBlock, only when the switch is on, a banner, optionally
 * a chat line and a sound - the chosen file, otherwise the sound the game uses to indicate freezing.
 */
public final class ColdAlert {

    private static final int READ_EVERY_TICKS = 5;
    /** Ice blue: the colour of the cold in the sidebar */
    private static final int COLOUR = 0x55FFFF;

    private static final ColdWatch watch = new ColdWatch();
    private static int ticks = 0;
    private static Object lastLevel = null;

    private ColdAlert() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(ColdAlert::tick);
    }

    private static ColdAlertCategory cfg() {
        return ModConfig.INSTANCE.mining.cold;
    }

    private static void tick(Minecraft client) {
        // Switched off or not in SkyBlock: read nothing, and start afresh next time
        if (client == null || client.level == null || client.player == null || !FeatureGate.coldAlert()
                || !GameState.Server.isSkyblock()) {
            watch.reset();
            return;
        }
        // A new world (island changed) forgets that a warning was already given
        if (client.level != lastLevel) {
            lastLevel = client.level;
            watch.reset();
        }
        if (++ticks % READ_EVERY_TICKS != 0) return;

        List<String> lines = ScoreboardUtils.getSidebarLines(client);
        // If the sidebar is not there right now, that is no answer
        if (lines.isEmpty()) return;

        int cold = ColdWatch.read(plain(lines));
        if (watch.feed(cold, threshold())) fire(client, cold);
    }

    /** The lines without colour codes */
    private static List<String> plain(List<String> lines) {
        List<String> out = new ArrayList<>(lines.size());
        for (String line : lines) out.add(ScoreboardUtils.stripColor(line));
        return out;
    }

    /** The threshold from the settings, limited to 1 to 99: at 100 it is already too late */
    static int threshold() {
        return Math.max(1, Math.min(99, cfg().atCold));
    }

    // ---- The message ----

    private static void fire(Minecraft client, int cold) {
        ColdAlertCategory c = cfg();
        if (c.banner) {
            DropBanner.show(ModConfig.INSTANCE.chat.banner.designOrDefault(c.bannerDesign),
                    "Cold at " + cold + "!", "", "", COLOUR, ItemStack.EMPTY);
        }
        if (client.player != null) {
            if (c.chatLine) {
                client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                        .append(Component.literal("Your cold is at " + cold + " - warm up at a campfire!")
                                .withStyle(ChatFormatting.WHITE)));
            }
            sound(client);
        }
        ShokiMod.LOGGER.info("[Cold] warned at {}", cold);
    }

    /** The sound: the chosen file, otherwise the game's freezing sound */
    private static void sound(Minecraft client) {
        ColdAlertCategory c = cfg();
        if (!c.sound) return;
        String file = c.soundFile;
        if (file != null && !file.isBlank() && GardenReminder.soundExists(file.trim())) {
            CustomSoundPlayer.play(file.trim(), AlertVolume.factor(), ColdAlert.class);
            return;
        }
        com.shokiteufel.shokimod.util.ModSound.play(client.player, SoundEvents.PLAYER_HURT_FREEZE, AlertVolume.factor(), 1.0f);
    }

    /** The button in the settings: demonstrate once, even if the warning is off */
    public static void test() {
        Minecraft client = Minecraft.getInstance();
        if (client != null) fire(client, threshold());
    }
}
