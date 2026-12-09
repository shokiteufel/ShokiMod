package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.garden.ShoppingListText;
import com.shokiteufel.shokimod.garden.VisitorBook;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.VisitorPrices;
import com.shokiteufel.shokimod.handler.VisitorWindow;
import com.shokiteufel.shokimod.mixin.AbstractContainerScreenAccessor;
import com.shokiteufel.shokimod.util.ItemValue;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Der Kasten der Einkaufsliste der Besucher (Garden > Visitor Shopping List).
 *
 * Herkunft der Idee: SkyHanni (LGPL-2.1, "Visitor Shopping List"). Was in der Liste steht und wo sie steht, regelt {@link ShoppingListText}; hier ist der Kasten des
 * HUD-Editors ({@code /shoki hud}) dazu - im Editor immer, mit einem Beispiel, damit er sich setzen lässt. Er ist anklickbar, solange ein Fenster mit freiem Zeiger
 * offen ist, vor dem die Liste steht: das eigene Inventar, der Chat, das Fenster eines Besuchers und der Basar (bis 2.5.10 nur das Inventar - im Fenster des
 * Besuchers und im Basar, wo man auf die Gegenstände wartet, ging der Klick ins Leere). Ein Klick auf den Namen eines Besuchers nimmt ihn aus der Summe
 * (durchgestrichen) und wieder hinein, ein Klick auf einen Gegenstand sucht ihn im Basar ({@code /bazaar <Gegenstand>}, die Suche geht gleich auf).
 */
public final class VisitorShoppingHud {

    /** Das Beispiel im HUD-Editor, solange kein Besucher da ist */
    static final List<String> SAMPLE = sample(UnaryOperator.identity());

    /** Das Beispiel; {@code number} formt jede Zahl (Menge, Preis) für die Anzeige - schlicht oder fett */
    static List<String> sample(UnaryOperator<String> number) {
        return List.of(
                "§7Visitor Shopping List: §7(§6" + number.apply("125k") + "§7)",
                " §7- §fEnchanted Carrot §ex" + number.apply("160") + " §7(§6" + number.apply("100k") + "§7)",
                " §7- §fEnchanted Cocoa Bean §ex" + number.apply("48") + " §7(§6" + number.apply("25k") + "§7)",
                "",
                "§e2 §7New Visitors:",
                " §7- §fSpaceman",
                " §7- §fJacob");
    }

    /** Der Abstand zum Fenster: links davon sitzen oft Knöpfe anderer Mods (wie bei NPC Shop Values) */
    static final int GAP = 42;
    static final int MARGIN = 2;
    /** Die Breite jedes Fensters mit Inventar (wie bei Recipe cost) */
    static final int WINDOW_WIDTH = 176;
    /** Der Platz unter dem letzten Platz des Fensters (Hotbar) bis zu seinem unteren Rand */
    static final int WINDOW_BELOW_LAST_SLOT = 24;
    /** Kleiner als dieser Anteil der gewählten Größe wird die Liste nicht, um neben das Fenster zu passen - die Schrift wäre nicht mehr zu lesen */
    static final float MIN_FIT = 0.5f;

    /** Wo und wie groß die Liste gezeichnet wird: die linke Kante und die Größe */
    record Placement(int x, float scale) {
    }

    private VisitorShoppingHud() {
    }

    /**
     * Rein: Die Lage der Liste bei offenem Fenster. Ragt sie auf das Fenster (Bild des Users, 09.12.: die Liste lag über dem Inventar), rückt sie links neben das Fenster,
     * mit {@link #GAP} Abstand und so viel kleiner, dass sie dort Platz hat - nicht unter {@link #MIN_FIT} der gewählten Größe. Liegt sie nicht auf dem Fenster, bleibt alles, wie
     * es gesetzt ist. Die Höhe bleibt immer die gesetzte.
     *
     * @param ownX          die gesetzte linke Kante, ownY die obere
     * @param chosen        die gewählte Größe
     * @param naturalWidth  die Breite der Liste ohne Größe, naturalHeight die Höhe
     * @param windowLeft    der linke Rand des Fensters; windowTop und windowBottom sein oberer und unterer
     */
    static Placement place(int ownX, int ownY, float chosen, int naturalWidth, int naturalHeight, int windowLeft, int windowTop, int windowBottom) {
        int width = Math.round(naturalWidth * chosen);
        int height = Math.round(naturalHeight * chosen);
        boolean onWindow = ownX < windowLeft + WINDOW_WIDTH && ownX + width > windowLeft && ownY < windowBottom && ownY + height > windowTop;
        if (!onWindow) return new Placement(ownX, chosen);

        int room = windowLeft - GAP - MARGIN;
        float scale = width <= room ? chosen : Math.max(Math.min(chosen, MIN_FIT), chosen * Math.max(room, 0) / width);
        return new Placement(Math.max(MARGIN, windowLeft - Math.round(naturalWidth * scale) - GAP), scale);
    }

