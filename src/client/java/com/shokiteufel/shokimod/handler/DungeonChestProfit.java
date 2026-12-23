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
     * Items the chest window also shows as a button: the Wheel of Fate lies below the loot of a Kuudra chest as the offer to reroll its shard, and the
     * reward list in the chat does not name it. In the loot row it is a find like any other.
     */
    private static final java.util.Set<String> OFFERED_IDS = java.util.Set.of("WHEEL_OF_FATE");
    private static final Pattern SHARD_NAME = Pattern.compile("^(?<name>[A-Za-z' -]+?) Shard(?: x[0-9,]+)?$");
    private static final Pattern AMOUNT_SUFFIX = Pattern.compile(" x(?<amount>[0-9][0-9,]*)$");

    /** The loot of a reward chest lies in the second row of the window */
    static boolean inLootRow(int slotIndex) {
        return slotIndex >= 9 && slotIndex <= 17;
    }

    /** "Kraken Shard x2" is SHARD_KRAKEN, the way the Bazaar lists it; null if the name is not a shard */
    static String shardIdOfName(String name) {
        Matcher m = SHARD_NAME.matcher(name == null ? "" : name.trim());
        if (!m.matches()) return null;
        return "SHARD_" + m.group("name").trim().toUpperCase(Locale.ROOT).replace(' ', '_').replace("'", "");
    }

    /** The amount a name ends with (" x2"), otherwise the size of the stack */
    static int amountOfName(String name, int stackCount) {
        Matcher m = AMOUNT_SUFFIX.matcher(name == null ? "" : name.trim());
        if (m.find()) {
            try {
                return Math.max(1, Integer.parseInt(m.group("amount").replace(",", "")));
            } catch (NumberFormatException e) {
                // Falls back to the stack
            }
        }
        return Math.max(1, stackCount);
    }
    private static final Pattern COINS = Pattern.compile("^([0-9][0-9,]*) Coins?$");
    private static final Pattern ESSENCE = Pattern.compile("^(?<type>[A-Za-z]+) Essence(?: x(?<amount>[0-9]+))?$");
    private static final Pattern KUUDRA_KEY = Pattern.compile("(?:(Hot|Burning|Fiery|Infernal) )?Kuudra Key");

    /**
     * Two clicks in quick succession on the same content are one, even in a re-sent window.
     * The time alone says nothing: chest after chest can be opened within a second or two.
     */
    private static long lastBookedAt = 0L;
    private static String lastBooked = "";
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

        if (bookedMenu.get() == screen.getMenu()) return;

        Map<String, Integer> loot = new LinkedHashMap<>();
        for (Slot other : screen.getMenu().slots) {
            // Only the chest, not your own inventory below it
            if (other.container instanceof Inventory) continue;
            ItemStack stack = other.getItem();
            if (stack == null || stack.isEmpty() || other == slot) continue;
            collect(stack, other.index, loot);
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

        long now = System.currentTimeMillis();
        String content = loot + "|" + coins + "|" + key;
        if (isRepeat(lastBooked, lastBookedAt, content, now)) return;
        lastBooked = content;
        lastBookedAt = now;
        bookedMenu = new java.lang.ref.WeakReference<>(screen.getMenu());

        ShokiMod.LOGGER.info("[DungeonChest] \"{}\" opened: loot={} cost={} coins key={}{}",
                screen.getTitle().getString(), loot, coins, key,
                costSeen ? "" : " (NO cost line found - lore: " + text + ")");
        ProfitTracker.chestOpened(loot, coins, key);
    }

    static boolean isRepeat(String lastContent, long lastAt, String content, long now) {
        return now - lastAt < DEBOUNCE_MILLIS && content.equals(lastContent);
    }

    /** One line of loot: essence by name, everything else by the SkyBlock ID */
    private static void collect(ItemStack stack, int slotIndex, Map<String, Integer> loot) {
        String name = stack.getHoverName().getString().trim();
        if (NOT_LOOT.contains(name)) return;
        if (isFiller(stack)) return;

        Matcher essence = ESSENCE.matcher(name);
        if (essence.matches()) {
            int amount = essence.group("amount") != null ? Integer.parseInt(essence.group("amount")) : stack.getCount();
            String essenceId = "ESSENCE_" + essence.group("type").toUpperCase(Locale.ROOT);
            // The chest shows the amount without the player's own bonus; what is really gained is more
            loot.merge(essenceId, amount + EssenceBonus.extra(essenceId, amount), Integer::sum);
            return;
        }
        String id = SkyBlockItems.idOf(stack);
        if (id == null) {
            // A shard lies in the chest without an identifier: it is known by its name ("Kraken Shard x2")
            String shard = shardIdOfName(name);
            if (shard != null) {
                loot.merge(shard, amountOfName(name, stack.getCount()), Integer::sum);
                return;
            }
            ShokiMod.LOGGER.info("[DungeonChest] slot without an identifier, not booked: \"{}\" x{}", name, stack.getCount());
            return;
        }
        if (id.equals("SKYBLOCK_MENU")) return;
        // Below the loot row the same item is a button, not a find
        if (OFFERED_IDS.contains(id) && !inLootRow(slotIndex)) return;
        ProfitTracker.armorSeen(id, (int) name.chars().filter(c -> c == '\u272A').count());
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
