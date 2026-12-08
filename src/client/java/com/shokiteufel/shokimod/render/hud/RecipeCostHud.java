package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.ItemSearch;
import com.shokiteufel.shokimod.handler.RecipeCost;
import com.shokiteufel.shokimod.mixin.AbstractContainerScreenAccessor;
import com.shokiteufel.shokimod.util.BuyOrderPrice;
import com.shokiteufel.shokimod.util.ItemValue;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import java.util.ArrayList;
import java.util.List;

/**
 * Der Kasten zu Recipe cost: über dem Rezept-Fenster die Kosten der Zutaten, je Zutat eine Zeile, unten die Summe (siehe {@link RecipeCost}).
 *
 * <p>Wunsch des Users (28.11.): "über dem Craft-Fenster ein extra Fenster, das die Craft-Kosten anzeigt, mit einem kleinen Einstellungs-Knopf wie bei den Trackern, an dem
 * man Insta Buy oder Buy Order einstellen kann - für alle Crafts". Der Knopf ist die unterstrichene Preisart in der Überschrift, wie beim Profit Tracker der unterstrichene
 * Zeitraum: Ein Klick wechselt zwischen Insta Buy und Buy Order ({@link ModConfig.RecipeCostMode#other()}); die Wahl steht auch in den Einstellungen.
 *
 * <p>Eigene Funktion, keine der 26.3-Umstellung. Er steht - je nach Einstellung "Position" - dicht über dem Fenster, in der Mitte; ist darüber zu wenig Platz (ein hohes
 * Rezept bei großer GUI), wird er kleiner, bis zu {@link #MIN_ABOVE} der gewählten Größe, und passt er auch dann nicht, steht er links neben dem Fenster (wie NPC Shop
 * Values). Oder dort, wo man ihn im HUD-Editor ({@code /shoki hud}) hingesetzt hat. Im HUD-Editor steht er immer, mit einem Beispiel.
 */
public final class RecipeCostHud {

    /** Der Abstand zwischen dem Kasten und der Oberkante des Fensters */
    private static final int GAP_ABOVE = 4;
    /** Links vom Fenster sitzen oft Knöpfe anderer Mods; derselbe Abstand wie bei NPC Shop Values */
    private static final int GAP_LEFT = 42;
    private static final int MARGIN = 2;
    /** Die Breite eines Fensters mit sechs Reihen (bei jedem Truhen-Fenster gleich) */
    static final int WINDOW_WIDTH = 176;
    /** Kleiner als dieser Anteil der gewählten Größe wird der Kasten über dem Fenster nicht - die Schrift wäre nicht mehr zu lesen */
    static final float MIN_ABOVE = 0.6f;
    /** Links neben dem Fenster geht er bis hierher herunter, wie NPC Shop Values */
    static final float MIN_LEFT = 0.35f;

    private static final String TITLE = "Craft cost";
    /** Zwei Leerzeichen zwischen dem Titel und dem Knopf; der Klick misst genau diesen Text */
    private static final String TITLE_GAP = "  ";

    private RecipeCostHud() {
    }

    /** Soll der Kasten jetzt gezeichnet werden? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.inventory.bazaarAuction.recipeCost.enabled) return false;
        return RecipeCost.active() || HudEditorScreen.isOpen();
    }

    // ------------------------------------------------------------------ Zeilen

    /** Eine Zeile des Kastens: links Menge und Name (mit Farbcode), rechts der Preis, in dieser Farbe */
    record Entry(String label, String value, int valueColour) {
    }

