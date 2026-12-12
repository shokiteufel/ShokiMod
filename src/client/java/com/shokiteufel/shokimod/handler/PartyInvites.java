package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ModConfig;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Party invites: accept with a key, and invite with one click when someone writes a word in guild chat.
 *
 * Accepting: Hypixel writes "[MVP++] Name has invited you to join their party!" and below it "Click here to join!". The mod remembers the
 * invite for 60 seconds - that is how long it is valid -, and the chosen key sends "/party accept Name". The key has no default
 * (as with hotspot sharing: polled, not registered as a key binding of the game). Which name the command gets, the
 * mod reads from the click of the line itself ("Click to run /party accept Name") instead of guessing whether the inviter or the leader is meant.
 *
 * Inviting: If someone writes exactly the configured word (default "+") in guild chat, a line with a click appears that invites them into the
 * party - like the Vanguard call, only without the call and without the 30 seconds. Only from guild chat; off is the default.
 *
 * Invite all: A second key (also without a default) invites everyone who has written this word in guild chat in the last 30 seconds -
 * with one command "/party Name1 Name2 ...". The key listens to guild chat itself and does not need the suggestion.
 */
public final class PartyInvites {

    /** "You have 60 seconds to accept" - that is how long an invite is valid */
    static final long INVITE_MILLIS = 60_000L;
    /** The same word from the same person gets no second line within this time */
    static final long SUGGEST_GAP_MILLIS = 20_000L;
    private static final int SUGGESTED_MAX = 100;
    /** This soon after the invite line, the line with the click may follow if Hypixel sends it separately */
    private static final long CLICK_FOLLOW_MILLIS = 5_000L;

    /**
     * "[MVP++] Name has invited you to join their party!" or, when someone other than the leader invites,
     * "Name has invited you to join [MVP+] Leader's party!". The line must start with the name: A player's chat line
     * ("[MVP+] Name: ...", "Guild > Name: ...") has a colon after the name and never matches.
     */
    private static final Pattern INVITE = Pattern.compile(
            "^(?:\\[[^\\]]+\\]\\s*)?(?<name>[A-Za-z0-9_]{1,16}) has invited you to join "
                    + "(?:their|(?:\\[[^\\]]+\\]\\s*)?(?<leader>[A-Za-z0-9_]{1,16})'s) party!$");
    /** The command that Hypixel attaches to the click of the line */
    private static final Pattern ACCEPT_COMMAND = Pattern.compile(
            "^/?party accept (?<name>[A-Za-z0-9_]{1,16})$", Pattern.CASE_INSENSITIVE);
    /** Whoever has already joined the party no longer needs the invite */
    private static final Pattern JOINED = Pattern.compile(
            "^You have joined (?:\\[[^\\]]+\\]\\s*)?[A-Za-z0-9_]{1,16}'s party!$");
    /** "Guild > [MVP+] Name [Rank]: Text" - rank and title are optional. Officer chat ("Officer >") is not part of it */
    private static final Pattern GUILD_LINE = Pattern.compile(
            "^Guild > (?:\\[[^\\]]+\\]\\s*)?(?<name>[A-Za-z0-9_]{1,16})(?:\\s*\\[[^\\]]+\\])?:\\s*(?<text>.+)$");

    /** The invite that is currently waiting: who invited, whom the command is for, until when */
    private static String pendingFrom = "";
    private static String pendingTarget = "";
    private static long pendingUntil = 0L;

    private static final Map<String, Long> suggested = new HashMap<>();

    /** For this long after their word, someone counts for the invite key */
    static final long WRITER_WINDOW_MILLIS = 30_000L;
    /**
     * This many names go into one command. "/party Name1 Name2 ..." invites all of them at once (that is how it works on Hypixel); a chat line holds
     * about 250 characters, ten names of at most 16 characters each stay far below that. Whoever wrote beyond that waits for the
     * next press.
     */
    static final int INVITE_MAX = 10;
    private static final int WRITERS_MAX = 50;

    /** Who wrote the word, and when - for the invite key, in the order of writing */
    private record Writer(String name, long at) {
    }

    private static final Map<String, Writer> writers = new LinkedHashMap<>();
    private static boolean acceptWasDown = false;
    private static boolean inviteWasDown = false;

