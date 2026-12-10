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
 * Erinnert daran, dass Ubik's Cube im Rift wieder spielbar ist, und weiß, wie lange es noch dauert (für den Kasten {@code UbikHud} und {@code /shoki ubik}).
 *
 * <p><b>Herkunft.</b> Die Idee und die Regeln stammen aus SkyHanni ("Ubik's Cube Reminder", hannibal002/SkyHanni, LGPL-2.1, Datei
 * {@code UbikReminder.kt}), abgeglichen am 09.12.2026: Der Würfel hat zwei Stunden Wartezeit. Sie beginnt, sobald das Fenster
 * "Split or Steal" aufgeht; wer zu früh wiederkommt, bekommt die Zeile "SPLIT! You need to wait 1h 23m before you can play again."
 * und damit die genaue Restzeit. Ist die Zeit um, kommt eine Meldung - einmal, danach bleibt es still, bis das Fenster wieder aufgeht.
 *
 * <p>Die Umsetzung ist eigene Arbeit: Java statt Kotlin, die Zeit als Zeitstempel in der Mod-Einstellung, Ton mit der
 * Alarmlautstärke und ein Testknopf. Die Anzeige ("Ubik's Cube GUI", "Only Show When Ready") ist ein Kasten des HUD-Editors, ohne das Würfel-Symbol.
 * SkyHanni merkt die Zeit je Profil; die Mod kennt das Profil nicht, deshalb gilt hier ein einziger Stand (die Zeile mit der Restzeit richtet ihn wieder).
 *
 * <p>Der Zeitpunkt {@code ubikReadyAt} bleibt nach der Meldung stehen (bis das Fenster wieder aufgeht): Der Kasten zeigt dann READY, und
 * {@code /shoki ubik} kann sagen, was die Mod weiß. Dass der Zeitpunkt schon abgehandelt ist, steht in {@code ubikAnnounced}.
 */
public final class UbikReminder {

    /** Zwei Stunden Wartezeit ab dem Öffnen des Fensters */
    static final long COOLDOWN_MILLIS = 2L * 60 * 60 * 1000;
    /** Der Titel des Fensters, in dem gespielt wird */
    static final String WINDOW_TITLE = "Split or Steal";
    /** Einmal je Sekunde nachsehen reicht: Die Meldung kommt auf die Minute genau gut genug */
    private static final int CHECK_TICKS = 20;

    private static final Pattern WAIT_LINE = Pattern.compile("^SPLIT! You need to wait (.+) before you can play again\\.$");

    private static int ticks = 0;
    /** Das Fenster, das die Wartezeit schon gestartet hat: Ein Neuaufbau desselben Fensters (Größe geändert) startet sie nicht noch einmal */
    private static Screen lastScreen = null;
    /** Wann in dieser Sitzung das Fenster aufging und wann die Zeile mit der Restzeit kam (0: noch nicht) - für {@code /shoki ubik}: "wurde es erkannt?" */
    private static long windowSeenAt = 0L;
    private static long lineSeenAt = 0L;

    /** Was die Mod über den Würfel weiß */
    public enum Phase {
        /** Nichts gemerkt: Das Fenster ging noch nie auf, und die Zeile mit der Restzeit kam nicht */
        UNKNOWN,
        /** Die Wartezeit läuft */
        WAITING,
        /** Die Wartezeit ist um; der Würfel ist spielbar, bis das Fenster wieder aufgeht */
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

    /** Rein: Ist das der Titel des Fensters, in dem gespielt wird? Ohne Farbcodes, ohne Beachtung der Groß- und Kleinschreibung */
    static boolean isGameTitle(String title) {
        return title != null && WINDOW_TITLE.equalsIgnoreCase(TextCodes.strip(title).trim());
    }

    /** Rein: Die Restzeit aus der Zeile "SPLIT! You need to wait 1h 23m before you can play again." in Millisekunden; -1, wenn die Zeile keine ist */
    static long waitOf(String message) {
        if (message == null) return -1L;
        Matcher m = WAIT_LINE.matcher(message.trim());
        if (!m.matches()) return -1L;
        long millis = ChocolateFactoryStats.parseDuration(m.group(1));
        return millis > 0L ? millis : -1L;
    }