    /** Die Zeilen unter der Überschrift, rein: je Zutat eine, dann die Summe (und bei einem Rezept mit mehreren Ergebnissen der Preis je Stück) */
    static List<Entry> entries(RecipeCost.Cost cost, boolean loading) {
        List<Entry> out = new ArrayList<>(cost.lines().size() + 3);
        for (RecipeCost.Line line : cost.lines()) {
            out.add(new Entry(labelOf(line.ingredient()), line.priced() ? ItemValue.format(line.total()) + noteOf(line.via()) : "?", line.priced() ? HudColours.GOLD : HudColours.RED));
        }
        // Eine Summe mit einem Fragezeichen: Es fehlt ein Preis, die Zahl ist also zu klein - das muss dranstehen
        String total = ItemValue.format(cost.total()) + (cost.complete() ? "" : "+?");
        out.add(new Entry("Total:", total, cost.complete() ? HudColours.GOLD : HudColours.YELLOW));
        if (cost.yield() > 1) {
            out.add(new Entry("Per item (x" + cost.yield() + "):", ItemValue.format(cost.perItem()) + (cost.complete() ? "" : "+?"), cost.complete() ? HudColours.GOLD : HudColours.YELLOW));
        }
        if (loading) out.add(new Entry("Loading prices...", "", HudColours.GRAY));
        return out;
    }

    /** Woher der Preis kommt, wenn nicht aus der gewählten Preisart: Der Kaufauftrag würde nicht bedient (siehe {@link BuyOrderPrice}) - das muss an der Zahl stehen */
    static String noteOf(BuyOrderPrice.Via via) {
        return switch (via) {
            case CRAFT -> " §7(craft)";
            case OFFER -> " §7(instant)";
            case MARKET -> "";
        };
    }

    /** Menge und Name einer Zutat, wie sie links in ihrer Zeile stehen: die Menge grau, der Name in seiner Farbe. Der Klick auf diesen Text sucht die Zutat ({@link ItemSearch}) */
    static String labelOf(RecipeCost.Ingredient ingredient) {
        return "§7" + ingredient.count() + "x §r" + ingredient.colour() + ingredient.name();
    }

    /** Die Überschrift: "Craft cost" und dahinter die Preisart, unterstrichen, weil man sie anklicken kann */
    static String titleText(ModConfig.RecipeCostMode mode) {
        return TITLE + TITLE_GAP + "§n" + mode + "§r";
    }

    /** Das Beispiel im HUD-Editor */
    static RecipeCost.Cost sample() {
        RecipeCost.Ingredient ice = new RecipeCost.Ingredient("ENCHANTED_ICE", "Enchanted Ice", "§a", 16);
        RecipeCost.Ingredient wood = new RecipeCost.Ingredient("ENCHANTED_OAK_LOG", "Enchanted Oak Wood", "§a", 4);
        RecipeCost.Ingredient mixin = new RecipeCost.Ingredient("EXAMPLE", "Rare Ingredient", "§9", 1);
        return new RecipeCost.Cost(List.of(
                new RecipeCost.Line(ice, 2_000, 32_000),
                new RecipeCost.Line(wood, 1_500, 6_000),
                new RecipeCost.Line(mixin, 0, 0)), 38_000, false, 1);
    }

    public static HudPanel build() {
        ModConfig.RecipeCostCategory cfg = ModConfig.INSTANCE.inventory.bazaarAuction.recipeCost;
        RecipeCost.Cost cost = RecipeCost.cost();
        boolean editor = HudEditorScreen.isOpen();
        if (cost == null) {
            if (!editor) return new HudPanel();
            cost = sample();
        }
        HudPanel panel = new HudPanel();
        panel.title(titleText(cfg.mode), HudColours.AQUA);
        // Beim Rezept-Fenster ist der Basar-Stand ausschlaggebend; solange er nicht geladen ist, stehen die Fragezeichen nicht für "kein Preis"
        boolean loading = !editor && !ItemValue.BAZAAR.ready();
        for (Entry entry : entries(cost, loading)) {
            if (entry.value().isEmpty()) panel.line(entry.label(), HudColours.GRAY);
            else panel.pair(entry.label(), entry.value(), HudColours.WHITE, entry.valueColour()).boldValue();
        }
        return panel;
    }

    // ------------------------------------------------------------------ Knopf

