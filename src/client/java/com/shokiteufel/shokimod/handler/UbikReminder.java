package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.ReminderCategory;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.ModSound;
import com.shokiteufel.shokimod.util.TextCodes;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reminds you that Ubik's Cube in the Rift can be played again, and knows how much longer it takes (for the {@code UbikHud} box and {@code /shoki ubik}).
 *
 * <p><b>Origin.</b> The idea and the rules come from SkyHanni ("Ubik's Cube Reminder", hannibal002/SkyHanni, LGPL-2.1, file
 * {@code UbikReminder.kt}), checked against it on 09.12.2026: the cube has a two-hour waiting time. It begins as soon as the window
 * "Split or Steal" opens; whoever comes back too early gets the line "SPLIT! You need to wait 1h 23m before you can play again."
 * and with it the exact remaining time. When the time is up, a message comes - once, after that it stays quiet until the window opens again.
 *
 * <p>The implementation is own work: Java instead of Kotlin, the time as a timestamp in the mod settings, sound with the
 * alarm volume and a test button. The display ("Ubik's Cube GUI", "Only Show When Ready") is a box of the HUD editor, without the cube icon.
 * SkyHanni remembers the time per profile; the mod does not know the profile, so a single state applies here (the line with the remaining time corrects it again).
 *
 * <p>The timestamp {@code ubikReadyAt} stays after the message (until the window opens again): the box then shows READY, and
 * {@code /shoki ubik} can say what the mod knows. That the timestamp has already been dealt with is recorded in {@code ubikAnnounced}.
 */
public final class UbikReminder {

    /** Two hours of waiting time from the opening of the window */
    static final long COOLDOWN_MILLIS = 2L * 60 * 60 * 1000;
    /** The title of the window in which you play */
    static final String WINDOW_TITLE = "Split or Steal";
    /** Checking once per second is enough: the message comes accurate to the minute, which is good enough */
    private static final int CHECK_TICKS = 20;

    private static final Pattern WAIT_LINE = Pattern.compile("^SPLIT! You need to wait (.+) before you can play again\\.$");

    private static int ticks = 0;
    /** The window that has already started the waiting time: a rebuild of the same window (size changed) does not start it again */
    private static Screen lastScreen = null;
    /** When the window opened in this session and when the line with the remaining time came (0: not yet) - for {@code /shoki ubik}: "was it detected?" */
    private static long windowSeenAt = 0L;
    private static long lineSeenAt = 0L;

    /** What the mod knows about the cube */
    public enum Phase {
        /** Nothing remembered: the window has never opened, and the line with the remaining time did not come */
        UNKNOWN,
        /** The waiting time is running */
        WAITING,
        /** The waiting time is over; the cube can be played until the window opens again */
        READY
    }

