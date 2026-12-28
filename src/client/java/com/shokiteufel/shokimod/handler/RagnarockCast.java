package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The cast of the Ragnarock, large on the screen (Misc > Ragnarock cast timer).
 *
 * The game counts it only in the action bar: "CASTING IN 3s", 2s, 1s, then "CASTING". Damage ends it with "CANCELLED" there or with a line in chat. The countdown runs on
 * between the seconds of the bar, so tenths can be shown.
 */
public final class RagnarockCast {

    private static final Pattern COUNTING = Pattern.compile("CASTING IN (\\d+)s?");
    private static final long BUFF_MS = 10_000L, CANCELLED_MS = 1_500L;

    /** The text to show and whether it is bad news; null while there is nothing to show */
    public record Shown(String text, boolean cancelled) {
    }

    private static int second;
    private static long castEnd, buffEnd, cancelledEnd;

    private RagnarockCast() {
    }

    /** The action bar without color codes */
    public static void onActionBar(String plain) {
        if (!FeatureGate.ragnarockCast() || !GameState.Server.isSkyblock()) return;
        read(plain, System.currentTimeMillis());
    }

    public static void onChatMessage(String plain) {
        if (FeatureGate.ragnarockCast() && plain != null && plain.startsWith("Ragnarock was cancelled")) cancel(System.currentTimeMillis());
    }

    static void read(String plain, long now) {
        Matcher m = COUNTING.matcher(plain);
        if (m.find()) {
            int left = Integer.parseInt(m.group(1));
            // The same second stands in the bar for a while: only a new one moves the end
            if (left != second || now >= castEnd) castEnd = now + left * 1000L;
            second = left;
            buffEnd = 0;
            cancelledEnd = 0;
        } else if (second > 0 && plain.contains("CANCELLED")) {
            cancel(now);
        } else if (second > 0 && plain.contains("CASTING")) {
            second = 0;
            castEnd = 0;
            buffEnd = now + BUFF_MS;
        }
    }

    private static void cancel(long now) {
        second = 0;
        castEnd = 0;
        buffEnd = 0;
        cancelledEnd = now + CANCELLED_MS;
    }

    public static void clear() {
        second = 0;
        castEnd = buffEnd = cancelledEnd = 0;
    }

    public static Shown shown(long now) {
        if (now < cancelledEnd) return new Shown("Ragnarock CANCELLED", true);
        if (now < buffEnd) return new Shown("Ragnarock active " + seconds(buffEnd - now), false);
        // The last second can run out before the bar says "CASTING": it stays at zero for a moment
        if (second > 0 && now < castEnd + 1_000L) return new Shown("Casting in " + seconds(Math.max(0, castEnd - now)), false);
        return null;
    }

    private static String seconds(long ms) {
        return String.format(Locale.ROOT, "%.1fs", ms / 1000.0);
    }
}
