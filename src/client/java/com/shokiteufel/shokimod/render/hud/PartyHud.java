package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.chat.FriendRoster;
import com.shokiteufel.shokimod.chat.PartyActions;
import com.shokiteufel.shokimod.chat.PartyPanelLines;
import com.shokiteufel.shokimod.chat.PartyRoster;
import com.shokiteufel.shokimod.chat.TabCompleteRosters;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.MouseButtons;
import com.shokiteufel.shokimod.handler.PartyInfoApi;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.function.Function;

/**
 * The panel for Guild / Party > Party > Show party panel: who is in the party (see {@link PartyPanelLines}), the leader first, in front of every name the player's head (the user's request, 7.12.: "like with Skysoft the player head in front of the name", {@link PartyHeads}). With your own inventory open, a right-click on
 * a name opens a small menu with "Player Kick", "Transfer" (only as leader), "Open PV" and "Trade Request" ({@link PartyActions}; the user's request, 6.12.).
 *
 * <p>A feature of its own, not one of the 26.3 migration. It stands as long as you are in a party that the mod knows from the chat (joining, leaving, {@code /party list}); in the HUD editor
 * ({@code /shoki hud}) always, with an example. The menu only opens in your own inventory ({@link NearbyOverlay#interactive()}), like the clicks with Garden Plots; in every other window
 * a click belongs to the window. It belongs to the window in which it opened: if the window closes, it is gone, and likewise if the player leaves the party.
 */
public final class PartyHud {

    /** The menu has its own background, even if the panel has none: over the slots of the inventory the text could otherwise not be read */
    private static final float MENU_ALPHA = 0.85f;

    /** Whose menu is open (the name from the list), otherwise null */
    private static String menuName = null;
    /** Where the right-click was, in screen points; the menu is pushed so that it fits on the screen */
    private static double menuX = 0;
    private static double menuY = 0;
    /** In which window it opened; held weakly, a closed window does not linger */
    private static WeakReference<Object> menuScreen = null;

    private PartyHud() {
    }

    /** Should the panel be drawn now? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.guild.party.showPanel) return false;
        return HudEditorScreen.isOpen() || !entries().isEmpty();
    }

    /** The places now: the leader, yourself, the others - empty if the mod knows no party */
    static List<PartyPanelLines.Entry> entries() {
        PartyRoster roster = PartyRoster.INSTANCE;
        List<String> others = roster.members();
        // No party: ask nothing further (your own name needs the game)
        if (others.isEmpty()) return List.of();
        return PartyPanelLines.entries(others, roster.leader(), selfName(), roster.offline());
    }

    private static String selfName() {
        Minecraft client = Minecraft.getInstance();
        return client == null || client.player == null ? null : client.player.getName().getString();
    }

    public static HudPanel build() {
        List<PartyPanelLines.Entry> entries = entries();
        boolean sample = false;
        if (entries.isEmpty()) {
            if (!HudEditorScreen.isOpen()) return new HudPanel();
            entries = PartyPanelLines.sample();
            sample = true;
        }
        // The example in the HUD editor has made-up names: no lookup, only the default head
        return panel(entries, ModConfig.INSTANCE.guild.party.showHeads, sample ? PartyHeads::placeholder : PartyHeads::of);
    }

    /** The panel from the places: the heading, then one line per place; {@code heads}: with the head in front ({@code headOf} supplies it per name, is otherwise never asked) */
    static HudPanel panel(List<PartyPanelLines.Entry> entries, boolean heads, Function<String, HudPanel.Head> headOf) {
        HudPanel panel = new HudPanel();
        panel.title(PartyPanelLines.title(entries.size()), HudColours.AQUA);
        for (PartyPanelLines.Entry entry : entries) {
            String text = PartyPanelLines.text(entry);
            if (heads) panel.head(headOf.apply(entry.name()), text, HudColours.WHITE);
            else panel.line(text, HudColours.WHITE);
        }
        return panel;
    }

    // ------------------------------------------------------------------ Menu

    /** Is this place on the friends list, as far as the mod knows it? (The saved list is used for this if needed.) */
    private static boolean friend(PartyPanelLines.Entry entry) {
        TabCompleteRosters.load();
        return FriendRoster.INSTANCE.isFriend(entry.name());
    }

    /** The menu: the name as heading, below it the lines; the one under the pointer glows yellow ({@code hovered} = number of the line, -1: none); {@code friend}: then without "Add Friend"; {@code youLead}: you are the leader yourself, then with "Transfer" */
    static HudPanel menuPanel(PartyPanelLines.Entry entry, boolean friend, boolean youLead, int hovered) {
        return menuPanel(entry, friend, youLead, true, hovered);
    }

    /** As above; {@code kick}: with "Player Kick" (false if according to Hypixel you are only a member, see Kick by role) */
    static HudPanel menuPanel(PartyPanelLines.Entry entry, boolean friend, boolean youLead, boolean kick, int hovered) {
        HudPanel panel = new HudPanel();
        panel.title(entry.name(), HudColours.AQUA);
        List<PartyActions.Action> actions = PartyActions.actionsFor(entry, friend, youLead, kick);
        for (int i = 0; i < actions.size(); i++) {
            panel.line(actions.get(i).label(), i == hovered ? HudColours.YELLOW : HudColours.WHITE);
        }
        return panel;
    }

    /** Pure: the left (or upper) edge of the menu - where the click was, but such that it fits completely on the screen */
    static int fit(double wanted, int size, int screen) {
        return (int) Math.max(0, Math.min(Math.round(wanted), screen - size));
    }

