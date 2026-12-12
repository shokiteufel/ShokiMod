package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.CustomSoundPlayer;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * The shared mechanics of the Garden warnings: full pest traps and waiting visitors.
 *
 * Both follow the same rule. The state is read from the tab list that Hypixel writes
 * itself, and it is only there in the Garden - the server does not send the widgets outside of it.
 * So a warning "it has just become full" cannot be had while fishing without
 * making it up. What can be said covers the expensive case:
 *
 * <ul>
 *   <li><b>In the Garden:</b> as soon as the state is high enough, with repetition.</li>
 *   <li><b>On leaving:</b> once, if you left the Garden behind with a full state.
 *       That is exactly the mistake that costs hours - walking away and not noticing.</li>
 *   <li><b>After {@value #AWAY_MINUTES} minutes outside:</b> once, if the state was not yet high enough
 *       when you left. From outside you cannot see it; after that period it presumably
 *       is.</li>
 * </ul>
 *
 * What differs - which lines are read, what "enough" means, the wording -
 * is in the subclasses. The state belongs to each warning, hence no static fields.
 */
abstract class GardenReminder {

    /** Only check every few seconds - the numbers do not change at tick rate */
    private static final long CHECK_INTERVAL_MILLIS = 3_000L;
    /** How long after leaving the Garden until the warning comes from outside */
    static final long AWAY_MINUTES = 60L;
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

    private long lastCheck = 0L;
    private long lastReminder = 0L;
    private boolean armed = true;

    /** The last state from the Garden - it survives the warp, the Garden does too after all */
    int lastCount = 0;
    int lastTotal = 0;
    long lastSeenAt = 0L;
    boolean lastReached = false;
    private boolean leftWarned = false;
    private boolean widgetWarned = false;

    /**
     * The Garden was left with a state that was not full: since when, how much it was, and how much
     * it could have been. Null means: no alarm set. Survives the world change - leaving the
     * Garden is one, after all.
     */
    long awayAt = 0L;
    int awayCount = 0;
    int awayTotal = 0;
    /** Was the Garden the destination at the last look? This is how the moment of leaving is recognized */
    boolean wasInGarden = false;

    // ==========================================
    // What the subclasses provide
    // ==========================================

    /** Short name for the log, such as "[Pests]" */
    abstract String tag();

    /** Is the warning switched on? */
    abstract boolean isOn();

    /** Have the lines been read yet? */
    abstract boolean available();

    /** The state now: how many traps are full, how many visitors are there */
    abstract int count();

    /** How much it can be at most: placed traps, room in the queue. 0: nothing to fill */
    abstract int total();

    /** Is the state high enough now for a warning? */
    abstract boolean reached();

    /** Should there be a warning after leaving the Garden? */
    abstract boolean awayOn();

    abstract long repeatMillis();

    abstract boolean soundOn();

    abstract String soundFile();

    /** The command behind [Go] */
    abstract String command();

    /** Has the widget been missing long enough to say so in chat? */
    abstract boolean waitingForWidget();

    /** Once per world: the note in the log that the widget is missing */
    abstract void hintIfMissing();

    /** The sentence in chat when the widget is missing */
    abstract String widgetHint();

    /** The warning line: how many there are, and whether you are already gone */
    abstract Component message(int count, boolean afterLeaving);

    /** The line after the period: how many there were on leaving, out of how many possible */
    abstract Component awayMessage(long minutes, int count, int total);

    /** Forget the lines that were read */
    abstract void resetScanner();

    // ==========================================
    // The mechanics
    // ==========================================

    /**
     * After a world change the read state no longer applies - the remembered one does.
     *
     * The warp out of the Garden is a world change: whoever forgets everything here can no longer
     * say afterwards what it looked like on leaving, and that is exactly the warning that matters.
     */
    final void clear() {
        armed = true;
        lastReminder = 0L;
        resetScanner();
    }

    final void tick(Minecraft client) {
        if (!isOn() || client.player == null || !GameState.Server.isSkyblock()) return;

        long now = System.currentTimeMillis();
        if (now - lastCheck < CHECK_INTERVAL_MILLIS) return;
        lastCheck = now;

        if (!inGarden()) {
            // Outside there is no number. But if the last one from the Garden says that everything there
            // is full, that is worth saying once
            if (!leftWarned && lastSeenAt > 0 && lastReached) {
                leftWarned = true;
                remind(client, lastCount, true);
            }
            armAway(now);
            checkAway(client, now);
            return;
        }

        // Back in the Garden: there are real numbers here, the alarm is no longer needed
        awayAt = 0L;
        wasInGarden = true;

        hintIfMissing();
        hintInChat(client);
        if (!available()) return;

        lastCount = count();
        lastTotal = total();
        lastReached = reached();
        lastSeenAt = now;
        // In the Garden the warning for walking away starts over
        leftWarned = false;

        if (!lastReached) {
            // Emptied: the next full state may report again
            armed = true;
            return;
        }

        long repeat = repeatMillis();
        boolean again = repeat > 0 && lastReminder > 0 && now - lastReminder >= repeat;
        if (!armed && !again) return;

        armed = false;
        lastReminder = now;
        remind(client, lastCount, false);
    }

    /**
     * Is the player in the Garden? Only there does Hypixel send the lines.
     *
     * Two ways, and one is enough: the area name from the tab list, or the lines themselves.
     * The latter exist nowhere else - whoever sees them is in the Garden, even if the "Area:" line
     * is missing from their tab list or is called something else.
     */
    final boolean inGarden() {
        if (available()) return true;
        String area = GameState.Server.map;
        if (area == null) return false;
        String lower = area.toLowerCase(Locale.ROOT);
        return lower.equals("garden") || lower.equals("the garden");
    }

    /**
     * On leaving the Garden: if the state was not yet high enough, an alarm is set. After
     * the period has passed it presumably is - and from outside you cannot see that.
     */
    final void armAway(long now) {
        if (!wasInGarden) return;
        wasInGarden = false;

        // Without a read number or without anything that could become full there is nothing to warn about
        if (!awayOn() || lastSeenAt <= 0 || lastTotal <= 0 || lastReached) return;

        awayAt = now;
        awayCount = lastCount;
        awayTotal = lastTotal;
        ShokiMod.LOGGER.info("{} Left the garden with {} of {} - warning again in {} min",
                tag(), lastCount, lastTotal, AWAY_MINUTES);
    }

    /** Once the period since leaving is over, the warning comes - once */
    final void checkAway(Minecraft client, long now) {
        if (awayAt <= 0) return;

        if (!awayOn()) {
            awayAt = 0L;
            return;
        }
        if (now - awayAt < AWAY_MINUTES * 60_000L) return;

        awayAt = 0L;
        client.player.sendSystemMessage(awayMessage(AWAY_MINUTES, awayCount, awayTotal));
        sound(client);
        ShokiMod.LOGGER.info("{} Away alert after {} min", tag(), AWAY_MINUTES);
    }

    /**
     * The note about the missing widget - in chat, not just in the log.
     *
     * Without the lines the warning can never come, and there is nowhere to see why.
     * Once per session, and only in the Garden: that is where it can be switched on, outside
     * Hypixel does not even offer the Garden widgets.
     */
    private void hintInChat(Minecraft client) {
        if (widgetWarned || available() || !waitingForWidget()) return;

        widgetWarned = true;
        client.player.sendSystemMessage(Component.literal("[ShokiMod] ")
                .withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal(widgetHint()).withStyle(ChatFormatting.YELLOW)));
    }

    private void remind(Minecraft client, int count, boolean afterLeaving) {
        client.player.sendSystemMessage(message(count, afterLeaving));
        sound(client);
        ShokiMod.LOGGER.info("{} {} reached{}", tag(), count, afterLeaving ? " (left the garden)" : "");
    }

    // ==========================================
    // Line and sound
    // ==========================================

    /** "[ShokiMod] text" - the text with hover - and behind it the button */
    final MutableComponent line(String text, String hover) {
        return Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal(text).withStyle(ChatFormatting.GOLD)
                        .withStyle(style -> style.withHoverEvent(
                                new HoverEvent.ShowText(Component.literal(hover)))))
                .append(Component.literal(" "))
                .append(goButton());
    }

    /** When the state was read - for the hover of the line after leaving */
    final String readAt() {
        return "\nRead at " + LocalTime.now().withNano(0).format(CLOCK)
                + " - the garden does not report while you are away";
    }

    /** [Go]: runs the configured command, if one is configured */
    private MutableComponent goButton() {
        String command = command() == null ? "" : command().trim();
        MutableComponent click = Component.literal("[Go]").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD);
        if (!command.isEmpty()) {
            String run = command.startsWith("/") ? command : "/" + command;
            click = click.withStyle(style -> style
                    .withClickEvent(new ClickEvent.RunCommand(run))
                    .withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to run " + run))));
        }
        return click;
    }

    /**
     * The sound for the warning: the chosen file, otherwise the built-in pling.
     *
     * If the chosen file is missing (renamed, deleted), it falls back to the pling - a
     * warning that stays silent is worse than one with the wrong sound.
     */
    final void sound(Minecraft client) {
        if (!soundOn()) return;

        String file = soundFile();
        if (file != null && !file.isBlank() && soundExists(file.trim())) {
            CustomSoundPlayer.play(file.trim(), AlertVolume.factor(), getClass());
            return;
        }
        com.shokiteufel.shokimod.util.ModSound.play(client.player, SoundEvents.NOTE_BLOCK_PLING.value(), AlertVolume.factor(), 0.8f);
    }

    /** Also for the other reminders: does the chosen sound file still exist? */
    static boolean soundExists(String file) {
        try {
            return Files.isRegularFile(CustomSoundPlayer.SOUND_DIRECTORY.resolve(file));
        } catch (InvalidPathException e) {
            return false;
        }
    }
}
