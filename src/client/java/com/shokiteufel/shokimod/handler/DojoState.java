package com.shokiteufel.shokimod.handler;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dojo on the Crimson Isle (Master Tao): are you standing in the arena, and which test is running? All helpers of the "Dojo" tab ask here.
 *
 * The knowledge comes only from the chat (idea and lines from Skyblocker, DojoManager): Master Tao's start line opens the arena, the line "Test of ... OBJECTIVES"
 * names the test, "CHALLENGE COMPLETED" or "CHALLENGE FAILED" ends it. A world change resets everything. Neither the tab list nor location detection is
 * needed - the dojo helpers do not make the mod more expensive.
 *
 * The evaluation of the lines is pure (testable without the game); only the log writes.
 */
public final class DojoState {

    /** The seven tests of Master Tao; NONE = none (or one that the mod does not know) */
    public enum Challenge {
        NONE, FORCE, STAMINA, MASTERY, DISCIPLINE, SWIFTNESS, CONTROL, TENACITY;

        /** The test for the word in "Test of Force OBJECTIVES"; NONE if it is none of the seven */
        static Challenge named(String word) {
            if (word == null) return NONE;
            String key = word.trim().toUpperCase(Locale.ROOT);
            for (Challenge c : values()) {
                if (c != NONE && c.name().equals(key)) return c;
            }
            return NONE;
        }
    }

    /** The line with which Master Tao brings the player into the arena (without color codes) */
    static final String START_LINE = "[NPC] Master Tao: Ahhh, here we go! Let's get you into the Arena.";
    private static final Pattern TEST_OF = Pattern.compile("^\\s*Test of (\\w+) OBJECTIVES\\s*$");
    private static final Pattern FINISHED = Pattern.compile("^\\s*CHALLENGE (?:COMPLETED|FAILED)\\s*$");

    private static boolean inArena = false;
    private static Challenge challenge = Challenge.NONE;
    /** Counts up when the arena or the test changes: whoever remembers entity numbers (Force) clears its list as soon as the number is a different one */
    private static int generation = 0;

    private DojoState() {
    }

    /** The number that becomes a different one at every start and end of arena and test */
    public static int generation() {
        return generation;
    }

    /** Are you standing in the arena (start line seen, end not yet)? */
    public static boolean inArena() {
        return inArena;
    }

    /** The running test; NONE as long as none has been named or you are not in the arena */
    public static Challenge challenge() {
        return challenge;
    }

    /** Forget everything: on world change and when no dojo helper is on any more */
    public static void reset() {
        // Without a change the number stays (reset runs on every chat line as long as no helper is on)
        if (inArena || challenge != Challenge.NONE) generation++;
        inArena = false;
        challenge = Challenge.NONE;
    }

    // ------------------------------------------------------------------ Reading lines (pure)

    /** Is this Master Tao's line that opens the arena? */
    static boolean isStart(String line) {
        return line != null && START_LINE.equals(line.trim());
    }

    /** The test that a line "Test of ... OBJECTIVES" names; null if the line is not such a line, NONE for an unknown word */
    static Challenge challengeIn(String line) {
        if (line == null) return null;
        Matcher m = TEST_OF.matcher(line);
        return m.matches() ? Challenge.named(m.group(1)) : null;
    }

    /** Does this line end the test ("CHALLENGE COMPLETED" or "CHALLENGE FAILED")? */
    static boolean isFinished(String line) {
        return line != null && FINISHED.matcher(line).matches();
    }

    /**
     * Read a chat line (without color codes). As in Skyblocker: only a line after the start line names the test, and it applies until it ends - a second
     * "Test of" line in the middle of the test changes nothing.
     */
    public static void onChatMessage(String line) {
        if (line == null) return;
        if (isStart(line)) {
            inArena = true;
            challenge = Challenge.NONE;
            generation++;
            com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Dojo] arena entered");
            return;
        }
        if (!inArena) return;
        if (isFinished(line)) {
            com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Dojo] challenge over ({})", challenge);
            reset();
            return;
        }
        if (challenge != Challenge.NONE) return;
        Challenge found = challengeIn(line);
        if (found != null && found != Challenge.NONE) {
            challenge = found;
            generation++;
            com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Dojo] Test of {} started", found);
        }
    }
}