    /** The place whose menu is open - or null (and the menu is closed) if it has become obsolete: different window, party left, panel off */
    private static PartyPanelLines.Entry openEntry(Minecraft client) {
        String name = menuName;
        if (name == null) return null;
        WeakReference<Object> screen = menuScreen;
        if (screen == null || screen.get() != client.gui.screen() || !SafariHud.Panel.PARTY_LIST.visible()) {
            closeMenu();
            return null;
        }
        for (PartyPanelLines.Entry entry : entries()) {
            if (entry.name().equalsIgnoreCase(name)) return entry;
        }
        closeMenu();
        return null;
    }

    private static void closeMenu() {
        menuName = null;
        menuScreen = null;
    }

    /** Where the pointer is, in screen points (as with the click injection) */
    private static double[] mouse(Minecraft client) {
        double x = client.mouseHandler.xpos() * client.getWindow().getGuiScaledWidth() / client.getWindow().getScreenWidth();
        double y = client.mouseHandler.ypos() * client.getWindow().getGuiScaledHeight() / client.getWindow().getScreenHeight();
        return new double[] {x, y};
    }

    /** Drawn by the drawing path of the panels, right after the panel itself (see {@code SafariHud.drawIfShown}): the menu, if one is open */
    public static void drawMenu(GuiGraphicsExtractor graphics, Minecraft client) {
        PartyPanelLines.Entry entry = openEntry(client);
        if (entry == null || client.getWindow() == null) return;
        SafariHud.Panel panel = SafariHud.Panel.PARTY_LIST;
        float scale = panel.scale();
        boolean friend = friend(entry);
        boolean youLead = PartyPanelLines.youLead(entries());
        boolean kick = PartyInfoApi.kickAllowed();
        HudPanel plain = menuPanel(entry, friend, youLead, kick, -1);
        int left = fit(menuX, SafariHud.scaledWidth(panel, plain, client.font), client.getWindow().getGuiScaledWidth());
        int top = fit(menuY, Math.round(plain.height() * scale), client.getWindow().getGuiScaledHeight());
        double[] mouse = mouse(client);
        int row = plain.rowAt(client.font, left, top, scale, mouse[0], mouse[1]);
        HudPanel content = menuPanel(entry, friend, youLead, kick, row - 1);
        graphics.pose().pushMatrix();
        graphics.pose().translate(left, top);
        graphics.pose().scale(scale, scale);
        content.render(graphics, client.font, 0, 0, MENU_ALPHA);
        graphics.pose().popMatrix();
    }

    /**
     * A click with an open menu: on a line it runs the command and closes the menu; on the heading it is consumed; next to it it closes the menu and goes
     * on (a right-click on another name then opens that one's menu right away). Every mouse button counts as "in the menu", only the left one runs the command.
     */
    public static boolean handleMenuClick(double mouseX, double mouseY, int button) {
        Minecraft client = Minecraft.getInstance();
        PartyPanelLines.Entry entry = openEntry(client);
        if (entry == null || client.getWindow() == null) return false;
        SafariHud.Panel panel = SafariHud.Panel.PARTY_LIST;
        float scale = panel.scale();
        boolean friend = friend(entry);
        boolean youLead = PartyPanelLines.youLead(entries());
        boolean kick = PartyInfoApi.kickAllowed();
        HudPanel plain = menuPanel(entry, friend, youLead, kick, -1);
        int left = fit(menuX, SafariHud.scaledWidth(panel, plain, client.font), client.getWindow().getGuiScaledWidth());
        int top = fit(menuY, Math.round(plain.height() * scale), client.getWindow().getGuiScaledHeight());
        int row = plain.rowAt(client.font, left, top, scale, mouseX, mouseY);
        if (row < 0) {
            closeMenu();
            return false;
        }
        if (row >= 1 && MouseButtons.isLeft(button)) {
            List<PartyActions.Action> actions = PartyActions.actionsFor(entry, friend, youLead, kick);
            String command = row - 1 < actions.size() ? PartyActions.command(actions.get(row - 1), entry.name()) : null;
            closeMenu();
            if (command != null && client.getConnection() != null) client.getConnection().sendCommand(command);
        }
        return true;
    }

    /**
     * A click with your own inventory open on the panel (not on the menu): a right-click on a name opens its menu. Every click in the panel is consumed, so that it does not land on a
     * slot of the inventory under the panel; one next to the panel stays with the window. With "Right-click menu" off the panel does nothing and swallows nothing.
     */
    public static boolean handleClick(double mouseX, double mouseY, int button) {
        SafariHud.Panel panel = SafariHud.Panel.PARTY_LIST;
        if (!ModConfig.INSTANCE.guild.party.rightClickMenu) return false;
        if (HudEditorScreen.isOpen() || !panel.visible() || !panel.showsHere() || !panel.showsNow()) return false;
        List<PartyPanelLines.Entry> entries = entries();
        if (entries.isEmpty()) return false;
        Minecraft client = Minecraft.getInstance();
        HudPanel content = panel.build();
        int row = content.rowAt(client.font, SafariHud.originX(panel), SafariHud.originY(panel), SafariHud.scaleNow(panel, panel.scale()), mouseX, mouseY);
        if (row < 0) return false;
        String name = PartyPanelLines.nameAtRow(entries, row);
        if (name != null && MouseButtons.isRight(button)) {
            menuName = name;
            menuX = mouseX;
            menuY = mouseY;
            menuScreen = new WeakReference<>(client.gui.screen());
        }
        return true;
    }
}
