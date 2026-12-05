package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.ChestValue;
import com.shokiteufel.shokimod.handler.SackValue;
import com.shokiteufel.shokimod.mixin.AbstractContainerScreenAccessor;
import com.shokiteufel.shokimod.util.ItemValue;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

import java.util.List;

/**
 * Der Kasten zu Chest value: links neben der offenen Seite einer Enderchest (oder eines Rucksacks) die wertvollsten Gegenstaende, darunter die Summe dieser einen Seite (siehe
 * {@link ChestValue}).
 *
 * <p>Wunsch des Users (3.12.): "wenn man eine Enderchest aufhat, soll man die Total Value der Chest sehen, so dass nur die aktive Chest-Seite angezeigt wird, links an der Seite vom
 * Chest-Overlay". Die Zeilen sind die von Sack value ({@link SackValueHud#entries}); ueber ihnen steht, welche Seite gemeint ist ("Ender Chest (3/9)"). Es gibt keinen Knopf in der
 * Ueberschrift: Der Wert eines Gegenstands kommt aus dem Rechner von Estimated Item Value, dessen Preisart dort eingestellt wird.
 *
 * <p>Eigene Funktion, keine der 26.3-Umstellung. Er steht - je nach Einstellung "Position" - dicht links neben dem Fenster (rechter Rand des Kastens am linken Rand des Fensters, oben bei
 * der Oberkante), egal wie gross die GUI ist, oder dort, wo man ihn im HUD-Editor ({@code /shoki hud}) hingesetzt hat. Im HUD-Editor steht er immer, mit einem Beispiel.
 */
public final class ChestValueHud {

    private static final String TITLE = "Chest value";
    /** So gross ist das gewoehnliche Fenster einer Truhe: 176 Punkte breit, mit sechs Reihen 222 hoch; die Plaetze der Truhe liegen darin */
    private static final int WINDOW_WIDTH = 176;
    private static final int WINDOW_HEIGHT = 222;
    /** So weit darf ein Platz ueber den Rand hinaus liegen, ohne dass es auffaellt */
    private static final int SLACK = 8;

    private ChestValueHud() {
    }

    /** Soll der Kasten jetzt gezeichnet werden? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.inventory.sacks.chestValue.enabled) return false;
        return ChestValue.active() || HudEditorScreen.isOpen();
    }

    /** Das Beispiel im HUD-Editor */
    static SackValue.Result sample() {
        SackValue.Stack sword = new SackValue.Stack(10, "Hyperion", "§6", 1, List.of());
        SackValue.Stack bows = new SackValue.Stack(11, "Terminator", "§6", 1, List.of());
        SackValue.Stack books = new SackValue.Stack(12, "Wither Shield", "§6", 2, List.of());
        return new SackValue.Result(List.of(
                new SackValue.Row(sword, 880_000_000.0, 880_000_000L),
                new SackValue.Row(bows, 350_000_000.0, 350_000_000L),
                new SackValue.Row(books, 24_000_000.0, 48_000_000L)), 1_278_000_000L, 0, 3);
    }

    public static HudPanel build() {
        SackValue.Result result = ChestValue.result();
        String page = ChestValue.pageTitle();
        boolean editor = HudEditorScreen.isOpen();
        if (result == null) {
            if (!editor) return new HudPanel();
            result = sample();
            page = "Ender Chest (3/9)";
        }
        HudPanel panel = new HudPanel();
        panel.title(TITLE, HudColours.AQUA);
        if (!page.isEmpty()) panel.line(page, HudColours.GRAY);
        boolean loading = !editor && !ItemValue.BAZAAR.ready();
        for (SackValueHud.Entry entry : SackValueHud.entries(result, loading)) {
            if (entry.value().isEmpty()) panel.line(entry.label(), HudColours.GRAY);
            else panel.pair(entry.label(), entry.value(), HudColours.WHITE, entry.valueColour()).boldValue();
        }
        return panel;
    }

    // ------------------------------------------------------------------ Lage

