package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.HuntingBoxValue;
import com.shokiteufel.shokimod.handler.SackValue;
import com.shokiteufel.shokimod.mixin.AbstractContainerScreenAccessor;
import com.shokiteufel.shokimod.render.hud.SackValueHud.Entry;
import com.shokiteufel.shokimod.util.ItemValue;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import java.util.ArrayList;
import java.util.List;

/**
 * Der Kasten zu Hunting Box value: links neben dem Fenster der Hunting Box jeder Shard der Seite, der wertvollste oben, darunter die Summe der Seite und die der gelesenen Seiten zusammen
 * (siehe {@link HuntingBoxValue}).
 *
 * <p>Wunsch des Users (28.11.): "links vom Fenster eine Hunting Box Value von der Seite, diesmal von allen Shards, und ein Total Price mit einem Knopf fuer Insta Sell oder Sell Order, und
 * wieder ein Leuchten, wenn man in der Anzeige ueber den Shard zeigt". Es ist der Kasten von Sack value ({@link SackValueHud}) - derselbe Knopf in der Ueberschrift (die unterstrichene
 * Preisart, ein Klick wechselt), dasselbe Aufleuchten -, mit zwei Unterschieden: Die Liste wird nicht gekuerzt, und weil eine Seite bis zu dreissig Shards hat, wird der Kasten nicht nur zu
 * breite, sondern auch zu hohe Listen kleiner gezeichnet, bis er neben das Fenster und auf den Bildschirm passt.
 *
 * <p>Eigene Funktion, keine der 26.3-Umstellung. Er steht - je nach Einstellung "Position" - dicht links neben dem Fenster (rechter Rand des Kastens am linken Rand des Fensters, oben bei
 * der Oberkante) oder dort, wo man ihn im HUD-Editor ({@code /shoki hud}) hingesetzt hat. Im HUD-Editor steht er immer, mit einem Beispiel.
 */
public final class HuntingBoxValueHud {

    private static final String TITLE = "Hunting Box value";
    /** Zwei Leerzeichen zwischen dem Titel und dem Knopf; der Klick misst genau diesen Text */
    private static final String TITLE_GAP = "  ";

    private HuntingBoxValueHud() {
    }

    /** Soll der Kasten jetzt gezeichnet werden? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.inventory.sacks.huntingBoxValue.enabled) return false;
        return HuntingBoxValue.active() || HudEditorScreen.isOpen();
    }

    // ------------------------------------------------------------------ Zeilen

    /** Die Ueberschrift: "Hunting Box value" und dahinter die Preisart, unterstrichen, weil man sie anklicken kann */
    static String titleText(ModConfig.SackValueMode mode) {
        return TITLE + TITLE_GAP + "§n" + mode + "§r";
    }

    /**
     * Die Zeilen unter der Ueberschrift, rein: je Shard der Seite eine (mit seinem Platz in der Box), dann die Summe der Seite; hat die Box mehrere Seiten, dahinter die Summe aller gelesenen
     * und - solange welche fehlen - der Hinweis, weiterzublaettern. Shards ohne Preis stehen nicht in den Summen; das steht dabei, sonst gilt eine zu kleine Zahl als die ganze.
     */
    static List<Entry> entries(HuntingBoxValue.Report report, boolean loading) {
        SackValue.Result page = report.page();
        List<Entry> out = new ArrayList<>(page.rows().size() + 6);
        for (SackValue.Row row : page.rows()) {
            out.add(new Entry(SackValueHud.labelOf(row), ItemValue.format(row.value()), HudColours.GOLD, row.stack().slot()));
        }
        if (page.stored() == 0) out.add(new Entry("No shards on this page", "", HudColours.GRAY, -1));
        boolean pageOpen = page.unpriced() > 0;
        out.add(new Entry("Page total:", ItemValue.format(page.total()) + (pageOpen ? "+?" : ""), pageOpen ? HudColours.YELLOW : HudColours.GOLD, -1));
        if (pageOpen) out.add(new Entry(page.unpriced() + " without a price", "", HudColours.GRAY, -1));

        if (report.pagesTotal() > 1) {
            boolean allOpen = report.allUnpriced() > 0;
            out.add(new Entry("All read pages (" + report.pagesRead() + "/" + report.pagesTotal() + "):",
                    ItemValue.format(report.allTotal()) + (allOpen ? "+?" : ""), allOpen ? HudColours.YELLOW : HudColours.GOLD, -1));
            if (report.pagesRead() < report.pagesTotal()) out.add(new Entry("page on to read the rest", "", HudColours.GRAY, -1));
        }
        // Solange der Basar nicht geladen ist, steht "kein Preis" nicht fuer "kein Preis"
        if (loading) out.add(new Entry("Loading prices...", "", HudColours.GRAY, -1));
        return out;
    }

