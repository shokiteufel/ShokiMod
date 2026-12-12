package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.NpcDayLimitCategory;
import com.shokiteufel.shokimod.data.ModConfig.NpcNumberFormat;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The NPC Daily Limit Tracker: how much one has sold to NPCs today, measured against the limit of 500 million coins per day.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, "NPC Daily Limit Tracker"). The rule comes from there - counting is done from the chat line
 * "You sold Evergreen Chip x64 for 9,600,000 Coins!", the day changes at midnight GMT - and the display 400k/500m (short) or
 * 400,000/500,000,000 (long). The implementation is our own work: Java, the counter is kept in the settings file, it is saved at most
 * once per minute, and shortening truncates instead of rounding (499,999,999 is shown as 499.9m, not as 500m - that would be an
 * edge case that does not exist yet).
 *
 * <p>Unlike in SkyHanni, the counter belongs to the player and not to the profile: whether Hypixel counts the limit per profile or per account has
 * not been observed here.
 */
public final class NpcDayLimit {

    /** How much an NPC buys in total per day */
    public static final long DAILY_LIMIT = 500_000_000L;

    private static final Pattern SOLD = Pattern.compile("^You sold .+ for ([\\d,]+) Coins!$");
    private static final long SAVE_EVERY_MILLIS = 60_000L;

    private static boolean dirty = false;
    private static long savedAt = 0L;

    private NpcDayLimit() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(NpcDayLimit::tick);
    }

    /** The coins of a sale line, or -1 if the line is not one (color codes are already removed) */
    static long parseSale(String plain) {
        if (plain == null) return -1L;
        Matcher m = SOLD.matcher(plain.trim());
        if (!m.matches()) return -1L;
        try {
            return Long.parseLong(m.group(1).replace(",", ""));
        } catch (NumberFormatException e) {
            return -1L;
        }
    }

    /** Today according to GMT, in days since 1970 */
    static long today() {
        return LocalDate.now(ZoneOffset.UTC).toEpochDay();
    }

    /** What was sold today. If the counter belongs to a different day, it starts at zero here */
    static long soldToday(NpcDayLimitCategory c, long epochDay) {
        if (c.gmtEpochDay != epochDay) {
            c.gmtEpochDay = epochDay;
            c.soldCoins = 0L;
        }
        return c.soldCoins;
    }

    /** Add a sale sum */
    static void add(NpcDayLimitCategory c, long coins, long epochDay) {
        soldToday(c, epochDay);
        c.soldCoins += coins;
    }

    /** What is still left up to the limit, never below zero */
    static long remaining(long sold) {
        return Math.max(0L, DAILY_LIMIT - sold);
    }

    /** Whole units and one decimal place, truncated, without ".0": 1500 becomes 1.5, 400000 becomes 400 */
    private static String unit(long coins, long unit) {
        long whole = coins / unit;
        long tenth = (coins % unit) * 10 / unit;
        return tenth == 0 ? Long.toString(whole) : whole + "." + tenth;
    }

    /** 400k, 12.3m, 1.5b - or the number if it is below a thousand */
    static String shorten(long coins) {
        if (coins >= 1_000_000_000L) return unit(coins, 1_000_000_000L) + "b";
        if (coins >= 1_000_000L) return unit(coins, 1_000_000L) + "m";
        if (coins >= 1_000L) return unit(coins, 1_000L) + "k";
        return Long.toString(coins);
    }

    static String format(long coins, NpcNumberFormat format) {
        if (format == NpcNumberFormat.LONG) return NumberFormat.getIntegerInstance(Locale.US).format(coins);
        return shorten(coins);
    }

    /** The line in the box: "400k/500m", the numbers in gold, the slash white */
    static String line(long sold, NpcNumberFormat format) {
        return "§6" + format(sold, format) + "§f/§6" + format(DAILY_LIMIT, format);
    }

    /** The line for the box, with the current state */
    public static String hudLine() {
        NpcDayLimitCategory c = ModConfig.INSTANCE.misc.npcLimit;
        return line(soldToday(c, today()), c.numberFormat);
    }

    /** A chat line (without color codes): if it is a sale to an NPC, it goes into the total */
    public static void onChatMessage(String plain) {
        if (!FeatureGate.npcDayLimit() || !GameState.Server.isSkyblock()) return;
        long coins = parseSale(plain);
        if (coins <= 0L) return;
        add(ModConfig.INSTANCE.misc.npcLimit, coins, today());
        dirty = true;
    }

    private static void tick(Minecraft client) {
        if (!dirty) return;
        long now = System.currentTimeMillis();
        // Write at most once per minute - a burst of sales brings many lines in a row
        if (now - savedAt >= SAVE_EVERY_MILLIS) {
            dirty = false;
            savedAt = now;
            ModConfig.INSTANCE.saveNow();
        }
    }
}
