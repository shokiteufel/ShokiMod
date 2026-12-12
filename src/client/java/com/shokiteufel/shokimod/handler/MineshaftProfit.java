package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.scanner.ItemChanges;
import com.shokiteufel.shokimod.scanner.MineshaftState;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.ItemValue.SellMode;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What a shaft has brought in - one line on leaving, nothing else.
 *
 * No box, no setting, no counter running along somewhere: the question
 * comes up exactly once, namely when one leaves the shaft, and then the
 * answer should be there. The same is counted as what the Profit Tracker counts - what
 * actually arrives in the inventory or in a sack -, valued at sell order.
 *
 * Sell order, not instant sell: the shaft is an hour of work, and
 * whoever has worked for an hour lists their goods instead of dumping them.
 */
public final class MineshaftProfit {

    /** What has come in since entering */
    private static final Map<String, Integer> gains = new LinkedHashMap<>();
    /** The keys that were used up in this shaft */
    private static final Map<String, Integer> keys = new LinkedHashMap<>();
    /** The campfires that were placed in this shaft - each one is an expense */
    private static int campfires = 0;
    private static final String CAMPFIRE = "PORTABLE_CAMPFIRE";
    private static final java.util.regex.Pattern CAMPFIRE_PLACED =
            java.util.regex.Pattern.compile("^You placed a Portable Campfire!");
    /** The shaft in which counting happens - empty means: none right now */
    private static String shaft = "";

    private MineshaftProfit() {
    }

    public static void register() {
        ItemChanges.listen(MineshaftProfit::onGains);
    }

    /** A new shaft: whatever is left of the last one is done with */
    public static void enter(String type, String variant) {
        String name = type + "_" + variant;
        if (name.equals(shaft)) return;

        leave();
        shaft = name;
        gains.clear();
        keys.clear();
        campfires = 0;
    }

    /**
     * "You placed a Portable Campfire!" in the shaft: the campfire costs money, and the price
     * belongs in the balance - in the shaft as well as in the Profit Tracker.
     */
    public static void onChatMessage(String plain) {
        if (plain == null || !CAMPFIRE_PLACED.matcher(plain.trim()).find()) return;
        if (!FeatureGate.mineshaftKnown() || !MineshaftState.inMineshaft()) return;

        if (!shaft.isEmpty()) campfires++;
        ProfitTracker.campfirePlaced();
        shareCampfire();
    }

    /**
     * The line for party chat. Until 2.0.13 "Campfire Placed! (x, y, z)"; now in the form that Skyblocker recognizes in chat
     * and offers as a waypoint with one click (ChatCoords)
     */
    public static String campfireText(net.minecraft.core.BlockPos at) {
        return "Campfire Placed! " + com.shokiteufel.shokimod.util.ChatCoords.format(at);
    }

    /** "Campfire Placed! x: ..., y: ..., z: ..." into party chat - to where one is standing right now */
    private static void shareCampfire() {
        if (!com.shokiteufel.shokimod.data.ModConfig.INSTANCE.mining.mineshaft.shareCampfire) return;
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.getConnection() == null) return;

        net.minecraft.core.BlockPos at = client.player.blockPosition();
        String text = campfireText(at);
        ShokiMod.LOGGER.info("[Mineshaft] telling the party: {}", text);
        PartyChat.send(client.getConnection(), text);
    }

    /** A key was used up on a corpse: deducted from the balance of the shaft */
    public static void keySpent(String keyId, int amount) {
        if (shaft.isEmpty() || amount <= 0) return;
        keys.merge(keyId, amount, Integer::sum);
    }

    /** The key was saved: it costs nothing */
    public static void keyRefunded(String keyId, int amount) {
        if (shaft.isEmpty() || amount <= 0) return;
        keys.computeIfPresent(keyId, (k, v) -> v - amount > 0 ? v - amount : null);
    }

    /**
     * Out of the shaft: say it once.
     *
     * Is called on every tick outside a shaft, so it must do nothing when
     * nothing is running - otherwise the line would be there twenty times per second.
     */
    public static void leave() {
        if (shaft.isEmpty()) return;

        String gewesen = shaft;
        shaft = "";
        if (gains.isEmpty()) {
            keys.clear();
            campfires = 0;
            return;
        }

        double coins = worth();
        Map<String, Integer> beute = Map.copyOf(gains);
        gains.clear();
        keys.clear();
        campfires = 0;
        ShokiMod.LOGGER.info("[Mineshaft] {} brought {} at sell order: {}",
                gewesen, ItemValue.format(coins), beute);
        if (coins <= 0) return;

        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        client.player.sendSystemMessage(Component.literal("[ShokiMod] ")
                .withStyle(ChatFormatting.DARK_AQUA)
                .append(Component.literal("You got ").withStyle(ChatFormatting.YELLOW))
                .append(Component.literal(ItemValue.format(coins)).withStyle(ChatFormatting.GOLD))
                .append(Component.literal(" coins in that mineshaft.").withStyle(ChatFormatting.YELLOW)));
    }

    /** What the loot is worth at sell order. Whatever has no price counts zero */
    static double worth() {
        double sum = 0.0;
        for (Map.Entry<String, Integer> entry : gains.entrySet()) {
            double unit = ItemValue.trackedUnitPrice(entry.getKey(), SellMode.SELL_ORDER);
            if (unit > 0) sum += unit * entry.getValue();
        }
        // The placed campfires
        if (campfires > 0) {
            double unit = ItemValue.trackedUnitPrice(CAMPFIRE, SellMode.INSTANT_SELL);
            if (unit > 0) sum -= unit * campfires;
        }
        // And what the keys cost, if the tracker includes them
        if (com.shokiteufel.shokimod.handler.ProfitTracker.keysCounted()) {
            for (Map.Entry<String, Integer> entry : keys.entrySet()) {
                double unit = ItemValue.trackedUnitPrice(entry.getKey(), SellMode.SELL_ORDER);
                if (unit > 0) sum -= unit * entry.getValue();
            }
        }
        return sum;
    }

    /** What the inventory comparison reports while one is in a shaft */
    private static void onGains(Map<String, Integer> found) {
        if (shaft.isEmpty() || !FeatureGate.mineshaftKnown() || !MineshaftState.inMineshaft()) return;

        for (Map.Entry<String, Integer> entry : found.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null || entry.getValue() <= 0) continue;
            gains.merge(entry.getKey(), entry.getValue(), Integer::sum);
        }
    }

    /** Only for the test: the count */
    static Map<String, Integer> gains() {
        return gains;
    }

    /** Only for the test: set the shaft, without sidebar */
    static void openFor(String name) {
        shaft = name;
        gains.clear();
        campfires = 0;
    }
}
