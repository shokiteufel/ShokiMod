package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * Misc > Transfer cooldown: Wer gleich nach einem Serverwechsel {@code /warp}, {@code /is} oder {@code /hub} tippt, wird von Hypixel abgewiesen - die Mod haelt den Befehl zurueck und
 * schickt ihn, wenn die Wartezeit um ist.
 *
 * Herkunft der Idee: SkyHanni (LGPL-2.1, {@code TransferCooldown}; Wunsch des Users, 7.12.: "und einen Warp fix, falls du sowas findest bei SH"). Nach jedem Wechsel des Servers (Lobby, Insel,
 * Hub) laeuft eine kurze Sperrzeit fuer den Spielerwechsel; SkyHanni rechnet mit drei Sekunden. Waehrenddessen werden {@code /is}, {@code /warp <Ziel>}, {@code /warpforge} und {@code /hub}
 * nicht gesendet, sondern gemerkt - der letzte gewinnt - und gehen nach den drei Sekunden hinaus. Die Umsetzung ist eigene Arbeit: Java, die Fabric-Ereignisse ({@code ALLOW_COMMAND},
 * {@code JOIN}, der Tick) statt SkyHannis Zeitgeber.
 *
 * <p>Abweichungen von SkyHanni, mit Absicht: Ein blosses {@code /warp} (ohne Ziel) oeffnet nur das Menue der Warps und wird nicht gehalten. Wartet ein Befehl und die Welt wechselt noch einmal,
 * verfaellt er (er gehoerte zur alten Welt). Ob man in SkyBlock ist, merkt sich die Mod ueber den Wechsel hinweg - gleich nach dem Betreten kennt sie den neuen Ort noch nicht. Mit "Transfer
 * cooldown message" sagt die Mod beim Halten und beim Senden Bescheid (SkyHanni nur am Ende).
 *
 * <p>Der Takt kommt aus dem Tick, nicht aus einem Schlaf oder einem eigenen Thread. Nur mit dem Schalter an.
 */
public final class TransferCooldown {

    /** So lange nach dem Betreten einer Welt gilt die Sperrzeit fuer den Spielerwechsel (der Wert von SkyHanni) */
    static final long COOLDOWN_MILLIS = 3000L;

    /** Wann man diese Welt betreten hat (Millisekunden) - 0 heisst: noch nie, dann gilt keine Sperrzeit */
    private static long joinedAt = 0L;
    /** Der gemerkte Befehl ohne Schraegstrich - null heisst: keiner wartet */
    private static String pending = null;
    /** War man in dieser Verbindung schon in SkyBlock? Der Wechsel setzt den Ort der Mod zurueck, darum merkt sie es sich */
    private static boolean skyblockSeen = false;
    /** Gerade schickt die Mod den gemerkten Befehl: Der laeuft im selben Aufruf durch {@code ALLOW_COMMAND}, darum reicht ein Merker */
    private static boolean sendingOwn = false;

    private TransferCooldown() {
    }

    /** Was beim Halten herauskommt: der Befehl, der spaeter geht, und wie viele Sekunden es noch dauert */
    record Hold(String command, int seconds) {
    }

