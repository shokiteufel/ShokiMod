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

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Erinnert daran, dass Ubik's Cube im Rift wieder spielbar ist.
 *
 * <p><b>Herkunft.</b> Die Idee und die Regeln stammen aus SkyHanni ("Ubik's Cube Reminder", hannibal002/SkyHanni, LGPL-2.1, Datei
 * {@code UbikReminder.kt}), abgeglichen am 09.12.2026: Der Würfel hat zwei Stunden Wartezeit. Sie beginnt, sobald das Fenster
 * "Split or Steal" aufgeht; wer zu früh wiederkommt, bekommt die Zeile "SPLIT! You need to wait 1h 23m before you can play again."
 * und damit die genaue Restzeit. Ist die Zeit um, kommt eine Meldung - einmal, danach bleibt es still, bis das Fenster wieder aufgeht.
 *
 * <p>Die Umsetzung ist eigene Arbeit: Java statt Kotlin, die Zeit als Zeitstempel in der Mod-Einstellung, Ton mit der
 * Alarmlautstärke und ein Testknopf. Nicht übernommen ist die Anzeige mit dem Würfel-Symbol ("Ubik's Cube GUI"). SkyHanni merkt die
 * Zeit je Profil; die Mod kennt das Profil nicht, deshalb gilt hier ein einziger Stand (die Zeile mit der Restzeit richtet ihn wieder).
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

    /** Ein Fenster ist aufgegangen: Ist es das Spiel, beginnt die Wartezeit von zwei Stunden */
    private static void onScreen(Screen screen) {
        if (!FeatureGate.ubikReminder()) return;
        if (screen == lastScreen || !(screen instanceof AbstractContainerScreen<?>)) return;
        if (!isGameTitle(screen.getTitle().getString())) return;
        lastScreen = screen;
        remember(System.currentTimeMillis() + COOLDOWN_MILLIS);
    }

    /** Eine Chatzeile, ohne Farbcodes. Nur die Zeile mit der Restzeit interessiert */
    public static void onChatMessage(String message) {
        if (!FeatureGate.ubikReminder()) return;
        long wait = waitOf(message);
        if (wait > 0L) remember(System.currentTimeMillis() + wait);
    }

    private static void remember(long readyAt) {
        cfg().ubikReadyAt = readyAt;
        ModConfig.INSTANCE.saveNow();
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.ubikReminder()) return;
        if (++ticks < CHECK_TICKS) return;
        ticks = 0;
        if (client.player == null || !GameState.Server.isSkyblock()) return;
        if (!due(cfg().ubikReadyAt, System.currentTimeMillis())) return;
        // Einmal melden: Bis das Fenster wieder aufgeht, steht nichts mehr an
        cfg().ubikReadyAt = 0L;
        ModConfig.INSTANCE.saveNow();
        remind(client);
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
        lastScreen = null;
        ModConfig.INSTANCE.saveNow();
    }
}
