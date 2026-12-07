package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.CustomSoundPlayer;
import com.shokiteufel.shokimod.util.ScoreboardUtils;
import net.minecraft.client.Minecraft;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/**
 * Der gemerkte Stand des laufenden Contests.
 *
 * Die Tab-Liste führt den Contest nur dort, wo er stattfindet - anderswo fällt sie
 * weg und mit ihr die Zahlen. Gemerkt wird deshalb der zuletzt gesehene Stand, und
 * zwar in der Config: so überlebt er auch einen Neustart mitten im Contest.
 *
 * Zurückgesetzt wird beim Tageswechsel, denn dann fängt der Contest von vorn an.
 */
public final class ContestState {

    /** So lange vor Schluss wird gewarnt */
    private static final long WARN_SECONDS = 60;
    /** Die halbe Minute Pause zwischen zwei Contests */
    private static final long PAUSE_SECONDS = 30;
    /** Ein SkyBlock-Tag in echten Millisekunden */
    private static final long DAY_MILLIS = 20 * 60 * 1000L;
    /**
     * Ab dieser Abweichung wird der Endzeitpunkt nachgezogen.
     *
     * Die SkyBlock-Uhr springt in Stufen von 8,3 Sekunden, die eigene Rechnung weicht
     * dadurch um bis zu einer Sekunde ab. Wer bei jeder Abweichung nachzieht, lässt die
     * Anzeige auf die grobe Quelle einrasten - sichtbar als Sprung um ein, zwei Sekunden.
     * Nachgezogen wird deshalb nur, wenn die Abweichung größer ist als das Rauschen.
     */
    private static final long RESYNC_TOLERANCE_MILLIS = 2500L;

    /**
     * Der zuletzt gesehene Quellwert.
     *
     * Zwischen ihren Sprüngen steht die Quelle still: sagt sie "noch 20 Sekunden",
     * sagt sie das acht Sekunden lang. Wer daraus laufend einen Endzeitpunkt rechnet,
     * bekommt einen, der mitwandert. Verglichen wird deshalb nur im Moment des
     * Sprungs - dann, und nur dann, trägt die Quelle eine neue Information.
     */
    private static long lastSourceSeconds = Long.MIN_VALUE;

    private ContestState() {
    }

