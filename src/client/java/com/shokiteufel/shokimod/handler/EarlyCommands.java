package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayDeque;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Misc > Prevent early commands: Ein Befehl, der kurz nach dem Betreten eines Servers kommt, wird nicht verloren, sondern wartet und geht nach der Sperrzeit nochmal hinaus.
 *
 * Herkunft der Idee: SkyHanni (LGPL-2.1, {@code PreventEarlyCommands}; Wunsch des Users, 7.12.: "wenn man ein Command eingibt, nachdem man frisch auf einer Lobby ist, hat man eine CD darauf -
 * bei SH hatte man vorher eine Command Queue, die bitte noch uebernehmen"). Hypixel antwortet auf manche Befehle in den ersten Sekunden auf einem Server mit "You may only use this command
 * after 4s on the server!" und fuehrt sie nicht aus. Die Mod merkt sich den zuletzt getippten Befehl; kommt die Antwort, blendet sie sie aus, schreibt "Cannot execute /warp hub yet. Running
 * it in 3 seconds." und schickt den Befehl, wenn die Zeit seit dem Betreten um ist. Die Umsetzung ist eigene Arbeit: Java, Fabric-Ereignisse ({@code COMMAND}, {@code JOIN}, der Tick) statt
 * SkyHannis Ereignis- und Zeitgeber-Klassen.
 *
 * <p>Wo sie von SkyHanni abweicht, ist es Absicht: ein Befehl wird hoechstens zweimal nochmal geschickt (SkyHanni liesse eine Antwort, die immer wiederkommt, ohne Ende weiterschicken);
 * die Antwort gehoert nur zu einem Befehl, der hoechstens fuenf Sekunden davor ging; ein Wechsel der Welt verwirft die Wartenden (sie gehoeren zur alten Welt und haetten in der neuen gleich
 * wieder eine Sperrzeit); mehrere Wartende gehen mit Abstand hinaus. Eine Antwort, zu der die Mod keinen Befehl kennt (zum Beispiel auf einen Befehl eines anderen Mods), bleibt unveraendert
 * im Chat.
 *
 * <p>Der Takt kommt aus dem Tick, nicht aus einem Schlaf oder einem eigenen Thread (wie bei {@link CommandSequence}). Nur mit dem Schalter an.
 */
public final class EarlyCommands {

    /** Die Antwort des Servers, ohne Farbcodes: "You may only use this command after 4s on the server!" */
    private static final Pattern COOLDOWN = Pattern.compile("^You may only use this command after (\\d{1,3})s on the server!$");
    /** Der Anfang der Antwort - jede Chatzeile laeuft hier durch, darum erst dieser billige Vergleich vor dem Muster */
    private static final String COOLDOWN_START = "You may only use this command after ";

    /** So lange nach dem Befehl darf die Antwort kommen und noch zu ihm gehoeren */
    static final long ANSWER_WINDOW_MILLIS = 5000L;
    /** Wie oft ein Befehl hoechstens nochmal geschickt wird - danach bleibt Hypixels Antwort stehen */
    static final int MAX_RESENDS = 2;
    /** Reserve auf die Sperrzeit: Der Server zaehlt ab seinem Betreten, die Mod ab ihrem - eine halbe Sekunde, damit der Befehl nicht knapp davor ankommt */
    static final long MARGIN_MILLIS = 500L;
    /** Abstand zwischen zwei Befehlen, die gleichzeitig fertig werden */
    static final long GAP_MILLIS = 1000L;

    /** Der zuletzt getippte Befehl ohne Schraegstrich - null heisst: keiner in dieser Welt */
    private static String lastCommand = null;
    private static long lastCommandAt = 0L;
    /** Wie oft der gemerkte Befehl schon nochmal geschickt wurde */
    private static int resends = 0;
    /** Wann man diese Welt betreten hat (Millisekunden) */
    private static long joinedAt = 0L;
    private static final ArrayDeque<Due> pending = new ArrayDeque<>();
    /** Fruehestens dann darf der naechste Wartende hinaus */
    private static long nextSendAt = 0L;
    /** Gerade schickt die Mod einen gemerkten Befehl: Der laeuft im selben Aufruf durch {@code COMMAND}, darum reicht ein Merker */
    private static boolean sendingOwn = false;

    private EarlyCommands() {
    }

    /** Ein Befehl, der warten muss: was geschickt wird und ab wann */
    record Due(String command, long dueAt) {
    }

    /** Was nach einer Antwort des Servers geschieht: der Befehl, wie viele Sekunden angezeigt werden, und wann er hinausgeht */
    record Retry(String command, int seconds, long dueAt) {
    }

    public static void register() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> worldJoined(System.currentTimeMillis()));
        // Ohne Verbindung hat kein Wartender mehr einen Sinn
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> worldJoined(0L));
        ClientSendMessageEvents.COMMAND.register(command -> commandSent(command, System.currentTimeMillis(), sendingOwn));
        ClientTickEvents.END_CLIENT_TICK.register(EarlyCommands::tick);
    }

    /** Eine neue Welt: der gemerkte Befehl und alle Wartenden gehoeren zur alten, die Sperrzeit zaehlt von jetzt */
    static void worldJoined(long now) {
        joinedAt = now;
        lastCommand = null;
        lastCommandAt = 0L;
        resends = 0;
        pending.clear();
        nextSendAt = 0L;
    }

    /**
     * Ein Befehl ist hinausgegangen. Ein getippter wird der gemerkte (und beginnt die Zaehlung der Wiederholungen neu); einer, den die Mod selbst nochmal schickt, bleibt derselbe -
     * er frischt nur die Zeit auf, damit eine zweite Antwort noch zu ihm gehoert.
     *
     * @param command ohne Schraegstrich, so wie er hinausgeht (nach allen Umschreibungen)
     */
    static void commandSent(String command, long now, boolean own) {
        String clean = clean(command);
        if (clean.isEmpty()) return;
        lastCommandAt = now;
        if (own) return;
        lastCommand = clean;
        resends = 0;
    }

    /** Ohne Schraegstrich und ohne Raender - "/warp hub " und "warp hub" sind derselbe Befehl */
    static String clean(String command) {
        if (command == null) return "";
        String c = command.trim();
        while (c.startsWith("/")) c = c.substring(1);
        return c.trim();
    }

    /**
     * Rein: Gehoert diese Zeile zu einem Befehl, den die Mod merkt? Wenn ja, wird er eingeplant.
     *
     * @param plainLine die Chatzeile ohne Farbcodes
     * @return was zu tun ist (die Zeile ausblenden und den Hinweis zeigen) - oder null, wenn die Zeile bleibt, wie sie ist: nicht die Antwort, kein Befehl bekannt, die Antwort kam zu spaet
     *         oder der Befehl ging schon zweimal nochmal
     */
    static Retry cooldownAnswer(String plainLine, long now) {
        if (plainLine == null) return null;
        Matcher m = COOLDOWN.matcher(plainLine.trim());
        if (!m.matches()) return null;
        if (lastCommand == null || now - lastCommandAt > ANSWER_WINDOW_MILLIS || resends >= MAX_RESENDS) return null;
        long cooldownMillis = Long.parseLong(m.group(1)) * 1000L;
        long remaining = Math.max(0L, cooldownMillis - Math.max(0L, now - joinedAt));
        long due = now + remaining + MARGIN_MILLIS;
        resends++;
        pending.add(new Due(lastCommand, due));
        // Angezeigt wird die Sperrzeit, die noch bleibt, ohne die Reserve; mindestens eine Sekunde
        int seconds = (int) Math.max(1L, (remaining + 999L) / 1000L);
        return new Retry(lastCommand, seconds, due);
    }

    /** Der Hinweis im Chat, ohne Farben: "Cannot execute /warp hub yet. Running it in 3 seconds." */
    static String note(String command, int seconds) {
        return "Cannot execute /" + command + " yet. Running it in " + seconds + (seconds == 1 ? " second." : " seconds.");
    }

    /**
     * Fuer NetworkHandler: Ist diese Chatzeile die Antwort des Servers auf einen zu frueh gesendeten Befehl, den die Mod nachholt? Dann ist die Zeile weg und der Hinweis steht im Chat.
     *
     * @param plainLine die Chatzeile ohne Farbcodes
     */
    public static boolean hides(String plainLine) {
        if (!FeatureGate.preventEarlyCommands()) return false;
        if (plainLine == null || !plainLine.startsWith(COOLDOWN_START)) return false;
        Retry retry = cooldownAnswer(plainLine, System.currentTimeMillis());
        if (retry == null) return false;
        say(retry);
        return true;
    }

    /** Ein Schritt der Warteschlange: schickt den ersten Wartenden, wenn seine Zeit da und der Abstand zum vorigen vorbei ist. Getrennt vom Tick, damit es sich ohne Spiel pruefen laesst */
    static void step(long now, Consumer<String> sender) {
        Due head = pending.peek();
        if (head == null || now < head.dueAt() || now < nextSendAt) return;
        pending.poll();
        nextSendAt = now + GAP_MILLIS;
        sender.accept(head.command());
    }

    private static void tick(Minecraft client) {
        if (pending.isEmpty()) return;
        var connection = client.getConnection();
        // Ohne Verbindung (Welt verlassen) haben die Reste keinen Sinn mehr
        if (client.player == null || connection == null) {
            pending.clear();
            return;
        }
        step(System.currentTimeMillis(), command -> {
            sendingOwn = true;
            try {
                connection.sendCommand(command);
            } finally {
                sendingOwn = false;
            }
        });
    }

    private static void say(Retry retry) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal("Cannot execute ").withStyle(ChatFormatting.RED))
                .append(Component.literal("/" + retry.command() + " ").withStyle(ChatFormatting.YELLOW))
                .append(Component.literal("yet. ").withStyle(ChatFormatting.RED))
                .append(Component.literal("Running it in " + retry.seconds() + (retry.seconds() == 1 ? " second." : " seconds.")).withStyle(ChatFormatting.GREEN)));
    }

    /** Nur fuer die Tests: alles auf Anfang */
    static void resetForTests() {
        worldJoined(0L);
    }

    /** Nur fuer die Tests: wie viele Befehle warten */
    static int pendingForTests() {
        return pending.size();
    }
}
