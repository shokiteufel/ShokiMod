package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.ItemNames;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.ItemValue.SellMode;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleFunction;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a Kuudra key costs: read from the shop of the faction's emissary, where the key is bought (user request, 18 December: "the prices of the keys are at the NPC").
 *
 * A Kuudra key is soulbound and stands in no price list. The emissary sells it for coins and materials ("2,328,000 Coins", "Enchanted Red Sand x80", "Nether Star x2"),
 * and the amounts depend on the player. So the mod remembers what the shop showed last, per key, and values the materials at their current instant-buy price.
 * A key whose shop was never opened has no price and is not deducted.
 */
public final class KuudraKeyCost {

    /** The entry for the coins in a remembered cost; everything else in it is an item ID */
    static final String COINS = "COINS";
    private static final Pattern KEY = Pattern.compile("^(?:(Hot|Burning|Fiery|Infernal) )?Kuudra Key$");
    private static final Pattern COIN_LINE = Pattern.compile("^([0-9][0-9,]*) Coins?$");
    private static final Pattern ITEM_LINE = Pattern.compile("^(.+?)(?: x([0-9][0-9,]*))?$");
    private static final int LOOK_EVERY_TICKS = 10;

    private static int ticks = 0;

    private KuudraKeyCost() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(KuudraKeyCost::tick);
    }

    // ------------------------------------------------------------------ pure

    /** The ID of the key with this name ("Infernal Kuudra Key"), or null if it is none */
    static String keyId(String name) {
        Matcher m = KEY.matcher(name == null ? "" : name.trim());
        if (!m.matches()) return null;
        return m.group(1) == null ? "KUUDRA_TIER_KEY" : "KUUDRA_" + m.group(1).toUpperCase(Locale.ROOT) + "_TIER_KEY";
    }

    public static boolean isKey(String itemId) {
        return itemId != null && itemId.startsWith("KUUDRA_") && itemId.endsWith("TIER_KEY");
    }

    /**
     * The cost in the description of a key in the shop: the lines below "Cost" up to the next empty one.
     *
     * @param idOf the ID for the name of a material, or null if nobody knows it (the whole cost is then unknown: half a price would be a wrong one)
     * @return {@link #COINS} and item IDs with their amounts; empty if the description names no cost
     */
    static Map<String, Integer> read(List<String> lore, UnaryOperator<String> idOf) {
        Map<String, Integer> out = new LinkedHashMap<>();
        boolean inCost = false;
        for (String raw : lore) {
            String line = raw == null ? "" : raw.trim();
            if (line.equals("Cost")) {
                inCost = true;
                continue;
            }
            if (!inCost) continue;
            if (line.isEmpty()) break;
            try {
                Matcher coins = COIN_LINE.matcher(line);
                if (coins.matches()) {
                    out.merge(COINS, Integer.parseInt(coins.group(1).replace(",", "")), Integer::sum);
                    continue;
                }
                Matcher item = ITEM_LINE.matcher(line);
                if (!item.matches()) return Map.of();
                String id = idOf.apply(item.group(1).trim());
                if (id == null) return Map.of();
                out.merge(id, item.group(2) == null ? 1 : Integer.parseInt(item.group(2).replace(",", "")), Integer::sum);
            } catch (NumberFormatException e) {
                return Map.of();
            }
        }
        return out;
    }

    /** Coins plus the materials at their price; a material without a price counts nothing */
    static double value(Map<String, Integer> cost, ToDoubleFunction<String> priceOf) {
        if (cost == null || cost.isEmpty()) return -1;
        double sum = 0;
        for (Map.Entry<String, Integer> e : cost.entrySet()) {
            if (e.getValue() == null) continue;
            if (COINS.equals(e.getKey())) sum += e.getValue();
            else sum += e.getValue() * Math.max(0, priceOf.applyAsDouble(e.getKey()));
        }
        return sum > 0 ? sum : -1;
    }

    // ------------------------------------------------------------------ now

    /** What this key costs at the prices of now, or -1 if its shop was never seen */
    public static double price(String keyId) {
        Map<String, Map<String, Integer>> known = ModConfig.INSTANCE.profit.kuudraKeyCosts;
        if (known == null || keyId == null) return -1;
        return value(known.get(keyId), KuudraKeyCost::materialPrice);
    }

    /** A material has to be bought: the instant-buy price, otherwise what the price lists say */
    private static double materialPrice(String itemId) {
        double buy = ItemValue.instantBuyPrice(itemId);
        return buy > 0 ? buy : ItemValue.trackedUnitPrice(itemId, SellMode.INSTANT_SELL);
    }

    private static String materialId(String name) {
        List<String> ids = ItemNames.idsFor(name);
        return ids.isEmpty() ? null : ids.get(0);
    }

    /** With a window open: do keys with a cost lie in it? Then it is the emissary's shop, and their cost is remembered */
    private static void tick(Minecraft client) {
        if (++ticks < LOOK_EVERY_TICKS) return;
        ticks = 0;
        if (client == null || !(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
        ModConfig.ProfitCategory c = ModConfig.INSTANCE.profit;
        if (!c.enabled || !c.countChestKey || !GameState.Server.isSkyblock()) return;
        boolean changed = false;
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container instanceof Inventory) continue;
            ItemStack stack = slot.getItem();
            if (stack == null || stack.isEmpty()) continue;
            String id = keyId(stack.getHoverName().getString());
            ItemLore lore = id == null ? null : stack.get(DataComponents.LORE);
            if (lore == null) continue;
            List<String> lines = new ArrayList<>();
            for (net.minecraft.network.chat.Component line : lore.lines()) lines.add(line.getString());
            Map<String, Integer> cost = read(lines, KuudraKeyCost::materialId);
            if (cost.isEmpty()) continue;
            if (c.kuudraKeyCosts == null) c.kuudraKeyCosts = new java.util.HashMap<>();
            if (!cost.equals(c.kuudraKeyCosts.get(id))) {
                c.kuudraKeyCosts.put(id, new LinkedHashMap<>(cost));
                changed = true;
                ShokiMod.LOGGER.info("[Profit] {} costs {} at the emissary - remembered", id, cost);
            }
        }
        if (changed) {
            ProfitTracker.pricesChanged();
            ModConfig.INSTANCE.saveNow();
        }
    }
}
