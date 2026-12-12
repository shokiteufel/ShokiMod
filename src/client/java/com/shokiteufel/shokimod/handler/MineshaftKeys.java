package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.scanner.CorpseKeys;
import com.shokiteufel.shokimod.scanner.MiningState;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.ToIntFunction;

/**
 * On entering a Glacite Mineshaft: get the keys for the corpses out of the sack.
 *
 * If the tab list says that there are two Umber and one Tungsten corpse in the shaft, a chat line
 * with a click comes once per shaft: {@code [Get Keys from Sacks]}. The click
 * runs {@code /gfs UMBER_KEY 2} and {@code /gfs TUNGSTEN_KEY 1}, one second apart
 * (see {@link CommandSequence}).
 *
 * What is still to be fetched is what gets counted: whoever already has an Umber key in the inventory fetches only one for
 * two corpses. Lapis needs no key; Vanguard (Skeleton Key) was not
 * wanted and stays left out.
 *
 * The click leads to {@code /shoki sackkeys}, not to the commands themselves: what gets fetched is stored
 * in this class, not in the chat line, and the line applies only to the shaft in which it came
 * and only once - a second click fetches nothing twice.
 */
public final class MineshaftKeys {

    /** The command that the chat line runs */
    public static final String CLICK_COMMAND = "/shoki sackkeys";
    private static final String CLICK_TEXT = "[Get Keys from Sacks]";

    /** A key type in the shaft: how many corpses, how many keys one already has with them */
    record Need(String keyId, String label, int corpses, int carried) {
        int missing() {
            return Math.max(0, corpses - carried);
        }
    }

    /** The shaft for which the line has already come - once per shaft */
    private static String announcedFor = "";
    /** What the click fetches, and for which shaft */
    private static List<Need> pending = List.of();
    private static String pendingFor = "";

    private MineshaftKeys() {
    }

    /**
     * Which keys are needed in this shaft: Umber, then Tungsten - only the types that occur.
     * Open corpses count, not the already emptied ones: those need nothing anymore.
     */
    static List<Need> plan(List<MiningState.Corpse> found, ToIntFunction<String> carried) {
        int umber = 0;
        int tungsten = 0;
        for (MiningState.Corpse c : found) {
            String type = c.type().toLowerCase(Locale.ROOT);
            if (type.equals("umber")) umber += c.open();
            else if (type.equals("tungsten")) tungsten += c.open();
        }
        List<Need> out = new ArrayList<>(2);
        if (umber > 0) out.add(new Need("UMBER_KEY", "Umber", umber, carried.applyAsInt("UMBER_KEY")));
        if (tungsten > 0) out.add(new Need("TUNGSTEN_KEY", "Tungsten", tungsten, carried.applyAsInt("TUNGSTEN_KEY")));
        return out;
    }

    /** The commands that the click runs: one per type with missing keys, without slash */
    static List<String> commands(List<Need> plan) {
        List<String> out = new ArrayList<>(plan.size());
        for (Need need : plan) {
            if (need.missing() > 0) out.add("gfs " + need.keyId() + " " + need.missing());
        }
        return out;
    }

    /** "2 Umber, 1 Tungsten" - what lies in the shaft */
    static String corpsesText(List<Need> plan) {
        StringBuilder out = new StringBuilder();
        for (Need need : plan) {
            if (out.length() > 0) out.append(", ");
            out.append(need.corpses()).append(' ').append(need.label());
        }
        return out.toString();
    }

    /** "1 Umber" - what one already has in the inventory, or empty */
    static String carriedText(List<Need> plan) {
        StringBuilder out = new StringBuilder();
        for (Need need : plan) {
            if (need.carried() <= 0) continue;
            if (out.length() > 0) out.append(", ");
            out.append(need.carried()).append(' ').append(need.label());
        }
        return out.toString();
    }

    /** The list from the tab list, called on every read (MiningState). Reports once per shaft */
    public static void onCorpses(List<MiningState.Corpse> found) {
        if (!FeatureGate.mineshaftKeys() || found.isEmpty()) return;
        String shaft = GameState.Server.id;
        if (shaft == null || shaft.isBlank() || shaft.equals(announcedFor)) return;
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;

        List<Need> plan = plan(found, CorpseKeys::count);
        // No Umber and no Tungsten corpse (or the list is not fully there yet): nothing to report, try again on the next read
        if (plan.isEmpty()) return;
        // Remember first, then send: the line comes at most once per shaft
        announcedFor = shaft;
        // All keys already in the inventory: nothing to fetch, just a note in the log
        if (commands(plan).isEmpty()) {
            ShokiMod.LOGGER.info("[Mineshaft] keys: nothing to fetch ({} corpses, carrying {})", corpsesText(plan), carriedText(plan));
            return;
        }
        pending = plan;
        pendingFor = shaft;
        ShokiMod.LOGGER.info("[Mineshaft] keys offered: {} (carrying {})", commands(plan), carriedText(plan).isEmpty() ? "none" : carriedText(plan));
        client.player.sendSystemMessage(message(plan));
    }

    /** The line: what lies in the shaft, and the click */
    static Component message(List<Need> plan) {
        StringBuilder hover = new StringBuilder("Runs, one second apart:");
        for (String command : commands(plan)) hover.append("\n/").append(command);
        String carried = carriedText(plan);
        if (!carried.isEmpty()) hover.append("\nYou already carry: ").append(carried);

        MutableComponent click = Component.literal(CLICK_TEXT).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
                .withStyle(style -> style
                        .withClickEvent(new ClickEvent.RunCommand(CLICK_COMMAND))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal(hover.toString()))));
        return Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal("Corpses here: " + corpsesText(plan) + " ").withStyle(ChatFormatting.GOLD))
                .append(click);
    }

    /** The click: fetch the keys - once, and only in the shaft in which the line came */
    public static void run() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        if (pending.isEmpty() || !pendingFor.equals(GameState.Server.id)) {
            client.player.sendSystemMessage(Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                    .append(Component.literal("Nothing to fetch - that line was used already or belongs to an earlier shaft.")
                            .withStyle(ChatFormatting.GRAY)));
            return;
        }
        List<String> commands = commands(pending);
        pending = List.of();
        ShokiMod.LOGGER.info("[Mineshaft] fetching keys: {}", commands);
        CommandSequence.enqueue(commands);
    }

    /** Only for the tests */
    static void resetForTests() {
        announcedFor = "";
        pending = List.of();
        pendingFor = "";
    }
}
