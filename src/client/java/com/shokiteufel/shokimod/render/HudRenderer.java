package com.shokiteufel.shokimod.render;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.gui.BannerDesignScreen;
import com.shokiteufel.shokimod.render.hud.SafariHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Everything this mod lays over the game screen. Called from the HudRenderMixin. */
public class HudRenderer {

    /** Has the hook before the player list already drawn the panels in this frame? Reset at the end of the frame */
    private static boolean panelsDone = false;
    private static boolean hookNoted = false;
    private static boolean fallbackNoted = false;

    public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        boolean done = panelsDone;
        panelsDone = false;
        // For the Performance log (Logs tab): one call per frame, without the switch it costs one look at a flag
        com.shokiteufel.shokimod.util.PerfSampler.bild();
        com.shokiteufel.shokimod.util.DungeonLog.bild();
        // The popup also runs outside SkyBlock, so that the test button
        // in the settings window shows something everywhere.
        // The sandbox draws the preview itself, above its window - here it would lie underneath
        if (!(Minecraft.getInstance().gui.screen() instanceof BannerDesignScreen)) DropBanner.render(graphics);

        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.gui.hud.isHidden()) return;
        if (client.level == null) return;
        if (!GameState.Server.isSkyblock()) return;

        // Nameplates are drawn as HUD, not as text in the world:
        // this way they are reliably in front of the Glow post effect
        BossNameplateRenderer.render(graphics, client, deltaTracker.getGameTimeDeltaPartialTick(true));
        // Garden > Visitor Reward Warning > Show over Name: the reward above the visitor's name
        VisitorRewardNames.render(graphics, client, deltaTracker.getGameTimeDeltaPartialTick(true));
        // Misc > Hotbar cooldowns: the numbers on the slots of the bar (calculated ready by the tick, only drawn here)
        HotbarCooldownHud.render(graphics);

        // Fallback: if the call before the player list did not arrive in this frame (the hook did not find its target in this game version),
        // the panels come here, as up to 2.3.14 - then they lie over the player list, but they are never missing
        if (!done) {
            if (!fallbackNoted) {
                fallbackNoted = true;
                com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Hud] the panels are drawn at the end of the frame: the hook before the player list did not fire");
            }
            renderPanels(graphics);
        }
    }

    /** The hook before the chat (HudRenderMixin): draws the panels and remembers that the end of the frame does not have to do it again */
    public static void renderPanelsBeforeChat(GuiGraphicsExtractor graphics) {
        panelsDone = true;
        if (!hookNoted) {
            hookNoted = true;
            com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Hud] the panels are drawn before the chat and the player list (Tab), so both cover them");
        }
        renderPanels(graphics);
    }

    /**
     * The panels of this mod, drawn before the chat and the player list (Tab key) instead of at the end of the frame: this way both lie over them, instead
     * of having to be read through the panels (user 18.11.: "Shoki's tabs should be behind the Tab window",
     * 19.11.: "like Tab, the chat should also lie over Shoki's windows"). The call comes from the HudRenderMixin, exactly before the drawing of the
     * chat. Banners and nameplates stay at the end of the frame ({@link #render}): an alert should also be visible with the key pressed.
     */
    public static void renderPanels(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.gui.hud.isHidden()) return;
        if (client.level == null) return;
        if (!GameState.Server.isSkyblock()) return;

        // While setting up banners or panels, the panels should not be in between.
        // With any other open window the NearbyOverlayMixin draws them on top of it -
        // drawing them here once more costs the same work and disappears behind the window.
        // Exception: Skill progress and its bar lie UNDER the window in inventory, chest and storage (user request, 4.12.): this pass lies underneath anyway, so it draws
        // them, and the overlay above the window leaves them out (SafariHud#drawsInPass)
        net.minecraft.client.gui.screens.Screen open = client.gui.screen();
        if (open != null) {
            if (SafariHud.isWindowWithSlots(open.getClass())) SafariHud.renderBelowWindows(graphics);
            return;
        }
        SafariHud.render(graphics);
        // The Funny Map: the whole dungeon, drawn after the panels so that it lies over the map of NoammAddons
        com.shokiteufel.shokimod.dungeonkarte.FunnyKarteHud.render(graphics);
    }
}
