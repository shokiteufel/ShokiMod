package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.scanner.PestCooldownTab;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.CustomSoundPlayer;
import com.shokiteufel.shokimod.util.SkyBlockYear;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Pest timer (Garden > Pest Timer, since 2.9.8): how long ago the last pest was, how long the spawn cooldown still lasts, a warning shortly before the end - and on request an
 * own cooldown that counts from the spawn.
 *
 * <p>Request from the user (3.12.): "für den Garden nochmal von SkyHanni den Pest Cooldown Timer mit Alert übernehmen und die Funktion 'Custom Pest Cooldown' - 70 Sekunden bei
 * Finnegan mit dem Pest-CD-Perk, 130 ohne den Perk - als Beschreibung". Looked up at SkyHanni ({@code PestSpawnTimer}, {@code PestTimerConfig}; read from the clone): The box shows
 * "Last pest spawned: 8s ago" and "Pest Cooldown: 1m 8s"; the warning comes an adjustable time before the end ("Warn Before Cooldown End", 5 s) or, if it was missed, at the end;
 * "Custom Pest Cooldown" replaces the time from the tab list with spawn plus a fixed time (a shorter one with the perk "Pest Eradicator" from Finnegan). Adopted are the behaviour
 * and the patterns of the lines, not the code.
 *
 * <p><b>Where the numbers come from:</b> the spawn from the chat line ("GROSS! A Pest has appeared in Plot - 4!", "YUCK! 4 Pest have spawned in The Barn!" - the line "While you were
 * offline" does not count), the cooldown from the "Pests" widget of the tab list ({@link PestCooldownTab}), the perk from the election API ({@link SkyBlockYear#hasPerk}: the perk of the
 * mayor or the minister). Without the widget (to be turned on with /widget) there is no cooldown to read; with "Custom Pest Cooldown" it also works without, as soon as a pest
 * has spawned.
 *
 * <p><b>Unlike SkyHanni:</b> The warning is a chat line and a sound (like the reminder about full pest traps), not a title on the screen; there is no repetition of the
 * warning and no average line. The default of the own time is 130 and 70 seconds (SkyHanni 135 and 75), both adjustable.
 *
 * <p>Own feature, not one of the 26.3 migration ({@link FeatureGate#pestTimer()}), off by default. Calculations happen only in the Garden.
 */
public final class PestTimer {

    /** The line for one pest: "GROSS! A (symbol) Pest has appeared in Plot - S 4!" or "... in The Barn!" - the symbol is one that stays when the colours are removed */
    private static final Pattern ONE = Pattern.compile("^\\w+! A\\s+(?:[^\\s\\w]\\s+)?Pest has appeared in (?:Plot - .+|The Barn)!");
    /** The line for several: "YUCK! 4 (symbol) Pest have spawned in Plot - 14!" */
    private static final Pattern MANY = Pattern.compile("^\\w+! (\\d+)\\s+(?:[^\\s\\w]\\s+)?Pests? have spawned in (?:Plot - .+|The Barn)!");

    /** Finnegan's perk that shortens the spawn cooldown */
    static final String PERK = "Pest Eradicator";
    /** This old the last reading of the widget may be for the player to still count as in the Garden */
    private static final long WIDGET_FRESH_MILLIS = 15_000L;
    private static final int TICKS_BETWEEN_PERK_LOADS = 200;

    /** What the warning says: nothing, shortly before the end, or the end has already passed (the warning before it was missed) */
    enum Alert {
        NONE, SOON, EXPIRED
    }

    private static long lastSpawnAt = 0L;
    private static long endAt = 0L;
    private static boolean ready = false;
    private static boolean maxPests = false;
    private static boolean alerted = false;
    private static boolean widgetSeen = false;
    private static long widgetSeenAt = 0L;
    private static boolean wasInGarden = false;
    private static int perkTicks = 0;

    private PestTimer() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(PestTimer::tick);
    }

    private static ModConfig.GardenPestTimerCategory cfg() {
        return ModConfig.INSTANCE.garden.pestTimer;
    }

    // ------------------------------------------------------------------ pure

    /** Pure: How many pests spawned according to this chat line (without colour codes)? 0 if it reports no spawn - also the line "While you were offline" and everything a player sends */
    static int spawnCount(String clean) {
        if (clean == null) return 0;
        String line = clean.trim();
        if (ONE.matcher(line).find()) return 1;
        java.util.regex.Matcher many = MANY.matcher(line);
        if (many.find()) {
            try {
                return Math.max(1, Integer.parseInt(many.group(1)));
            } catch (NumberFormatException e) {
                return 1;
            }
        }
        return 0;
    }

    /** Pure: A duration as in the game: "1h 2m", "1m 8s", "1m", "58s", "0s" (never negative) */
    static String duration(long seconds) {
        long total = Math.max(0, seconds);
        long hours = total / 3600;
        long minutes = (total % 3600) / 60;
        long rest = total % 60;
        StringBuilder out = new StringBuilder();
        if (hours > 0) out.append(hours).append("h ");
        if (minutes > 0 || hours > 0) out.append(minutes).append("m ");
        if (rest > 0 || out.isEmpty()) out.append(rest).append("s ");
        return out.toString().trim();
    }

    /** Pure: The time the own cooldown lasts, in milliseconds; 0 if it is off */
    static long customMillis(boolean on, boolean perk, int normalSeconds, int perkSeconds) {
        if (!on) return 0L;
        return (perk ? perkSeconds : normalSeconds) * 1000L;
    }

    /**
     * Pure: Must a warning be given now? Only if the end is known ({@code endAt} greater than 0) and no warning has been given yet: shortly before the end ({@code warnBeforeSeconds}) with
     * {@link Alert#SOON}, if the end is already there, with {@link Alert#EXPIRED}.
     */
    static Alert alertFor(long now, long endAt, boolean alerted, int warnBeforeSeconds) {
        if (alerted || endAt <= 0) return Alert.NONE;
        if (now >= endAt) return Alert.EXPIRED;
        return endAt - now <= warnBeforeSeconds * 1000L ? Alert.SOON : Alert.NONE;
    }

    /**
     * Pure: The two lines of the box. The first says how long ago the last pest was (or that none has spawned since entering), the second the cooldown: this much longer,
     * "Ready!", "Max Pests!", "Unknown" - or that the widget is missing, if it cannot be read and no own cooldown applies either.
     */
    static List<String> displayLines(long now, long lastSpawnAt, long endAt, boolean ready, boolean maxPests, boolean widgetSeen, boolean customRunning) {
        String spawned = lastSpawnAt <= 0
                ? "§cNo pest spawned since joining."
                : "§eLast pest spawned: §b" + duration(Math.max(0, now - lastSpawnAt) / 1000) + " ago";
        String cooldown;
        if (!widgetSeen && !customRunning) {
            cooldown = "§cPests widget not detected! Enable via /widget!";
        } else {
            String value;
            if (maxPests) value = "§cMax Pests!";
            else if (ready) value = "§aReady!";
            else if (endAt <= 0) value = "§cUnknown";
            else if (endAt <= now) value = "§aReady!";
            else value = "§b" + duration((endAt - now + 999) / 1000);
            cooldown = "§ePest Cooldown: " + value;
        }
        return List.of(spawned, cooldown);
    }

    // ------------------------------------------------------------------ state (per Garden visit)

    /** A pest has spawned: the cooldown begins - with "Custom Pest Cooldown" its end is fixed right away, otherwise the widget provides it */
    static void applySpawn(long now, long customMillis) {
        lastSpawnAt = now;
        ready = false;
        maxPests = false;
        alerted = false;
        endAt = customMillis > 0 ? now + customMillis : 0L;
    }

    /**
     * A reading of the widget: With a time the widget counts - but with "Custom Pest Cooldown" and a known spawn, its own time (spawn plus cooldown). "READY" and
     * "MAX PESTS" drop the end. If a new cooldown begins after a warning has already been given (more than the lead time plus two seconds until the end), the warning applies again.
     */
    static void applyReading(PestCooldownTab.Reading reading, long now, long customMillis, int warnBeforeSeconds) {
        widgetSeen = true;
        widgetSeenAt = now;
        switch (reading.kind()) {
            case MAX_PESTS -> {
                maxPests = true;
                ready = false;
                endAt = 0L;
            }
            case READY -> {
                ready = true;
                maxPests = false;
                endAt = 0L;
            }
            case SECONDS -> {
                ready = false;
                maxPests = false;
                endAt = customMillis > 0 && lastSpawnAt > 0 ? lastSpawnAt + customMillis : now + reading.seconds() * 1000L;
                if (alerted && endAt - now > (warnBeforeSeconds + 2) * 1000L) alerted = false;
            }
        }
    }

    /** On entering the Garden: What was there from the last visit no longer applies. That the widget has been read remains - it can also be the reason the Garden is recognised. */
    private static void resetVisit() {
        lastSpawnAt = 0L;
        endAt = 0L;
        ready = false;
        maxPests = false;
        alerted = false;
        perkTicks = 0;
    }

    /** Forget everything - on leaving and in tests */
    static void reset() {
        resetVisit();
        widgetSeen = false;
        widgetSeenAt = 0L;
        wasInGarden = false;
    }

    static long lastSpawnAt() {
        return lastSpawnAt;
    }

    static long endAt() {
        return endAt;
    }

    static boolean ready() {
        return ready;
    }

    static boolean maxPests() {
        return maxPests;
    }

    static boolean alerted() {
        return alerted;
    }

    /** Only for tests: pretend that a warning has been given (otherwise the tick does that) */
    static void markAlerted() {
        alerted = true;
    }

    // ------------------------------------------------------------------ called by the game

    /** A chat line (without colour codes): if it reports a pest, the cooldown begins */
    public static void onChatMessage(String clean) {
        if (!FeatureGate.pestTimer() || spawnCount(clean) == 0) return;
        applySpawn(System.currentTimeMillis(), customMillisNow());
    }

    /** Called by the widget's reader */
    public static void onReading(PestCooldownTab.Reading reading, long now) {
        if (!FeatureGate.pestTimer()) return;
        applyReading(reading, now, customMillisNow(), cfg().warnBefore);
    }

    private static long customMillisNow() {
        ModConfig.GardenPestTimerCategory c = cfg();
        return customMillis(c.customCooldown, c.customCooldown && SkyBlockYear.hasPerk(PERK), c.customCooldownTime, c.customCooldownTimeFinnegan);
    }

    /** Is the player in the Garden? The map from the tab list, or the widget has just been read */
    public static boolean inGarden() {
        if (widgetSeen && System.currentTimeMillis() - widgetSeenAt < WIDGET_FRESH_MILLIS) return true;
        String area = GameState.Server.map;
        if (area == null) return false;
        String lower = area.toLowerCase(Locale.ROOT);
        return lower.equals("garden") || lower.equals("the garden");
    }

    /** The lines of the box, now */
    public static List<String> lines(long now) {
        boolean custom = cfg().customCooldown && lastSpawnAt > 0;
        return displayLines(now, lastSpawnAt, endAt, ready, maxPests, widgetSeen, custom);
    }

    /** The example in the HUD editor */
    public static List<String> sample() {
        return List.of("§eLast pest spawned: §b8s ago", "§ePest Cooldown: §b1m 8s");
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.pestTimer() || client.player == null || !GameState.Server.isSkyblock()) {
            if (wasInGarden) reset();
            return;
        }
        boolean garden = inGarden();
        // On entering the Garden everything starts over: What was there from the last visit no longer applies
        if (garden && !wasInGarden) {
            resetVisit();
            wasInGarden = true;
        } else if (!garden) {
            // Outside, the widget no longer applies either: Whoever comes back and has turned it off should see the hint
            wasInGarden = false;
            widgetSeen = false;
            return;
        }
        // The perk is in the election API: it is needed with "Custom Pest Cooldown" and refetches itself when it is old
        if (cfg().customCooldown && ++perkTicks >= TICKS_BETWEEN_PERK_LOADS) {
            perkTicks = 0;
            SkyBlockYear.ready();
        }
        if (!cfg().alert) return;
        long now = System.currentTimeMillis();
        Alert alert = alertFor(now, endAt, alerted, cfg().warnBefore);
        if (alert == Alert.NONE) return;
        alerted = true;
        warn(client, alert, endAt - now);
    }

    // ------------------------------------------------------------------ warning

    /** The text of the warning: this many seconds left, or the end */
    static String alertText(Alert alert, long remainingMillis) {
        if (alert == Alert.EXPIRED) return "Pest spawn cooldown is over - pests can spawn again";
        return "Pest spawn cooldown ends in " + duration((remainingMillis + 999) / 1000);
    }

    private static void warn(Minecraft client, Alert alert, long remainingMillis) {
        client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal(alertText(alert, remainingMillis)).withStyle(ChatFormatting.GOLD)));
        sound(client);
    }

    /** The sound: the chosen file, otherwise the built-in pling - a silent warning is worse than one with the wrong sound */
    private static void sound(Minecraft client) {
        ModConfig.GardenPestTimerCategory c = cfg();
        if (!c.sound) return;
        String file = c.soundFile;
        if (file != null && !file.isBlank() && GardenReminder.soundExists(file.trim())) {
            CustomSoundPlayer.play(file.trim(), AlertVolume.factor(), PestTimer.class);
            return;
        }
        com.shokiteufel.shokimod.util.ModSound.play(client.player, SoundEvents.NOTE_BLOCK_PLING.value(), AlertVolume.factor(), 0.8f);
    }

    /** Button in the settings: the line "ends in ..." and the sound */
    public static void test() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        warn(client, Alert.SOON, cfg().warnBefore * 1000L);
    }
}
