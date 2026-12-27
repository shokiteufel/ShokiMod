package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.BannerDesignScreen;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The panels above an open window.
 *
 * As soon as a window is open, Minecraft lays a dark veil over everything
 * that was drawn before - world and HUD alike. A panel from the
 * normal HUD pass lies underneath it and then looks grey, although its text is
 * white. That is why all panels are drawn once more on top here.
 *
 * Deliberately an ordinary class and not a mixin: the two mixins - one for
 * drawing, one for the click - call from here. Mixin classes should
 * not call each other, after all their contents are moved into the target
 * classes.
 */
public final class NearbyOverlay {

    private NearbyOverlay() {
    }

    public static boolean shown() {
        return ModConfig.INSTANCE.mobVisuals.masterEnabled && ModConfig.INSTANCE.mobVisuals.showNearbyHud
                && !(Minecraft.getInstance().gui.screen() instanceof HudEditorScreen);
    }

    /**
     * Is any panel switched on at all?
     *
     * This question comes before every frame with an open window. If all panels are off,
     * the pass ends here without starting the drawing routine.
     */
    public static boolean anyPanel() {
        // Draw even if not a single panel is on: the hint above the
        // Hunting Box does not depend on them
        if (HuntingBoxOverlay.shown()) return true;
        // The Funny Map too: it stays when you open the inventory or a container
        if (com.shokiteufel.shokimod.dungeonkarte.FunnyKarte.sichtbar()) return true;
        for (SafariHud.Panel panel : SafariHud.panels()) {
            if (panel.visible()) return true;
        }
        return false;
    }

    /** Has the ordinary path (the injection at the end of Screen.extractRenderState) drawn in this frame? The fallback ({@link #drawIfMissed}) asks for this. */
    private static boolean drawnThisFrame = false;
    private static boolean fallbackNoted = false;
    private static boolean standInNoted = false;
    private static boolean fillNoted = false;

    /** Pure: is a window with this edge and size as large as the screen (or larger)? An ordinary chest window is 176 wide and sits in the middle */
    static boolean fillsScreen(int left, int top, int width, int height, int screenWidth, int screenHeight) {
        return screenWidth > 0 && screenHeight > 0 && left <= 0 && top <= 0 && width >= screenWidth && height >= screenHeight;
    }

    /** Has a storage overview made this container window as large as the screen? */
    public static boolean fillsScreen(net.minecraft.client.gui.screens.Screen screen) {
        if (!(screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)) return false;
        com.shokiteufel.shokimod.mixin.AbstractContainerScreenAccessor window = (com.shokiteufel.shokimod.mixin.AbstractContainerScreenAccessor) screen;
        return fillsScreen(window.shokimod$leftPos(), window.shokimod$topPos(), window.shokimod$imageWidth(), window.shokimod$imageHeight(), screen.width, screen.height);
    }

    /** Called by the injection at the start of every frame of a window: nothing has been drawn yet in this frame */
    public static void frameStart() {
        drawnThisFrame = false;
        behindDrawnThisFrame = false;
        fallbackAsked = false;
    }

    /** Has {@link #drawIfMissed} already been asked in this frame? It is called at the end of the window's method and once more after the call of that method (GuiScreenPassMixin) */
    private static boolean fallbackAsked = false;

    /** Noted that drawing happened in this frame */
    static void markDrawn() {
        drawnThisFrame = true;
    }

    static boolean drawnThisFrame() {
        return drawnThisFrame;
    }