    /** Das Beispiel im HUD-Editor */
    static HuntingBoxValue.Report sample() {
        SackValue.Stack strongarm = new SackValue.Stack(10, "Strongarm", "§f", 567, List.of());
        SackValue.Stack ghost = new SackValue.Stack(11, "Ghost", "§a", 120, List.of());
        SackValue.Stack sprawl = new SackValue.Stack(12, "Sprawl", "§9", 35, List.of());
        SackValue.Result page = new SackValue.Result(List.of(
                new SackValue.Row(strongarm, 1_500.0, 850_500),
                new SackValue.Row(ghost, 900.0, 108_000),
                new SackValue.Row(sprawl, 700.0, 24_500)), 983_000, 0, 3);
        return new HuntingBoxValue.Report(page, 2_400_000, 0, 3, 5);
    }

    /** Die Plaetze zu den Zeilen des Kastens, wie er zuletzt gebaut wurde (Index 0 ist die Ueberschrift) - ueber sie findet der Zeiger seinen Shard */
    private static volatile List<Integer> slotAt = List.of();

    public static HudPanel build() {
        ModConfig.HuntingBoxValueCategory cfg = ModConfig.INSTANCE.inventory.sacks.huntingBoxValue;
        HuntingBoxValue.Report report = HuntingBoxValue.report();
        boolean editor = HudEditorScreen.isOpen();
        if (report == null) {
            if (!editor) {
                slotAt = List.of();
                return new HudPanel();
            }
            report = sample();
        }
        HudPanel panel = new HudPanel();
        panel.title(titleText(cfg.mode), HudColours.AQUA);
        List<Integer> slots = new ArrayList<>(report.page().rows().size() + 6);
        slots.add(-1);
        boolean loading = !editor && !ItemValue.BAZAAR.ready();
        for (Entry entry : entries(report, loading)) {
            if (entry.value().isEmpty()) panel.line(entry.label(), HudColours.GRAY);
            else panel.pair(entry.label(), entry.value(), HudColours.WHITE, entry.valueColour()).boldValue();
            slots.add(entry.slot());
        }
        slotAt = slots;
        return panel;
    }

    // ------------------------------------------------------------------ Knopf

    /**
     * Ein Klick: Liegt er auf der Preisart in der Ueberschrift, wechselt sie zwischen Insta Sell und Sell Order, und der Klick ist verbraucht. Sonst bleibt er beim Fenster - der Kasten
     * steht neben der Box und schluckt keinen Klick, der nicht auf seinem Knopf liegt.
     */
    public static boolean handleClick(double mouseX, double mouseY) {
        SafariHud.Panel panel = SafariHud.Panel.HUNTING_BOX_VALUE;
        if (HudEditorScreen.isOpen() || !panel.visible() || !panel.showsHere() || !panel.showsNow() || !HuntingBoxValue.active()) return false;
        Minecraft client = Minecraft.getInstance();
        HudPanel content = panel.build();
        float scale = effectiveScale(panel);
        int left = SafariHud.originX(panel);
        int row = content.rowAt(client.font, left, SafariHud.originY(panel), scale, mouseX, mouseY);
        if (row != 0 || scale <= 0) return false;

        double localX = (mouseX - left) / scale - HudPanel.padding();
        Font font = client.font;
        ModConfig.HuntingBoxValueCategory cfg = ModConfig.INSTANCE.inventory.sacks.huntingBoxValue;
        if (!RecipeCostHud.onButton(localX, font.width(TITLE + TITLE_GAP), font.width(cfg.mode.toString()))) return false;
        cfg.mode = cfg.mode.other();
        ModConfig.INSTANCE.saveNow();
        SafariHud.invalidate(panel);
        return true;
    }

    // ------------------------------------------------------------------ Zeiger

