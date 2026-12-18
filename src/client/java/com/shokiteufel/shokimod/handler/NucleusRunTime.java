package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ModConfig;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Mining > Nucleus runs > Run time: how long a Crystal Nucleus run took, from one loot bundle to the next (user request, 18 December).
 *
 * A run ends with the heading "CRYSTAL NUCLEUS LOOT BUNDLE" in chat, the same line the loot is read from ({@code RareLootParser}). The time between two of them is the run.
 * Anything over ten minutes is not a run but a break and is neither shown nor saved; the first bundle after starting the game has nothing to count from. The clock goes on across
 * lobbies, because a run often leads through several.
 *
 * As with the slayers ({@link SlayerKillStats}): the line names a new personal best and the rank, and {@code /shoki topnucleusrun} shows the three fastest runs. Only the
 * 25 fastest are kept, not 500.
 */
public final class NucleusRunTime {

    private static final String BUNDLE = "CRYSTAL NUCLEUS LOOT BUNDLE";
    /** Longer than this is not shown and not saved */
    static final long MAX_MILLIS = 10L * 60_000L;
    /** Faster than this no run is: the same heading twice */
    static final long MIN_MILLIS = 10_000L;
    static final int KEEP = 25;
    static final int TOP_COUNT = 3;

    private static long lastBundleAt = 0L;

    private NucleusRunTime() {
    }

    // ------------------------------------------------------------------ pure

    static boolean isBundle(String plain) {
        return plain != null && plain.trim().equalsIgnoreCase(BUNDLE);
    }

    /** The time of the run that ends now, or -1 if there is none to show: no bundle before, a break, or the same heading again */
    static long runMillis(long lastBundleAt, long now) {
        if (lastBundleAt <= 0L) return -1L;
        long millis = now - lastBundleAt;
        return millis >= MIN_MILLIS && millis <= MAX_MILLIS ? millis : -1L;
    }

    /** Inserts the time; the list stays ascending and at most {@link #KEEP} long */
    static SlayerKillStats.Standing record(List<Long> times, long millis) {
        SlayerKillStats.Standing standing = SlayerKillStats.record(times, millis);
        while (times.size() > KEEP) times.remove(times.size() - 1);
        return new SlayerKillStats.Standing(standing.rank(), Math.min(standing.total(), KEEP), standing.best(), standing.previous());
    }

    /** The line without colours: "Nucleus run: 4m 12,30Sec  !!NEW PERSONAL BEST!!  (Rank #1 of 7)", otherwise with the best time behind it */
    static String line(long millis, SlayerKillStats.Standing standing, Locale locale) {
        StringBuilder out = new StringBuilder("Nucleus run: ").append(SlayerKillStats.format(millis, locale));
        if (standing.best()) out.append("  ").append(SlayerKillStats.BEST_TEXT);
        else if (standing.previous() >= 0L) out.append("  (Best: ").append(SlayerKillStats.format(standing.previous(), locale)).append(')');
        return out.append("  (").append(rankText(standing)).append(')').toString();
    }

    /** "Rank #3 of 12"; a run slower than all the kept ones has no rank */
    static String rankText(SlayerKillStats.Standing standing) {
        return standing.rank() > KEEP ? "not in your top " + KEEP : SlayerKillStats.rankText(standing);
    }

    /** "Nucleus run: #1 3m 58,10Sec  #2 4m 02,00Sec  #3 4m 12,30Sec" */
    static String topLine(List<Long> times, Locale locale) {
        StringBuilder out = new StringBuilder("Nucleus run:");
        for (int i = 0; i < Math.min(TOP_COUNT, times.size()); i++) {
            out.append(i == 0 ? " " : "  ").append('#').append(i + 1).append(' ').append(SlayerKillStats.format(times.get(i), locale));
        }
        return out.toString();
    }

    // ------------------------------------------------------------------ now

    private static List<Long> times() {
        ModConfig.NucleusRunsCategory c = ModConfig.INSTANCE.mining.nucleus;
        if (c.runTimes == null) c.runTimes = new ArrayList<>();
        return c.runTimes;
    }

    private static MutableComponent prefix() {
        return Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA);
    }

    /** A chat line, without colour codes */
    public static void onChatMessage(String plain) {
        if (!isBundle(plain)) return;
        long now = System.currentTimeMillis();
        long millis = runMillis(lastBundleAt, now);
        // The same heading again within seconds is the same bundle: the clock stays where it was
        if (lastBundleAt > 0L && now - lastBundleAt < MIN_MILLIS) return;
        lastBundleAt = now;
        if (millis < 0L) return;

        Locale locale = Locale.getDefault(Locale.Category.FORMAT);
        SlayerKillStats.Standing standing = record(times(), millis);
        ModConfig.INSTANCE.saveNow();
        ShokiMod.LOGGER.info("[Mining] {}", line(millis, standing, locale));
        Minecraft client = Minecraft.getInstance();
        if (!ModConfig.INSTANCE.mining.nucleus.runTime || client == null || client.player == null) return;

        MutableComponent out = prefix().append(Component.literal("Nucleus run: ").withStyle(ChatFormatting.AQUA))
                .append(Component.literal(SlayerKillStats.format(millis, locale)).withStyle(ChatFormatting.GREEN));
        if (standing.best()) {
            out.append(Component.literal("  " + SlayerKillStats.BEST_TEXT).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        } else if (standing.previous() >= 0L) {
            out.append(Component.literal("  (Best: " + SlayerKillStats.format(standing.previous(), locale) + ")").withStyle(ChatFormatting.GRAY));
        }
        out.append(Component.literal("  (" + rankText(standing) + ")").withStyle(ChatFormatting.GRAY));
        client.player.sendSystemMessage(out);
    }

    /** {@code /shoki topnucleusrun}: the three fastest runs */
    public static void showTop() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        List<Long> times = times();
        if (times.isEmpty()) {
            client.player.sendSystemMessage(prefix().append(Component.literal("No Nucleus run times yet - a run counts from one loot bundle to the next, up to 10 minutes.")
                    .withStyle(ChatFormatting.GRAY)));
            return;
        }
        Locale locale = Locale.getDefault(Locale.Category.FORMAT);
        MutableComponent out = prefix().append(Component.literal("Nucleus run:").withStyle(ChatFormatting.AQUA));
        for (int i = 0; i < Math.min(TOP_COUNT, times.size()); i++) {
            out.append(Component.literal("  #" + (i + 1) + " ").withStyle(ChatFormatting.GRAY))
                    .append(Component.literal(SlayerKillStats.format(times.get(i), locale)).withStyle(i == 0 ? ChatFormatting.GOLD : ChatFormatting.GREEN));
        }
        client.player.sendSystemMessage(out);
    }
}
