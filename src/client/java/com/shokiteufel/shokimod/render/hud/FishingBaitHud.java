package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.FishingBaitDisplay;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.text.NumberFormat;
import java.util.Locale;

/**
 * The panel for the bait: image, count and name - or "No Bait" if there is none in the last slot of the hotbar.
 *
 * Origin of the idea: SkyHanni ("Fishing Bait Display"). It is only there while you are holding a fishing rod; in the HUD editor ({@code /shoki hud}) always,
 * with an example, so that it can be positioned.
 */
public final class FishingBaitHud {

    private FishingBaitHud() {
    }

    /** Should the panel be drawn now? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.fishing.baitDisplay.enabled) return false;
        return FishingBaitDisplay.holdingRod() || HudEditorScreen.isOpen();
    }

    /** "1,234x" in aqua, followed by the name of the bait in its colors */
    static String label(int amount, String name) {
        return "§b" + NumberFormat.getIntegerInstance(Locale.US).format(amount) + "x §r" + name;
    }

    public static HudPanel build() {
        HudPanel panel = new HudPanel();
        FishingBaitDisplay.Bait bait = FishingBaitDisplay.current();
        // In the editor without a fishing rod in hand there is an example
        if (bait == null && !FishingBaitDisplay.holdingRod() && HudEditorScreen.isOpen()) {
            bait = new FishingBaitDisplay.Bait(new ItemStack(Items.COD), 49, "§fCommon Bait");
        }
        if (bait == null) {
            panel.line("§cNo Bait", HudColours.RED);
            return panel;
        }
        if (ModConfig.INSTANCE.fishing.baitDisplay.showIcon) {
            panel.icon(bait.icon(), label(bait.amount(), bait.name()), "", HudColours.WHITE, HudColours.WHITE);
        } else {
            panel.line(label(bait.amount(), bait.name()), HudColours.WHITE);
        }
        return panel;
    }
}