    /**
     * In jedem Bild gerufen (nach dem Zeichnen der Kaesten): Liegt der Zeiger auf der Zeile eines Shards, merkt sich {@link HuntingBoxValue}, welchen Platz er hat; im naechsten Bild
     * leuchtet er in der Box auf. Ein Bild Verzug sieht man nicht. Ohne die Hunting Box kostet der Aufruf eine Abfrage.
     */
    public static void updateHover() {
        if (!HuntingBoxValue.active()) {
            HuntingBoxValue.setHoverSlot(-1);
            return;
        }
        Minecraft client = Minecraft.getInstance();
        SafariHud.Panel panel = SafariHud.Panel.HUNTING_BOX_VALUE;
        if (client.gui.screen() == null || client.getWindow() == null || !panel.visible() || !panel.showsHere() || !panel.showsNow()) {
            HuntingBoxValue.setHoverSlot(-1);
            return;
        }
        double mouseX = client.mouseHandler.xpos() * client.getWindow().getGuiScaledWidth() / client.getWindow().getScreenWidth();
        double mouseY = client.mouseHandler.ypos() * client.getWindow().getGuiScaledHeight() / client.getWindow().getScreenHeight();
        HudPanel content = panel.build();
        int row = content.rowAt(client.font, SafariHud.originX(panel), SafariHud.originY(panel), effectiveScale(panel), mouseX, mouseY);
        List<Integer> slots = slotAt;
        HuntingBoxValue.setHoverSlot(row >= 0 && row < slots.size() ? slots.get(row) : -1);
    }

    // ------------------------------------------------------------------ Lage

    /** Das Fenster, neben dem der Kasten steht, oder null, wenn der gesetzte Platz gilt (Einstellung, HUD-Editor, keine Hunting Box offen) */
    private static AbstractContainerScreen<?> windowToAnchor() {
        if (ModConfig.INSTANCE.inventory.sacks.huntingBoxValue.position != ModConfig.ShopValuePosition.LEFT_OF_WINDOW || HudEditorScreen.isOpen()) return null;
        Screen screen = Minecraft.getInstance().gui.screen();
        return screen instanceof AbstractContainerScreen<?> container && HuntingBoxValue.active() ? container : null;
    }

    /**
     * Rein: Die Groesse des Kastens bei {@code naturalWidth} Punkten Breite und {@code naturalHeight} Hoehe (mit der gewaehlten Groesse) und {@code roomWidth} Punkten Platz links vom
     * Fenster und {@code roomHeight} Punkten unter dessen Oberkante: die kleinere der beiden Groessen, mit denen er der Breite und der Hoehe nach passt ({@link ShopValueHud#fitted}), nie
     * groesser als gewaehlt.
     */
    static float fitted(float chosen, int naturalWidth, int naturalHeight, int roomWidth, int roomHeight) {
        return Math.min(ShopValueHud.fitted(chosen, naturalWidth, roomWidth), ShopValueHud.fitted(chosen, naturalHeight, roomHeight));
    }

    /**
     * Die Groesse, in der der Kasten gezeichnet wird: die gewaehlte; steht er neben dem Fenster und ist zu breit fuer den Platz links davon oder zu hoch fuer den Bildschirm (eine volle Seite
     * hat bis zu dreissig Zeilen), kleiner - so liegt er nie auf dem Fenster und nie ueber den Rand.
     */
    public static float effectiveScale(SafariHud.Panel panel) {
        float chosen = panel.scale();
        AbstractContainerScreen<?> window = windowToAnchor();
        if (window == null) return chosen;
        Minecraft client = Minecraft.getInstance();
        HudPanel content = panel.build();
        int naturalWidth = Math.round(content.width(client.font) * chosen);
        int naturalHeight = Math.round(content.height() * chosen);
        AbstractContainerScreenAccessor accessor = (AbstractContainerScreenAccessor) window;
        int roomWidth = accessor.shokimod$leftPos() - ShopValueHud.GAP - ShopValueHud.MARGIN;
        int roomHeight = client.getWindow().getGuiScaledHeight() - Math.max(ShopValueHud.MARGIN, accessor.shokimod$topPos()) - ShopValueHud.MARGIN;
        return fitted(chosen, naturalWidth, naturalHeight, roomWidth, roomHeight);
    }

    /** Die linke Kante des Kastens neben dem Fenster, oder null, wenn der gesetzte Platz gilt */
    public static Integer anchoredX(SafariHud.Panel panel) {
        AbstractContainerScreen<?> window = windowToAnchor();
        if (window == null) return null;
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