    private PartyInvites() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(PartyInvites::tick);
    }

    /** A chat line - with the component, because the invite's command is attached to its click */
    public static void onChatMessage(Component message, String plain) {
        if (plain == null || plain.isEmpty()) return;
        // The lines are cheap to check; only when one matches do work and output happen
        boolean maybeInvite = plain.contains("invited you to join");
        // If Hypixel sends the lines of an invite separately, the click is only in the second ("... to accept. Click here to join!")
        boolean maybeClick = pendingUntil > 0L && plain.contains("to accept");
        boolean maybeJoined = pendingUntil > 0L && plain.contains("You have joined");
        // Guild chat is read when the suggestion or the invite key needs the word
        ModConfig.PartyInvitesCategory party = ModConfig.INSTANCE.guild.party;
        boolean maybeGuild = plain.startsWith("Guild >") && (party.suggestInvites || party.hasInviteKey());
        if (!maybeInvite && !maybeClick && !maybeJoined && !maybeGuild) return;

        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        long now = System.currentTimeMillis();

        if (maybeClick && !maybeInvite && now < pendingUntil && now - (pendingUntil - INVITE_MILLIS) <= CLICK_FOLLOW_MILLIS) {
            String clicked = acceptTargetOf(message);
            if (clicked != null && !clicked.equalsIgnoreCase(pendingTarget)) {
                ShokiMod.LOGGER.info("[Party] the click of the invite names {}, not {}", clicked, pendingTarget);
                pendingTarget = clicked;
            }
        }

        for (String raw : plain.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;

            Matcher invite = INVITE.matcher(line);
            if (invite.matches()) {
                noteInvite(client, invite.group("name"), invite.group("leader"), acceptTargetOf(message), now);
                continue;
            }
            if (JOINED.matcher(line).matches()) {
                pendingUntil = 0L;
                continue;
            }
            if (maybeGuild) suggest(client, line, now);
        }
    }

    /** An invite has arrived: remember it, and - if a key is chosen - say which */
    private static void noteInvite(Minecraft client, String from, String leader, String clicked, long now) {
        // The click of the line is the source; if it is missing, the leader applies, and if there is none, the inviter
        String target = clicked != null ? clicked : (leader != null ? leader : from);
        pendingFrom = from;
        pendingTarget = target;
        pendingUntil = now + INVITE_MILLIS;
        ShokiMod.LOGGER.info("[Party] invite from {}, /party accept {} ({})", from, target, clicked != null ? "from the click" : "guessed");

        int key = acceptKey();
        if (key > 0) {
            chat(client, Component.literal("Press ").withStyle(ChatFormatting.WHITE)
                    .append(Component.literal(ShortcutHandler.keyName(key)).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD))
                    .append(Component.literal(" to accept the party invite of " + from).withStyle(ChatFormatting.WHITE)));
        }
    }

    /**
     * A word in guild chat: Whoever writes it is remembered for the invite key (30 seconds) and gets - if the suggestion is on -
     * an invite button.
     */
    private static void suggest(Minecraft client, String line, long now) {
        ModConfig.PartyInvitesCategory cfg = ModConfig.INSTANCE.guild.party;
        String trigger = cfg.inviteText == null ? "" : cfg.inviteText.trim();
        if (trigger.isEmpty()) return;

        Matcher m = GUILD_LINE.matcher(line);
        if (!m.matches()) return;
        String name = m.group("name");
        String text = m.group("text").trim();
        if (!text.equalsIgnoreCase(trigger)) return;
        if (name.equalsIgnoreCase(client.player.getName().getString())) return;

        // For the key: also in the Vanguard window and also without the suggestion - it listens to guild chat itself. Whoever writes
        // a second time moves to the end with the new time
        if (cfg.hasInviteKey()) remember(name, now);

        if (!cfg.suggestInvites) return;
        // In the window of the Vanguard call there is already a line for the plus, with the more fitting text
        if (text.equals("+") && VanguardGuildCall.windowOpen()) return;

        String key = name.toLowerCase(Locale.ROOT);
        Long last = suggested.get(key);
        if (last != null && now - last < SUGGEST_GAP_MILLIS) return;
        if (suggested.size() >= SUGGESTED_MAX) suggested.clear();
        suggested.put(key, now);

        String run = "/party invite " + name;
        Component click = Component.literal("[Click to invite " + name + "]")
                .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
                .withStyle(style -> style
                        .withClickEvent(new ClickEvent.RunCommand(run))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to run " + run))));
        // Chat (part 2) > Hide Clickable Hints: With the switch the button is missing, click and hover are on the whole line
        chat(client, com.shokiteufel.shokimod.chat.ClickableHints.attach(Component.literal(name + " wrote \"" + text + "\" in the guild chat ").withStyle(ChatFormatting.YELLOW), click));
    }

    /** Remembers a writer for the invite key; old entries drop out in the process */
    private static void remember(String name, long now) {
        prune(now);
        String key = name.toLowerCase(Locale.ROOT);
        // Re-insert instead of replace: Whoever writes again is at the back again (LinkedHashMap otherwise keeps the old position)
        writers.remove(key);
        if (writers.size() >= WRITERS_MAX) writers.remove(writers.keySet().iterator().next());
        writers.put(key, new Writer(name, now));
    }

    /** Throws out the writers whose word is more than 30 seconds old */
    private static void prune(long now) {
        writers.values().removeIf(w -> now - w.at() > WRITER_WINDOW_MILLIS);
    }

    /** Who has written the word in the last 30 seconds, in the order of writing. For the test */
    static List<String> writerNames(long now) {
        prune(now);
        List<String> names = new ArrayList<>();
        for (Writer w : writers.values()) names.add(w.name());
        return names;
    }

    /**
     * The name from the click of the line: Hypixel attaches the command "/party accept Name" to "Click here to join!". Null if the line carries
     * no such click.
     */
    static String acceptTargetOf(Component component) {
        if (component == null) return null;
        if (component.getStyle().getClickEvent() instanceof ClickEvent.RunCommand run) {
            Matcher m = ACCEPT_COMMAND.matcher(run.command().trim());
            if (m.matches()) return m.group("name");
        }
        for (Component sibling : component.getSiblings()) {
            String found = acceptTargetOf(sibling);
            if (found != null) return found;
        }
        return null;
    }

    // ---- The key ----

    /** The chosen key, a GLFW code; 0 means: none (a mouse button also counts as none here) */
    private static int acceptKey() {
        ModConfig.PartyInvitesCategory c = ModConfig.INSTANCE.guild.party;
        return c.hasAcceptKey() ? c.acceptKey : 0;
    }

    /** The chosen invite key, a GLFW code; 0 means: none */
    private static int inviteKey() {
        ModConfig.PartyInvitesCategory c = ModConfig.INSTANCE.guild.party;
        return c.hasInviteKey() ? c.inviteKey : 0;
    }

    private static void tick(Minecraft client) {
        int acceptKey = acceptKey();
        int inviteKey = inviteKey();
        boolean acceptDown = acceptKey > 0 && ShortcutHandler.isDown(acceptKey);
        boolean inviteDown = inviteKey > 0 && ShortcutHandler.isDown(inviteKey);
        if (client.player == null) {
            // The state of the keys keeps being tracked outside as well, so that a held key does not count as a press on entering
            acceptWasDown = acceptDown;
            inviteWasDown = inviteDown;
            return;
        }
        // Only if the game holds the mouse and is in the foreground: Whoever is typing in chat triggers nothing
        boolean canFire = client.mouseHandler.isMouseGrabbed() && client.isWindowActive();
        boolean fireAccept = acceptDown && !acceptWasDown && canFire;
        boolean fireInvite = inviteDown && !inviteWasDown && canFire;
        acceptWasDown = acceptDown;
        inviteWasDown = inviteDown;

        long now = System.currentTimeMillis();
        if (fireAccept) accept(client, now);
        if (fireInvite) inviteWriters(client, now);
    }

    /**
     * The invite key was pressed: invite everyone who has written the word in the last 30 seconds into the party - one command
     * "/party Name1 Name2 ...". Whoever is invited is forgotten: A second press does not invite them again, unless they write
     * the word anew.
     */
    static void inviteWriters(Minecraft client, long now) {
        if (client.getConnection() == null || client.player == null) return;
        prune(now);
        String trigger = ModConfig.INSTANCE.guild.party.inviteText == null ? "" : ModConfig.INSTANCE.guild.party.inviteText.trim();
        if (writers.isEmpty()) {
            chat(client, Component.literal("Nobody wrote \"" + trigger + "\" in the guild chat in the last 30 seconds.").withStyle(ChatFormatting.GRAY));
            return;
        }

        List<String> names = new ArrayList<>();
        for (Writer w : writers.values()) {
            if (names.size() >= INVITE_MAX) break;
            names.add(w.name());
        }
        for (String name : names) writers.remove(name.toLowerCase(Locale.ROOT));

        String command = "party " + String.join(" ", names);
        ShokiMod.LOGGER.info("[Party] inviting the writers of \"{}\": /{}", trigger, command);
        client.getConnection().sendCommand(command);

        String more = writers.isEmpty() ? "" : " " + writers.size() + " more are waiting - press again.";
        chat(client, Component.literal("Inviting " + String.join(", ", names) + " (wrote \"" + trigger + "\" in the last 30 seconds)." + more)
                .withStyle(ChatFormatting.WHITE));
    }

    /** The key was pressed: accept the waiting invite - or say that none is waiting */
    static void accept(Minecraft client, long now) {
        if (client.getConnection() == null || client.player == null) return;
        if (pendingTarget.isEmpty() || now > pendingUntil) {
            chat(client, Component.literal("No party invite waiting.").withStyle(ChatFormatting.GRAY));
            return;
        }
        String command = "party accept " + pendingTarget;
        String from = pendingFrom;
        // Forget before sending: a second press does not send again
        pendingUntil = 0L;
        pendingTarget = "";
        ShokiMod.LOGGER.info("[Party] accepting: /{}", command);
        client.getConnection().sendCommand(command);
        chat(client, Component.literal("Accepting the party invite of " + from + ".").withStyle(ChatFormatting.WHITE));
    }

    /** The waiting invite, if it is still valid - null otherwise. For the test */
    static String pendingCommand(long now) {
        return pendingTarget.isEmpty() || now > pendingUntil ? null : "party accept " + pendingTarget;
    }

    /** Forget everything - for the test and on world change */
    public static void reset() {
        pendingFrom = "";
        pendingTarget = "";
        pendingUntil = 0L;
        suggested.clear();
        writers.clear();
        acceptWasDown = false;
        inviteWasDown = false;
    }

    private static void chat(Minecraft client, Component text) {
        if (client.player == null) return;
        client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA).append(text));
    }
}
