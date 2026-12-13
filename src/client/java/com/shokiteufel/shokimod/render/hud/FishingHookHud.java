package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.FishingHookDisplay;

/**
 * The panel for the time above the fishing hook: only the number (or the alert), large, without a background.
 *
 * Origin of the idea: SkyHanni ("Fishing Hook Display"). It is only there while your own hook shows a number or a "!!!"; in the HUD editor
 * ({@code /shoki hud}) always, with an example, so that it can be positioned. Position, size and opacity are adjustable; the opacity is
 * zero by default, so only the text is drawn.
 */
public final class FishingHookHud {

    /** The example in the editor: a number the way Hypixel writes it (yellow, bold) */
    static final String SAMPLE = "§e§l2.1";

    private FishingHookHud() {
    }

    /**
     * Pure: is a window with slots (inventory, chest, bazaar ...) over the game? Then the panel is not shown: otherwise it would lie across the items (user report, 4.12.,
     * picture of the inventory with the alert text "ALARM!" over it: "the Fishing Hook Display should not be shown over the inventory"). The class of the window, so that it can be tested without the game.
     */
    static boolean windowCovers(Class<?> screen) {
        return screen != null && net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class.isAssignableFrom(screen);
    }

    /** Should the panel be drawn now? In the HUD editor always (with the example); otherwise only with a number or an alert and without a window with slots over it */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.fishing.hookDisplay.enabled) return false;
        if (HudEditorScreen.isOpen()) return true;
        if (FishingHookDisplay.shown() == null) return false;
        // "Show Timer over Inventory": the user wants the number there too, also over the items
        if (ModConfig.INSTANCE.fishing.hookDisplay.showOverInventory) return true;
        net.minecraft.client.gui.screens.Screen screen = net.minecraft.client.Minecraft.getInstance().gui.screen();
        return screen == null || !windowCovers(screen.getClass());
    }

    public static HudPanel build() {
        String text = FishingHookDisplay.shown();
        if (text == null) text = SAMPLE;
        HudPanel panel = new HudPanel();
        panel.line(text, HudColours.WHITE);
        return panel;
    }
}
