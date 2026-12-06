package com.shokiteufel.shokimod.chat;

/**
 * Was eine Chatzeile ist - die Grundlage der Reiter (Chat > Chat Tabs).
 *
 * <p>Die ersten fuenf Arten sind Zeilen, die ein Spieler geschrieben hat ({@link #playerWritten()}); die drei "System"-Arten sind Zeilen des Servers, die zu einem Chat gehoeren (eine
 * Einladung in die Party, "X joined the guild", eine Freundschaftsanfrage): Sie stehen im Reiter ihres Chats, zaehlen aber nicht als von einem Spieler geschrieben. Alles andere ist
 * {@link #OTHER}.
 */
public enum ChatLineKind {
    /** Chat an alle (und "/show": Spieler zeigt einen Gegenstand) */
    PUBLIC(true),
    PARTY_CHAT(true),
    /** Gilde und Offiziers-Chat */
    GUILD_CHAT(true),
    /** Private Nachricht ("From X: ...", "To X: ...") */
    PRIVATE_CHAT(true),
    COOP_CHAT(true),
    PARTY_SYSTEM(false),
    GUILD_SYSTEM(false),
    /** Freunde und private Nachrichten: Anfragen, "X joined", Fehlermeldungen */
    DIRECT_SYSTEM(false),
    OTHER(false);

    private final boolean playerWritten;

    ChatLineKind(boolean playerWritten) {
        this.playerWritten = playerWritten;
    }

    /** Hat ein Spieler diese Zeile geschrieben? */
    public boolean playerWritten() {
        return playerWritten;
    }
}
