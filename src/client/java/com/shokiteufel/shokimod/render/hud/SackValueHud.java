package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import com.shokiteufel.shokimod.handler.SackValue;
import com.shokiteufel.shokimod.mixin.AbstractContainerScreenAccessor;
import com.shokiteufel.shokimod.util.ItemValue;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Der Kasten zu Sack value: links neben dem Fenster eines Sacks die wertvollsten Posten, darunter die Summe (siehe {@link SackValue}).
 *
 * <p>Wunsch des Users (28.11.): "links an der Seite eine Liste mit den Items, die im Sack drin sind, von teuer nach billiger (Top 10), mit einem Knopf, an dem man Insta Sell
 * oder Sell Order einstellt, darunter Total Value; ueber einem Item soll es im Sack aufleuchten". Der Knopf ist die unterstrichene Preisart in der Ueberschrift, wie bei Recipe
 * cost und beim Profit Tracker: Ein Klick wechselt zwischen Insta Sell und Sell Order ({@link ModConfig.SackValueMode#other()}); die Wahl steht auch in den Einstellungen.
 * Zeigt der Zeiger auf die Zeile eines Postens, leuchtet er im Sack auf ({@link #updateHover}).
 *
 * <p>Eigene Funktion, keine der 26.3-Umstellung. Er steht - je nach Einstellung "Position" - dicht links neben dem Fenster (rechter Rand des Kastens am linken Rand des
 * Fensters, oben bei der Oberkante), egal wie gross die GUI ist, oder dort, wo man ihn im HUD-Editor ({@code /shoki hud}) hingesetzt hat. Im HUD-Editor steht er immer, mit
 * einem Beispiel, damit er sich setzen laesst.
 */
public final class SackValueHud {

    private static final String TITLE = "Sack value";
    /** Zwei Leerzeichen zwischen dem Titel und dem Knopf; der Klick misst genau diesen Text */
    private static final String TITLE_GAP = "  ";

    private SackValueHud() {
    }

    /** Soll der Kasten jetzt gezeichnet werden? */
    public static boolean shownNow() {
        if (!ModConfig.INSTANCE.inventory.sacks.sackValue.enabled) return false;
        return SackValue.active() || HudEditorScreen.isOpen();
    }

    // ------------------------------------------------------------------ Zeilen

    /** Eine Zeile des Kastens: links Beschriftung, rechts der Wert in dieser Farbe; {@code slot} ist der Platz des Postens im Sack (-1: keiner) */
    record Entry(String label, String value, int valueColour, int slot) {
    }

    /** Menge und Name eines Postens, wie sie links in seiner Zeile stehen: die Menge grau, der Name in seiner Farbe */
    static String labelOf(SackValue.Row row) {
        return "§7" + amount(row.stack().amount()) + "x §r" + row.stack().colour() + row.stack().name();
    }

    /** Rein: Die Menge mit Tausenderkomma, wie der Sack sie zeigt ("31,441") */
    static String amount(long amount) {
        return String.format(Locale.ROOT, "%,d", amount);
    }

    /** Die Ueberschrift: "Sack value" und dahinter die Preisart, unterstrichen, weil man sie anklicken kann */
    static String titleText(ModConfig.SackValueMode mode) {
        return TITLE + TITLE_GAP + "§n" + mode + "§r";
    }

    /**
     * Die Zeilen unter der Ueberschrift, rein: je Posten eine (mit seinem Platz im Sack), dann die Summe; dahinter, wenn etwas fehlt, ein Hinweis - Posten ohne Preis stehen
     * nicht in der Summe, das muss dastehen, sonst gilt eine zu kleine Zahl als die ganze.
     */
    static List<Entry> entries(SackValue.Result result, boolean loading) {
        List<Entry> out = new ArrayList<>(result.rows().size() + 3);
        for (SackValue.Row row : result.rows()) {
            out.add(new Entry(labelOf(row), ItemValue.format(row.value()), HudColours.GOLD, row.stack().slot()));
        }
        if (result.stored() == 0) out.add(new Entry("Nothing stored", "", HudColours.GRAY, -1));
        out.add(new Entry("Total value:", ItemValue.format(result.total()) + (result.unpriced() > 0 ? "+?" : ""),
                result.unpriced() > 0 ? HudColours.YELLOW : HudColours.GOLD, -1));
        if (result.unpriced() > 0) out.add(new Entry(result.unpriced() + " without a price", "", HudColours.GRAY, -1));
        // Solange der Basar nicht geladen ist, steht "kein Preis" nicht fuer "kein Preis"
        if (loading) out.add(new Entry("Loading prices...", "", HudColours.GRAY, -1));
        return out;
    }

    /** Das Beispiel im HUD-Editor */
    static SackValue.Result sample() {
        SackValue.Stack tongue = new SackValue.Stack(10, "Agarimoo Tongue", "§a", 31_441, List.of());
        SackValue.Stack sponge = new SackValue.Stack(11, "Sponge", "§a", 12_800, List.of());
        SackValue.Stack flesh = new SackValue.Stack(12, "Raw Salmon", "§f", 4_096, List.of());
        return new SackValue.Result(List.of(
                new SackValue.Row(tongue, 6.7, 210_655),
                new SackValue.Row(sponge, 4.0, 51_200),
                new SackValue.Row(flesh, 3.0, 12_288)), 274_143, 0, 3);
    }

    /** Die Plaetze zu den Zeilen des Kastens, wie er zuletzt gebaut wurde (Index 0 ist die Ueberschrift) - ueber sie findet der Zeiger seinen Posten */
    private static volatile List<Integer> slotAt = List.of();

    public static HudPanel build() {
        ModConfig.SackValueCategory cfg = ModConfig.INSTANCE.inventory.sacks.sackValue;
        SackValue.Result result = SackValue.result();
        boolean editor = HudEditorScreen.isOpen();
        if (result == null) {
            if (!editor) {
                slotAt = List.of();
                return new HudPanel();
            }
            result = sample();
        }
        HudPanel panel = new HudPanel();
        panel.title(titleText(cfg.mode), HudColours.AQUA);
        List<Integer> slots = new ArrayList<>(result.rows().size() + 4);
        slots.add(-1);
        boolean loading = !editor && !ItemValue.BAZAAR.ready();
        for (Entry entry : entries(result, loading)) {
            if (entry.value().isEmpty()) panel.line(entry.label(), HudColours.GRAY);
            else panel.pair(entry.label(), entry.value(), HudColours.WHITE, entry.valueColour()).boldValue();
            slots.add(entry.slot());
        }
        slotAt = slots;
        return panel;
    }

    // ------------------------------------------------------------------ Knopf

    /**
     * Ein Klick: Liegt er auf der Preisart in der Ueberschrift, wechselt sie zwischen Insta Sell und Sell Order, und der Klick ist verbraucht. Sonst bleibt er beim Fenster -
     * der Kasten steht neben dem Sack und schluckt keinen Klick, der nicht auf seinem Knopf liegt.
     */
    public static boolean handleClick(double mouseX, double mouseY) {
        SafariHud.Panel panel = SafariHud.Panel.SACK_VALUE;
        if (HudEditorScreen.isOpen() || !panel.visible() || !panel.showsHere() || !panel.showsNow() || !SackValue.active()) return false;
        Minecraft client = Minecraft.getInstance();
        HudPanel content = panel.build();
        float scale = effectiveScale(panel);
        int left = SafariHud.originX(panel);
        int row = content.rowAt(client.font, left, SafariHud.originY(panel), scale, mouseX, mouseY);
        if (row != 0 || scale <= 0) return false;

        double localX = (mouseX - left) / scale - HudPanel.padding();
        Font font = client.font;
        ModConfig.SackValueCategory cfg = ModConfig.INSTANCE.inventory.sacks.sackValue;
        if (!RecipeCostHud.onButton(localX, font.width(TITLE + TITLE_GAP), font.width(cfg.mode.toString()))) return false;
        cfg.mode = cfg.mode.other();
        ModConfig.INSTANCE.saveNow();
        SafariHud.invalidate(panel);
        return true;
    }

    // ------------------------------------------------------------------ Zeiger

    /**
     * In jedem Bild gerufen (nach dem Zeichnen der Kaesten): Liegt der Zeiger auf der Zeile eines Postens, merkt sich {@link SackValue}, welchen Platz er hat; im naechsten
     * Bild leuchtet er im Sack auf. Ein Bild Verzug sieht man nicht. Ohne Sack-Fenster kostet der Aufruf eine Abfrage.
     */
    public static void updateHover() {
        if (!SackValue.active()) {
            SackValue.setHoverSlot(-1);
            return;
        }
        Minecraft client = Minecraft.getInstance();
        SafariHud.Panel panel = SafariHud.Panel.SACK_VALUE;
        if (client.gui.screen() == null || client.getWindow() == null || !panel.visible() || !panel.showsHere() || !panel.showsNow()) {
            SackValue.setHoverSlot(-1);
            return;
        }
        double mouseX = client.mouseHandler.xpos() * client.getWindow().getGuiScaledWidth() / client.getWindow().getScreenWidth();
        double mouseY = client.mouseHandler.ypos() * client.getWindow().getGuiScaledHeight() / client.getWindow().getScreenHeight();
        HudPanel content = panel.build();
        int row = content.rowAt(client.font, SafariHud.originX(panel), SafariHud.originY(panel), effectiveScale(panel), mouseX, mouseY);
        List<Integer> slots = slotAt;
        SackValue.setHoverSlot(row >= 0 && row < slots.size() ? slots.get(row) : -1);
    }

    // ------------------------------------------------------------------ Lage

    /** Das Fenster, neben dem der Kasten steht, oder null, wenn der gesetzte Platz gilt (Einstellung, HUD-Editor, kein Sack offen) */
    private static AbstractContainerScreen<?> windowToAnchor() {
        if (ModConfig.INSTANCE.inventory.sacks.sackValue.position != ModConfig.ShopValuePosition.LEFT_OF_WINDOW || HudEditorScreen.isOpen()) return null;
        Screen screen = Minecraft.getInstance().gui.screen();
        return screen instanceof AbstractContainerScreen<?> container && SackValue.active() ? container : null;
    }

    /**
     * Die Groesse, in der der Kasten gezeichnet wird: die gewaehlte; steht er neben dem Fenster und ist zu breit fuer den Platz links davon, kleiner - so liegt er nie auf dem
     * Fenster. Dieselbe Rechnung wie bei NPC Shop Values ({@link ShopValueHud#fitted}).
     */
    public static float effectiveScale(SafariHud.Panel panel) {
        float chosen = panel.scale();
        AbstractContainerScreen<?> window = windowToAnchor();
        if (window == null) return chosen;
        int natural = Math.round(panel.build().width(Minecraft.getInstance().font) * chosen);
        int room = ((AbstractContainerScreenAccessor) window).shokimod$leftPos() - ShopValueHud.GAP - ShopValueHud.MARGIN;
        return ShopValueHud.fitted(chosen, natural, room);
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
