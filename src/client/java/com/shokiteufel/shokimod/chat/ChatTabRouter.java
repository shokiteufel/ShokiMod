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

    /**
     * Was der Custom-Reiter zeigt: ein Schalter je Art. "Public chat" ist, was Spieler an alle schreiben; Party, Guild und Direct zeigen den Chat und die Meldungen des Servers dazu
     * (wie die eigenen Reiter); Co-op ist der Co-op-Chat; Other ist alles, was kein Spieler schrieb und zu keinem der Chats gehoert (NPC-Dialoge, Drops, Meldungen des Servers).
     */
    public record Custom(boolean publicChat, boolean party, boolean guild, boolean direct, boolean coop, boolean other) {

        /** Nichts gewaehlt: der Custom-Reiter zeigt dann keine Zeile */
        public static final Custom NONE = new Custom(false, false, false, false, false, false);

        /** Zeigt der Custom-Reiter eine Zeile dieser Art? */
        public boolean matches(ChatLineKind kind) {
            return switch (kind) {
                case PUBLIC -> publicChat;
                case PARTY_CHAT, PARTY_SYSTEM -> party;
                case GUILD_CHAT, GUILD_SYSTEM -> guild;
                case PRIVATE_CHAT, DIRECT_SYSTEM -> direct;
                case COOP_CHAT -> coop;
                case OTHER -> other;
            };
        }
    }

    private ChatTabRouter() {
    }

    /** Rein: Steht die Zeile dieser Art in diesem Reiter? Der Custom-Reiter ist hier leer (siehe {@link #visible(ChatTab, ChatLineKind, Custom)}) */
    public static boolean visible(ChatTab tab, ChatLineKind kind) {
        return visible(tab, kind, Custom.NONE);
    }

    /** Rein: Steht die Zeile dieser Art in diesem Reiter? {@code custom} sagt, was der Custom-Reiter zeigt */
    public static boolean visible(ChatTab tab, ChatLineKind kind, Custom custom) {
        return switch (tab) {
            case ALL -> true;
            case GENERAL -> kind.playerWritten();
            case NPC -> !kind.playerWritten();
            case PARTY -> kind == ChatLineKind.PARTY_CHAT || kind == ChatLineKind.PARTY_SYSTEM;
            case GUILD -> kind == ChatLineKind.GUILD_CHAT || kind == ChatLineKind.GUILD_SYSTEM;
            case DIRECT -> kind == ChatLineKind.PRIVATE_CHAT || kind == ChatLineKind.DIRECT_SYSTEM;
            case CUSTOM -> custom.matches(kind);
        };
    }
}
