package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.scanner.CorpseKeys;
import com.shokiteufel.shokimod.scanner.MineshaftState;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the keys of a looted corpse cost - going by the chat, not by the inventory.
 *
 * Earlier version: a key that disappeared from the inventory counted as used up. But the
 * corpse opens a window, and with a window open the mod does not compare the inventory -
 * so Umber, Tungsten and Skeleton Keys often went uncounted. SkyHanni does it as done here: a
 * corpse that pours out its loot ("UMBER CORPSE LOOT!" ... line of dashes) has cost its
 * key, unless the Resourceful perk saved it. Lapis needs none.
 */
public final class CorpseKeyCost {

    private static final Pattern START = Pattern.compile("^(?<type>LAPIS|TUNGSTEN|UMBER|VANGUARD) CORPSE LOOT!");
    private static final Pattern END = Pattern.compile("^▬{20,}$");
    private static final Pattern SAVED = Pattern.compile(
            "^LUCKY! Your Resourceful perk saved your key from being consumed!");
    /** For this long after booking, a late rescue message can still take it back */
    private static final long SAVE_WINDOW_MILLIS = 5_000L;

    private static boolean inLoot = false;
    private static String type = "";
    /** The rescue came before the loot had ended (or shortly before) */
    private static long savedAt = 0L;
    private static String lastKey = null;
    private static long lastKeyAt = 0L;

    private CorpseKeyCost() {
    }

    public static void onChatMessage(String plain) {
        if (plain == null) return;
        String line = plain.trim();

        Matcher start = START.matcher(line);
        if (start.find()) {
            inLoot = true;
            type = start.group("type");
            return;
        }

        if (SAVED.matcher(line).find()) {
            long now = System.currentTimeMillis();
            if (lastKey != null && now - lastKeyAt < SAVE_WINDOW_MILLIS) {
                // The loot had already been booked: the rescue came afterwards
                ProfitTracker.keyRefunded(lastKey, 1);
                MineshaftProfit.keyRefunded(lastKey, 1);
                lastKey = null;
            } else {
                savedAt = now;
            }
            return;
        }

        if (inLoot && END.matcher(line).find()) {
            inLoot = false;
            String key = CorpseKeys.keyFor(type);
            type = "";
            if (key == null || !MineshaftState.inMineshaft()) return;

            long now = System.currentTimeMillis();
            if (savedAt > 0L && now - savedAt < SAVE_WINDOW_MILLIS) {
                savedAt = 0L;
                ShokiMod.LOGGER.info("[Profit] {} saved by Resourceful - no cost", key);
                return;
            }
            savedAt = 0L;
            lastKey = key;
            lastKeyAt = now;
            ProfitTracker.keySpent(key, 1);
            MineshaftProfit.keySpent(key, 1);
        }
    }
}
