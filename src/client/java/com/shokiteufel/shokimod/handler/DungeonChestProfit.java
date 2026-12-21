package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.util.SkyBlockItems;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a reward chest from a dungeon or from Kuudra has yielded and cost.
 *
 * It is read at the moment you click "Open Reward Chest": the loot
 * is then in the chest as items, the price is in the lore of the button.
 * Skyblocker and SkyBlockAddons do it this way too - they only show it beforehand instead of
 * booking it (looked up in the bytecode, no code taken over).
 *
 * The loot is booked as income, the chest's coins as an expense, and the Dungeon
 * Chest Key, if the chest needs one, as consumed goods. The inventory comparison
 * sees none of this: the loot comes through the chest window, the coins are not an item.
 */
public final class DungeonChestProfit {

    /** The button that opens the chest */
    private static final String OPEN_BUTTON = "Open Reward Chest";
    /** Buttons and filler material in the chest: not loot */
    private static final java.util.Set<String> NOT_LOOT = java.util.Set.of(
            "Open Reward Chest", "Reroll Chest", "Close", "Go Back", "Rewards", "Reward Chest");
    /**
     * Items the chest window shows without giving them: the Wheel of Fate lies in a Kuudra chest as the offer to reroll its shard, and the reward list in the
     * chat does not name it. One that really arrives is seen by the inventory.
     */
    private static final java.util.Set<String> NOT_LOOT_IDS = java.util.Set.of("WHEEL_OF_FATE");
    private static final Pattern COINS = Pattern.compile("^([0-9][0-9,]*) Coins?$");
    private static final Pattern ESSENCE = Pattern.compile("^(?<type>[A-Za-z]+) Essence(?: x(?<amount>[0-9]+))?$");
    private static final Pattern KUUDRA_KEY = Pattern.compile("(?:(Hot|Burning|Fiery|Infernal) )?Kuudra Key");

    /** Two clicks on the same button in quick succession are one */
    private static long lastBookedAt = 0L;
    private static final long DEBOUNCE_MILLIS = 2_500L;
    /** The window whose chest is booked: a chest opens once, however often and however late its button is clicked again */
    private static java.lang.ref.WeakReference<Object> bookedMenu = new java.lang.ref.WeakReference<>(null);

    private DungeonChestProfit() {
    }

    /** From the click mixin: a slot in the open window was clicked */
    public static void onSlotClick(AbstractContainerScreen<?> screen, Slot slot) {
        if (slot == null || screen == null || !GameState.Server.isSkyblock()) return;
        ItemStack clicked = slot.getItem();
        if (clicked == null || clicked.isEmpty()) return;
        if (!clicked.getHoverName().getString().trim().equals(OPEN_BUTTON)) return;
        if (!ProfitTracker.enabled()) return;

        long now = System.currentTimeMillis();
        if (now - lastBookedAt < DEBOUNCE_MILLIS || bookedMenu.get() == screen.getMenu()) return;
        lastBookedAt = now;
        bookedMenu = new java.lang.ref.WeakReference<>(screen.getMenu());

        Map<String, Integer> loot = new LinkedHashMap<>();
        for (Slot other : screen.getMenu().slots) {
            // Only the chest, not your own inventory below it
            if (other.container instanceof Inventory) continue;
            ItemStack stack = other.getItem();
            if (stack == null || stack.isEmpty() || other == slot) continue;
            collect(stack, loot);
        }

        long coins = 0L;
        String key = null;
        boolean costSeen = false;
        ItemLore lore = clicked.get(DataComponents.LORE);
        StringBuilder text = new StringBuilder();
        if (lore != null) {
            boolean inCost = false;
            for (net.minecraft.network.chat.Component line : lore.lines()) {
                String plain = line.getString().trim();
                text.append(plain).append(" | ");
                if (plain.equals("Cost")) {
                    inCost = true;
                    costSeen = true;
                    continue;
                }
                if (plain.isEmpty()) {
                    inCost = false;
                    continue;
                }
                if (plain.contains("Dungeon Chest Key")) key = "DUNGEON_CHEST_KEY";
                Matcher kuudra = KUUDRA_KEY.matcher(plain);
                if (kuudra.find()) key = kuudraKeyId(kuudra.group(1));
                if (inCost) {
                    Matcher c = COINS.matcher(plain);
                    if (c.matches()) coins = Long.parseLong(c.group(1).replace(",", ""));
                }
            }
        }

        ShokiMod.LOGGER.info("[DungeonChest] \"{}\" opened: loot={} cost={} coins key={}{}",
                screen.getTitle().getString(), loot, coins, key,
                costSeen ? "" : " (NO cost line found - lore: " + text + ")");
        ProfitTracker.chestOpened(loot, coins, key);
    }

    /** One line of loot: essence by name, everything else by the SkyBlock ID */
    private static void collect(ItemStack stack, Map<String, Integer> loot) {
        String name = stack.getHoverName().getString().trim();
        if (NOT_LOOT.contains(name)) return;
        if (isFiller(stack)) return;

        Matcher essence = ESSENCE.matcher(name);
        if (essence.matches()) {
            int amount = essence.group("amount") != null ? Integer.parseInt(essence.group("amount")) : stack.getCount();
            loot.merge("ESSENCE_" + essence.group("type").toUpperCase(Locale.ROOT), amount, Integer::sum);
            return;
        }
        String id = SkyBlockItems.idOf(stack);
        if (id == null) {
            // Shards lie in the chest without an identifier: named in the log, so a missing one can be traced
            ShokiMod.LOGGER.info("[DungeonChest] slot without an identifier, not booked: \"{}\" x{}", name, stack.getCount());
            return;
        }
        if (id.equals("SKYBLOCK_MENU") || NOT_LOOT_IDS.contains(id)) return;
        loot.merge(id, Math.max(1, stack.getCount()), Integer::sum);
    }

    /** Glass panes and barriers fill the gaps in the window */
    private static boolean isFiller(ItemStack stack) {
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return path.endsWith("glass_pane") || path.equals("barrier");
    }

    private static String kuudraKeyId(String tier) {
        if (tier == null) return "KUUDRA_TIER_KEY";
        return "KUUDRA_" + tier.toUpperCase(Locale.ROOT) + "_TIER_KEY";
    }
}