    /**
     * Called by the injection at the end of every frame of a window (ScreenFallbackMixin): if the ordinary path has not drawn the panels in this frame - because a window
     * cancels it, like Skysoft's storage overview -, this fallback draws them, in a new layer above everything. Only above container windows and only if a panel is on.
     * If the ordinary path ran, the call costs two queries.
     */
    public static void drawIfMissed(GuiGraphicsExtractor graphics, net.minecraft.client.gui.screens.Screen screen) {
        if (fallbackAsked) return;
        fallbackAsked = true;
        // A storage overview that is a window of its own (it keeps the container window inside): the ordinary path draws nothing over it, so Chest value comes here, above it
        if (com.shokiteufel.shokimod.util.WrappedScreens.standsIn(screen)) {
            if (!anyPanel()) return;
            if (!standInNoted) {
                standInNoted = true;
                com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Hud] a window ({}) stands in for a container window: only Chest value in front of it", screen.getClass().getName());
            }
            graphics.nextStratum();
            drawFront(graphics);
            return;
        }
        if (!(screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) || !anyPanel()) return;
        if (drawnThisFrame) {
            // The ordinary path ran: the overview no longer cancels it (it was switched off) - the panels lie as usual again
            if (behindOverlay(screen)) forgetOverlay();
            return;
        }
        // An overview cancels the ordinary path: from the next frame on drawBehindOverlay draws the panels BEHIND it; here, above everything, only Chest value
        rememberOverlay(screen);
        if (!fallbackNoted) {
            fallbackNoted = true;
            com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Hud] a window ({}) cancels the normal drawing: the panels lie behind it, only Chest value in front of it", screen.getClass().getName());
        }
        graphics.nextStratum();
        drawFront(graphics);
    }

    /**
     * The window whose ordinary path was cancelled in an earlier frame - Skysoft's storage overview (Storage Overlay) draws its picture in a layer of its own above the window and
     * cancels {@code Screen.extractRenderState}. With it the panels lie BEHIND the overview, only Chest value in front of it (the user's request, 5.12.: "of the whole HUD everything should be behind the Storage
     * overlay, only the Chest value in front of it"). Held weakly: a closed window does not linger, a new one is a different window.
     */
    private static java.lang.ref.WeakReference<Object> overlayScreen = null;

    /** Has drawBehindOverlay already drawn the panels in this frame? Then the ordinary path, if it did run, only draws Chest value */
    private static boolean behindDrawnThisFrame = false;

    /** Remembers the window whose ordinary path was cancelled */
    static void rememberOverlay(Object screen) {
        if (screen == null) return;
        java.lang.ref.WeakReference<Object> current = overlayScreen;
        if (current == null || current.get() != screen) overlayScreen = new java.lang.ref.WeakReference<>(screen);
    }

    /** Forgets it: the ordinary path ran again */
    static void forgetOverlay() {
        overlayScreen = null;
    }

    /** With this window, do the panels lie behind an overview that cancels the ordinary path? */
    static boolean behindOverlay(Object screen) {
        java.lang.ref.WeakReference<Object> current = overlayScreen;
        return screen != null && current != null && current.get() == screen;
    }

    /**
     * Called by the injection before the window itself is drawn (ScreenFallbackMixin: after the background, before {@code Screen.extractRenderState} and therefore BEFORE Skysoft's layer, which follows before the
     * deferred elements): for a window whose ordinary path was cancelled in a previous frame, all panels except Chest value and the Funny Map come here - they then lie
     * below the overview. Afterwards the fallback ({@link #drawIfMissed}) draws Chest value above it. In the first frame of such a window nobody knows yet that the overview cancels
     * the path: there the panels are missing for a single frame.
     */
    public static void drawBehindOverlay(GuiGraphicsExtractor graphics, net.minecraft.client.gui.screens.Screen screen) {
        if (!behindOverlay(screen) || !anyPanel()) return;
        behindDrawnThisFrame = true;
        SafariHud.renderBehindOverlay(graphics);
        com.shokiteufel.shokimod.dungeonkarte.FunnyKarteHud.render(graphics);
    }

    /** What stands above the storage overview: the hint above the Hunting Box, Chest value and the hover checks of the lists - the other panels lie behind it */
    private static void drawFront(GuiGraphicsExtractor graphics) {
        markDrawn();
        HuntingBoxOverlay.draw(graphics);
        SafariHud.renderFrontOverlay(graphics);
        ShopValueHud.updateHover();
        SackValueHud.updateHover();
        HuntingBoxValueHud.updateHover();
        drawNegativeTooltip(graphics);
    }

    public static void draw(GuiGraphicsExtractor graphics) {
        markDrawn();
        // The panel above the Hunting Box does not belong to the panels of the game
        // and does not follow their rules: it appears exactly where it is needed
        HuntingBoxOverlay.draw(graphics);

        // Over a game menu the panels belong there - over a window of a
        // mod they do not. Whoever has the winnings list or the settings open wants to
        // read them and not look through panels; in the setup window
        // they draw themselves anyway, at the spot they are dragged to.
        net.minecraft.client.gui.screens.Screen offen = Minecraft.getInstance().gui.screen();
        // The chat belongs here: with it the ordinary path stops drawing
        // (every open window counts there), and here it did not get through so far either,
        // because it is not a container window. So the panels fell through between the two
        // paths and disappeared as soon as someone wanted to type something
        if (offen != null && !panelsDrawnOver(offen)) {
            return;
        }
        // A storage overview that makes the container window as large as the screen and draws itself in it (NoammAddons from 1.3.8 on): every panel would lie "on the
        // window" then. Of the panels only Chest value belongs in front of an overview, in a layer of its own above its picture
        if (fillsScreen(offen)) {
            if (!fillNoted) {
                fillNoted = true;
                com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Hud] a container window ({}) fills the whole screen: a storage overview draws in it, only Chest value in front of it", offen.getClass().getName());
            }
            graphics.nextStratum();
            SafariHud.renderFrontOverlay(graphics);
            ShopValueHud.updateHover();
            SackValueHud.updateHover();
            HuntingBoxValueHud.updateHover();
            drawNegativeTooltip(graphics);
            return;
        }
        // The same selection as during play - what is switched on and belongs here. With the chat open the injection at the start
        // of the chat window has already drawn them (drawUnderChat), below the chat; only if that did not take effect do they come here, above the chat
        boolean schonUnterDemChat = panelsUnderChat;
        panelsUnderChat = false;
        if (!(offen instanceof net.minecraft.client.gui.screens.ChatScreen && schonUnterDemChat)) {
            // If drawBehindOverlay has already placed the other panels behind the window in this frame (the overview cancelled the path in the previous frame, now it ran), only Chest value comes here
            if (behindDrawnThisFrame) SafariHud.renderFrontOverlay(graphics);
            else SafariHud.render(graphics);
            // NPC Shop Values: which piece of the window does the line under the pointer point to? In the next frame it lights up
            ShopValueHud.updateHover();
            // Sack value: which item of the sack does the line under the pointer point to? In the next frame it lights up
            SackValueHud.updateHover();
            // Hunting Box value: which shard of the box does the line under the pointer point to? In the next frame it lights up
            HuntingBoxValueHud.updateHover();
            // The Funny Map after the panels, as in the game (HudRenderer): with an open inventory or container it stays visible
            if (!behindDrawnThisFrame) com.shokiteufel.shokimod.dungeonkarte.FunnyKarteHud.render(graphics);
        }
        drawNegativeTooltip(graphics);
    }

    /**
     * Do the panels draw over this window? Only over container windows (inventory, chests, Bazaar ...) and the chat. What is not drawn must not swallow a click
     * either: the shopping list of the visitors stood invisibly over the settings window (/shoki) and took away clicks on its lines there (no longer since 2.6.4).
     */
    static boolean panelsDrawnOver(net.minecraft.client.gui.screens.Screen screen) {
        return screen != null && panelsDrawnOver(screen.getClass());
    }

    /** Like {@link #panelsDrawnOver(net.minecraft.client.gui.screens.Screen)}, by the class of the window - testable without the game this way */
    static boolean panelsDrawnOver(Class<?> screen) {
        return screen != null
                && (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class.isAssignableFrom(screen)
                || net.minecraft.client.gui.screens.ChatScreen.class.isAssignableFrom(screen));
    }

    /** Has the injection at the start of the chat window already drawn the panels in this frame? Reset in {@link #draw} */
    private static boolean panelsUnderChat = false;
    private static boolean underChatNoted = false;

    /**
     * With the chat open, draw the panels before the chat, so that the chat lies above them (see ChatScreenPanelsMixin). The same selection and
     * the same conditions as during play (SafariHud.render itself asks about SkyBlock, hidden interface and what is switched on).
     */
    public static void drawUnderChat(GuiGraphicsExtractor graphics) {
        if (!anyPanel()) return;
        panelsUnderChat = true;
        if (!underChatNoted) {
            underChatNoted = true;
            com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Hud] with the chat open the panels are drawn before the chat, so the chat covers them");
        }
        SafariHud.render(graphics);
        com.shokiteufel.shokimod.dungeonkarte.FunnyKarteHud.render(graphics);
    }

    private static HudPanel tooltipKasten;
    private static net.minecraft.client.gui.Font tooltipSchrift;
    private static java.util.List<String> tooltipZeilen = java.util.List.of();
    private static int tooltipBreite;

    /** Pointer on "Negative:" in the profit tracker: shows what deducted how much */
    private static void drawNegativeTooltip(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        SafariHud.Panel panel = SafariHud.Panel.PROFIT;
        if (client.gui.screen() == null || client.getWindow() == null || !panel.visible()) return;

        double mouseX = client.mouseHandler.xpos() * client.getWindow().getGuiScaledWidth()
                / client.getWindow().getScreenWidth();
        double mouseY = client.mouseHandler.ypos() * client.getWindow().getGuiScaledHeight()
                / client.getWindow().getScreenHeight();
        HudPanel content = panel.build();
        int row = content.rowAt(client.font, SafariHud.originX(panel), SafariHud.originY(panel),
                SafariHud.scaleNow(panel, panel.scale()), mouseX, mouseY);
        if (row < 0) return;
        // Pointer on "+N more": which goods the line summarises, with their value
        if (row == ProfitHud.moreRow()) {
            drawRestTooltip(graphics, client, mouseX, mouseY);
            return;
        }
        if (row != ProfitHud.negativeRow()) return;

        // The lines apply as long as the panel is the same: SafariHud only rebuilds it when its content changes - not in every frame
        if (content != tooltipKasten || client.font != tooltipSchrift) {
            tooltipKasten = content;
            tooltipSchrift = client.font;
            java.util.Map<String, Double> parts = com.shokiteufel.shokimod.handler.ProfitTracker.negatives();
            java.util.List<String> built = new java.util.ArrayList<>();
            if (parts.isEmpty()) built.add("Nothing deducted yet");
            java.util.Map<String, Long> used = com.shokiteufel.shokimod.handler.ProfitTracker.negativeCounts();
            for (var entry : parts.entrySet()) {
                Long amount = used.get(entry.getKey());
                built.add(entry.getKey() + (amount == null ? "" : " x" + amount) + " - "
                        + com.shokiteufel.shokimod.util.ItemValue.format(-entry.getValue()));
            }
            int breit = 0;
            for (String line : built) breit = Math.max(breit, client.font.width(line));
            tooltipZeilen = built;
            tooltipBreite = breit;
        }
        java.util.List<String> lines = tooltipZeilen;
        int width = tooltipBreite;
        int x = (int) mouseX + 10;
        int y = (int) mouseY + 10;
        int height = lines.size() * 10 + 6;
        int screenW = client.getWindow().getGuiScaledWidth();
        int screenH = client.getWindow().getGuiScaledHeight();
        if (x + width + 8 > screenW) x = Math.max(0, (int) mouseX - width - 14);
        if (y + height > screenH) y = Math.max(0, screenH - height);
        graphics.fill(x - 3, y - 3, x + width + 3, y + lines.size() * 10 + 1, 0xF0100010);
        graphics.fill(x - 2, y - 2, x + width + 2, y + lines.size() * 10, 0xF0200030);
        for (int i = 0; i < lines.size(); i++) {
            graphics.text(client.font, lines.get(i), x, y + i * 10, 0xFFFF5555, true);
        }
    }

    /** At most this many goods are named by the tooltip over "+N more" */
    private static final int REST_LINES = 25;

    /**
     * Pointer on "+N more" in the profit tracker: the goods that the line summarises, each with its value (the user's request, 4.12.: "at +x Other also list the value of the Other items, and
     * when you have the inventory open and hover over it, it should list which items with which value"). The names in the colour of their goods, the values on the right in gold.
     */
    private static void drawRestTooltip(GuiGraphicsExtractor graphics, Minecraft client, double mouseX, double mouseY) {
        java.util.List<ProfitHud.RestLine> lines = ProfitHud.restLines(ProfitHud.hiddenRows(), REST_LINES);
        if (lines.isEmpty()) return;
        net.minecraft.client.gui.Font font = client.font;
        int nameWidth = 0;
        int valueWidth = 0;
        for (ProfitHud.RestLine line : lines) {
            nameWidth = Math.max(nameWidth, font.width(line.name()));
            valueWidth = Math.max(valueWidth, font.width(line.value()));
        }
        int width = nameWidth + (valueWidth > 0 ? 12 + valueWidth : 0);
        int x = (int) mouseX + 10;
        int y = (int) mouseY + 10;
        int height = lines.size() * 10 + 6;
        int screenW = client.getWindow().getGuiScaledWidth();
        int screenH = client.getWindow().getGuiScaledHeight();
        if (x + width + 8 > screenW) x = Math.max(0, (int) mouseX - width - 14);
        if (y + height > screenH) y = Math.max(0, screenH - height);
        graphics.fill(x - 3, y - 3, x + width + 3, y + lines.size() * 10 + 1, 0xF0100010);
        graphics.fill(x - 2, y - 2, x + width + 2, y + lines.size() * 10, 0xF0200030);
        for (int i = 0; i < lines.size(); i++) {
            ProfitHud.RestLine line = lines.get(i);
            int colour = line.itemId() == null ? 0xFFAAAAAA : (com.shokiteufel.shokimod.handler.ProfitTracker.colourOf(line.itemId()) | 0xFF000000);
            graphics.text(font, line.name(), x, y + i * 10, colour, true);
            if (!line.value().isEmpty()) {
                graphics.text(font, line.value(), x + width - font.width(line.value()), y + i * 10, line.negative() ? 0xFFFF5555 : 0xFFFFAA00, true);
            }
        }
    }

    /** Is the player currently holding a Shift key? */
    private static boolean shiftDown() {
        return com.mojang.blaze3d.platform.InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_LSHIFT)
                || com.mojang.blaze3d.platform.InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_RSHIFT);
    }

    /**
     * Does a panel currently accept clicks?
     *
     * Only in your own inventory. The panels are drawn over every container, and
     * it should stay that way - but a click in another window belongs to that
     * window. A profile book, a chest or the SkyBlock menu have a button at the same
     * spot, and then the counter was at zero without anyone having
     * touched it.
     */
    public static boolean interactive() {
        return Minecraft.getInstance().gui.screen()
                instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen;
    }

    /** Is this the title of a Party Finder window (Catacombs or Kuudra)? */
    static boolean partyFinderTitle(String title) {
        return title != null && title.contains("Party Finder");
    }

    /** The party panel takes clicks in your own inventory and in the Party Finder, where one looks for more people */
    private static boolean partyClickable() {
        if (interactive()) return true;
        net.minecraft.client.gui.screens.Screen screen = Minecraft.getInstance().gui.screen();
        return screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>
                && partyFinderTitle(screen.getTitle().getString()) && panelsDrawnOver(screen) && !behindOverlay(screen);
    }

    /** Is there anything clickable at all with an open window? */
    public static boolean anyClickable() {
        boolean own = interactive();
        boolean hunting = HuntingBoxOverlay.shown();
        // The shopping list of the visitors also stands before the chat, a visitor's window and the Bazaar (see VisitorWindow.screenAllowsList)
        // ... but only where it is also drawn: not over the settings window, the HUD editor and other windows of the mod
        // ... and the price type in the Recipe cost panel (its window is always a container window; it is only visible in the recipe window)
        // ... and the price type in the Sack value panel (it only stands in the window of a sack, also a container window)
        // ... and in the Hunting Box value panel (only stands in the Hunting Box, also a container window)
        boolean visitors = (SafariHud.Panel.VISITOR_LIST.visible() || SafariHud.Panel.RECIPE_COST.visible() || SafariHud.Panel.SACK_VALUE.visible()
                || SafariHud.Panel.HUNTING_BOX_VALUE.visible())
                && panelsDrawnOver(Minecraft.getInstance().gui.screen())
                // What lies behind the storage overview takes no clicks: they belong to the overview
                && !behindOverlay(Minecraft.getInstance().gui.screen());
        if (!own) return anyClickable(false, hunting, false, false, false, false, visitors, false, SafariHud.Panel.PARTY_LIST.visible() && partyClickable());
        return anyClickable(true, hunting, shown(), SafariHud.Panel.PROFIT.visible(), SafariHud.Panel.SEATRACKER.visible(),
                SafariHud.Panel.SKILL_XP.visible() || SafariHud.Panel.TREASURE.visible(), visitors, SafariHud.Panel.GARDEN_PLOTS.visible(), SafariHud.Panel.PARTY_LIST.visible());
    }

    /**
     * Pure: is there anything clickable? In your own inventory every panel that is shown counts; in every other window a click belongs to the window - except on the
     * hunting button, on the shopping list of the visitors and on the price type button of Recipe cost ({@code visitorList} stands for both panels that also accept clicks over other
     * windows; {@code partyList}: the party panel, only in your own inventory). The shopping list stands where you wait for its items (at the visitor, in the Bazaar), and its click only swallows if it lies on a
     * line with a visitor or item; that of Recipe cost only if it lies on the button in the heading.
     */
    static boolean anyClickable(boolean ownInventory, boolean hunting, boolean nearby, boolean profit, boolean seaTracker, boolean skillXpOrTreasure,
                                boolean visitorList, boolean gardenPlots, boolean partyList) {
        if (!ownInventory) return hunting || visitorList || partyList;
        return hunting || nearby || profit || seaTracker || skillXpOrTreasure || visitorList || gardenPlots || partyList;
    }

    /** Is the pointer on a line? Then act and swallow the click (every mouse button, except for the party panel: there the button decides) */
    public static boolean handleClick(double mouseX, double mouseY) {
        return handleClick(mouseX, mouseY, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
    }

    /** Like {@link #handleClick(double, double)}, with the pressed button: the party panel opens its menu with the right one, the rest does not ask for it */
    public static boolean handleClick(double mouseX, double mouseY, int button) {
        if (Minecraft.getInstance().gui.screen() instanceof HudEditorScreen) return false;
        // The menu of the party panel lies above everything, also above the button of the box: it gets the click first (only where it can be opened)
        if (partyClickable() && PartyHud.handleMenuClick(mouseX, mouseY, button)) return true;
        // First the button above the box: it lies above everything else, so it also
        // gets the click first
        if (HuntingBoxOverlay.handleClick(mouseX, mouseY)) return true;

        // Everything else belongs to your own inventory - except for the shopping list of the visitors: it also stands before the chat, a visitor's window and the
        // Bazaar. Its click on an item searches for it in the Bazaar; if the click lies on no line with a visitor or item, it stays with the window
        if (!interactive()) {
            if (!panelsDrawnOver(Minecraft.getInstance().gui.screen())) return false;
            // Behind the storage overview: a click belongs to the overview, not to the panel underneath
            if (behindOverlay(Minecraft.getInstance().gui.screen())) return false;
            // Party Finder: the names of your party open their menu there as well
            if (SafariHud.Panel.PARTY_LIST.visible() && partyClickable() && PartyHud.handleClick(mouseX, mouseY, button)) return true;
            // The button in the heading of Recipe cost (above the recipe window): switches Insta Buy and Buy Order; a click next to it stays with the window
            if (SafariHud.Panel.RECIPE_COST.visible() && RecipeCostHud.handleClick(mouseX, mouseY)) return true;
            // The button in the heading of Sack value (next to the window of a sack): switches Insta Sell and Sell Order; a click next to it stays with the window
            if (SafariHud.Panel.SACK_VALUE.visible() && SackValueHud.handleClick(mouseX, mouseY)) return true;
            // The button in the heading of Hunting Box value (next to the window of the box): switches Insta Sell and Sell Order; a click next to it stays with the window
            if (SafariHud.Panel.HUNTING_BOX_VALUE.visible() && HuntingBoxValueHud.handleClick(mouseX, mouseY)) return true;
            return SafariHud.Panel.VISITOR_LIST.visible() && VisitorShoppingHud.handleClick(mouseX, mouseY);
        }

        if (shown()) {
            SafariHud.Panel panel = SafariHud.Panel.NEARBY;
            HudPanel content = NearbyHud.build();
            int row = content.rowAt(Minecraft.getInstance().font,
                    SafariHud.originX(panel), SafariHud.originY(panel), SafariHud.scaleNow(panel, panel.scale()), mouseX, mouseY);
            if (row >= 0 && NearbyHud.click(row)) return true;
        }

        if (SafariHud.Panel.PROFIT.visible()) {
            SafariHud.Panel panel = SafariHud.Panel.PROFIT;
            HudPanel content = panel.build();
            int row = content.rowAt(Minecraft.getInstance().font,
                    SafariHud.originX(panel), SafariHud.originY(panel), SafariHud.scaleNow(panel, panel.scale()), mouseX, mouseY);
            // In the heading: behind it the reset button (only in the current run), otherwise a
            // click switches the period - run, day, all
            if (row == 0) {
                double titleX = (mouseX - SafariHud.originX(panel)) / SafariHud.scaleNow(panel, panel.scale()) - HudPanel.padding();
                // [Add]: the selection mode, in which a click on a stack in the inventory takes it into the tracker
                if (ProfitHud.addAt(Minecraft.getInstance().font, titleX)) {
                    com.shokiteufel.shokimod.handler.InventoryPick.toggle();
                    SafariHud.invalidate(panel);
                    return true;
                }
                if (ProfitHud.resetAt(Minecraft.getInstance().font, titleX)) {
                    com.shokiteufel.shokimod.handler.ProfitTracker.askReset();
                    return true;
                }
                if (ProfitHud.pauseAt(Minecraft.getInstance().font, titleX)) {
                    com.shokiteufel.shokimod.handler.ProfitTracker.pauseByHand();
                    SafariHud.invalidate(panel);
                    return true;
                }
                com.shokiteufel.shokimod.handler.ProfitTracker.cycleView();
                SafariHud.invalidate(panel);
                return true;
            }

            // In front of every item there are two buttons. Which one is meant is told by the distance
            // from the left edge of the text - calculated in the dimensions of the panel, because
            // it is drawn enlarged
            String itemId = ProfitHud.itemAt(row);
            if (itemId != null && SafariHud.scaleNow(panel, panel.scale()) > 0) {
                double localX = (mouseX - SafariHud.originX(panel)) / SafariHud.scaleNow(panel, panel.scale()) - HudPanel.padding();
                int direction = ProfitHud.buttonAt(Minecraft.getInstance().font, localX);
                if (direction == 2) {
                    // The red cross removes the item completely - but only after the
                    // confirmation in the window
                    com.shokiteufel.shokimod.handler.ProfitTracker.askRemove(itemId);
                    return true;
                }
                if (direction != 0) {
                    // Steps of ten with Shift: clicking away thirty pieces one by one
                    // would no longer be a touch-up
                    int step = shiftDown() ? 10 : 1;
                    com.shokiteufel.shokimod.handler.ProfitTracker.adjust(itemId, direction * step);
                    SafariHud.invalidate(panel);
                    return true;
                }
            }
        }

        if (SafariHud.Panel.SEATRACKER.visible()) {
            SafariHud.Panel panel = SafariHud.Panel.SEATRACKER;
            HudPanel content = panel.build();
            int row = content.rowAt(Minecraft.getInstance().font,
                    SafariHud.originX(panel), SafariHud.originY(panel), SafariHud.scaleNow(panel, panel.scale()), mouseX, mouseY);
            // The heading switches between Total and Session
            if (row == 0) {
                double localX = (mouseX - SafariHud.originX(panel)) / SafariHud.scaleNow(panel, panel.scale()) - HudPanel.padding();
                if (SeaTrackerHud.resetAt(Minecraft.getInstance().font, localX)) {
                    com.shokiteufel.shokimod.handler.SeaCreatureTracker.askReset();
                    return true;
                }
                if (SeaTrackerHud.pauseAt(Minecraft.getInstance().font, localX)) {
                    com.shokiteufel.shokimod.handler.SeaCreatureTracker.pauseByHand();
                    SafariHud.invalidate(panel);
                    return true;
                }
                com.shokiteufel.shokimod.handler.SeaCreatureTracker.toggleView();
                SafariHud.invalidate(panel);
                return true;
            }
        }

        if (SafariHud.Panel.SKILL_XP.visible()) {
            SafariHud.Panel panel = SafariHud.Panel.SKILL_XP;
            HudPanel content = panel.build();
            int row = content.rowAt(Minecraft.getInstance().font,
                    SafariHud.originX(panel), SafariHud.originY(panel), SafariHud.scaleNow(panel, panel.scale()), mouseX, mouseY);
            // The reset button sits in the heading, next to the name
            double titleX = (mouseX - SafariHud.originX(panel)) / SafariHud.scaleNow(panel, panel.scale()) - HudPanel.padding();
            if (row == 0 && SkillXpHud.resetAt(Minecraft.getInstance().font, titleX)) {
                com.shokiteufel.shokimod.handler.SkillXpTracker.askReset();
                SafariHud.invalidate(panel);
                return true;
            }
            if (row == 0 && SkillXpHud.pauseAt(Minecraft.getInstance().font, titleX)) {
                com.shokiteufel.shokimod.handler.SkillXpTracker.pauseByHand(System.currentTimeMillis());
                SafariHud.invalidate(panel);
                return true;
            }
        }

        if (SafariHud.Panel.TREASURE.visible()) {
            SafariHud.Panel panel = SafariHud.Panel.TREASURE;
            float scale = SafariHud.scaleNow(panel, panel.scale());
            int row = panel.build().rowAt(Minecraft.getInstance().font, SafariHud.originX(panel), SafariHud.originY(panel), scale, mouseX, mouseY);
            double titleX = (mouseX - SafariHud.originX(panel)) / scale - HudPanel.padding();
            if (row == 0 && TreasureHud.resetAt(Minecraft.getInstance().font, titleX)) {
                com.shokiteufel.shokimod.handler.TreasureTracker.askReset();
                SafariHud.invalidate(panel);
                return true;
            }
        }

        // Garden: a click on a number of the plot map teleports; one on the list of visitors removes a name or searches for an item in the Bazaar
        if (SafariHud.Panel.GARDEN_PLOTS.visible() && GardenPlotsHud.handleClick(mouseX, mouseY)) return true;
        if (SafariHud.Panel.VISITOR_LIST.visible() && VisitorShoppingHud.handleClick(mouseX, mouseY)) return true;
        // Party: a right-click on a name of the party opens its menu (Kick, PV, Trade)
        if (SafariHud.Panel.PARTY_LIST.visible() && PartyHud.handleClick(mouseX, mouseY, button)) return true;

        // Last: if the selection mode is on, a click on a stack in your own inventory takes it into the Profit Tracker. Only here,
        // so that a panel lying over the inventory keeps its clicks
        return com.shokiteufel.shokimod.handler.InventoryPick.handleClick(shiftDown());
    }
}
