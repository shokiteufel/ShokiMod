package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The drill has only little fuel left: a chat line with a click to refuel.
 *
 * Hypixel writes "Your Auspicious Divan's Drill has 50% fuel remaining!". This is followed by a
 * line with {@code [Refuel ...]}; the click gets the missing Oil Barrels from the sack
 * ({@code /gfs OIL_BARREL 5}), waits one second and then calls Jotraeline
 * ({@code /call jotraeline}), who fills the drill (see {@link CommandSequence}).
 *
 * The calculation as stated by the user: a tank holds 100,000 fuel, an Oil Barrel refills 10,000
 * - that is, ten percentage points. At 50% there are 50,000 missing, that is 5 barrels. It is rounded down: one
 * barrel too many would overflow and be lost. At 95% no whole barrel is needed, so no line comes.
 *
 * The click leads to {@code /shoki refuel}, not to the commands themselves: the amount is stored in the mod, not in
 * the line, and a second click on the same line does not fetch barrels again.
 */
public final class DrillRefuel {

    /** The command that the chat line runs */
    public static final String CLICK_COMMAND = "/shoki refuel";

    /** "Your Auspicious Divan's Drill has 50% fuel remaining!" - the drill's name varies, so does the percentage */
    private static final Pattern LOW = Pattern.compile(
            "^Your (?<drill>.+?) has (?<percent>\\d{1,3})% fuel remaining!$");

    /** This much fuel the tank holds, and this much an Oil Barrel refills (as stated by the user) */
    static final int TANK_FUEL = 100_000;
    static final int BARREL_FUEL = 10_000;
    static final String BARREL_ID = "OIL_BARREL";
    /** Who refuels the drill: the Abiphone contact, called with /call */
    static final String CONTACT = "jotraeline";

    /** What the click fetches: the drill, its level and the number of barrels */
    record Refill(String drill, int percent, int barrels) {
    }

    private static Refill pending = null;

    private DrillRefuel() {
    }

    /** How many whole barrels fit into the tank when it is at {@code percent} percent. Rounded down; 0 means: not worth it */
    static int barrels(int percent) {
        if (percent < 0 || percent >= 100) return 0;
        long missing = (long) TANK_FUEL * (100 - percent) / 100;
        return (int) (missing / BARREL_FUEL);
    }

    /** Recognize the message "Your X has N% fuel remaining!" - or null */
    static Refill parse(String plain) {
        if (plain == null) return null;
        Matcher m = LOW.matcher(plain.trim());
        if (!m.matches()) return null;
        int percent = Integer.parseInt(m.group("percent"));
        int barrels = barrels(percent);
        if (barrels <= 0) return null;
        return new Refill(m.group("drill").trim(), percent, barrels);
    }

    /** The commands that the click runs: first fetch the barrels, then call (the sequence puts one second in between) */
    static List<String> commands(Refill refill) {
        return List.of("gfs " + BARREL_ID + " " + refill.barrels(), "call " + CONTACT);
    }

    /** A chat line, without color codes */
    public static void onChatMessage(String plain) {
        if (!FeatureGate.drillRefuel() || !GameState.Server.isSkyblock()) return;
        Refill refill = parse(plain);
        if (refill == null) return;
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;

        pending = refill;
        ShokiMod.LOGGER.info("[Mining] drill {} at {}% - offering {} barrels", refill.drill(), refill.percent(), refill.barrels());
        client.player.sendSystemMessage(message(refill));
    }

    /** "[Refuel: 5 Oil Barrels]" - the clickable part says right away how many are fetched */
    static String clickText(Refill refill) {
        return "[Refuel: " + refill.barrels() + (refill.barrels() == 1 ? " Oil Barrel]" : " Oil Barrels]");
    }

    /** The line: the level and the click */
    static Component message(Refill refill) {
        StringBuilder hover = new StringBuilder("Runs, one second apart:");
        for (String command : commands(refill)) hover.append("\n/").append(command);

        MutableComponent click = Component.literal(clickText(refill))
                .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
                .withStyle(style -> style
                        .withClickEvent(new ClickEvent.RunCommand(CLICK_COMMAND))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal(hover.toString()))));
        return Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal(refill.drill() + " at " + refill.percent() + "% fuel. ").withStyle(ChatFormatting.GOLD))
                .append(click);
    }

    /** The click: fetch barrels and call - once per line */
    public static void run() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        Refill refill = pending;
        if (refill == null) {
            client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                    .append(Component.literal("Nothing to refuel - that line was used already.").withStyle(ChatFormatting.GRAY)));
            return;
        }
        pending = null;
        ShokiMod.LOGGER.info("[Mining] refuelling {}: {}", refill.drill(), commands(refill));
        CommandSequence.enqueue(commands(refill));
    }

    /** Only for the tests */
    static void resetForTests() {
        pending = null;
    }
}
