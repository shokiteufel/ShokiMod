package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.RareLootParser;
import com.shokiteufel.shokimod.data.RareLootParser.Drop;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the chat block of an opened corpse: heading "UMBER CORPSE LOOT!", below it "REWARDS" and one line per item, finally the line of dashes -
 * without Minecraft classes, so that it can be tested with sample lines.
 *
 * The format has been established since 2.1.13 from Schiggy's latest.log ({@link com.shokiteufel.shokimod.scanner.ItemChanges}, {@link CorpseKeyCost}: line of dashes, heading,
 * blank line, "REWARDS", one line per item - gemstones with a symbol before them, the amount as "x20" -, line of dashes) and matches what Skyblocker's
 * corpse tracker reads. The individual lines are read by {@link RareLootParser#parseBundleLine}, the same rule as in the Profit Tracker: so the same names and
 * IDs apply, and "+1 bonus drop!" and the HotM XP lines are not items.
 *
 * A block without a line of dashes at the end (the chat was interrupted) lapses after {@link #TIMEOUT_MS}, so that a line of dashes read later does not
 * add unrelated lines.
 */
final class CorpseReader {

    /** "UMBER CORPSE LOOT!" - with or without exclamation mark, the type first */
    private static final Pattern START = Pattern.compile("^(?<type>LAPIS|TUNGSTEN|UMBER|VANGUARD) CORPSE LOOT!?");
    /** The saving of the key by the Resourceful perk (this is also how {@link CorpseKeyCost} writes it) */
    private static final Pattern SAVED = Pattern.compile("^LUCKY! Your Resourceful perk saved your key from being consumed!");
    /** Lines from a chat in between are not loot */
    private static final String[] FOREIGN_PREFIXES = {"Party >", "Guild >", "Co-op >", "From ", "To "};

    /** How long a block may take until its line of dashes is there - the lines arrive a few ticks apart */
    static final long TIMEOUT_MS = 8_000L;
    static final int MAX_LINES = 60;

    /** The finished loot of a corpse. {@code saved}: the perk saved the key before the line of dashes came */
    record Loot(String type, List<Drop> drops, boolean saved) {
    }

    private boolean in = false;
    private String type = "";
    private final List<Drop> drops = new ArrayList<>();
    private long startAt = 0L;
    private int lines = 0;
    private boolean saved = false;

    /** Is a block currently open? */
    boolean active() {
        return in;
    }

    /** Is this the line "LUCKY! Your Resourceful perk saved your key ..."? */
    static boolean isSaved(String plain) {
        return plain != null && SAVED.matcher(plain.trim()).find();
    }

    /**
     * A chat line (without colour codes).
     *
     * @return the finished loot when the line of dashes at the end arrives; otherwise null
     */
    Loot feed(String plain, long now) {
        if (plain == null) return null;
        String line = plain.trim();

        Matcher start = START.matcher(line);
        if (start.find()) {
            // A new heading discards a block already started
            in = true;
            type = start.group("type");
            drops.clear();
            startAt = now;
            lines = 0;
            saved = false;
            return null;
        }
        if (!in) return null;
        if (now - startAt > TIMEOUT_MS || ++lines > MAX_LINES) {
            in = false;
            return null;
        }
        if (SAVED.matcher(line).find()) {
            saved = true;
            return null;
        }
        if (line.isEmpty()) return null;
        for (String prefix : FOREIGN_PREFIXES) {
            if (line.startsWith(prefix)) return null;
        }
        if (RareLootParser.isBundleEnd(line)) {
            in = false;
            return new Loot(type, List.copyOf(drops), saved);
        }
        Drop drop = RareLootParser.parseBundleLine(line);
        if (drop != null && drop.amount() > 0) drops.add(drop);
        return null;
    }

    /** Forget everything - after switching off and in the test */
    void reset() {
        in = false;
        drops.clear();
        lines = 0;
        saved = false;
    }
}
