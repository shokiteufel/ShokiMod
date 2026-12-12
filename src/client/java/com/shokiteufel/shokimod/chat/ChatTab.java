package com.shokiteufel.shokimod.chat;

/**
 * The tabs above the chat (Chat > Chat Tabs, since 2.12.10): each one shows only a part of the lines.
 *
 * <p>The order is that of the bar on the screen. The first five (All, General, Party, Guild, NPC) are the user's specification (6 December), "DM" is the tab for private
 * messages and friend notifications from Skysoft's Chat Tabs and is not in the bar by default.
 *
 * <p><b>General and NPC are counterparts:</b> General shows only what a player has written (public chat, party, guild, co-op, private messages, "/show"), NPC everything that no
 * player has written (dialogues, drops, server messages). Every line is in exactly one of the two; All shows both.
 *
 * <p>{@link #CUSTOM} is the custom tab: which kinds of lines it shows is set in the settings ({@link ChatTabRouter.Custom}); by default guild and party, and not in the bar.
 */
public enum ChatTab {
    ALL("All"),
    GENERAL("General"),
    PARTY("Party"),
    GUILD("Guild"),
    DIRECT("DM"),
    NPC("NPC"),
    /** The custom tab (since 2.12.11): what it shows is chosen in the settings; the name can be set ("Custom" is the default) */
    CUSTOM("Custom");

    private final String label;

    ChatTab(String label) {
        this.label = label;
    }

    /** The label of the button */
    public String label() {
        return label;
    }
}