    /** Die Lage der Liste jetzt: bei offenem Fenster (nicht im HUD-Editor) nach {@link #place}, sonst die gesetzte */
    static Placement placement(HudPanel content, Font font) {
        SafariHud.Panel panel = SafariHud.Panel.VISITOR_LIST;
        int ownX = SafariHud.originX(panel);
        float chosen = panel.scale();
        if (HudEditorScreen.isOpen() || !(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> window)) return new Placement(ownX, chosen);
        AbstractContainerScreenAccessor geometry = (AbstractContainerScreenAccessor) window;
        int top = geometry.shokimod$topPos();
        int lowestSlot = 0;
        for (Slot slot : window.getMenu().slots) lowestSlot = Math.max(lowestSlot, slot.y);
        return place(ownX, SafariHud.originY(panel), chosen, content.width(font), content.height(), geometry.shokimod$leftPos(), top, top + lowestSlot + WINDOW_BELOW_LAST_SLOT);
    }

    /** Soll der Kasten jetzt gezeichnet werden? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.garden.shoppingList.enabled) return false;
        return HudEditorScreen.isOpen() || VisitorWindow.listShownHere();
    }

    /** Die Liste, wie sie jetzt aussieht */
    static ShoppingListText.Built built() {
        boolean showPrice = ModConfig.INSTANCE.garden.shoppingList.showPrice;
        // HUD > Bold numbers: Menge und Preise fett, nur in dieser Anzeige. ItemValue.format selbst bleibt schlicht (es geht auch in Chat und
        // Befehle); der Fettdruck wird hier um das Ergebnis gelegt. "§l" nach dem Farbcode: "§6" + "§l100k", das nächste "§7" beendet es.
        if (!HudNumbers.bold()) {
            return ShoppingListText.build(VisitorBook.INSTANCE, showPrice, VisitorPrices::buyPrice, ItemValue::format);
        }
        return ShoppingListText.build(VisitorBook.INSTANCE, showPrice, VisitorPrices::buyPrice,
                coins -> HudNumbers.bolden(ItemValue.format(coins)), HudNumbers::bolden);
    }

    public static HudPanel build() {
        ShoppingListText.Built built = built();
        List<String> lines = built.isEmpty() && HudEditorScreen.isOpen()
                ? (HudNumbers.bold() ? sample(HudNumbers::bolden) : SAMPLE)
                : built.lines();
        HudPanel panel = new HudPanel();
        for (String line : lines) {
            if (line.isEmpty()) panel.blank();
            else panel.line(line, HudColours.WHITE);
        }
        return panel;
    }

    /** Ein Klick bei offenem Inventar: auf einem Namen oder einem Gegenstand der Liste? Dann handeln und den Klick schlucken */
    public static boolean handleClick(double mouseX, double mouseY) {
        SafariHud.Panel panel = SafariHud.Panel.VISITOR_LIST;
        if (HudEditorScreen.isOpen() || !panel.visible() || !panel.showsHere() || !panel.showsNow()) return false;
        Minecraft client = Minecraft.getInstance();
        ShoppingListText.Built built = built();
        if (built.isEmpty()) return false;
        HudPanel content = panel.build();
        Placement placed = placement(content, client.font);
        int row = content.rowAt(client.font, placed.x(), SafariHud.originY(panel), placed.scale(), mouseX, mouseY);
        if (row < 0 || row >= built.lines().size()) return false;

        String visitor = built.visitorAt().get(row);
        if (visitor != null) {
            VisitorBook.INSTANCE.toggleIgnored(visitor);
            SafariHud.invalidate(panel);
            return true;
        }
        String item = built.itemAt().get(row);
        if (item != null && client.getConnection() != null) {
            client.getConnection().sendCommand("bazaar " + item);
            return true;
        }
        return false;
    }
}