    public static void register() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> worldJoined(System.currentTimeMillis()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            worldJoined(0L);
            skyblockSeen = false;
        });
        ClientSendMessageEvents.ALLOW_COMMAND.register(TransferCooldown::allow);
        ClientTickEvents.END_CLIENT_TICK.register(TransferCooldown::tick);
    }

    /** Eine neue Welt: die Sperrzeit zaehlt von jetzt, ein wartender Befehl der alten Welt verfaellt */
    static void worldJoined(long now) {
        joinedAt = now;
        pending = null;
    }

    /**
     * Rein: Welcher Befehl wird bei einem getippten Befehl gehalten?
     *
     * @param command ohne Schraegstrich ("warp hub", "hub", "is", "warpforge")
     * @return der Befehl, der spaeter hinausgeht, oder null, wenn es keiner der vier ist: {@code is} (ohne alles dahinter), {@code warp <Ziel>} (so, wie getippt), {@code warpforge} als
     *         {@code warp forge}, {@code hub} als {@code warp hub}
     */
    static String actionFor(String command) {
        String clean = EarlyCommands.clean(command);
        int space = clean.indexOf(' ');
        String first = (space < 0 ? clean : clean.substring(0, space)).toLowerCase(Locale.ROOT);
        String rest = space < 0 ? "" : clean.substring(space + 1).trim();
        return switch (first) {
            case "is" -> "is";
            case "warp" -> rest.isEmpty() ? null : "warp " + rest;
            case "warpforge" -> "warp forge";
            case "hub" -> "warp hub";
            default -> null;
        };
    }

    /**
     * Rein: Wird dieser Befehl jetzt gehalten? Wenn ja, ist er der wartende (ein frueherer ist ersetzt).
     *
     * @param command  ohne Schraegstrich, wie getippt
     * @param now      die Zeit in Millisekunden
     * @param skyblock ob man in SkyBlock ist
     * @return was gehalten wird und wie lange noch - oder null, wenn der Befehl ungehindert hinausgeht (nicht in SkyBlock, die Sperrzeit ist um, oder keiner der vier Befehle)
     */
    static Hold hold(String command, long now, boolean skyblock) {
        if (!skyblock || joinedAt <= 0L) return null;
        long remaining = joinedAt + COOLDOWN_MILLIS - now;
        if (remaining <= 0L) return null;
        String action = actionFor(command);
        if (action == null) return null;
        pending = action;
        return new Hold(action, (int) Math.max(1L, (remaining + 999L) / 1000L));
    }

    /** Rein: Der wartende Befehl, wenn seine Zeit gekommen ist - er ist dann auch nicht mehr gemerkt. Sonst null */
    static String due(long now) {
        if (pending == null || joinedAt <= 0L || now < joinedAt + COOLDOWN_MILLIS) return null;
        String out = pending;
        pending = null;
        return out;
    }

    /** Der Hinweis beim Halten, ohne Farben */
    static String holdNote(String command, int seconds) {
        return "Transfer cooldown: /" + command + " follows in " + seconds + (seconds == 1 ? " second." : " seconds.");
    }

    /** Der Hinweis beim Senden, ohne Farben */
    static String sentNote(String command) {
        return "Transfer cooldown is over. Sending /" + command + ".";
    }

    private static boolean allow(String command) {
        if (sendingOwn || !FeatureGate.transferCooldown()) return true;
        Hold hold = hold(command, System.currentTimeMillis(), skyblockSeen);
        if (hold == null) return true;
        if (ModConfig.INSTANCE.misc.transferCooldownMessage) say(holdNote(hold.command(), hold.seconds()), ChatFormatting.YELLOW);
        return false;
    }

    private static void tick(Minecraft client) {
        // Der Ort wird nur gelesen, solange der Schalter an ist (FeatureGate#location sorgt dafuer, dass er gelesen wird)
        if (!skyblockSeen && GameState.Server.isSkyblock()) skyblockSeen = true;
        if (pending == null) return;
        var connection = client.getConnection();
        if (client.player == null || connection == null) {
            pending = null;
            return;
        }
        String command = due(System.currentTimeMillis());
        if (command == null) return;
        if (ModConfig.INSTANCE.misc.transferCooldownMessage) say(sentNote(command), ChatFormatting.GREEN);
        sendingOwn = true;
        try {
            connection.sendCommand(command);
        } finally {
            sendingOwn = false;
        }
    }

    private static void say(String text, ChatFormatting colour) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal(text).withStyle(colour)));
    }

    /** Nur fuer die Tests: alles auf Anfang */
    static void resetForTests() {
        worldJoined(0L);
        skyblockSeen = false;
    }

    /** Nur fuer die Tests: der wartende Befehl */
    static String pendingForTests() {
        return pending;
    }
}
