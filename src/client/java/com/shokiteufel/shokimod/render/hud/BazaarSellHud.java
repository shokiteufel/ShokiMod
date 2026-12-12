package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.BazaarHelpers;

/**
 * The panel "Best sell method": what you lose if you instantly sell what you carry instead of via an offer.
 *
 * Origin of the idea: SkyHanni ("Best Sell Method"). It only appears in the window of a bazaar product and only if you have some of it in your inventory; in the
 * HUD editor ({@code /shoki hud}) always, with an example, so that it can be positioned.
 */
public final class BazaarSellHud {

    static final String SAMPLE = "§fEnchanted Coal§7 sell difference: §6120k coins";

    private BazaarSellHud() {
    }

    /** Should the panel be drawn now? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.inventory.bazaarAuction.bazaar.bestSellMethod) return false;
        return BazaarHelpers.sellDifference() != null || HudEditorScreen.isOpen();
    }

    public static HudPanel build() {
        String text = BazaarHelpers.sellDifference();
        if (text == null) text = SAMPLE;
        HudPanel panel = new HudPanel();
        // HUD > Bold numbers: the amount ("§6120k coins" -> "§6§l120k coins"); BazaarHelpers.sellDifference() stays unchanged
        panel.line(HudNumbers.styleCoins(text), HudColours.WHITE);
        return panel;
    }
}
