package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.chat.PartyPanelLines.Entry;

import java.util.ArrayList;
import java.util.List;

/**
 * Das Menue, das ein Rechtsklick auf einen Namen im Party-Kasten oeffnet (Guild / Party > Party > Right-click menu): "Player Kick", "Transfer" (nur als Leiter), "Open PV", "Trade Request" und - fuer wen noch nicht
 * auf der Freundesliste steht - "Add Friend"; bei einem selbst "Open PV" und ganz unten "Leave Party". Dazu die Befehle dahinter. Rein: keine Minecraft-Typen.
 *
 * <p>Wunsch des Users (6.12.): "wenn man rechtsklick auf eine Person macht im Party-Overlay, soll man Player Kick, Open PV und Trade Request haben" (statt eines Klicks, der gleich
 * {@code /pv} oeffnet). Was zu wem passt: Man selbst kann sich weder rauswerfen noch Handel anbieten - bei einem selbst steht "Open PV" und ganz unten "Leave Party" (Wunsch des Users, 7.12.: "wenn man auf sich selber klickt, soll ganz unten noch Leave Party stehen"). Der Leiter laesst sich nicht rauswerfen. "Transfer" (Wunsch des Users, 7.12.: "wenn man der Party-Lead ist, noch die Moeglichkeit, Transfer zu druecken, um den Lead weiterzugeben") steht nur, wenn man selbst Leiter ist, und nur bei den anderen. Ob man
 * selbst Leiter oder Moderator ist und rauswerfen darf, weiss die Mod nicht sicher (sie kennt den Leiter nur, soweit sie ihn gesehen hat); sie bietet es an, und Hypixel sagt, wenn es
 * nicht geht. Mit "Kick by role" und Hypixels Mod API ({@link com.shokiteufel.shokimod.handler.PartyInfoApi}) kennt sie die Rolle genau und laesst "Player Kick" fuer ein Mitglied weg.
 */
public final class PartyActions {

    /** Eine Zeile des Menues, in der Reihenfolge, in der sie dort steht */
    public enum Action {
        KICK("Player Kick"),
        TRANSFER("Transfer"),
        OPEN_PV("Open PV"),
        TRADE("Trade Request"),
        ADD_FRIEND("Add Friend"),
        LEAVE("Leave Party");

        private final String label;

        Action(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    private PartyActions() {
    }

    /**
     * Was das Menue bei diesem Platz anbietet; leer, wo es keinen Platz gibt. {@code friend}: Der Spieler steht auf der Freundesliste, soweit die Mod sie kennt - dann fehlt "Add Friend"
     * (Wunsch des Users, 7.12.: "falls die Person noch nicht auf der Freundesliste ist, noch den Add-Friend-Knopf dazu"). Bei einem selbst stehen "Open PV" und - ganz unten - "Leave Party" (Wunsch des Users, 7.12.).
     * {@code youLead}: Man ist selbst der Leiter, soweit die Mod es gesehen hat - dann steht bei den anderen "Transfer" (den Lead weitergeben, {@code /party transfer}) zwischen "Player Kick" und "Open PV";
     * bei einem selbst nie (Wunsch des Users, 7.12.).
     */
    public static List<Action> actionsFor(Entry entry, boolean friend, boolean youLead) {
        return actionsFor(entry, friend, youLead, true);
    }

    /**
     * Wie oben; {@code kick}: Darf "Player Kick" stehen? Falsch, wenn Hypixel gesagt hat, dass man in der Party nur Mitglied ist (Kick by role). Bei einem selbst steht es ohnehin nie, beim Leiter auch nicht.
     */
    public static List<Action> actionsFor(Entry entry, boolean friend, boolean youLead, boolean kick) {
        if (entry == null) return List.of();
        if (entry.self()) return List.of(Action.OPEN_PV, Action.LEAVE);
        List<Action> out = new ArrayList<>(5);
        if (kick && !entry.leader()) out.add(Action.KICK);
        // Den Lead gibt nur ab, wer ihn hat - und an jemand anderen (der Leiter ist man dann selbst, ein anderer Leiter steht in der Liste nur, wenn man ihn nicht ist)
        if (youLead && !entry.leader()) out.add(Action.TRANSFER);
        out.add(Action.OPEN_PV);
        out.add(Action.TRADE);
        if (!friend) out.add(Action.ADD_FRIEND);
        return out;
    }

    /**
     * Der Befehl zu einer Zeile, ohne Schraegstrich, wie {@code sendCommand} ihn nimmt - oder null, wenn der Name keiner ist (nichts schicken, was einen zweiten Befehl einschleusen
     * koennte). {@code /pv Name} ist der Profile Viewer von Skyblocker.
     */
    public static String command(Action action, String name) {
        // "Leave Party" nennt keinen Namen im Befehl: nichts aus der Anzeige geht hinein
        if (action == null || (action != Action.LEAVE && !PlayerNames.isName(name))) return null;
        return switch (action) {
            case KICK -> "party kick " + name;
            case TRANSFER -> "party transfer " + name;
            case OPEN_PV -> "pv " + name;
            case TRADE -> "trade " + name;
            case ADD_FRIEND -> "friend add " + name;
            case LEAVE -> "party leave";
        };
    }
}
