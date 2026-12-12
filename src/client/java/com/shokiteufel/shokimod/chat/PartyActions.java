package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.chat.PartyPanelLines.Entry;

import java.util.ArrayList;
import java.util.List;

/**
 * The menu that a right click on a name in the party box opens (Guild / Party > Party > Right-click menu): "Player Kick", "Transfer" (only as leader), "Open PV", "Trade Request" and - for those not yet
 * on the friends list - "Add Friend"; on yourself "Open PV" and at the very bottom "Leave Party". Plus the commands behind them. Pure: no Minecraft types.
 *
 * <p>The user's wish (6 December): "when you right-click on a person in the party overlay, you should have Player Kick, Open PV and Trade Request" (instead of a click that immediately
 * opens {@code /pv}). What fits whom: you can neither kick yourself nor offer yourself a trade - on yourself there is "Open PV" and at the very bottom "Leave Party" (the user's wish, 7 December: "when you click on yourself, Leave Party should also be at the very bottom"). The leader cannot be kicked. "Transfer" (the user's wish, 7 December: "when you are the party lead, also the option to press Transfer to pass on the lead") is only there if you are the leader yourself, and only on the others. Whether you
 * yourself are leader or moderator and are allowed to kick, the mod does not know for sure (it knows the leader only as far as it has seen them); it offers it, and Hypixel says if
 * it does not work. With "Kick by role" and Hypixel's Mod API ({@link com.shokiteufel.shokimod.handler.PartyInfoApi}) it knows the role exactly and leaves out "Player Kick" for a member.
 */
public final class PartyActions {

    /** A line of the menu, in the order in which it appears there */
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
     * What the menu offers for this slot; empty where there is no slot. {@code friend}: the player is on the friends list, as far as the mod knows it - then "Add Friend" is missing
     * (the user's wish, 7 December: "if the person is not yet on the friends list, also add the Add Friend button"). On yourself there are "Open PV" and - at the very bottom - "Leave Party" (the user's wish, 7 December).
     * {@code youLead}: you are the leader yourself, as far as the mod has seen it - then on the others "Transfer" (pass on the lead, {@code /party transfer}) is between "Player Kick" and "Open PV";
     * never on yourself (the user's wish, 7 December).
     */
    public static List<Action> actionsFor(Entry entry, boolean friend, boolean youLead) {
        return actionsFor(entry, friend, youLead, true);
    }

    /**
     * As above; {@code kick}: may "Player Kick" be shown? False if Hypixel has said that you are only a member in the party (Kick by role). On yourself it is never there anyway, nor on the leader.
     */
    public static List<Action> actionsFor(Entry entry, boolean friend, boolean youLead, boolean kick) {
        if (entry == null) return List.of();
        if (entry.self()) return List.of(Action.OPEN_PV, Action.LEAVE);
        List<Action> out = new ArrayList<>(5);
        if (kick && !entry.leader()) out.add(Action.KICK);
        // Only whoever has the lead can give it away - and to someone else (the leader is then yourself; another leader is only in the list if you are not the leader)
        if (youLead && !entry.leader()) out.add(Action.TRANSFER);
        out.add(Action.OPEN_PV);
        out.add(Action.TRADE);
        if (!friend) out.add(Action.ADD_FRIEND);
        return out;
    }

    /**
     * The command for a line, without slash, as {@code sendCommand} takes it - or null if the name is not one (send nothing that could smuggle in a second
     * command). {@code /pv Name} is Skyblocker's Profile Viewer.
     */
    public static String command(Action action, String name) {
        // "Leave Party" names no name in the command: nothing from the display goes into it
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
