package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.chat.PartyPanelLines.Entry;

import java.util.List;

/**
 * Das Menue, das ein Rechtsklick auf einen Namen im Party-Kasten oeffnet (Guild / Party > Party > Right-click menu): "Player Kick", "Open PV" und "Trade Request" - und welche
 * Befehle dahinter stehen. Rein: keine Minecraft-Typen.
 *
 * <p>Wunsch des Users (6.12.): "wenn man rechtsklick auf eine Person macht im Party-Overlay, soll man Player Kick, Open PV und Trade Request haben" (statt eines Klicks, der gleich
 * {@code /pv} oeffnet). Was zu wem passt: Man selbst kann sich weder rauswerfen noch Handel anbieten - bei einem selbst steht nur "Open PV". Der Leiter laesst sich nicht rauswerfen. Ob man
 * selbst Leiter oder Moderator ist und rauswerfen darf, weiss die Mod nicht sicher (sie kennt den Leiter nur, soweit sie ihn gesehen hat); sie bietet es an, und Hypixel sagt, wenn es
 * nicht geht.
 */
public final class PartyActions {

    /** Eine Zeile des Menues, in der Reihenfolge, in der sie dort steht */
    public enum Action {
        KICK("Player Kick"),
        OPEN_PV("Open PV"),
        TRADE("Trade Request");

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

    /** Was das Menue bei diesem Platz anbietet; leer, wo es keinen Platz gibt */
    public static List<Action> actionsFor(Entry entry) {
        if (entry == null) return List.of();
        if (entry.self()) return List.of(Action.OPEN_PV);
        if (entry.leader()) return List.of(Action.OPEN_PV, Action.TRADE);
        return List.of(Action.KICK, Action.OPEN_PV, Action.TRADE);
    }

    /**
     * Der Befehl zu einer Zeile, ohne Schraegstrich, wie {@code sendCommand} ihn nimmt - oder null, wenn der Name keiner ist (nichts schicken, was einen zweiten Befehl einschleusen
     * koennte). {@code /pv Name} ist der Profile Viewer von Skyblocker.
     */
    public static String command(Action action, String name) {
        if (action == null || !PlayerNames.isName(name)) return null;
        return switch (action) {
            case KICK -> "party kick " + name;
            case OPEN_PV -> "pv " + name;
            case TRADE -> "trade " + name;
        };
    }
}
