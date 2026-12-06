package com.shokiteufel.shokimod.chat;

/**
 * Die Reiter ueber dem Chat (Chat > Chat Tabs, seit 2.12.10): je einer zeigt nur einen Teil der Zeilen.
 *
 * <p>Die Reihenfolge ist die der Leiste auf dem Bildschirm. Die ersten fuenf (All, General, Party, Guild, NPC) sind die Vorgabe des Users (6.12.), "DM" ist der Reiter fuer private
 * Nachrichten und Freundes-Meldungen aus Skysofts Chat Tabs und von Haus aus nicht in der Leiste.
 *
 * <p><b>General und NPC sind Gegenstuecke:</b> General zeigt nur, was ein Spieler geschrieben hat (Chat an alle, Party, Gilde, Co-op, private Nachrichten, "/show"), NPC alles, was kein
 * Spieler geschrieben hat (Dialoge, Drops, Meldungen des Servers). Jede Zeile steht in genau einem von beiden; All zeigt beide.
 *
 * <p>{@link #CUSTOM} ist der eigene Reiter: Welche Arten von Zeilen er zeigt, steht in den Einstellungen ({@link ChatTabRouter.Custom}); von Haus aus Gilde und Party, und nicht in der Leiste.
 */
public enum ChatTab {
    ALL("All"),
    GENERAL("General"),
    PARTY("Party"),
    GUILD("Guild"),
    DIRECT("DM"),
    NPC("NPC"),
    /** Der eigene Reiter (seit 2.12.11): was er zeigt, waehlt man in den Einstellungen; der Name ist einstellbar ("Custom" ist die Vorgabe) */
    CUSTOM("Custom");

    private final String label;

    ChatTab(String label) {
        this.label = label;
    }

    /** Die Beschriftung des Knopfes */
    public String label() {
        return label;
    }
}
