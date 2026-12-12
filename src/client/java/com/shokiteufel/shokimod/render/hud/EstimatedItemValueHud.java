package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.EstimatedItemValue;

import java.util.List;

/**
 * The panel for Estimated Item Value: the value of the item under the mouse, entry by entry.
 *
 * Origin of the idea: SkyHanni ("Estimated Item Value"). It is shown as long as the mouse is on an item that is worth more than its base price, and depending
 * on the setting always or only with the key; in the HUD editor ({@code /shoki hud}) always, with an example, so that it can be positioned.
 */
public final class EstimatedItemValueHud {

    static final List<String> SAMPLE = List.of(
            "§aEstimated Item Value:",
            "§7Base item: §6Hyperion §7(§6850M§7)",
            "§7Reforge: §9Withered",
            " §7Stone: §6Wither Blood §7(§6300k§7)",
            "§7Stars: §e5§7/§e5 §7(§635M§7)",
            "§7Enchantments: §6120M",
            " §9Sharpness VI §7(§6150k§7)",
            "§aTotal: §6§l1.1B coins");

    private EstimatedItemValueHud() {
    }

    /** Should the panel be drawn now? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.inventory.itemValue.enabled) return false;
        return EstimatedItemValue.visible() || HudEditorScreen.isOpen();
    }

    public static HudPanel build() {
        List<String> lines = EstimatedItemValue.display();
        if (lines.isEmpty() && HudEditorScreen.isOpen()) lines = SAMPLE;
        HudPanel panel = new HudPanel();
        // HUD > Bold numbers: the coin amounts of the entries bold like the total "§6§l...". The lines themselves (EivCalculator, display()) stay
        // unchanged - tests check their text; the bold print only comes here, when building the panel (not every frame)
        boolean bold = HudNumbers.bold();
        for (String line : lines) panel.line(bold ? HudNumbers.boldCoins(line) : line, HudColours.WHITE);
        return panel;
    }
}
