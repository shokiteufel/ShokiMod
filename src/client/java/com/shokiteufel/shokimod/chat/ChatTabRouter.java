package com.shokiteufel.shokimod.chat;

/**
 * Welche Zeile in welchem Reiter steht (Chat > Chat Tabs). Rein: Die Art der Zeile ({@link ChatLineKind}) und der Reiter sagen alles.
 *
 * <ul>
 *   <li>All: jede Zeile.</li>
 *   <li>General: nur, was ein Spieler geschrieben hat; NPC: das Gegenteil - jede Zeile steht in genau einem von beiden.</li>
 *   <li>Party, Guild, DM: der Chat selbst und die Meldungen des Servers, die zu ihm gehoeren (Einladungen, "joined the guild", Freundschaftsanfragen), wie bei Skysoft.</li>
 * </ul>
 */
public final class ChatTabRouter {

    private ChatTabRouter() {
    }

    /** Rein: Steht die Zeile dieser Art in diesem Reiter? */
    public static boolean visible(ChatTab tab, ChatLineKind kind) {
        return switch (tab) {
            case ALL -> true;
            case GENERAL -> kind.playerWritten();
            case NPC -> !kind.playerWritten();
            case PARTY -> kind == ChatLineKind.PARTY_CHAT || kind == ChatLineKind.PARTY_SYSTEM;
            case GUILD -> kind == ChatLineKind.GUILD_CHAT || kind == ChatLineKind.GUILD_SYSTEM;
            case DIRECT -> kind == ChatLineKind.PRIVATE_CHAT || kind == ChatLineKind.DIRECT_SYSTEM;
        };
    }
}
