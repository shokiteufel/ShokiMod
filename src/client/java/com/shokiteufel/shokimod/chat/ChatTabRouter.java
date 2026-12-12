package com.shokiteufel.shokimod.chat;

/**
 * Which line appears in which tab (Chat > Chat Tabs). Pure: the kind of the line ({@link ChatLineKind}) and the tab say everything.
 *
 * <ul>
 *   <li>All: every line.</li>
 *   <li>General: only what a player has written; NPC: the opposite - every line is in exactly one of the two.</li>
 *   <li>Party, Guild, DM: the chat itself and the server messages that belong to it (invitations, "joined the guild", friend requests), as in Skysoft.</li>
 * </ul>
 */
public final class ChatTabRouter {

    /**
     * What the Custom tab shows: one switch per kind. "Public chat" is what players write to everyone; Party, Guild and Direct show the chat and the server messages for it
     * (like their own tabs); Co-op is the co-op chat; Other is everything that no player wrote and that belongs to none of the chats (NPC dialogues, drops, server messages).
     */
    public record Custom(boolean publicChat, boolean party, boolean guild, boolean direct, boolean coop, boolean other) {

        /** Nothing selected: the Custom tab then shows no line */
        public static final Custom NONE = new Custom(false, false, false, false, false, false);

        /** Does the Custom tab show a line of this kind? */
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

    /** Pure: does a line of this kind appear in this tab? The Custom tab is empty here (see {@link #visible(ChatTab, ChatLineKind, Custom)}) */
    public static boolean visible(ChatTab tab, ChatLineKind kind) {
        return visible(tab, kind, Custom.NONE);
    }

    /** Pure: does a line of this kind appear in this tab? {@code custom} says what the Custom tab shows */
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