    private UbikReminder() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(UbikReminder::tick);
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> onScreen(screen));
    }

    private static ReminderCategory cfg() {
        return ModConfig.INSTANCE.chat.reminder;
    }

    /** Pure: is this the title of the window in which you play? Without color codes, ignoring upper and lower case */
    static boolean isGameTitle(String title) {
        return title != null && WINDOW_TITLE.equalsIgnoreCase(TextCodes.strip(title).trim());
    }

    /** Pure: the remaining time from the line "SPLIT! You need to wait 1h 23m before you can play again." in milliseconds; -1 if the line is not one */
    static long waitOf(String message) {
        if (message == null) return -1L;
        Matcher m = WAIT_LINE.matcher(message.trim());
        if (!m.matches()) return -1L;
        long millis = ChocolateFactoryStats.parseDuration(m.group(1));
        return millis > 0L ? millis : -1L;
    }

    /** Pure: is the remembered time up? 0 means: nothing remembered or already announced */
    static boolean due(long readyAt, long now) {
        return readyAt > 0L && now >= readyAt;
    }

    /** Pure: is there a timestamp pending that has not been dealt with yet? The time is up and it has not been announced yet (or silently ticked off) */
    static boolean pending(boolean announced, long readyAt, long now) {
        return !announced && due(readyAt, now);
    }

    /** Pure: what does the mod know? 0 or less: nothing remembered; otherwise the time is still running or is up */
    public static Phase phaseOf(long readyAt, long now) {
        if (readyAt <= 0L) return Phase.UNKNOWN;
        return now >= readyAt ? Phase.READY : Phase.WAITING;
    }

    /** The phase now, from the remembered timestamp */
    public static Phase phase(long now) {
        return phaseOf(cfg().ubikReadyAt, now);
    }

    /** When the cube can be played again (milliseconds since 1970); 0: nothing remembered */
    public static long readyAt() {
        return cfg().ubikReadyAt;
    }

    /**
     * Pure: a duration as "1h 23m 45s". The seconds are rounded up, so that a running waiting time never shows "0s" before it is really over;
     * units without a value at the front are dropped ("12m 5s", "40s"), between the levels they stay ("1h 0m 5s").
     */
    public static String span(long millis) {
        long total = Math.max(0L, (millis + 999L) / 1000L);
        long h = total / 3600L;
        long m = total % 3600L / 60L;
        long s = total % 60L;
        if (h > 0L) return h + "h " + m + "m " + s + "s";
        if (m > 0L) return m + "m " + s + "s";
        return s + "s";
    }

    /** A window has opened: if it is the game, the two-hour waiting time begins */
    private static void onScreen(Screen screen) {
        if (!FeatureGate.ubikTracking()) return;
        if (screen == lastScreen || !(screen instanceof AbstractContainerScreen<?>)) return;
        if (!isGameTitle(screen.getTitle().getString())) return;
        lastScreen = screen;
        long now = System.currentTimeMillis();
        windowSeenAt = now;
        remember(now + COOLDOWN_MILLIS);
    }

    /** A chat line, without color codes. Only the line with the remaining time is of interest */
    public static void onChatMessage(String message) {
        if (!FeatureGate.ubikTracking()) return;
        long wait = waitOf(message);
        if (wait <= 0L) return;
        long now = System.currentTimeMillis();
        lineSeenAt = now;
        remember(now + wait);
    }

    /** A new timestamp: it has not been dealt with yet (not announced) */
    private static void remember(long readyAt) {
        cfg().ubikReadyAt = readyAt;
        cfg().ubikAnnounced = false;
        ModConfig.INSTANCE.saveNow();
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.ubikTracking()) return;
        if (++ticks < CHECK_TICKS) return;
        ticks = 0;
        if (client.player == null || !GameState.Server.isSkyblock()) return;
        ReminderCategory c = cfg();
        if (!pending(c.ubikAnnounced, c.ubikReadyAt, System.currentTimeMillis())) return;
        // Deal with it once: until the window opens again, nothing more is pending. The timestamp stays, the box shows READY.
        // Without the message (only the box is on) the timestamp passes silently, so that it does not come out of the blue later
        c.ubikAnnounced = true;
        ModConfig.INSTANCE.saveNow();
        if (c.ubikAlert) remind(client);
    }

    /**
     * Pure: the state in lines, for {@code /shoki ubik}: whether it is being read along, how much longer it takes and whether window or line were detected in this session.
     * Intended for the case "nothing comes": whoever sends the lines shows what the mod knows at that moment.
     *
     * @param windowSeen when the window opened in this session (0: it did not)
     * @param lineSeen   when the line with the remaining time came in this session (0: it did not)
     */
    static List<String> statusLines(long now, boolean inSkyblock, boolean alert, boolean panel, boolean onlyReady, long readyAt, boolean announced,
            long windowSeen, long lineSeen, ZoneId zone) {
        List<String> out = new ArrayList<>();
        out.add("reminder=" + alert + ", panel=" + panel + (panel ? " (" + (onlyReady ? "only when ready" : "always") + ")" : ""));
        out.add("in SkyBlock=" + inSkyblock + ", window and chat are read=" + (alert || panel)
                + ((alert || panel) ? "" : " (turn on the reminder or the panel under Alerts > Reminder > Ubik's Cube)"));
        switch (phaseOf(readyAt, now)) {
            case UNKNOWN -> out.add("wait: nothing known yet - open the Split or Steal window once (the wait starts then) or read the SPLIT! line in chat");
            case WAITING -> out.add("wait: " + span(readyAt - now) + " left, ready at "
                    + DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT).format(Instant.ofEpochMilli(readyAt).atZone(zone)));
            case READY -> out.add("wait: over - ready since " + span(now - readyAt) + ", announced=" + announced);
        }
        if (windowSeen <= 0L && lineSeen <= 0L) {
            out.add("seen this session: nothing yet (the stored wait, if any, is from an earlier session)");
        } else {
            if (windowSeen > 0L) out.add("seen this session: Split or Steal window opened " + span(now - windowSeen) + " ago (the wait started then)");
            if (lineSeen > 0L) out.add("seen this session: SPLIT! wait line read " + span(now - lineSeen) + " ago (the wait was corrected)");
        }
        return out;
    }

    /** The state now, for {@code /shoki ubik} */
    public static List<String> status(long now, boolean inSkyblock) {
        ReminderCategory c = cfg();
        return statusLines(now, inSkyblock, c.ubikAlert, c.ubikHud, c.ubikHudOnlyReady, c.ubikReadyAt, c.ubikAnnounced, windowSeenAt, lineSeenAt, ZoneId.systemDefault());
    }

    private static void remind(Minecraft client) {
        client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal("Ubik's Cube is ready in the Rift!").withStyle(ChatFormatting.GREEN)));
        if (cfg().ubikSound) {
            ModSound.play(client.player, SoundEvents.NOTE_BLOCK_PLING.value(), AlertVolume.factor(), 1.2f);
        }
    }

    /** Button in the settings: the message once */
    public static void test() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        remind(client);
    }

    /** Button in the settings: forget the remembered waiting time - for example after switching to another profile */
    public static void clear() {
        cfg().ubikReadyAt = 0L;
        cfg().ubikAnnounced = false;
        lastScreen = null;
        windowSeenAt = 0L;
        lineSeenAt = 0L;
        ModConfig.INSTANCE.saveNow();
    }
}
