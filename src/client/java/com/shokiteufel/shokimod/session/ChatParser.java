package com.shokiteufel.shokimod.session;

import com.shokiteufel.shokimod.data.Critters;
import com.shokiteufel.shokimod.data.Critters.Critter;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads from a chat line what has just happened.
 *
 * Patterns taken verbatim from crittermod's ChatParser. The chat is the only source that
 * also knows the group's catches - in the game itself the client sees nothing of them.
 */
public final class ChatParser {

    /** Amount before the name, such as "3x Rockmite Shard" */
    private static final Pattern SHARD_AMOUNT = Pattern.compile("(\\d[\\d,]*)x\\s+\\S");
    /** Who made the catch, from the LOOT SHARE line */
    private static final Pattern LOOT_SHARE_CATCHER =
            Pattern.compile("from\\s+(\\w{1,16})\\s+(?:catching|finding)\\b");
    private static final Pattern ATTEMPT =
            Pattern.compile("^You threw a Critter Capsule at the (.+)!$");
    private static final Pattern FAILED =
            Pattern.compile("^The (.+?) (?:escaped your Critter Capsule|dodged your critter capsule)\\b");
    private static final Pattern ENTERED =
            Pattern.compile("^(?:\\[[^]]+]\\s*)?(\\w{1,16}) entered Critter Safari!$");
    /**
     * Lines written by players. These have to be filtered out, otherwise
     * someone who writes "CAPTURE! Rockmite" into party chat counts as a catch.
     */
    private static final Pattern PLAYER_SAID = Pattern.compile(
            "^(?:Party|Guild|Officer|Co-op|Team|Friend) >.*"
                    + "|^(?:From|To) .*"
                    + "|^(?:\\[(?!NPC]|MOB])[^]]+]\\s*)?\\w{1,16}: .*");

    public enum Type { OWN_CATCH, SHARED_CATCH, ATTEMPT, FAILED, ENTERED_SAFARI }

    /**
     * @param catcher who caught it; null means yourself
     * @param shards  how many shards the line names
     */
    public record Event(Type type, Critter critter, String catcher, int shards, boolean sparkling) {
    }

    private ChatParser() {
    }

    public static boolean playerSaid(String line) {
        return PLAYER_SAID.matcher(line).matches();
    }

    /** Remove colour codes and an appended quantity */
    public static String clean(String raw) {
        String text = raw.replaceAll("§.", "").trim();
        text = text.replaceAll("\\s*(?:\\(\\s*[x×]?\\s*\\d+\\s*\\)|\\[\\s*[x×]?\\s*\\d+\\s*])$", "");
        return text.trim();
    }

    /**
     * @param selfName own player name, to tell your own Safari entry apart from that of others
     * @return the event, or null if the line has nothing to do with it
     */
    public static Event parse(String text, String selfName) {
        if (text.startsWith("CAPTURE!")) {
            Critter critter = Critters.findIn(text);
            if (critter == null) return null;
            return new Event(Type.OWN_CATCH, critter, null,
                    shardAmount(text), text.contains("SPARKLING"));
        }

        if (text.startsWith("LOOT SHARE!")) {
            Critter critter = Critters.findIn(text);
            if (critter == null) return null;
            Matcher catcher = LOOT_SHARE_CATCHER.matcher(text);
            if (!catcher.find()) return null;
            return new Event(Type.SHARED_CATCH, critter, catcher.group(1),
                    shardAmount(text), text.contains("SPARKLING"));
        }

        Matcher attempt = ATTEMPT.matcher(text);
        if (attempt.matches()) {
            Critter critter = Critters.byName(attempt.group(1));
            return critter == null ? null : new Event(Type.ATTEMPT, critter, null, 0, false);
        }

        Matcher failed = FAILED.matcher(text);
        if (failed.find()) {
            Critter critter = Critters.byName(failed.group(1));
            return critter == null ? null : new Event(Type.FAILED, critter, null, 0, false);
        }

        Matcher entered = ENTERED.matcher(text);
        if (entered.matches() && selfName != null && selfName.equals(entered.group(1))) {
            return new Event(Type.ENTERED_SAFARI, null, selfName, 0, false);
        }

        return null;
    }

    private static int shardAmount(String text) {
        Matcher matcher = SHARD_AMOUNT.matcher(text);
        if (!matcher.find()) return 1;
        try {
            return Integer.parseInt(matcher.group(1).replace(",", ""));
        } catch (NumberFormatException e) {
            return 1;
        }
    }
}
