package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.ReminderCategory;
import com.shokiteufel.shokimod.scanner.TabListScanner;
import com.shokiteufel.shokimod.util.AlertVolume;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reminds you when a cake buff has expired.
 *
 * <p><b>Origin.</b> The procedure comes from RiccioFishingUtils ("Outdated cake
 * alert", GPL-3.0, Riccio) - compared on 13.09.2026 against its
 * CakeExpiredAlert.kt. What was adopted is the approach: whoever eats a New Year Cake
 * gets "Yum! You gain +X ... for 48 hours!" in chat; the time is remembered for each
 * cake, after 48 hours it counts as expired; newly expired ones are reported
 * immediately, then at intervals; when the tab list shows the full number of
 * Century Cakes again, the list is cleared.
 *
 * <p>The implementation is our own work and looks different: RFU hooks in three separate
 * tick loops (20, 300, 3000 ticks) and stores the cakes in its own
 * data classes with Instant; here one loop runs every twenty ticks and
 * branches inside it, and the data is remembered in the mod setting as name to timestamp.
 * The repeat interval is configurable instead of fixed, and resetting is done via
 * a button instead of a command of its own.
 *
 * <p>Only the two patterns are identical word for word - and they describe Hypixel's
 * chat and tab lines, not an invention of RFU. The message texts were initially
 * RFU's too; they have been replaced by our own so that nothing written from a
 * GPL mod is in this LGPL mod.
 *
 * <p>New compared with RFU: the clickable text [Get Cakes!], which runs a
 * command - by default /visit SchiggyMobil -, a sound and the test button.
 */
public final class CakeReminder {

    /** After the number comes the stat's symbol, also one made of several parts */
    private static final Pattern EATEN = Pattern.compile(
            "^(?:Big )?Yum! You (?:gain|refresh) \\+\\d+[^\\s\\d]* (.+) for 48 hours!$");
    /** Cakes that Hypixel renamed: old stat to new (report 08.12.: the Pet Luck Cake is now the Pet Growth Cake) */
    private static final Map<String, String> RENAMED = Map.of("Pet Luck", "Pet Growth");
    private static final Pattern CENTURY = Pattern.compile("Century Cakes:\\s*\\d+[hms]\\s*\\((\\d+)/(\\d+)\\)");
    private static final long CAKE_MILLIS = 48L * 60 * 60 * 1000;
    private static final int CHECK_TICKS = 20;
    private static final String CLICK_TEXT = "[Get Cakes!]";

    private static final List<String> lastOutdated = new ArrayList<>();
    private static int ticks = 0;
    private static long lastRemindMillis = 0L;
    private static boolean dirty = false;

    private CakeReminder() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(CakeReminder::tick);
    }

    private static ReminderCategory cfg() {
        return ModConfig.INSTANCE.chat.reminder;
    }

    /** A chat line, without colour codes. Only the Yum! line is of interest */
    public static void onChatMessage(String message) {
        if (!FeatureGate.cakeReminder()) return;
        String name = cakeOf(message);
        if (name == null) return;
        if (cfg().cakes == null) cfg().cakes = new HashMap<>();
        cfg().cakes.put(name, System.currentTimeMillis());
        lastOutdated.remove(name);
        dirty = true;
    }

    /** Pure: The cake from the Yum! line (its stat, under today's name), or null */
    static String cakeOf(String message) {
        if (message == null) return null;
        Matcher m = EATEN.matcher(message.trim());
        if (!m.matches()) return null;
        String name = m.group(1).trim();
        return RENAMED.getOrDefault(name, name);
    }

    /** Pure: Carry remembered cakes with old names under the new one; if both are present, the later time wins. True if something changed */
    static boolean renameCakes(Map<String, Long> cakes) {
        if (cakes == null) return false;
        boolean changed = false;
        for (Map.Entry<String, String> renamed : RENAMED.entrySet()) {
            if (!cakes.containsKey(renamed.getKey())) continue;
            Long old = cakes.remove(renamed.getKey());
            if (old != null) cakes.merge(renamed.getValue(), old, Math::max);
            changed = true;
        }
        return changed;
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.cakeReminder()) return;
        if (++ticks < CHECK_TICKS) return;
        ticks = 0;
        if (client.player == null || !GameState.Server.isSkyblock()) return;

        if (renameCakes(cfg().cakes)) {
            lastOutdated.clear();
            dirty = true;
        }
        if (dirty) {
            dirty = false;
            ModConfig.INSTANCE.saveNow();
        }

        List<String> outdated = outdated();
        if (!outdated.isEmpty() && allCakesActiveInTab()) {
            clear();
            return;
        }

        List<String> fresh = new ArrayList<>();
        for (String name : outdated) if (!lastOutdated.contains(name)) fresh.add(name);
        long now = System.currentTimeMillis();
        if (!fresh.isEmpty()) {
            remind(client, fresh.size() + " cake buffs just ran out", outdated);
            lastRemindMillis = now;
        } else if (!outdated.isEmpty() && cfg().cakeRepeatMinutes > 0
                && now - lastRemindMillis >= cfg().cakeRepeatMinutes * 60_000L) {
            remind(client, outdated.size() + " cake buffs are still missing", outdated);
            lastRemindMillis = now;
        }
        lastOutdated.clear();
        lastOutdated.addAll(outdated);
    }

    private static List<String> outdated() {
        List<String> out = new ArrayList<>();
        Map<String, Long> cakes = cfg().cakes;
        if (cakes == null) return out;
        long now = System.currentTimeMillis();
        for (Map.Entry<String, Long> entry : cakes.entrySet()) {
            if (FerocityCake.enabled() && FerocityCake.STAT.equals(entry.getKey())) continue;
            if (entry.getValue() != null && now - entry.getValue() > CAKE_MILLIS) out.add(entry.getKey());
        }
        return out;
    }

    /**
     * Pure: does the count of the tab list mean "everything is on"? With Skip Ferocity Cake one cake may be missing (19/20) - unless the Ferocity cake itself is known to be active,
     * then the missing one is another cake.
     */
    static boolean allActive(int active, int total, boolean skipFerocity, boolean ferocityActive) {
        return active >= (skipFerocity && !ferocityActive ? total - 1 : total);
    }

    private static boolean ferocityActive() {
        Long eaten = cfg().cakes == null ? null : cfg().cakes.get(FerocityCake.STAT);
        return eaten != null && System.currentTimeMillis() - eaten <= CAKE_MILLIS;
    }

    /** "Century Cakes: 5h (12/12)" in the tab list means: all active again */
    private static boolean allCakesActiveInTab() {
        for (String line : TabListScanner.lastLines()) {
            Matcher m = CENTURY.matcher(line);
            if (!m.find()) continue;
            try {
                return allActive(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), FerocityCake.enabled(), ferocityActive());
            } catch (NumberFormatException e) {
                return false;
            }
        }
        return false;
    }

    private static void remind(Minecraft client, String text, List<String> outdated) {
        client.player.sendSystemMessage(message(text, outdated));
        if (cfg().cakeSound) {
            com.shokiteufel.shokimod.util.ModSound.play(client.player, SoundEvents.NOTE_BLOCK_PLING.value(), AlertVolume.factor(), 1.2f);
        }
    }

    /** The line: text, then the clickable part that runs the command */
    static Component message(String text, List<String> outdated) {
        String command = cfg().cakeCommand == null ? "" : cfg().cakeCommand.trim();
        StringBuilder hover = new StringBuilder("Ran out:");
        for (String name : outdated) hover.append("\n- ").append(name);

        MutableComponent line = Component.literal("[ShokiMod] ").withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal(text).withStyle(ChatFormatting.GOLD)
                        .withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(Component.literal(hover.toString())))))
                .append(Component.literal(" "));
        MutableComponent click = Component.literal(CLICK_TEXT).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD);
        if (!command.isEmpty()) {
            String run = command.startsWith("/") ? command : "/" + command;
            click = click.withStyle(style -> style
                    .withClickEvent(new ClickEvent.RunCommand(run))
                    .withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to run " + run))));
        }
        return line.append(click);
    }

    /** Button in the settings: the line with an example cake */
    public static void test() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        remind(client, "1 cake buff just ran out", List.of("Test Cake"));
    }

    /** Button in the settings and tab comparison: forget everything */
    public static void clear() {
        if (cfg().cakes != null) cfg().cakes.clear();
        lastOutdated.clear();
        ModConfig.INSTANCE.saveNow();
    }
}
