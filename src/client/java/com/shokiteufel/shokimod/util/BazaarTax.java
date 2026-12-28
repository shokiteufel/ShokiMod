package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.data.ModConfig;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The Bazaar's sell tax of this player, read from the menu and used by every calculation of the mod */
public final class BazaarTax {

    private static final Pattern LINE = Pattern.compile("Current tax: ([0-9.]+)%");

    private BazaarTax() {
    }

    public static double percent() {
        ModConfig.SellTax tax = ModConfig.INSTANCE.inventory.bazaarAuction.flips.tax;
        return tax == null ? ModConfig.SellTax.PLAIN.percent : tax.percent;
    }

    /** The part of a sale that is taken, for example 0.01 */
    public static double fraction() {
        return percent() / 100;
    }

    /** The tier named in an item's description, or null. During Derpy the Bazaar shows four times the rate */
    public static ModConfig.SellTax parse(List<String> lore) {
        for (String text : lore) {
            Matcher m = LINE.matcher(text);
            if (!m.find()) continue;
            double shown = Double.parseDouble(m.group(1));
            if (shown > 1.3) shown /= 4;
            // 1.125 is shown rounded to 1.1
            ModConfig.SellTax best = null;
            for (ModConfig.SellTax tier : ModConfig.SellTax.values()) {
                if (Math.abs(tier.percent - shown) < 0.05) best = tier;
            }
            return best;
        }
        return null;
    }

    public static void seen(List<String> lore) {
        ModConfig.SellTax tier = parse(lore);
        if (tier == null || tier == ModConfig.INSTANCE.inventory.bazaarAuction.flips.tax) return;
        ModConfig.INSTANCE.inventory.bazaarAuction.flips.tax = tier;
        ModConfig.INSTANCE.saveNow();
    }
}
