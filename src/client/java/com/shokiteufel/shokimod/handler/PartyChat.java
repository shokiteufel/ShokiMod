package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;

import net.minecraft.client.multiplayer.ClientPacketListener;

import java.util.function.Consumer;

/**
 * Der Weg, auf dem die Mod in den Party-Chat schreibt ({@code /pc ...}): Rare Loot, Shiny-Alert, Mineshaft, Cocoon, Leap-Menue und die anderen. Mit "Skip party chat without party" (Guild / Party >
 * Party) schickt die Mod nichts, solange Hypixel gesagt hat, dass man in keiner Party ist - sonst antwortet Hypixel mit "You are not in a party" (Wunsch des Users, 7.12.: "5. ja, waere gut,
 * dann hat man die Meldung nicht mit 'you are not in a party'").
 *
 * <p>Die Auskunft kommt aus Hypixels Mod API ({@link PartyInfoApi}); ohne die Fabric-Mod, ohne Antwort oder mit dem Schalter aus geht alles hinaus wie vorher. Nur Nachrichten der Mod laufen hier
 * durch, nie ein Befehl, den der Spieler selbst tippt.
 */
public final class PartyChat {

    private PartyChat() {
    }

    /** Rein: Darf die Mod in den Party-Chat schreiben? Nur dann nicht, wenn Hypixel gesagt hat, dass man in keiner Party ist (kein Stand, keine Antwort: ja - Hypixel sagt dann selbst, wenn es nicht geht) */
    static boolean allowed(PartyInfoApi.State state) {
        return state == null || !state.loaded() || state.inParty();
    }

    /** Darf die Mod jetzt in den Party-Chat schreiben? Ohne den Schalter immer */
    public static boolean allowed() {
        return !FeatureGate.partySkipChat() || allowed(PartyInfoApi.state());
    }

    /** Schickt {@code text} an den Party-Chat, wenn das erlaubt ist ({@link #allowed()}); {@code connection} ist die Verbindung des Spiels. @return ob gesendet wurde */
    public static boolean send(ClientPacketListener connection, String text) {
        return sendVia(connection == null ? null : connection::sendCommand, text);
    }

    /** Wie {@link #send}, mit dem Weg, auf dem ein Befehl (ohne Schraegstrich) hinausgeht; null heisst: keine Verbindung */
    static boolean sendVia(Consumer<String> sender, String text) {
        if (sender == null || text == null) return false;
        if (!allowed()) {
            ShokiMod.LOGGER.info("[PartyChat] Hypixel says you are in no party, not sent: {}", text);
            return false;
        }
        sender.accept("pc " + text);
        return true;
    }
}
