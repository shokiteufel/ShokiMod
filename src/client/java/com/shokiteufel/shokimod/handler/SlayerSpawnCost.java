package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.ScoreboardUtils;

import net.minecraft.client.Minecraft;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What it costs to start a slayer boss - calculated the way SkyHanni does it.
 *
 * The cost does not come as a chat line, only the purse in the sidebar goes down. So the
 * purse is watched: if it drops at the moment "SLAYER QUEST STARTED!" is in the chat,
 * that is the cost. The chat sometimes comes a tick before, sometimes after the sidebar, which is why
 * a drop shortly before or shortly after the line counts. No boss costs more than
 * 350,000 coins - larger deductions (a purchase, a throw) are discarded.
 *
 * With Auto Slayer, Hypixel takes the money from the bank and says so in chat:
 * "Took 1.9k coins from your bank for auto-slayer...".
 */
public final class SlayerSpawnCost {

    private static final long WINDOW_MILLIS = 1_500L;
    private static final long MAX_COST = 350_000L;
    private static final Pattern PURSE = Pattern.compile("^(?:Purse|Piggy):\\s*([\\d,]+)");
    private static final Pattern QUEST_START = Pattern.compile("^SLAYER QUEST STARTED!");
    private static final Pattern BANK = Pattern.compile(
            "^Took (?<coins>[\\d.,]+[kKmM]?) coins from your bank for auto-slayer");

    private static long purse = -1L;
    /** The last drop of the purse and when it was - in case the chat line only comes afterwards */
    private static long lastDrop = 0L;
    private static long lastDropAt = 0L;
    private static long questStartAt = 0L;

    private SlayerSpawnCost() {
    }

    /** Once per tick: read the purse in the sidebar */
    public static void tick(Minecraft client) {
        if (client == null || client.level == null || !ProfitTracker.enabled()) return;

        long now = readPurse(client);
        if (now < 0) return;
        long before = purse;
        purse = now;
        if (before < 0 || now >= before) return;

        long drop = before - now;
        long at = System.currentTimeMillis();
        // If the line has already come, the drop belongs to it; otherwise it is noted down for the line
        if (at - questStartAt <= WINDOW_MILLIS) {
            book(drop);
            questStartAt = 0L;
        } else {
            lastDrop = drop;
            lastDropAt = at;
        }
    }

    public static void onChatMessage(String plain) {
        if (plain == null || !ProfitTracker.enabled()) return;
        String line = plain.trim();
        if (QUEST_START.matcher(line).find()) {
            long at = System.currentTimeMillis();
            if (lastDrop > 0 && at - lastDropAt <= WINDOW_MILLIS) {
                book(lastDrop);
                lastDrop = 0L;
            } else {
                questStartAt = at;
            }
            return;
        }
        Matcher bank = BANK.matcher(line);
        if (bank.find()) book(Math.round(ItemValue.parseAmount(bank.group("coins"))));
    }

    private static void book(long coins) {
        if (coins <= 0 || coins > MAX_COST) {
            ShokiMod.LOGGER.info("[Profit] slayer spawn cost {} out of range - ignored", coins);
            return;
        }
        ProfitTracker.adjust(ProfitTracker.SPAWN_COINS, (int) -coins);
        ShokiMod.LOGGER.info("[Profit] slayer spawn cost -{}", coins);
    }

    /** The purse from the sidebar, or -1 */
    private static long readPurse(Minecraft client) {
        for (String raw : ScoreboardUtils.getSidebarLines(client)) {
            Matcher m = PURSE.matcher(ScoreboardUtils.stripColor(raw).trim());
            if (!m.find()) continue;
            try {
                return Long.parseLong(m.group(1).replace(",", ""));
            } catch (NumberFormatException e) {
                return -1L;
            }
        }
        return -1L;
    }
}
