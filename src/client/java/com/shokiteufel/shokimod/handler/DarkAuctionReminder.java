package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.ReminderCategory;
import com.shokiteufel.shokimod.render.DropBanner;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.CustomSoundPlayer;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

/**
 * Warns shortly before the Dark Auction opens.
 *
 * The Dark Auction starts every third SkyBlock day. A SkyBlock day lasts twenty minutes of real time,
 * which makes exactly one hour, and it always begins at minute 55 of the full hour. The time therefore
 * does not depend on the game but solely on the clock: nothing is read from chat or the tab list,
 * and the warning comes on every island. Calculation is in UTC - the minute there is the same as in
 * local time, except in time zones with half or quarter hour offsets, and for those UTC is correct.
 *
 * A warning is given once per opening: whoever only joins SkyBlock within the time window gets the warning with
 * what is still left; whoever joins after the opening gets none - the next one is then an hour away.
 */
public final class DarkAuctionReminder {

    static final long HOUR_MILLIS = 3_600_000L;
    /** Minute 55 of the full hour */
    static final long OPEN_OFFSET_MILLIS = 55L * 60_000L;
    /** Looking every ten ticks is enough: the shortest advance warning is ten seconds */
    private static final int CHECK_TICKS = 10;
    private static final int MIN_LEAD_SECONDS = 10;
    private static final int MAX_LEAD_SECONDS = 60;
    private static final int COLOUR = 0xAA55FF;

    private static int ticks = 0;
    /** The opening before which a warning has already been given (timestamp) */
    private static long announcedFor = 0L;

    private DarkAuctionReminder() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(DarkAuctionReminder::tick);
    }

    private static ReminderCategory cfg() {
        return ModConfig.INSTANCE.chat.reminder;
    }

    /** The time of the next opening from {@code now} (milliseconds since 1970). Exactly at the opening it is that same one */
    public static long nextOpening(long now) {
        long hourStart = now - Math.floorMod(now, HOUR_MILLIS);
        long opening = hourStart + OPEN_OFFSET_MILLIS;
        return opening >= now ? opening : opening + HOUR_MILLIS;
    }

    /** How long until the next opening, in milliseconds - never negative */
    public static long millisUntilOpening(long now) {
        return nextOpening(now) - now;
    }

    /** The configured advance warning in seconds, adjusted to 10 to 60 */
    public static int leadSeconds() {
        return Math.max(MIN_LEAD_SECONDS, Math.min(MAX_LEAD_SECONDS, cfg().darkAuctionLeadSeconds));
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.darkAuction()) return;
        if (++ticks < CHECK_TICKS) return;
        ticks = 0;
        if (client.player == null || !GameState.Server.isSkyblock()) return;
        check(client, System.currentTimeMillis());
    }

    /**
     * Is it time to warn? Then a warning is given, once per opening.
     *
     * Separate from the tick, so that the clock can be supplied from outside: the warning only comes in a window
     * of at most one minute per hour, and a test waiting for this window would never run.
     *
     * @return whether a warning was given
     */
    public static boolean check(Minecraft client, long now) {
        long opening = nextOpening(now);
        long left = opening - now;
        if (left > leadSeconds() * 1000L || opening == announcedFor) return false;
        announcedFor = opening;
        announce(client, left);
        return true;
    }

    /** Banner and sound, depending on the settings */
    private static void announce(Minecraft client, long leftMillis) {
        int seconds = (int) Math.max(1L, Math.round(leftMillis / 1000.0));
        ReminderCategory cfg = cfg();
        if (cfg.darkAuctionBanner) {
            DropBanner.show(ModConfig.INSTANCE.chat.banner.designOrDefault(cfg.darkAuctionBannerDesign),
                    "Dark Auction in " + seconds + "s", "", "", COLOUR, ItemStack.EMPTY);
        }
        sound(client);
        ShokiMod.LOGGER.info("[DarkAuction] opens in {}s - alert shown", seconds);
    }

    /**
     * The sound: the chosen file, otherwise the pling. If the file is missing (renamed, deleted), it falls
     * back to the pling - a warning that stays silent is worse than one with the wrong sound.
     */
    private static void sound(Minecraft client) {
        ReminderCategory cfg = cfg();
        if (!cfg.darkAuctionSound || client.player == null) return;
        String file = cfg.darkAuctionSoundFile;
        if (file != null && !file.isBlank() && GardenReminder.soundExists(file.trim())) {
            CustomSoundPlayer.play(file.trim(), AlertVolume.factor(), DarkAuctionReminder.class);
            return;
        }
        com.shokiteufel.shokimod.util.ModSound.play(client.player, SoundEvents.NOTE_BLOCK_PLING.value(), AlertVolume.factor(), 0.8f);
    }

    /** The test button: the warning once, with the configured advance warning time */
    public static void test() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        announce(client, leadSeconds() * 1000L);
    }
}