    /** Rein: Ist die gemerkte Zeit um? 0 heißt: nichts gemerkt oder schon gemeldet */
    static boolean due(long readyAt, long now) {
        return readyAt > 0L && now >= readyAt;
    }

    /** Rein: Steht ein Zeitpunkt an, der noch nicht abgehandelt ist? Die Zeit ist um und es wurde noch nicht gemeldet (oder still abgehakt) */
    static boolean pending(boolean announced, long readyAt, long now) {
        return !announced && due(readyAt, now);
    }

    /** Rein: Was weiß die Mod? 0 oder weniger: nichts gemerkt; sonst läuft die Zeit noch oder ist um */
    public static Phase phaseOf(long readyAt, long now) {
        if (readyAt <= 0L) return Phase.UNKNOWN;
        return now >= readyAt ? Phase.READY : Phase.WAITING;
    }

    /** Die Phase jetzt, aus dem gemerkten Zeitpunkt */
    public static Phase phase(long now) {
        return phaseOf(cfg().ubikReadyAt, now);
    }

    /** Wann der Würfel wieder spielbar ist (Millisekunden seit 1970); 0: nichts gemerkt */
    public static long readyAt() {
        return cfg().ubikReadyAt;
    }

    /**
     * Rein: Eine Dauer als "1h 23m 45s". Die Sekunden werden aufgerundet, damit eine laufende Wartezeit nie "0s" zeigt, ehe sie wirklich um ist;
     * Einheiten ohne Wert vorne entfallen ("12m 5s", "40s"), zwischen den Stufen bleiben sie ("1h 0m 5s").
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

    /** Ein Fenster ist aufgegangen: Ist es das Spiel, beginnt die Wartezeit von zwei Stunden */
    private static void onScreen(Screen screen) {
        if (!FeatureGate.ubikTracking()) return;
        if (screen == lastScreen || !(screen instanceof AbstractContainerScreen<?>)) return;
        if (!isGameTitle(screen.getTitle().getString())) return;
        lastScreen = screen;
        long now = System.currentTimeMillis();
        windowSeenAt = now;
        remember(now + COOLDOWN_MILLIS);
    }

    /** Eine Chatzeile, ohne Farbcodes. Nur die Zeile mit der Restzeit interessiert */
    public static void onChatMessage(String message) {
        if (!FeatureGate.ubikTracking()) return;
        long wait = waitOf(message);
        if (wait <= 0L) return;
        long now = System.currentTimeMillis();
        lineSeenAt = now;
        remember(now + wait);
    }

    /** Ein neuer Zeitpunkt: Er ist noch nicht abgehandelt (nicht gemeldet) */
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
        // Einmal abhandeln: Bis das Fenster wieder aufgeht, steht nichts mehr an. Der Zeitpunkt bleibt stehen, der Kasten zeigt READY.
        // Ohne die Meldung (nur der Kasten ist an) geht der Zeitpunkt still vorbei, damit sie nicht später aus heiterem Himmel kommt
        c.ubikAnnounced = true;
        ModConfig.INSTANCE.saveNow();
        if (c.ubikAlert) remind(client);
    }

    /**
     * Rein: Der Zustand in Zeilen, für {@code /shoki ubik}: ob mitgelesen wird, wie lange es noch dauert und ob Fenster oder Zeile in dieser Sitzung erkannt wurden.
     * Gedacht für den Fall "es kommt nichts": Wer die Zeilen schickt, zeigt, was die Mod in dem Augenblick weiß.
     *
     * @param windowSeen wann das Fenster in dieser Sitzung aufging (0: nicht)
     * @param lineSeen   wann die Zeile mit der Restzeit in dieser Sitzung kam (0: nicht)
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

    /** Der Zustand jetzt, für {@code /shoki ubik} */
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

    /** Knopf in den Einstellungen: die Meldung einmal */
    public static void test() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        remind(client);
    }

    /** Knopf in den Einstellungen: die gemerkte Wartezeit vergessen - zum Beispiel nach dem Wechsel auf ein anderes Profil */
    public static void clear() {
        cfg().ubikReadyAt = 0L;
        cfg().ubikAnnounced = false;
        lastScreen = null;
        windowSeenAt = 0L;
        lineSeenAt = 0L;
        ModConfig.INSTANCE.saveNow();
    }
}
