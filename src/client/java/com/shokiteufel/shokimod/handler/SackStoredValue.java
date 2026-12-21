package com.shokiteufel.shokimod.handler;

import com.mojang.blaze3d.platform.InputConstants;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.ItemNames;
import com.shokiteufel.shokimod.util.ItemValue;
import com.shokiteufel.shokimod.util.TextCodes;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Inventory > Sack value > Stored value on Shift (since 2.16.34): in a sack, while Shift is held, the tooltip of an item says what everything stored of it is worth.
 *
 * <p>The user's request (21.12., with a tooltip "Stored: 2,403/155.2k" and the price lines of another mod, which are per piece): "when you are in the sack, hover an item and
 * press Shift, the values of all items together should be shown". The amount is the "Stored:" line as {@link SackValue} reads it (gemstones in whole Fine, like "Sell Sacks
 * Now"). Three lines, each only if the number exists: Insta Sell (into the buy orders, with their depth - a large amount brings less per piece than the top order), Sell Order
 * (the cheapest offer times the amount) and NPC Sell. Only in sack windows, and only with Shift, so the tooltip stays as short as it was.
 */
public final class SackStoredValue {

    private SackStoredValue() {
    }

    public static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> onTooltip(stack, lines));
    }

    private static String coins(double value) {
        return String.format(Locale.US, "%,.0f", value) + " coins";
    }

    /** Pure: the lines for {@code amount} stored pieces; totals of 0 or less have no line, and without any total there are no lines at all */
    static List<String> lines(long amount, double instaSell, double sellOrder, double npcSell) {
        List<String> out = new ArrayList<>(5);
        if (amount <= 0) return out;
        if (instaSell > 0) out.add("§6Insta Sell: §6" + coins(instaSell));
        if (sellOrder > 0) out.add("§6Sell Order: §6" + coins(sellOrder));
        if (npcSell > 0) out.add("§6NPC Sell: §6" + coins(npcSell));
        if (out.isEmpty()) return out;
        out.add(0, "§7All §f" + String.format(Locale.US, "%,d", amount) + " §7stored:");
        out.add(0, "");
        return out;
    }

    private static boolean shiftDown() {
        return ShortcutHandler.isDown(InputConstants.KEY_LSHIFT) || ShortcutHandler.isDown(InputConstants.KEY_RSHIFT);
    }

    private static void onTooltip(ItemStack stack, List<Component> lines) {
        if (lines == null || stack == null || stack.isEmpty() || !ModConfig.INSTANCE.inventory.sacks.sackValue.storedValueOnShift || !shiftDown()) return;
        if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen)
                || !SackValue.isSackTitle(TextCodes.strip(screen.getTitle().getString()))) return;
        SackValue.Stack entry = SackValue.stackOf(stack, -1);
        if (entry == null || entry.amount() <= 0) return;

        double insta = 0, order = 0, npc = 0;
        for (String id : entry.ids()) {
            ItemValue.BazaarPrice price = ItemValue.bazaarPrice(id);
            if (price == null) continue;
            insta = price.instantSellFor(entry.amount()) * entry.amount();
            order = price.sellOrder() * entry.amount();
            break;
        }
        for (String id : entry.ids()) {
            double each = ItemNames.npcSellPrice(id);
            if (each > 0) {
                npc = each * entry.amount();
                break;
            }
        }
        for (String line : lines(entry.amount(), insta, order, npc)) lines.add(Component.literal(line));
    }
}
