package com.shokiteufel.shokimod.chat;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chat > Hide Far Deaths: the death message of a player you have not seen nearby (25 blocks) in the last 30 seconds is not
 * shown. Not in the Dungeon and not in Kuudra - the caller decides that.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, {@code PlayerDeathMessages}, {@code PlayerDeathManager}). The rules come from there: The line reads
 * " ☠ Name was killed by Ashfang." ("You" is myself); every second it is remembered who stands within 25 blocks; whoever has not been
 * seen for more than 30 seconds (or never), their death does not go into the chat. The implementation is our own work: Java; {@link ChatFilters} reads the players in the tick
 * and passes them in here, the rest (reading the line, clock, decision) runs without the game.
 */
final class FarDeathMessages {

    /** How long a seen player counts as "nearby" */
    static final long NEAR_MS = 30_000L;

    private static final Pattern DEATH = Pattern.compile(" ☠ (\\w+) (.+)");

    private final HashMap<String, Long> seen = new HashMap<>();

    void reset() {
        seen.clear();
    }

    /** The player is now nearby */
    void seen(String name, long now) {
        if (name != null) seen.put(name, now);
    }

    /** Throw away old entries so that the list does not grow */
    void prune(long now) {
        Iterator<Map.Entry<String, Long>> it = seen.entrySet().iterator();
        while (it.hasNext()) {
            if (now - it.next().getValue() > NEAR_MS * 2) it.remove();
        }
    }

    /** Is the line the death message of a player who was not nearby? */
    boolean hides(String line, long now) {
        if (!line.startsWith(" ☠ ")) return false;
        Matcher m = DEATH.matcher(line);
        if (!m.matches()) return false;
        String name = m.group(1);
        // " ☠ You fell into the void." - your own message always stays
        if (name.equals("You")) return false;
        Long last = seen.get(name);
        return last == null || now - last > NEAR_MS;
    }
}