    /**
     * Rein: Liegt der Klick auf der Preisart in der Überschrift? {@code localX} ist der Abstand vom linken Rand der Schrift in den Massen des Kastens (ohne die Skalierung
     * und ohne den Rand); {@code titleWidth} die Breite von "Craft cost" samt Abstand, {@code labelWidth} die der Preisart.
     */
    static boolean onButton(double localX, int titleWidth, int labelWidth) {
        return localX >= titleWidth && localX < titleWidth + labelWidth;
    }

    /**
     * Rein: Welche Zutat liegt in dieser Zeile des Kastens? Zeile 0 ist die Überschrift, danach kommt je Zutat eine Zeile (die Zeilen der Summe stehen dahinter); gibt die
     * Nummer der Zutat zurück, oder -1, wo keine liegt.
     */
    static int ingredientRow(int row, int lineCount) {
        return row >= 1 && row <= lineCount ? row - 1 : -1;
    }

    /** Rein: Liegt der Klick auf dem Namen der Zutat (Menge und Name, der Text links in der Zeile)? Der Preis rechts und der Leerraum dazwischen zählen nicht */
    static boolean onName(double localX, int labelWidth) {
        return localX >= 0 && localX < labelWidth;
    }

    /**
     * Ein Klick: Liegt er auf dem Knopf in der Überschrift, wechselt die Preisart; liegt er auf dem Namen einer Zutat, wird sie gesucht - im Basar, wenn der sie führt, sonst
     * im Auktionshaus ({@link ItemSearch}). In beiden Fällen ist der Klick verbraucht. Sonst bleibt er beim Fenster - der Kasten schluckt keinen Klick, der nicht auf seinem
     * Knopf oder einem Namen liegt (er liegt zwar über dem Fenster, aber nicht auf dessen Plätzen).
     */
    public static boolean handleClick(double mouseX, double mouseY) {
        SafariHud.Panel panel = SafariHud.Panel.RECIPE_COST;
        if (HudEditorScreen.isOpen() || !panel.visible() || !panel.showsHere() || !panel.showsNow()) return false;
        Minecraft client = Minecraft.getInstance();
        HudPanel content = panel.build();
        float scale = effectiveScale(panel);
        int left = SafariHud.originX(panel);
        int row = content.rowAt(client.font, left, SafariHud.originY(panel), scale, mouseX, mouseY);
        if (row < 0 || scale <= 0) return false;

        double localX = (mouseX - left) / scale - HudPanel.padding();
        Font font = client.font;
        if (row == 0) {
            ModConfig.RecipeCostCategory cfg = ModConfig.INSTANCE.inventory.bazaarAuction.recipeCost;
            if (!onButton(localX, font.width(TITLE + TITLE_GAP), font.width(cfg.mode.toString()))) return false;
            cfg.mode = cfg.mode.other();
            ModConfig.INSTANCE.saveNow();
            SafariHud.invalidate(panel);
            return true;
        }

        RecipeCost.Cost cost = RecipeCost.cost();
        if (cost == null) return false;
        int index = ingredientRow(row, cost.lines().size());
        if (index < 0) return false;
        RecipeCost.Ingredient ingredient = cost.lines().get(index).ingredient();
        if (!onName(localX, font.width(labelOf(ingredient)))) return false;
        // Der Klick ist verbraucht, auch wenn die Suche nicht losgeht (die Basar-Liste lädt noch: dann steht eine Zeile im Chat)
        ItemSearch.start(ingredient.id(), ingredient.name());
        return true;
    }

    // ------------------------------------------------------------------ Lage

    /** Wo der Kasten steht: links oben, und mit welcher Größe */
    record Placement(int x, int y, float scale) {
    }

