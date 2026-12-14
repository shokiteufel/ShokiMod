package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.ItemValue;

import net.minecraft.client.Minecraft;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Guild / Party > Party > !sprofit: whoever writes "!sprofit" in the party chat gets the Session of the Profit Tracker posted there - total profit, profit per hour and how long the
 * Session has been active.
 *
 * The user's request (14.12.): "!sprofit - upper and lower case should not matter - with it you post the Total Profit / Profit/h and how many hours the Session is active from the
 * Session profit tracker into the party chat, and the command should only work via the party chat".
 *
 * Only a line of the party chat counts ("Party > [MVP+] Name: !sprofit"), and the message has to be the word alone. From the start only your own line triggers it; with "Answer party
 * members" a line of anyone in the party does. The answer always names the Session, whatever the panel is showing (Day, Total). A few seconds have to pass between two answers, so that
 * the mod cannot be made to flood the chat.
 */
public final class ProfitPartyCommand {

    static final String WORD = "!sprofit";
    static final long COOLDOWN_MILLIS = 5_000L;

    /** "Party > [MVP+] Name: text" - the rank is optional, between name and colon there may be a symbol of another mod */
    private static final Pattern PARTY_LINE = Pattern.compile("^Party > (?:\\[[^\\]]+\\]\\s*)?([A-Za-z0-9_]{1,16})[^:]{0,8}: (.*)$");

    private static long lastAnswer = 0L;

    private ProfitPartyCommand() {
    }

    /** Pure: who wrote the command in this line (without colour codes) - or null if it is not the command in the party chat */
    static String senderOf(String unformatted) {
        if (unformatted == null) return null;
        Matcher m = PARTY_LINE.matcher(unformatted.trim());
        if (!m.matches()) return null;
        return m.group(2).trim().toLowerCase(Locale.ROOT).equals(WORD) ? m.group(1) : null;
    }

    /** Pure: does a command of this sender count? Your own always, that of another only with "Answer party members" */
    static boolean counts(String sender, String self, boolean answerOthers) {
        if (sender == null) return false;
        return answerOthers || (self != null && sender.equalsIgnoreCase(self));
    }

    /** Pure: "2h 41m", "41m", "0m" */
    static String duration(long millis) {
        long minutes = Math.max(0L, millis) / 60_000L;
        long hours = minutes / 60L;
        return hours > 0 ? hours + "h " + (minutes % 60L) + "m" : minutes + "m";
    }

    /** Pure: the line that goes into the party chat. Without a running clock ({@code uptimeMillis} below one second) only the total */
    static String answer(double total, long uptimeMillis) {
        String text = "Session Profit: " + ItemValue.format(total);
        if (uptimeMillis < 1_000L) return text;
        double perHour = total / (uptimeMillis / 3_600_000d);
        return text + " | Profit/h: " + ItemValue.format(perHour) + " | Active: " + duration(uptimeMillis);
    }

    /**
     * Pure: the answer with the most valuable item of the Session behind it ("... | Top: x11 Emperor's Skull") - the user's request (14.12.): "the top 1 item from the Session tracker
     * should be posted along, x11 Emperor's Skull as an example". Without an item (nothing found yet, or no name) the answer stays as it is.
     */
    static String withTop(String answer, long count, String name) {
        if (name == null || count <= 0) return answer;
        String clean = name.replaceAll("§.", "").trim();
        return clean.isEmpty() ? answer : answer + " | Top: x" + count + " " + clean;
    }

    /** Every chat line, without colour codes */
    public static void onChatMessage(String unformatted) {
        var cfg =ModConfig.INSTANCE.guild.party;
        if (!cfg.sprofit ||unformatted == null || !unformatted.startsWith("Party >")) return;
        String sender = senderOf(unformatted);
        if (sender == null) return;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !counts(sender, client.player.getName().getString(), cfg.profitCommandOthers)) return;
        // Without the Profit Tracker there is no Session to report
        if (!ProfitTracker.enabled()) return;
        long now = System.currentTimeMillis();
        if (now - lastAnswer < COOLDOWN_MILLIS) return;
        lastAnswer = now;
        java.util.List<ProfitTracker.Row> rows = ProfitTracker.sessionRows();
        double total = 0;
        for (ProfitTracker.Row row : rows) total += row.value();
        String answer = answer(total, ProfitTracker.cfg().uptimeMillis);
        // The rows come sorted by value: the first one is the top item - if it is worth something at all
        ProfitTracker.Row top = rows.isEmpty() || rows.get(0).value() <= 0 ? null : rows.get(0);
        String text = top == null ? answer : withTop(answer, top.count(), top.name());
        // Not from inside the handling of the incoming line: the answer goes out with the next pass of the game
        client.execute(() -> PartyChat.send(client.getConnection(), text));
    }
}
