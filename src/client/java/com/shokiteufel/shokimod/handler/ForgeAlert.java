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
 * Meldet, wenn ein Forge-Platz gleich fertig ist und wenn er fertig ist - auf jeder Map, denn die Zeiten liegen gemerkt in
 * {@link ForgeTracker} (gelesen werden sie nur in den Dwarven Mines, aus der Tab-Liste).
 *
 * Alle zehn Ticks (eine halbe Sekunde) nachzusehen reicht: Die kleinste Vorwarnung ist zehn Sekunden. Was zu melden ist, entscheidet
 * {@link ForgeTracker#faellige}; hier steht nur, wie es auf den Bildschirm kommt. Mehrere Plaetze zugleich (sieben Stueck, die zusammen
 * eingelegt wurden, werden zusammen fertig) geben ein Banner und einen Ton, nicht sieben.
 *
 * <p>Werden die Plaetze nacheinander fertig (zwei Sekunden Abstand reichen), waeren es sieben Banner hintereinander. Darum liegt zwischen zwei Meldungen ein Abstand (Vorgabe 20
 * Sekunden, einstellbar): Was in der Wartezeit faellig wird, bleibt liegen - {@link ForgeTracker#faellige} wird in der Zeit gar nicht gefragt, damit nichts als gemeldet gilt, was nicht
 * gezeigt wurde - und kommt danach gemeinsam in einer Meldung ("3 slots are ready!").
 */
public final class ForgeAlert {

    private static final int CHECK_TICKS = 10;
    /** Das Orange der Forge-Ueberschrift im Kasten */
    private static final int COLOUR = 0xFFAA00;

    private static int ticks = 0;
    /** Wann zuletzt eine Meldung kam (Millisekunden seit 1970); 0: noch keine */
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

    /** Der Abstand zwischen zwei Meldungen in Millisekunden: 0 bis 120 Sekunden; 0 heisst: keiner */
    static long gapMillis(ForgeCategory c) {
        return Math.max(0, Math.min(ForgeCategory.MAX_GAP_SECONDS, c.alertGapSeconds)) * 1000L;
    }

    /**
     * Rein: Ist seit der letzten Meldung genug Zeit vergangen? Ohne Abstand, ohne frueheres Melden und bei einer Uhr, die zurueckgestellt wurde (sonst wartete man auf eine Zeit, die nie
     * kommt), immer.
     */
    static boolean gapOver(long now, long lastAt, long gap) {
        return gap <= 0L || lastAt <= 0L || now < lastAt || now - lastAt >= gap;
    }

    /**
     * Was jetzt gemeldet werden darf: nichts, solange der Abstand seit der letzten Meldung nicht vorbei ist - dann wird {@link ForgeTracker#faellige} nicht gefragt, und was inzwischen
     * faellig wird, bleibt liegen und kommt gemeinsam, sobald der Abstand vorbei ist. Gibt es etwas, beginnt damit der Abstand neu.
     */
    static List<Meldung> dueNow(long now) {
        if (!gapOver(now, lastAlertAt, gapMillis(cfg()))) return List.of();
        List<Meldung> due = ForgeTracker.faellige(now);
        if (!due.isEmpty()) lastAlertAt = now;
        return due;
    }

    /** Nur fuer Tests: so tun, als sei noch nie gemeldet worden */
    static void resetGapForTests() {
        lastAlertAt = 0L;
    }

    /** Die Ueberschrift des Banners fuer die Meldungen eines Durchgangs; leer, wenn es nichts zu melden gibt */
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
     * Die Restzeit fuer das Banner: unter einer Minute in Sekunden ("30s"), sonst in Minuten ("2m"), und mit den Sekunden dahinter, wenn
     * mehr als ein paar uebrig sind ("1m 30s"). Die Vorwarnung kommt seit 2.4.8 auch 10 bis 59 Sekunden vor dem Ende.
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
     * Zeigt die Meldung. Ins Log kommt sie zuerst: Die Merker "gewarnt" und "gemeldet" sind zu diesem Zeitpunkt schon gesetzt ({@link ForgeTracker#faellige}), eine Meldung, die jetzt
     * scheitert, kommt nicht wieder - dann soll wenigstens im Log stehen, dass sie faellig war. Banner und Ton sind getrennt abgesichert: Scheitert das eine (ein kaputtes Design, eine
     * Ton-Datei, die sich nicht abspielen laesst), soll das andere trotzdem kommen.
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
     * Der Ton: die gewaehlte Datei, sonst das Pling. Fehlt die Datei (umbenannt, geloescht), faellt es aufs Pling zurueck - eine
     * Warnung, die stumm bleibt, ist schlimmer als eine mit dem falschen Ton.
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

    /** Der Testknopf: die Warnung einmal, so wie sie kurz vor dem Ende kaeme - auch bei ausgeschalteter Warnung */
    public static void test() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        announce(client, List.of(new Meldung(1, "Refined Diamond", Meldeart.GLEICH, 60_000L)));
    }
}