    /**
     * Rein: Liegt ein Platz (Lage im Fenster) ausserhalb dessen, was ein gewoehnliches Truhen-Fenster hat? Eine Lager-Uebersicht, die die Seiten einer Enderchest ueber den ganzen
     * Bildschirm verteilt (Skysoft, Skyblocker), schiebt die Plaetze weit hinaus - bis weit ausserhalb des Bildschirms, wenn ein Platz gerade nicht gezeigt wird.
     */
    static boolean slotOutside(int x, int y) {
        return x < -SLACK || x > WINDOW_WIDTH + SLACK || y < -SLACK || y > WINDOW_HEIGHT + SLACK;
    }

    /**
     * Hat eine Uebersicht die Plaetze dieses Fensters verschoben? Dann ist die Kante des Fensters (176 Punkte in der Mitte) nicht die der Uebersicht: Der Kasten stuende mitten in ihr
     * und ginge unter. Er steht dann am linken Rand des Bildschirms. Es wird nach keiner bestimmten Mod gefragt - nur nach den Plaetzen der Truhe selbst, nicht denen des Inventars.
     */
    private static boolean rearranged(AbstractContainerScreen<?> window) {
        for (Slot slot : window.getMenu().slots) {
            if (slot.container instanceof Inventory) continue;
            if (slotOutside(slot.x, slot.y)) return true;
        }
        return false;
    }

    /** Das Fenster, neben dem der Kasten steht, oder null, wenn der gesetzte Platz gilt (Einstellung, HUD-Editor, keine Seite offen) */
    private static AbstractContainerScreen<?> windowToAnchor() {
        if (ModConfig.INSTANCE.inventory.sacks.chestValue.position != ModConfig.ShopValuePosition.LEFT_OF_WINDOW || HudEditorScreen.isOpen()) return null;
        Screen screen = Minecraft.getInstance().gui.screen();
        return screen instanceof AbstractContainerScreen<?> container && ChestValue.active() ? container : null;
    }

    /**
     * Die Groesse, in der der Kasten gezeichnet wird: die gewaehlte; steht er neben dem Fenster und ist zu breit fuer den Platz links davon, kleiner - so liegt er nie auf dem
     * Fenster. Dieselbe Rechnung wie bei NPC Shop Values ({@link ShopValueHud#fitted}).
     */
    public static float effectiveScale(SafariHud.Panel panel) {
        float chosen = panel.scale();
        AbstractContainerScreen<?> window = windowToAnchor();
        // Am linken Rand des Bildschirms (neben einer Uebersicht) gilt die gewaehlte Groesse: Wie breit die Uebersicht ist, weiss die Mod nicht
        if (window == null || rearranged(window)) return chosen;
        int natural = Math.round(panel.build().width(Minecraft.getInstance().font) * chosen);
        int room = ((AbstractContainerScreenAccessor) window).shokimod$leftPos() - ShopValueHud.GAP - ShopValueHud.MARGIN;
        return ShopValueHud.fitted(chosen, natural, room);
    }

    /** Die linke Kante des Kastens neben dem Fenster, oder null, wenn der gesetzte Platz gilt */
    public static Integer anchoredX(SafariHud.Panel panel) {
        AbstractContainerScreen<?> window = windowToAnchor();
        if (window == null) return null;
        // Eine Uebersicht hat die Plaetze verschoben: der Kasten steht am linken Rand des Bildschirms, nicht an der Kante des Fensters in der Mitte
        if (rearranged(window)) return ShopValueHud.MARGIN;
        int width = Math.round(panel.build().width(Minecraft.getInstance().font) * effectiveScale(panel));
        return Math.max(ShopValueHud.MARGIN, ((AbstractContainerScreenAccessor) window).shokimod$leftPos() - width - ShopValueHud.GAP);
    }

    /** Die obere Kante des Kastens neben dem Fenster (gleich der des Fensters), oder null, wenn der gesetzte Platz gilt */
    public static Integer anchoredY() {
        AbstractContainerScreen<?> window = windowToAnchor();
        if (window == null) return null;
        return Math.max(ShopValueHud.MARGIN, ((AbstractContainerScreenAccessor) window).shokimod$topPos());
    }
}
