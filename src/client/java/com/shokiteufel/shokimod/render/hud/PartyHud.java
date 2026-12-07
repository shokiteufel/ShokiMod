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
 * Der Kasten zu Guild / Party > Party > Show party panel: wer in der Party ist (siehe {@link PartyPanelLines}), der Leiter zuerst, vor jedem Namen der Kopf des Spielers (Wunsch des Users, 7.12.: "wie bei Skysoft der Player head noch vor dem Namen", {@link PartyHeads}). Bei offenem eigenem Inventar oeffnet ein Rechtsklick auf
 * einen Namen ein kleines Menue mit "Player Kick", "Transfer" (nur als Leiter), "Open PV" und "Trade Request" ({@link PartyActions}; Wunsch des Users, 6.12.).
 *
 * <p>Eigene Funktion, keine der 26.3-Umstellung. Er steht, solange man in einer Party ist, die die Mod aus dem Chat kennt (Beitritt, Austritt, {@code /party list}); im HUD-Editor
 * ({@code /shoki hud}) immer, mit einem Beispiel. Das Menue geht nur im eigenen Inventar auf ({@link NearbyOverlay#interactive()}), wie die Klicks bei Garden Plots; in jedem anderen Fenster
 * gehoert ein Klick dem Fenster. Es gehoert zu dem Fenster, in dem es aufging: wird das Fenster zu, ist es weg, und ebenso, wenn der Spieler die Party verlaesst.
 */
public final class PartyHud {

    /** Das Menue hat einen eigenen Untergrund, auch wenn der Kasten keinen hat: ueber den Plaetzen des Inventars waere die Schrift sonst nicht zu lesen */
    private static final float MENU_ALPHA = 0.85f;

    /** Wessen Menue offen ist (der Name aus der Liste), sonst null */
    private static String menuName = null;
    /** Wo der Rechtsklick lag, in Bildschirmpunkten; das Menue wird so geschoben, dass es auf den Bildschirm passt */
    private static double menuX = 0;
    private static double menuY = 0;
    /** In welchem Fenster es aufging; schwach gehalten, ein geschlossenes Fenster bleibt nicht haengen */
    private static WeakReference<Object> menuScreen = null;

    private PartyHud() {
    }

    /** Soll der Kasten jetzt gezeichnet werden? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.guild.party.showPanel) return false;
        return HudEditorScreen.isOpen() || !entries().isEmpty();
    }

    /** Die Plaetze jetzt: der Leiter, man selbst, die anderen - leer, wenn die Mod keine Party kennt */
    static List<PartyPanelLines.Entry> entries() {
        PartyRoster roster = PartyRoster.INSTANCE;
        List<String> others = roster.members();
        // Keine Party: nichts weiter fragen (der eigene Name braucht das Spiel)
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
        // Das Beispiel im HUD-Editor hat erfundene Namen: kein Nachschlagen, nur der Standardkopf
        return panel(entries, ModConfig.INSTANCE.guild.party.showHeads, sample ? PartyHeads::placeholder : PartyHeads::of);
    }

    /** Der Kasten aus den Plaetzen: die Ueberschrift, dann eine Zeile je Platz; {@code heads}: mit dem Kopf davor ({@code headOf} liefert ihn je Name, wird sonst nie gefragt) */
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

    // ------------------------------------------------------------------ Menue

    /** Steht dieser Platz auf der Freundesliste, soweit die Mod sie kennt? (Die gespeicherte Liste wird dafuer bei Bedarf eingesetzt.) */
    private static boolean friend(PartyPanelLines.Entry entry) {
        TabCompleteRosters.load();
        return FriendRoster.INSTANCE.isFriend(entry.name());
    }

    /** Das Menue: der Name als Ueberschrift, darunter die Zeilen; die unter dem Zeiger leuchtet gelb ({@code hovered} = Nummer der Zeile, -1: keine); {@code friend}: dann ohne "Add Friend"; {@code youLead}: man ist selbst der Leiter, dann mit "Transfer" */
    static HudPanel menuPanel(PartyPanelLines.Entry entry, boolean friend, boolean youLead, int hovered) {
        return menuPanel(entry, friend, youLead, true, hovered);
    }

    /** Wie oben; {@code kick}: mit "Player Kick" (falsch, wenn man laut Hypixel nur Mitglied ist, siehe Kick by role) */
    static HudPanel menuPanel(PartyPanelLines.Entry entry, boolean friend, boolean youLead, boolean kick, int hovered) {
        HudPanel panel = new HudPanel();
        panel.title(entry.name(), HudColours.AQUA);
        List<PartyActions.Action> actions = PartyActions.actionsFor(entry, friend, youLead, kick);
        for (int i = 0; i < actions.size(); i++) {
            panel.line(actions.get(i).label(), i == hovered ? HudColours.YELLOW : HudColours.WHITE);
        }
        return panel;
    }

    /** Rein: die linke (oder obere) Kante des Menues - dort, wo geklickt wurde, aber so, dass es ganz auf den Bildschirm passt */
    static int fit(double wanted, int size, int screen) {
        return (int) Math.max(0, Math.min(Math.round(wanted), screen - size));
    }

    /** Der Platz, dessen Menue offen ist - oder null (und das Menue ist zu), wenn es sich erledigt hat: anderes Fenster, Party verlassen, Kasten aus */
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

    /** Wo der Zeiger steht, in Bildschirmpunkten (wie beim Klick-Einsprung) */
    private static double[] mouse(Minecraft client) {
        double x = client.mouseHandler.xpos() * client.getWindow().getGuiScaledWidth() / client.getWindow().getScreenWidth();
        double y = client.mouseHandler.ypos() * client.getWindow().getGuiScaledHeight() / client.getWindow().getScreenHeight();
        return new double[] {x, y};
    }

    /** Gezeichnet vom Zeichenweg der Kaesten, gleich nach dem Kasten selbst (siehe {@code SafariHud.drawIfShown}): das Menue, wenn eines offen ist */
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
     * Ein Klick bei offenem Menue: auf einer Zeile fuehrt er den Befehl aus und schliesst das Menue; auf der Ueberschrift ist er verbraucht; daneben schliesst er das Menue und geht
     * weiter (ein Rechtsklick auf einen anderen Namen oeffnet dann gleich dessen Menue). Jede Maustaste zaehlt als "im Menue", nur die linke fuehrt aus.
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
     * Ein Klick bei offenem eigenem Inventar auf den Kasten (nicht aufs Menue): Ein Rechtsklick auf einen Namen oeffnet dessen Menue. Jeder Klick im Kasten ist verbraucht, damit er nicht auf einem
     * Platz des Inventars unter dem Kasten landet; einer neben dem Kasten bleibt beim Fenster. Mit "Right-click menu" aus tut der Kasten nichts und schluckt nichts.
     */
    public static boolean handleClick(double mouseX, double mouseY, int button) {
        SafariHud.Panel panel = SafariHud.Panel.PARTY_LIST;
        if (!ModConfig.INSTANCE.guild.party.rightClickMenu) return false;
        if (HudEditorScreen.isOpen() || !panel.visible() || !panel.showsHere() || !panel.showsNow()) return false;
        List<PartyPanelLines.Entry> entries = entries();
        if (entries.isEmpty()) return false;
        Minecraft client = Minecraft.getInstance();
        HudPanel content = panel.build();
        int row = content.rowAt(client.font, SafariHud.originX(panel), SafariHud.originY(panel), panel.scale(), mouseX, mouseY);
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
