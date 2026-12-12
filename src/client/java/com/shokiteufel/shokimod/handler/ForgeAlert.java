package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.ForgeCategory;
import com.shokiteufel.shokimod.handler.ForgeTracker.Meldeart;
import com.shokiteufel.shokimod.handler.ForgeTracker.Meldung;
import com.shokiteufel.shokimod.render.DropBanner;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.CustomSoundPlayer;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Reports when a forge slot is about to finish and when it is finished - on every map, because the times are remembered in
 * {@link ForgeTracker} (they are only read in the Dwarven Mines, from the tab list).
 *
 * Checking every ten ticks (half a second) is enough: the smallest advance warning is ten seconds. What has to be reported is decided by
 * {@link ForgeTracker#faellige}; here is only how it gets onto the screen. Several slots at once (seven items that were put in together
 * finish together) give one banner and one sound, not seven.
 *
 * <p>If the slots finish one after another (two seconds apart is enough), there would be seven banners in a row. That is why there is a gap between two messages (default 20
 * seconds, configurable): whatever becomes due during the waiting time stays pending - {@link ForgeTracker#faellige} is not even asked during that time, so that nothing counts as reported that was not
 * shown - and then comes together in one message ("3 slots are ready!").
 */
public final class ForgeAlert {

    private static final int CHECK_TICKS = 10;
    /** The orange of the Forge heading in the box */
    private static final int COLOUR = 0xFFAA00;

    private static int ticks = 0;
    /** When the last message came (milliseconds since 1970); 0: none yet */
    private static long lastAlertAt = 0L;

    private ForgeAlert() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(ForgeAlert::tick);
    }

    private static ForgeCategory cfg() {
        return ModConfig.INSTANCE.mining.forge;
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.forgeAlert()) return;
        if (++ticks < CHECK_TICKS) return;
        ticks = 0;
        if (client == null || client.player == null || !GameState.Server.isSkyblock()) return;
        announce(client, dueNow(System.currentTimeMillis()));
    }

    /** The gap between two messages in milliseconds: 0 to 120 seconds; 0 means: none */
    static long gapMillis(ForgeCategory c) {
        return Math.max(0, Math.min(ForgeCategory.MAX_GAP_SECONDS, c.alertGapSeconds)) * 1000L;
    }

    /**
     * Pure: has enough time passed since the last message? Without a gap, without an earlier message and with a clock that was set back (otherwise one would wait for a time that never
     * comes), always.
     */
    static boolean gapOver(long now, long lastAt, long gap) {
        return gap <= 0L || lastAt <= 0L || now < lastAt || now - lastAt >= gap;
    }

    /**
     * What may be reported now: nothing as long as the gap since the last message is not over - then {@link ForgeTracker#faellige} is not asked, and whatever becomes
     * due in the meantime stays pending and comes together as soon as the gap is over. If there is something, the gap starts again with it.
     */
    static List<Meldung> dueNow(long now) {
        if (!gapOver(now, lastAlertAt, gapMillis(cfg()))) return List.of();
        List<Meldung> due = ForgeTracker.faellige(now);
        if (!due.isEmpty()) lastAlertAt = now;
        return due;
    }

    /** Only for tests: act as if nothing had ever been reported */
    static void resetGapForTests() {
        lastAlertAt = 0L;
    }

    /** The heading of the banner for the messages of one pass; empty if there is nothing to report */
    static String text(List<Meldung> list) {
        if (list == null || list.isEmpty()) return "";
        int ready = 0;
        int soon = 0;
        Meldung firstReady = null;
        Meldung firstSoon = null;
        for (Meldung m : list) {
            if (m.art() == Meldeart.FERTIG) {
                if (ready++ == 0) firstReady = m;
            } else if (soon++ == 0) {
                firstSoon = m;
            }
        }
        if (ready > 0 && soon == 0) {
            return ready == 1 ? "Forge: " + firstReady.item() + " is ready!" : "Forge: " + ready + " slots are ready!";
        }
        if (soon > 0 && ready == 0) {
            String left = inTime(firstSoon.restMs());
            return soon == 1 ? "Forge: " + firstSoon.item() + " ready in " + left
                    : "Forge: " + soon + " slots ready in " + left;
        }
        return "Forge: " + ready + " ready, " + soon + " almost";
    }

    /**
     * The remaining time for the banner: under a minute in seconds ("30s"), otherwise in minutes ("2m"), and with the seconds after it if
     * more than a few are left ("1m 30s"). Since 2.4.8 the advance warning also comes 10 to 59 seconds before the end.
     */
    static String inTime(long ms) {
        long seconds = Math.max(1L, Math.round(ms / 1000.0));
        if (seconds < 60L) return seconds + "s";
        long minutes = seconds / 60L;
        long rest = seconds % 60L;
        return rest < 5L ? minutes + "m" : minutes + "m " + rest + "s";
    }

    private static boolean failedOnce = false;

    /**
     * Shows the message. It goes into the log first: the "warned" and "reported" markers are already set at this point ({@link ForgeTracker#faellige}), a message that fails
     * now will not come again - then the log should at least say that it was due. Banner and sound are secured separately: if one fails (a broken design, a
     * sound file that cannot be played), the other should still come.
     */
    private static void announce(Minecraft client, List<Meldung> list) {
        String text = text(list);
        if (text.isEmpty()) return;
        ForgeCategory c = cfg();
        ShokiMod.LOGGER.info("[Forge] alert: {}", text);
        if (c.banner) {
            try {
                DropBanner.show(ModConfig.INSTANCE.chat.banner.designOrDefault(c.bannerDesign), text, "", "", COLOUR, ItemStack.EMPTY);
            } catch (RuntimeException e) {
                warnOnce("the banner", e);
            }
        }
        try {
            sound(client);
        } catch (RuntimeException e) {
            warnOnce("the sound", e);
        }
    }

    private static void warnOnce(String what, RuntimeException e) {
        if (failedOnce) return;
        failedOnce = true;
        ShokiMod.LOGGER.warn("[Forge] alert: {} failed: {}", what, e.toString());
    }

    /**
     * The sound: the chosen file, otherwise the pling. If the file is missing (renamed, deleted), it falls back to the pling - a
     * warning that stays silent is worse than one with the wrong sound.
     */
    private static void sound(Minecraft client) {
        ForgeCategory c = cfg();
        if (!c.sound || client.player == null) return;
        String file = c.soundFile;
        if (file != null && !file.isBlank() && GardenReminder.soundExists(file.trim())) {
            CustomSoundPlayer.play(file.trim(), AlertVolume.factor(), ForgeAlert.class);
            return;
        }
        com.shokiteufel.shokimod.util.ModSound.play(client.player, SoundEvents.NOTE_BLOCK_PLING.value(), AlertVolume.factor(), 0.8f);
    }

    /** The test button: the warning once, as it would come shortly before the end - even with the warning switched off */
    public static void test() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        announce(client, List.of(new Meldung(1, "Refined Diamond", Meldeart.GLEICH, 60_000L)));
    }
}