    private static ModConfig.SafariCategory cfg() {
        return ModConfig.INSTANCE.safari;
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> tick());
    }

    // ---- gemerkter Stand ----

    /** Das erreichte Bracket. Leer, solange man in keinem ist */
    public static String bracket() {
        return cfg().contestBracket == null ? "" : cfg().contestBracket;
    }

    /** Die eigene Menge. Nie negativ und nie unbekannt - ohne Wissen steht hier 0 */
    public static int amount() {
        return Math.max(0, cfg().contestAmount);
    }

    public static String next() {
        return cfg().contestNext == null ? "" : cfg().contestNext;
    }

    /**
     * Restsekunden bis zum nächsten Wechsel.
     *
     * Gerechnet wird gegen einen festen Endzeitpunkt, nicht gegen einen nachgezogenen
     * Restwert. Dadurch fällt die Zahl gleichmäßig, unabhängig davon in welchen
     * Stufen die Quelle springt.
     */
    public static long secondsRemaining() {
        if (cfg().contestEndsAt <= 0) return -1;

        long now = System.currentTimeMillis();
        long left = (cfg().contestEndsAt - now) / 1000L;
        if (!cfg().contestRunning) return Math.max(0, left);
        if (left > 0) return left;

        // Der Contest ist gerade abgelaufen, jetzt kommt die halbe Minute Pause
        return Math.max(0, (cfg().contestEndsAt + PAUSE_SECONDS * 1000L - now) / 1000L);
    }

    /** Läuft gerade einer, oder ist die Pause dazwischen? */
    public static boolean running() {
        return cfg().contestEndsAt > 0 && cfg().contestRunning
                && cfg().contestEndsAt > System.currentTimeMillis();
    }

    /** Restzeit als "m:ss" */
    public static String remaining() {
        long seconds = Math.max(0, secondsRemaining());
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    /** Was die Quellen gerade sagen, ohne Glättung. -1 wenn keine etwas hergibt */
    private static long sourceSeconds() {
        long stated = ContestTimer.statedSeconds();
        if (stated >= 0) return stated;

        long toDayEnd = SkyblockClock.secondsToDayEnd();
        // Der Contest endet eine halbe Minute vor dem Tageswechsel
        return toDayEnd < 0 ? -1 : Math.max(0, toDayEnd - PAUSE_SECONDS);
    }

    /** Wie viel bis zum nächsten Bracket fehlt, aus der Schwelle abzüglich der Menge */
    public static int needed() {
        int threshold = nextThreshold();
        return threshold <= 0 ? 0 : Math.max(0, threshold - amount());
    }

    /**
     * Die gelernte Schwelle des nächsten Brackets.
     *
     * Hypixel nennt sie nicht direkt, aber die Tab-Liste verrät sie: steht dort
     * "COMMON with 205" und "Uncommon requires +45", liegt Uncommon bei 250. Einmal
     * gesehen, gilt sie den ganzen Contest über - auch wenn die Tab-Liste weg ist.
     */
    public static int nextThreshold() {
        return Math.max(0, cfg().contestNextThreshold);
    }

    // ---- Fortschreibung ----

    private static void tick() {
        // Weder Kasten noch Warnton: dann braucht es auch keine Uhr und keine
        // Seitenleiste. Der gemerkte Stand bleibt liegen und altert von selbst aus
        if (!FeatureGate.contest()) return;

        SkyblockClock.tick();
        // Die Seitenleiste führt die Restzeit; die Tab-Liste tut das nicht
        TabContest.processSidebar(ScoreboardUtils.getSidebarLines(Minecraft.getInstance()));
        observe();

        // Der Tageswechsel hängt am SkyBlock-Datum, nicht an der Uhr der Minecraft-Welt:
        // die beiden laufen nicht synchron
        String date = SkyblockClock.date();
        if (date.isEmpty()) return;

        // Stimmt das gemerkte Datum nicht mehr, ist ein Tag vergangen - egal ob wir
        // dabei zugesehen haben oder Minecraft zu war.
        //
        // Der Datumsvergleich allein reicht aber nicht: die Namen wiederholen sich alle
        // 372 SkyBlock-Tage, also alle 5,2 echten Tage. Wäre Minecraft so lange zu,
        // passte "Winter 7th" wieder und der alte Stand überlebte. Deshalb gilt ein
        // Stand, der älter als ein SkyBlock-Tag ist, ohnehin als abgelaufen.
        boolean stale = cfg().contestEndsAt > 0
                && System.currentTimeMillis() - cfg().contestEndsAt > DAY_MILLIS;

        if (stale || !date.equals(cfg().contestDate)) {
            startNewDay(date);
            return;
        }

        anchorTime();

        warnIfDue(date);
    }

    /** Neuer Tag heißt neuer Contest: die Zahlen von gestern gelten nicht mehr */
    private static void startNewDay(String date) {
        cfg().contestDate = date;
        cfg().contestAmount = 0;
        cfg().contestBracket = "";
        cfg().contestNext = "";
        cfg().contestNextThreshold = 0;
        cfg().contestWarnedDate = "";
        cfg().contestEndsAt = 0L;
        cfg().contestRunning = true;
        lastSourceSeconds = Long.MIN_VALUE;
        ModConfig.INSTANCE.saveNow();
    }

    /**
     * Zieht den Endzeitpunkt nach, wenn die Quelle deutlich etwas anderes sagt.
     *
     * Kleine Abweichungen bleiben unbeachtet - sie sind das Rauschen der grob
     * springenden Quelle und würden die Anzeige zappeln lassen.
     */
    private static void anchorTime() {
        long stated = ContestTimer.statedSeconds();
        boolean isRunning;
        long seconds;

        if (stated >= 0) {
            // Steht der Contest in der Seitenleiste, läuft er auch
            seconds = stated;
            isRunning = true;
        } else {
            long toDayEnd = SkyblockClock.secondsToDayEnd();
            if (toDayEnd < 0) return;

            // Der Contest endet eine halbe Minute vor dem Tageswechsel. Darunter
            // läuft die Pause, und dann zählt die Uhr bis zum Tagesende selbst
            isRunning = toDayEnd > PAUSE_SECONDS;
            seconds = isRunning ? toDayEnd - PAUSE_SECONDS : toDayEnd;
        }

        // Nur wenn die Quelle etwas Neues sagt, ist ihr Wert überhaupt aussagekräftig
        if (seconds == lastSourceSeconds && isRunning == cfg().contestRunning) return;
        lastSourceSeconds = seconds;

        long candidate = System.currentTimeMillis() + seconds * 1000L;
        boolean phaseChanged = isRunning != cfg().contestRunning;
        boolean drifted = Math.abs(candidate - cfg().contestEndsAt) > RESYNC_TOLERANCE_MILLIS;
        if (!phaseChanged && !drifted) return;

        cfg().contestEndsAt = candidate;
        cfg().contestRunning = isRunning;
    }

    /**
     * Der Ton eine Minute vor Schluss.
     *
     * Einmal je Contest: das Datum, an dem gewarnt wurde, wird vermerkt - sonst käme
     * der Ton in jedem Tick der letzten Minute.
     */
    private static void warnIfDue(String date) {
        if (!cfg().contestWarning) return;
        if (date.equals(cfg().contestWarnedDate)) return;
        if (!running()) return;

        long left = secondsRemaining();
        if (left <= 0 || left > WARN_SECONDS) return;

        cfg().contestWarnedDate = date;
        ModConfig.INSTANCE.saveNow();

        String file = cfg().contestWarningSound;
        if (file != null && !file.isBlank()) {
            CustomSoundPlayer.play(file, AlertVolume.factor(), ContestState.class);
        }
    }

    /**
     * Übernimmt, was die Tab-Liste gerade hergibt. Fehlendes bleibt stehen.
     *
     * Die Punkte stehen nur im Canyon in der Liste. Außerhalb greift diese Methode
     * nicht, der gemerkte Stand bleibt also unverändert stehen - er soll ja nur dort
     * steigen, wo man auch sammelt.
     */
    public static void observe() {
        if (!TabContest.isActive()) return;

        boolean changed = false;
        int seen = parse(TabContest.amount());
        if (seen >= 0 && seen != cfg().contestAmount) {
            cfg().contestAmount = seen;
            changed = true;
        }

        if (!TabContest.bracket().isEmpty() && !TabContest.bracket().equals(bracket())) {
            cfg().contestBracket = TabContest.bracket();
            changed = true;
        }

        if (!TabContest.next().isEmpty()) {
            int needed = parse(TabContest.needed());
            // Die Schwelle steht fest, der Abstand dorthin nicht - also die Schwelle merken
            int threshold = seen >= 0 && needed >= 0 ? seen + needed : -1;
            if (!TabContest.next().equals(next()) || (threshold >= 0 && threshold != nextThreshold())) {
                cfg().contestNext = TabContest.next();
                if (threshold >= 0) cfg().contestNextThreshold = threshold;
                changed = true;
            }
        }

        if (changed) ModConfig.INSTANCE.saveNow();
    }

    /** Hypixel schreibt Tausender mit Trennzeichen */
    private static int parse(String text) {
        if (text == null || text.isBlank()) return -1;
        try {
            return Integer.parseInt(text.replace(",", "").replace(".", "").trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
