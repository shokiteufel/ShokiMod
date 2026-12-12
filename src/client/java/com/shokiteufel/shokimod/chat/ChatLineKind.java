package com.shokiteufel.shokimod.chat;

/**
 * What a chat line is - the basis of the tabs (Chat > Chat Tabs).
 *
 * <p>The first five kinds are lines written by a player ({@link #playerWritten()}); the three "system" kinds are server lines that belong to a chat (an
 * invitation to the party, "X joined the guild", a friend request): they appear in the tab of their chat but do not count as written by a player. Everything else is
 * {@link #OTHER}.
 */
public enum ChatLineKind {
    /** Public chat (and "/show": a player shows an item) */
    PUBLIC(true),
    PARTY_CHAT(true),
    /** Guild and officer chat */
    GUILD_CHAT(true),
    /** Private message ("From X: ...", "To X: ...") */
    PRIVATE_CHAT(true),
    COOP_CHAT(true),
    PARTY_SYSTEM(false),
    GUILD_SYSTEM(false),
    /** Friends and private messages: requests, "X joined", error messages */
    DIRECT_SYSTEM(false),
    OTHER(false);

    private final boolean playerWritten;

    ChatLineKind(boolean playerWritten) {
        this.playerWritten = playerWritten;
    }

    /** Did a player write this line? */
    public boolean playerWritten() {
        return playerWritten;
    }
}
