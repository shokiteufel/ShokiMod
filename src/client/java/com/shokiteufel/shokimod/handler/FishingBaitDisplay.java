package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.util.ScoreboardUtils;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The bait you are currently fishing with: icon, count and name, as long as you hold a fishing rod.
 *
 * Origin of the idea: SkyHanni (LGPL-2.1, "Fishing Bait Display"). The rule comes from there: the bait is in the last slot of the
 * hotbar (the ninth, index 8), and its description says "Bait Remaining: 49". If there is no bait there, "No Bait" is
 * shown. The implementation is original work: Java, one read every five ticks instead of events for every inventory change, own display.
 */
public final class FishingBaitDisplay {

    /** The hotbar slot in which the bait belongs (0 to 8) */
    static final int BAIT_SLOT = 8;
    private static final int READ_EVERY_TICKS = 5;
    private static final Pattern REMAINING = Pattern.compile("^Bait Remaining: ([\\d,]+)$");

    /** The bait: its icon (one piece), its count and its name in color codes */
    public record Bait(ItemStack icon, int amount, String name) {
    }

    private static int ticks = 0;
    private static boolean holdingRod = false;
    private static Bait bait = null;

    private FishingBaitDisplay() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(FishingBaitDisplay::tick);
    }

    /**
     * How much bait is left, according to the item's description - or -1 if there is no "Bait Remaining" there and the
     * item therefore is not a bait. The lines come without color codes.
     */
    static int amountOf(List<String> lore) {
        if (lore == null) return -1;
        for (String line : lore) {
            if (line == null) continue;
            Matcher m = REMAINING.matcher(line.trim());
            if (!m.matches()) continue;
            try {
                return Integer.parseInt(m.group(1).replace(",", ""));
            } catch (NumberFormatException e) {
                return -1;
            }
        }
        return -1;
    }

    private static void tick(Minecraft client) {
        if (!FeatureGate.baitDisplay()) {
            holdingRod = false;
            bait = null;
            return;
        }
        LocalPlayer player = client.player;
        if (player == null || !GameState.Server.isSkyblock()) {
            holdingRod = false;
            bait = null;
            return;
        }
        boolean rod = player.getMainHandItem().is(Items.FISHING_ROD);
        // Read immediately when switching to the rod, otherwise at the regular interval
        if (rod == holdingRod && ++ticks < READ_EVERY_TICKS) return;
        ticks = 0;
        holdingRod = rod;
        if (!rod) {
            bait = null;
            return;
        }
        ItemStack stack = player.getInventory().getItem(BAIT_SLOT);
        int amount = stack.isEmpty() ? -1 : amountOf(SkyBlockItems.loreOf(stack));
        if (amount < 0) {
            bait = null;
            return;
        }
        ItemStack icon = stack.copy();
        icon.setCount(1);
        bait = new Bait(icon, amount, ScoreboardUtils.toLegacyString(stack.getHoverName()));
    }

    /** Is the player holding a fishing rod? Then the box has something to say: the bait or "No Bait" */
    public static boolean holdingRod() {
        return holdingRod;
    }

    /** The bait, or null if there is none in the last slot */
    public static Bait current() {
        return bait;
    }
}
