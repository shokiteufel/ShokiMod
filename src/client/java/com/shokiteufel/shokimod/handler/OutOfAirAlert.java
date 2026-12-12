package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.BannerDesign;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.OutOfAirCategory;
import com.shokiteufel.shokimod.data.ModConstants;
import com.shokiteufel.shokimod.render.DropBanner;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.CustomSoundPlayer;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

/**
 * Warns when air is running low while diving - before one starts to drown.
 *
 * <p>Recreated from Feesh (Apache 2.0, Sleepy-Panda/Feesh, {@code features/alerts/OutOfAirAlert.kt}): once a
 * second it is checked how much air the player still has. If it drops to 15 percent or below,
 * the alert comes - once. Only when the air has risen above the threshold again can it come
 * once more. As in Feesh this applies only in the two areas where one fishes under water: in the Moonglade
 * Marsh and in the Torrhus Canyon.
 *
 * <p>15 percent of 300 are 45 game ticks, a good two seconds. Because the check happens only once a second,
 * one to two of them remain - tight, but that is Feesh's value, and it is deliberately fixed.
 */
public final class OutOfAirAlert {

    /** The warning comes from this little air - Feesh's value, fixed */
    static final double THRESHOLD_PERCENT = 15.0;
    private static final int CHECK_TICKS = 20;
    private static final long BANNER_MILLIS = 2500L;

    private static boolean alerted = false;
    private static int ticks = 0;
    private static Object lastLevel = null;

    private OutOfAirAlert() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(OutOfAirAlert::tick);
    }

    private static OutOfAirCategory cfg() {
        return ModConfig.INSTANCE.fishing.air;
    }

    /** Does the warning apply in this area? Only where one fishes under water */
    static boolean applies(String map) {
        return ModConstants.MAP_MOONGLADE_MARSH.equals(map) || ModConstants.MAP_TORRHUS_CANYON.equals(map);
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.outOfAir()) return;
        // A new world forgets that a warning was already given
        if (client.level != lastLevel) {
            lastLevel = client.level;
            alerted = false;
        }
        if (client.player == null || !GameState.Server.isSkyblock() || !applies(GameState.Server.map)) return;

        if (++ticks < CHECK_TICKS) return;
        ticks = 0;

        if (evaluate(client.player.getAirSupply(), client.player.getMaxAirSupply())) fire(client);
    }

    /**
     * Does a warning have to be given now? Remembers in the process that one was given.
     *
     * @param air    the air that is still there (in game ticks)
     * @param maxAir the full supply
     */
    static boolean evaluate(int air, int maxAir) {
        if (maxAir <= 0) return false;
        double percent = air * 100.0 / maxAir;
        if (percent > THRESHOLD_PERCENT) {
            alerted = false;
            return false;
        }
        if (alerted) return false;
        alerted = true;
        return true;
    }

    /** For the test: clear the memory */
    static void resetForTest() {
        alerted = false;
        ticks = 0;
        lastLevel = null;
    }

    // ---- The alert ----

    private static void fire(Minecraft client) {
        OutOfAirCategory c = cfg();
        if (c.banner) {
            BannerDesign look = ModConfig.INSTANCE.chat.banner.designOrDefault(c.bannerDesign);
            // Feesh does not show the title in bold: the "§r" resets the bold type of the design, the color
            // (red, from the banner) stays
            String headline = look.background == BannerDesign.Background.TITLE ? "§rOut of air soon!" : "Out of air soon!";
            DropBanner.show(look, "", headline, "", "", 0xFF5555, ItemStack.EMPTY, 0d);
        }
        if (client.player != null) {
            if (c.chatLine) {
                client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                        .append(Component.literal("You are almost out of air!").withStyle(ChatFormatting.WHITE)));
            }
            sound(client);
        }
        ShokiMod.LOGGER.info("[OutOfAir] warned");
    }

    /** The sound: the chosen file, otherwise the drowning sound as in Feesh */
    private static void sound(Minecraft client) {
        OutOfAirCategory c = cfg();
        if (!c.sound) return;
        String file = c.soundFile;
        if (file != null && !file.isBlank() && GardenReminder.soundExists(file.trim())) {
            CustomSoundPlayer.play(file.trim(), AlertVolume.factor(), OutOfAirAlert.class);
            return;
        }
        com.shokiteufel.shokimod.util.ModSound.play(client.player, SoundEvents.PLAYER_HURT_DROWN, AlertVolume.factor(), 1.0f);
    }

    /** The button in the settings: demonstrate once, even if the warning is off */
    public static void test() {
        Minecraft client = Minecraft.getInstance();
        if (client != null) fire(client);
    }
}
