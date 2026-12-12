package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.GameState;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A Vanguard shaft calls the guild: "Vanguard + if you want".
 *
 * Whoever replies to it in guild chat with a plus wants to come along. For that message there is
 * then a line with a click that invites them to the party - but only for a while
 * after the call, so that a plus from earlier no longer gets a button.
 */
public final class VanguardGuildCall {

    /** Plus signs count for this long after the call */
    private static final long WINDOW_MILLIS = 30_000L;
    private static final String TEXT = "Vanguard!!! schreibt \"+\" wenn ihr wollt";
    /**
     * This long after your own portal find, a Vanguard shaft counts as your own.
     *
     * Whoever is pulled into someone else's shaft has not found a portal - and should not call the
     * guild for a shaft that does not belong to them. The find appears in chat:
     * "WOW! You found a Glacite Mineshaft portal!". Only a few seconds pass between find and entering
     * (25 seconds apply).
     */
    private static final long OWN_PORTAL_MILLIS = 25_000L;
    private static final Pattern PORTAL_FOUND = Pattern.compile("^WOW! You found a Glacite Mineshaft portal");
    private static long portalFoundAt = 0L;

    /** "Guild > [MVP+] Name [Rank]: +" - rank and title are optional */
    private static final Pattern PLUS = Pattern.compile(
            "^Guild > (?:\\[[^\\]]+\\]\\s*)?(?<name>[A-Za-z0-9_]{1,16})(?:\\s*\\[[^\\]]+\\])?:\\s*\\+\\s*$");

    private static long windowUntil = 0L;
    /** The shaft for which a call has already been made */
    private static String calledFor = "";
    private static final java.util.Set<String> invited = new java.util.HashSet<>();

    private VanguardGuildCall() {
    }

    /** Is the window after a Vanguard call currently running? Then a plus in guild chat already has its own line there */
    public static boolean windowOpen() {
        return System.currentTimeMillis() <= windowUntil;
    }

    /** The shaft has a Vanguard corpse: call the guild once per shaft */
    public static void onVanguardShaft() {
        if (!ModConfig.INSTANCE.mining.mineshaft.vanguardGuildCall) return;
        String shaft = GameState.Server.id;
        if (shaft == null || shaft.isBlank() || shaft.equals(calledFor)) return;
        if (System.currentTimeMillis() - portalFoundAt > OWN_PORTAL_MILLIS) {
            // Not your own portal: pulled in by someone else
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getConnection() == null) return;

        calledFor = shaft;
        portalFoundAt = 0L;
        windowUntil = System.currentTimeMillis() + WINDOW_MILLIS;
        invited.clear();
        ShokiMod.LOGGER.info("[Mining] telling the guild: {}", TEXT);
        client.getConnection().sendCommand("gc " + TEXT);
    }

    /** A plus in guild chat, as long as the call is fresh, gets the invite button */
    public static void onChatMessage(String plain) {
        if (plain == null) return;
        if (PORTAL_FOUND.matcher(plain.trim()).find()) {
            portalFoundAt = System.currentTimeMillis();
            return;
        }
        if (System.currentTimeMillis() > windowUntil) return;
        Matcher m = PLUS.matcher(plain.trim());
        if (!m.matches()) return;

        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        String name = m.group("name");
        if (name.equalsIgnoreCase(client.player.getName().getString())) return;
        // Whoever writes a plus twice does not get a second line
        if (!invited.add(name.toLowerCase(java.util.Locale.ROOT))) return;

        String run = "/party invite " + name;
        Component click = Component.literal("[Click to invite " + name + "]")
                .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
                .withStyle(style -> style
                        .withClickEvent(new ClickEvent.RunCommand(run))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to run " + run))));
        // Chat (part 2) > Hide Clickable Hints: with the switch the button is missing, click and hover are on the whole line
        client.player.sendSystemMessage(com.shokiteufel.shokimod.chat.ClickableHints.attach(Component.literal("[ShokiMod] ")
                .withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal(name + " wants to join the Vanguard shaft ")
                        .withStyle(ChatFormatting.YELLOW)), click));
    }
}
