package com.shokiteufel.shokimod.chat;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Remembers which chat you are writing to - from the messages Hypixel sends about it. Pure: no Minecraft types, the time comes from outside.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code CurrentChatDisplay}). The rule comes from there: Hypixel says "You are now in the PARTY channel" (every
 * {@code /chat ...}), "You are not in a party and were moved to the ALL channel." and "The conversation you were in expired and you have been moved back to
 * the ALL channel." (back to everyone), and "Opened a chat conversation with [MVP+] Name for the next 5 minutes." (a conversation that lasts five minutes and
 * starts anew with every message "From Name: ..." or "To Name: ..."). The test examples are SkyHanni's {@code REGEX-TEST} lines without color codes. The
 * implementation is our own work: Java; the lines are read as plain text. Unlike in SkyHanni, an unknown chat kind does not count as an error: the message
 * is skipped.
 *
 * <p>SkyHanni does not read your own commands: Hypixel confirms every switch with a line, and that line counts. Since 2.5.12 the mod additionally reads
 * {@code /chat <Chat>} as an anticipation ({@link #onOwnCommand}): if the confirmation does not arrive or arrives in another form, the box is still correct; if it arrives, it counts
 * (including the message "moved to the ALL channel" if the switch did not work). The reason was the report "the box says Chat: All the whole time".
 */
public final class ChatChannelTracker {

    /** How long a private conversation lasts without anyone writing */
    public static final long PRIVATE_MILLIS = 5L * 60_000L;

    /** Whitespace of every kind, including the non-breaking space that a server may send instead of an ordinary one */
    private static final Pattern WHITESPACE = Pattern.compile("[\\s\\u00a0\\u202f]+");
    private static final Pattern CHANGED = Pattern.compile("^You are now in the (?<chat>.+?) channel\\.?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern BACK_TO_ALL = Pattern.compile(
            "^You are not in a party and were moved to the ALL channel\\.$"
                    + "|^The conversation you were in expired and you have been moved back to the ALL channel\\.$");
    private static final Pattern PRIVATE_OPENED = Pattern.compile(
            "^Opened a chat conversation with (?:\\[[^\\]]+\\]\\s*)?(?<player>\\S+) for the next 5 minutes\\. Use /chat a to leave.*$");
    private static final Pattern PRIVATE_MESSAGE = Pattern.compile("^(?:From|To) (?:\\[[^\\]]+\\]\\s*)?(?<player>[A-Za-z0-9_]{1,16}): .*$");

    private ChatChannel channel;
    private String privatePlayer;
    private long privateEnd;

    /** The chat, as far as known; null means: nothing read yet */
    public ChatChannel channel() {
        return channel;
    }

    /** Who the conversation is with (only in the PRIVATE chat), otherwise null */
    public String privatePlayer() {
        return privatePlayer;
    }

    /** When the conversation expires (milliseconds of the clock that was passed to {@link #onLine}) */
    public long privateEnd() {
        return privateEnd;
    }

    /**
     * After joining the server, as long as nothing has been read yet: the "All" chat applies (Hypixel puts you there; a later message overrides
     * that). Without this the box would stay empty until you type {@code /chat} for the first time - and whoever turns it on wants to see it. A known chat stays untouched:
     * the join happens again when switching between servers.
     */
    public void assumeAllIfUnknown() {
        if (channel == null) set(ChatChannel.ALL, null);
    }

    /**
     * After the start of the game, as long as nothing has been read yet: the chat of the last session applies. Hypixel keeps the chat over a restart (the user's log, 19 December:
     * started, typed "123" without any command, and it went to the party chat while the mod said "All"). A private conversation is not carried over: it expires.
     */
    public void assumeIfUnknown(ChatChannel remembered) {
        if (channel == null) set(remembered == null || remembered == ChatChannel.PRIVATE ? ChatChannel.ALL : remembered, null);
    }

    /**
     * Your own message has arrived in the chat: where it stands says which chat you are in, whatever the mod believed before. "Party > [MVP+] Name: text" is the party chat,
     * "Guild > ", "Officer > " and "Co-op > " likewise, and a line that begins with your level or rank is the "All" chat. Only for a message typed without a command -
     * {@code /pc text} writes into the party without changing the chat.
     *
     * @param plain   the chat line without color codes
     * @param ownName your player name
     * @param sent    what you typed
     * @return whether this changed the chat
     */
    public boolean onOwnMessage(String plain, String ownName, String sent) {
        ChatChannel next = channelOfOwnMessage(plain, ownName, sent);
        if (next == null || next == channel) return false;
        set(next, null);
        return true;
    }

    /** Pure: the chat this line of yours stands in, or null if it is not your message (or a private one: those have their own lines) */
    static ChatChannel channelOfOwnMessage(String plain, String ownName, String sent) {
        if (plain == null || ownName == null || ownName.isEmpty() || sent == null) return null;
        String line = WHITESPACE.matcher(plain).replaceAll(" ").trim();
        String text = WHITESPACE.matcher(sent).replaceAll(" ").trim();
        if (text.isEmpty() || !line.endsWith(": " + text)) return null;
        String head = line.substring(0, line.length() - text.length() - 2).trim();
        // Your name has to be the one who speaks: the last name before the colon (a guild rank "[Staff]" may follow it)
        if (!Pattern.compile("(^|[^A-Za-z0-9_])" + Pattern.quote(ownName) + "( \\[[^\\]]+\\])?$").matcher(head).find()) return null;
        // A colon before it: the name is part of what someone else wrote
        if (head.contains(": ") || head.startsWith("To ") || head.startsWith("From ")) return null;
        if (head.startsWith("Party > ")) return ChatChannel.PARTY;
        if (head.startsWith("Guild > ")) return ChatChannel.GUILD;
        if (head.startsWith("Officer > ")) return ChatChannel.OFFICER;
        if (head.startsWith("Co-op > ")) return ChatChannel.SKYBLOCK_COOP;
        return ChatChannel.ALL;
    }

    /** Forgets everything: the next switch that Hypixel reports is the first one again */
    public void reset() {
        channel = null;
        privatePlayer = null;
        privateEnd = 0L;
    }

    /**
     * Read a chat line (plain text, without color codes).
     *
     * @param now time in milliseconds
     * @return whether this changed anything
     */
    public boolean onLine(String plain, long now) {
        if (plain == null) return false;
        // Multiple and non-breaking whitespace counts as a single space: the line should be recognized by what it says, not by how it is written
        String line = WHITESPACE.matcher(plain).replaceAll(" ").trim();
        if (line.isEmpty()) return false;

        Matcher changed = CHANGED.matcher(line);
        if (changed.matches()) {
            ChatChannel next = ChatChannel.fromServerName(changed.group("chat"));
            if (next == null) return false;
            set(next, null);
            return true;
        }
        if (BACK_TO_ALL.matcher(line).matches()) {
            set(ChatChannel.ALL, null);
            return true;
        }
        Matcher opened = PRIVATE_OPENED.matcher(line);
        if (opened.matches()) {
            privateEnd = now + PRIVATE_MILLIS;
            set(ChatChannel.PRIVATE, opened.group("player"));
            return true;
        }
        if (channel == ChatChannel.PRIVATE && privatePlayer != null) {
            Matcher message = PRIVATE_MESSAGE.matcher(line);
            if (message.matches() && message.group("player").equalsIgnoreCase(privatePlayer)) {
                privateEnd = now + PRIVATE_MILLIS;
                return true;
            }
        }
        return false;
    }

    /**
     * A command you send yourself (without slash, a leading one is forgiven): {@code chat party} and its short forms switch the chat. An anticipation:
     * Hypixel answers with "You are now in the PARTY channel" (or, without a party, with "moved to the ALL channel"), and that line overrides it.
     *
     * <p>Only the four chats whose short names are certain (all/a, party/p, guild/g, officer/o). Everything else - the co-op, a private conversation, {@code /pc}
     * without a word - is left to Hypixel's message.
     *
     * @return whether the command selected a chat
     */
    public boolean onOwnCommand(String command) {
        if (command == null) return false;
        String text = WHITESPACE.matcher(command).replaceAll(" ").trim().toLowerCase(Locale.ROOT);
        while (text.startsWith("/")) text = text.substring(1);
        String[] words = text.split(" ");
        if (words.length != 2 || !words[0].equals("chat")) return false;
        ChatChannel next = switch (words[1]) {
            case "a", "all" -> ChatChannel.ALL;
            case "p", "party" -> ChatChannel.PARTY;
            case "g", "guild" -> ChatChannel.GUILD;
            case "o", "officer" -> ChatChannel.OFFICER;
            default -> null;
        };
        if (next == null) return false;
        set(next, null);
        return true;
    }

    private void set(ChatChannel next, String player) {
        channel = next;
        privatePlayer = player;
        if (next != ChatChannel.PRIVATE) privateEnd = 0L;
    }

    /**
     * The line for the box, with color codes - empty as long as no chat has been read yet.
     *
     * @param now          time in milliseconds
     * @param partyOthers  how many other players the mod knows in the party (not counting yourself)
     */
    public String text(long now, int partyOthers) {
        if (channel == null) return "";
        StringBuilder out = new StringBuilder("§aChat: ");
        if (channel == ChatChannel.PRIVATE) {
            out.append(privatePlayer != null ? "§6" + privatePlayer + " " : "§cUnknown ");
            out.append(privateEnd <= now ? "§c(EXPIRED)" : "§b" + remaining(privateEnd - now));
            return out.toString();
        }
        out.append(channel.display());
        if (channel == ChatChannel.PARTY) {
            // One more than known: the mod's list does not contain yourself
            out.append(partyOthers <= 0 ? " §c(NOT IN PARTY)" : " §a(" + (partyOthers + 1) + " members)");
        }
        return out.toString();
    }

    /**
     * Pure: the chat for the input line, in front of what you type: "§9Party: ", in a private conversation the name of the other one ("§6Name: "). Empty as long as nothing
     * has been read, while a command is typed (it does not go into that chat) and once the private conversation has expired.
     */
    public String barPrefix(String typed, long now) {
        if (channel == null || (typed != null && typed.startsWith("/"))) return "";
        if (channel == ChatChannel.PRIVATE) {
            return privatePlayer == null || privateEnd <= now ? "" : "§6" + privatePlayer + ": ";
        }
        return channel.display() + ": ";
    }

    /** "4m 59s", "59s" */
    static String remaining(long millis) {
        long seconds = Math.max(0L, (millis + 999L) / 1000L);
        long minutes = seconds / 60L;
        return minutes > 0 ? minutes + "m " + (seconds % 60L) + "s" : seconds + "s";
    }
}
