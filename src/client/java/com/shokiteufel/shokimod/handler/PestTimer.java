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
 * Pest timer (Garden > Pest Timer, seit 2.9.8): wie lange das letzte Pest her ist, wie lange der Spawn-Cooldown noch dauert, eine Warnung kurz vor dem Ende - und auf Wunsch ein
 * eigener Cooldown, der ab dem Spawn zaehlt.
 *
 * <p>Wunsch des Users (3.12.): "fuer den Garden nochmal von SkyHanni den Pest Cooldown Timer mit Alert uebernehmen und die Funktion 'Custom Pest Cooldown' - 70 Sekunden bei
 * Finnegan mit dem Pest-CD-Perk, 130 ohne den Perk - als Beschreibung". Nachgesehen bei SkyHanni ({@code PestSpawnTimer}, {@code PestTimerConfig}; am Klon gelesen): Der Kasten zeigt
 * "Last pest spawned: 8s ago" und "Pest Cooldown: 1m 8s"; die Warnung kommt eine einstellbare Zeit vor dem Ende ("Warn Before Cooldown End", 5 s) oder, wenn sie ausfiel, beim Ende;
 * "Custom Pest Cooldown" ersetzt die Zeit aus der Tab-Liste durch Spawn plus eine feste Zeit (mit dem Perk "Pest Eradicator" von Finnegan eine kuerzere). Uebernommen sind das Verhalten
 * und die Muster der Zeilen, nicht der Code.
 *
 * <p><b>Woher die Zahlen kommen:</b> der Spawn aus der Chatzeile ("GROSS! A Pest has appeared in Plot - 4!", "YUCK! 4 Pest have spawned in The Barn!" - die Zeile "While you were
 * offline" zaehlt nicht), der Cooldown aus dem Widget "Pests" der Tab-Liste ({@link PestCooldownTab}), der Perk aus der Wahl-API ({@link SkyBlockYear#hasPerk}: der Perk des
 * Buergermeisters oder des Ministers). Ohne das Widget (mit /widget einzuschalten) gibt es keinen Cooldown zu lesen; mit "Custom Pest Cooldown" geht es auch ohne, sobald ein Pest
 * entstanden ist.
 *
 * <p><b>Anders als SkyHanni:</b> Die Warnung ist eine Chatzeile und ein Ton (wie die Erinnerung an volle Pest-Fallen), kein Titel auf dem Bildschirm; es gibt keine Wiederholung der
 * Warnung und keine Durchschnittszeile. Der Standard der eigenen Zeit ist 130 und 70 Sekunden (SkyHanni 135 und 75), beide einstellbar.
 *
 * <p>Eigene Funktion, keine der 26.3-Umstellung ({@link FeatureGate#pestTimer()}), von Haus aus aus. Gerechnet wird nur im Garden.
 */
public final class PestTimer {

    /** Die Zeile bei einem Pest: "GROSS! A (Zeichen) Pest has appeared in Plot - S 4!" oder "... in The Barn!" - das Zeichen ist ein Symbol, das beim Entfernen der Farben bleibt */
    private static final Pattern ONE = Pattern.compile("^\\w+! A\\s+(?:[^\\s\\w]\\s+)?Pest has appeared in (?:Plot - .+|The Barn)!");
    /** Die Zeile bei mehreren: "YUCK! 4 (Zeichen) Pest have spawned in Plot - 14!" */
    private static final Pattern MANY = Pattern.compile("^\\w+! (\\d+)\\s+(?:[^\\s\\w]\\s+)?Pests? have spawned in (?:Plot - .+|The Barn)!");

    /** Der Perk von Finnegan, der den Spawn-Cooldown kuerzt */
    static final String PERK = "Pest Eradicator";
    /** So alt darf die letzte Ablesung des Widgets sein, damit der Spieler noch im Garden gilt */
    private static final long WIDGET_FRESH_MILLIS = 15_000L;
    private static final int TICKS_BETWEEN_PERK_LOADS = 200;

    /** Was die Warnung sagt: nichts, kurz vor dem Ende, oder das Ende war schon (die Warnung davor fiel aus) */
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

    // ------------------------------------------------------------------ rein

    /** Rein: Wie viele Pests entstanden laut dieser Chatzeile (ohne Farbcodes)? 0, wenn sie keinen Spawn meldet - auch die Zeile "While you were offline" und alles, was ein Spieler schickt */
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

    /** Rein: Eine Dauer wie im Spiel: "1h 2m", "1m 8s", "1m", "58s", "0s" (nie negativ) */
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

    /** Rein: Die Zeit, die der eigene Cooldown dauert, in Millisekunden; 0, wenn er aus ist */
    static long customMillis(boolean on, boolean perk, int normalSeconds, int perkSeconds) {
        if (!on) return 0L;
        return (perk ? perkSeconds : normalSeconds) * 1000L;
    }

    /**
     * Rein: Muss jetzt gewarnt werden? Nur, wenn das Ende bekannt ist ({@code endAt} groesser 0) und noch nicht gewarnt wurde: kurz vor dem Ende ({@code warnBeforeSeconds}) mit
     * {@link Alert#SOON}, ist das Ende schon da, mit {@link Alert#EXPIRED}.
     */
    static Alert alertFor(long now, long endAt, boolean alerted, int warnBeforeSeconds) {
        if (alerted || endAt <= 0) return Alert.NONE;
        if (now >= endAt) return Alert.EXPIRED;
        return endAt - now <= warnBeforeSeconds * 1000L ? Alert.SOON : Alert.NONE;
    }

    /**
     * Rein: Die zwei Zeilen des Kastens. Die erste sagt, wie lange das letzte Pest her ist (oder dass seit dem Betreten keines entstand), die zweite den Cooldown: noch so lange,
     * "Ready!", "Max Pests!", "Unknown" - oder dass das Widget fehlt, wenn es nicht zu lesen ist und auch kein eigener Cooldown gilt.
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

    // ------------------------------------------------------------------ Zustand (je Garten-Besuch)

    /** Ein Pest ist entstanden: der Cooldown beginnt - mit "Custom Pest Cooldown" steht sein Ende gleich fest, sonst bringt es das Widget */
    static void applySpawn(long now, long customMillis) {
        lastSpawnAt = now;
        ready = false;
        maxPests = false;
        alerted = false;
        endAt = customMillis > 0 ? now + customMillis : 0L;
    }

    /**
     * Eine Ablesung des Widgets: Bei einer Zeit zaehlt das Widget - mit "Custom Pest Cooldown" und einem bekannten Spawn aber dessen eigene Zeit (Spawn plus Cooldown). "READY" und
     * "MAX PESTS" lassen das Ende weg. Beginnt ein neuer Cooldown, nachdem schon gewarnt wurde (mehr als die Vorwarnzeit plus zwei Sekunden bis zum Ende), gilt die Warnung wieder.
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

    /** Beim Betreten des Gartens: Was vom letzten Besuch stand, gilt nicht mehr. Dass das Widget gelesen wurde, bleibt - es kann auch der Grund sein, dass der Garten erkannt ist. */
    private static void resetVisit() {
        lastSpawnAt = 0L;
        endAt = 0L;
        ready = false;
        maxPests = false;
        alerted = false;
        perkTicks = 0;
    }

    /** Alles vergessen - beim Verlassen und in Pruefungen */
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

    /** Nur fuer Pruefungen: so tun, als sei gewarnt worden (das tut sonst der Tick) */
    static void markAlerted() {
        alerted = true;
    }

    // ------------------------------------------------------------------ vom Spiel gerufen

    /** Eine Chatzeile (ohne Farbcodes): meldet sie ein Pest, beginnt der Cooldown */
    public static void onChatMessage(String clean) {
        if (!FeatureGate.pestTimer() || spawnCount(clean) == 0) return;
        applySpawn(System.currentTimeMillis(), customMillisNow());
    }

    /** Vom Leser des Widgets gerufen */
    public static void onReading(PestCooldownTab.Reading reading, long now) {
        if (!FeatureGate.pestTimer()) return;
        applyReading(reading, now, customMillisNow(), cfg().warnBefore);
    }

    private static long customMillisNow() {
        ModConfig.GardenPestTimerCategory c = cfg();
        return customMillis(c.customCooldown, c.customCooldown && SkyBlockYear.hasPerk(PERK), c.customCooldownTime, c.customCooldownTimeFinnegan);
    }

    /** Steht der Spieler im Garden? Die Karte aus der Tab-Liste, oder das Widget wurde eben gelesen */
    public static boolean inGarden() {
        if (widgetSeen && System.currentTimeMillis() - widgetSeenAt < WIDGET_FRESH_MILLIS) return true;
        String area = GameState.Server.map;
        if (area == null) return false;
        String lower = area.toLowerCase(Locale.ROOT);
        return lower.equals("garden") || lower.equals("the garden");
    }

    /** Die Zeilen des Kastens, jetzt */
    public static List<String> lines(long now) {
        boolean custom = cfg().customCooldown && lastSpawnAt > 0;
        return displayLines(now, lastSpawnAt, endAt, ready, maxPests, widgetSeen, custom);
    }

    /** Das Beispiel im HUD-Editor */
    public static List<String> sample() {
        return List.of("§eLast pest spawned: §b8s ago", "§ePest Cooldown: §b1m 8s");
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.pestTimer() || client.player == null || !GameState.Server.isSkyblock()) {
            if (wasInGarden) reset();
            return;
        }
        boolean garden = inGarden();
        // Beim Betreten des Gartens beginnt alles von vorn: Was vom letzten Besuch stand, gilt nicht mehr
        if (garden && !wasInGarden) {
            resetVisit();
            wasInGarden = true;
        } else if (!garden) {
            // Draussen gilt auch das Widget nicht mehr: Wer zurueckkommt und es ausgeschaltet hat, soll den Hinweis sehen
            wasInGarden = false;
            widgetSeen = false;
            return;
        }
        // Der Perk steht in der Wahl-API: sie wird mit "Custom Pest Cooldown" gebraucht und holt sich selbst nach, wenn sie alt ist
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

    // ------------------------------------------------------------------ Warnung

    /** Der Text der Warnung: noch so viele Sekunden, oder das Ende */
    static String alertText(Alert alert, long remainingMillis) {
        if (alert == Alert.EXPIRED) return "Pest spawn cooldown is over - pests can spawn again";
        return "Pest spawn cooldown ends in " + duration((remainingMillis + 999) / 1000);
    }

    private static void warn(Minecraft client, Alert alert, long remainingMillis) {
        client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal(alertText(alert, remainingMillis)).withStyle(ChatFormatting.GOLD)));
        sound(client);
    }

    /** Der Ton: die gewaehlte Datei, sonst das eingebaute Pling - eine stumme Warnung ist schlimmer als eine mit dem falschen Ton */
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

    /** Knopf in den Einstellungen: die Zeile "endet in ..." und der Ton */
    public static void test() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        warn(client, Alert.SOON, cfg().warnBefore * 1000L);
    }
}