    /**
     * Rein: Wo der Kasten über (oder neben) dem Fenster steht.
     *
     * <p>Erst über dem Fenster, in der Mitte: Passt er der Höhe nach nicht (Platz zwischen dem Bildschirmrand und der Oberkante des Fensters), wird er so viel kleiner, dass
     * er passt - aber nicht unter {@link #MIN_ABOVE} der gewählten Größe. Reicht auch das nicht, steht er links neben dem Fenster (Abstand {@link #GAP_LEFT}), dort so
     * klein wie nötig, bis zu {@link #MIN_LEFT}, mit der Oberkante des Fensters. Nie größer als gewählt.
     *
     * @param leftPos      linke Kante des Fensters
     * @param topPos       obere Kante des Fensters
     * @param windowWidth  Breite des Fensters
     * @param screenWidth  Breite des Bildschirms in GUI-Punkten
     * @param naturalWidth Breite des Kastens in der gewählten Größe
     * @param naturalHeight Höhe des Kastens in der gewählten Größe
     * @param chosen       die gewählte Größe
     */
    static Placement place(int leftPos, int topPos, int windowWidth, int screenWidth, int naturalWidth, int naturalHeight, float chosen) {
        int roomAbove = topPos - GAP_ABOVE - MARGIN;
        float aboveScale = naturalHeight <= 0 || naturalHeight <= roomAbove ? chosen : chosen * Math.max(roomAbove, 0) / naturalHeight;
        if (roomAbove > 0 && aboveScale >= Math.min(chosen, MIN_ABOVE) - 1.0e-4f) {
            float factor = chosen <= 0 ? 1.0f : aboveScale / chosen;
            int width = Math.round(naturalWidth * factor);
            int height = Math.round(naturalHeight * factor);
            int x = leftPos + (windowWidth - width) / 2;
            x = Math.max(MARGIN, Math.min(x, screenWidth - width - MARGIN));
            return new Placement(x, Math.max(MARGIN, topPos - GAP_ABOVE - height), aboveScale);
        }
        int roomLeft = leftPos - GAP_LEFT - MARGIN;
        float leftScale = naturalWidth <= 0 || naturalWidth <= roomLeft ? chosen : Math.max(Math.min(chosen, MIN_LEFT), chosen * Math.max(roomLeft, 0) / naturalWidth);
        float factor = chosen <= 0 ? 1.0f : leftScale / chosen;
        int width = Math.round(naturalWidth * factor);
        return new Placement(Math.max(MARGIN, leftPos - width - GAP_LEFT), Math.max(MARGIN, topPos), leftScale);
    }

    /** Die Lage über dem offenen Fenster, oder null, wenn der gesetzte Platz gilt (Einstellung, HUD-Editor, kein Rezept-Fenster) */
    private static Placement placement(SafariHud.Panel panel) {
        if (ModConfig.INSTANCE.inventory.bazaarAuction.recipeCost.position != ModConfig.RecipeCostPosition.ABOVE_WINDOW || HudEditorScreen.isOpen()) return null;
        Minecraft client = Minecraft.getInstance();
        Screen screen = client.gui.screen();
        if (!(screen instanceof AbstractContainerScreen<?> window) || !RecipeCost.active() || client.getWindow() == null) return null;
        HudPanel content = panel.build();
        float chosen = panel.scale();
        int width = Math.round(content.width(client.font) * chosen);
        int height = Math.round(content.height() * chosen);
        AbstractContainerScreenAccessor accessor = (AbstractContainerScreenAccessor) window;
        return place(accessor.shokimod$leftPos(), accessor.shokimod$topPos(), WINDOW_WIDTH, client.getWindow().getGuiScaledWidth(), width, height, chosen);
    }

    /** Die Größe, in der der Kasten gezeichnet wird: die gewählte, oder - über/neben dem Fenster - die, mit der er passt */
    public static float effectiveScale(SafariHud.Panel panel) {
        Placement placed = placement(panel);
        return placed == null ? panel.scale() : placed.scale();
    }

    /** Die linke Kante des Kastens über dem Fenster, oder null, wenn der gesetzte Platz gilt */
    public static Integer anchoredX(SafariHud.Panel panel) {
        Placement placed = placement(panel);
        return placed == null ? null : placed.x();
    }

    /** Die obere Kante des Kastens über dem Fenster, oder null, wenn der gesetzte Platz gilt */
    public static Integer anchoredY(SafariHud.Panel panel) {
        Placement placed = placement(panel);
        return placed == null ? null : placed.y();
    }
}
