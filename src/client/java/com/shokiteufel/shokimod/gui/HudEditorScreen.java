package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.BannerDesign;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.MouseButtons;
import com.shokiteufel.shokimod.render.DropBanner;
import com.shokiteufel.shokimod.render.hud.HudPanel;
import com.shokiteufel.shokimod.render.hud.SafariHud;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Kaesten oder Fund-Banner an die gewuenschte Stelle ziehen - eines von beiden.
 *
 * Der Editor kennt zwei Ansichten. In der Kasten-Ansicht liegen nur die Kaesten
 * auf dem Bildschirm; in der Banner-Ansicht nur das eine Design, das unten
 * ausgewaehlt ist. So verdeckt nichts das, woran man gerade arbeitet.
 *
 * Ziehen verschiebt, Scrollen ueber einem Element aendert seine Groesse. Beim
 * Banner gilt: nur die Verankerung "Free" folgt dem Ziehen - alle anderen haben
 * ihren festen Platz und nehmen von hier nur Groesse und Farbe.
 */
public class HudEditorScreen extends Screen {

    private static final int BANNER_BASE_WIDTH = 120;
    private static final int BANNER_BASE_HEIGHT = 26;

    /** Alle Kaesten und alle Zeitpunkte, einmal geholt: values() legt bei jedem Aufruf eine neue Kopie an, und das Bild fragt sie mehrfach */
    private static final SafariHud.Panel[] PANELS = SafariHud.Panel.values();
    private static final ModConfig.HudCategory.HudWhen[] WHENS = ModConfig.HudCategory.HudWhen.values();

    private final Screen parent;
    private final Map<SafariHud.Panel, HudPanel> content = new EnumMap<>(SafariHud.Panel.class);

    // Gemerkte Texte: gebaut nur, wenn sich ihre Quellen aendern, nicht in jedem Bild
    /** "Anchor Top edge has a fixed place ..." - gebaut nur, wenn die Verankerung des Designs wechselt */
    private final FensterText.Gemerkt ankerHinweis = new FensterText.Gemerkt();
    /** "progress   size 120%" ueber einem Kasten unter der Maus - gebaut nur, wenn der Kasten oder seine Groesse wechselt */
    private final FensterText.Gemerkt panelGroesse = new FensterText.Gemerkt();
    /** Dasselbe fuer das Banner-Design */
    private final FensterText.Gemerkt bannerGroesse = new FensterText.Gemerkt();

    /** Wahr: Banner-Ansicht. Falsch: Kasten-Ansicht */
    private boolean bannerMode;

    private SafariHud.Panel draggingPanel = null;
    private boolean draggingBanner = false;
    private int grabX = 0;
    private int grabY = 0;

    private SafariHud.Panel selectedPanel = SafariHud.Panel.PROGRESS;
    private int designIndex = 0;

    private OpacitySlider opacity;
    private Button previousDesign;
    private Button designButton;
    private Button nextDesign;
    private ColorSwatchButton swatch;
    private Button colourReset;
    private Button modeButton;
    private Button showsButton;
    private Button areasButton;

    /**
     * Steht der Editor gerade auf dem Bildschirm?
     *
     * Fuer Kaesten, die dort immer ihre Vorschau zeigen sollen, auch wenn sie ausserhalb gerade nichts haetten. Ein eigenes Flag statt der
     * Frage an Minecraft, welcher Bildschirm offen ist: Der Zugriff darauf heisst auf den Spielversionen verschieden, das hier nicht.
     */
    private static boolean open = false;

    public static boolean isOpen() {
        return open;
    }

    public HudEditorScreen(Screen parent, boolean bannerMode) {
        super(Component.literal("HUD editor"));
        this.parent = parent;
        this.bannerMode = bannerMode;
    }

    @Override
    public void removed() {
        open = false;
        super.removed();
    }

    private static List<BannerDesign> designs() {
        List<BannerDesign> all = ModConfig.INSTANCE.chat.banner.designs;
        if (all.isEmpty()) all.addAll(BannerDesign.presets());
        return all;
    }

    private BannerDesign design() {
        List<BannerDesign> all = designs();
        designIndex = Math.clamp(designIndex, 0, all.size() - 1);
        return all.get(designIndex);
    }

    @Override
    protected void init() {
        open = true;
        rebuildContent();

        opacity = new OpacitySlider(width / 2 - 105, height - 78, 210);
        addRenderableWidget(opacity);

        previousDesign = Button.builder(Component.literal("◀"), button -> selectDesign(designIndex - 1))
                .bounds(width / 2 - 105, height - 78, 20, 20).build();
        addRenderableWidget(previousDesign);
        designButton = Button.builder(designLabel(), button -> selectDesign(designIndex + 1))
                .bounds(width / 2 - 83, height - 78, 166, 20).build();
        designButton.setTooltip(Tooltip.create(Component.literal("The design being placed. Build new ones in Alerts > Banner > Sandbox.")));
        addRenderableWidget(designButton);
        nextDesign = Button.builder(Component.literal("▶"), button -> selectDesign(designIndex + 1))
                .bounds(width / 2 + 85, height - 78, 20, 20).build();
        addRenderableWidget(nextDesign);

        showsButton = Button.builder(showsLabel(), button -> {
            ModConfig.INSTANCE.hud.setEditorMode(mode().next());
            ModConfig.INSTANCE.saveNow();
            button.setMessage(showsLabel());
            rebuildContent();
        }).bounds(width / 2 - 105, height - 54, 103, 20).build();
        showsButton.setTooltip(Tooltip.create(Component.literal(
                "All panels: place them before switching them on.\nActive only: what is really on screen right now.\n"
                + "Map active: the active ones that may show on the map you are on (see Areas).")));
        addRenderableWidget(showsButton);

        areasButton = Button.builder(areasLabel(), button -> openAreas())
                .bounds(width / 2 + 2, height - 54, 103, 20).build();
        addRenderableWidget(areasButton);

        swatch = new ColorSwatchButton(width / 2 - 105, height - 54, 100, 20,
                this::bannerColour, () -> 255, this::openBannerColour);
        swatch.setTooltip(Tooltip.create(Component.literal("Colour of this design")));
        addRenderableWidget(swatch);

        colourReset = Button.builder(Component.literal("Tier colour"), button -> {
            design().colour = "";
            refreshColourReset();
        }).bounds(width / 2 + 5, height - 54, 100, 20).build();
        colourReset.setTooltip(Tooltip.create(Component.literal("No own colour: the banner takes the colour of the tier that fires it")));
        addRenderableWidget(colourReset);

        modeButton = Button.builder(modeLabel(), button -> {
            bannerMode = !bannerMode;
            draggingPanel = null;
            draggingBanner = false;
            applyMode();
        }).bounds(width / 2 - 105, height - 30, 100, 20).build();
        addRenderableWidget(modeButton);

        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(width / 2 + 5, height - 30, 100, 20).build());

        applyMode();
    }

    private void applyMode() {
        opacity.visible = !bannerMode;
        opacity.active = !bannerMode;
        for (Button button : new Button[]{previousDesign, designButton, nextDesign, colourReset}) {
            button.visible = bannerMode;
            button.active = bannerMode;
        }
        swatch.visible = bannerMode;
        swatch.active = bannerMode;
        showsButton.visible = !bannerMode;
        showsButton.active = !bannerMode;
        areasButton.visible = !bannerMode;
        areasButton.active = !bannerMode;
        refreshAreasButton();
        modeButton.setMessage(modeLabel());
        if (bannerMode) refreshColourReset();
    }

    private Component modeLabel() {
        return Component.literal(bannerMode ? "Edit: Banners" : "Edit: Panels");
    }

    private void selectDesign(int index) {
        designIndex = Math.floorMod(index, designs().size());
        designButton.setMessage(designLabel());
        refreshColourReset();
    }

    private Component designLabel() {
        BannerDesign d = design();
        String tiers = tiersUsing(d.name);
        return Component.literal(tiers.isEmpty() ? d.name : d.name + "  -  " + tiers);
    }

    /** "Tier 1, 3" wenn diese Stufen das Design ziehen, sonst leer - damit man nicht das falsche Design faerbt */
    static String tiersUsing(String name) {
        ModConfig.RareLootCategory rare = ModConfig.INSTANCE.chat.rareLoot;
        StringBuilder out = new StringBuilder();
        for (int tier = 1; tier <= ModConfig.RareLootCategory.TIERS; tier++) {
            String used = rare.designFor(tier);
            if (used == null || name == null || !used.trim().equalsIgnoreCase(name.trim())) continue;
            out.append(out.length() == 0 ? "Tier " : ", ").append(tier);
        }
        return out.toString();
    }

    /**
     * Welche Kaesten der Editor zeigt.
     *
     * Alle: auch die abgeschalteten, damit man sie vorher an ihren Platz legen kann.
     * Nur aktive: was gerade wirklich auf dem Bildschirm steht.
     * Map active: die aktiven, die auf der Map, auf der man gerade steht, erscheinen duerfen (Wunsch des Users, 7.12.).
     */
    private static ModConfig.HudCategory.EditorShows mode() {
        return ModConfig.INSTANCE.hud.editorMode();
    }

    /**
     * Wo der gewaehlte Kasten erscheinen darf.
     *
     * Ohne Auswahl gilt die eingebaute Vorgabe - der Knopf sagt dann "default", damit
     * niemand denkt, der Kasten laufe garantiert ueberall.
     */
    private void openAreas() {
        if (minecraft == null || selectedPanel == null) return;
        java.util.List<String> chosen = ModConfig.INSTANCE.hud.areasFor(selectedPanel.name());
        minecraft.setScreenAndShow(new AreaPickerScreen(this, "Areas: " + label(selectedPanel), chosen,
                "Nothing selected - the panel follows its default", ModConfig.INSTANCE::saveNow));
    }

    private Component areasLabel() {
        if (selectedPanel == null) return Component.literal("Areas");
        int n = ModConfig.INSTANCE.hud.areasFor(selectedPanel.name()).size();
        return Component.literal(n == 0 ? "Areas: default" : "Areas: " + n);
    }

    private void refreshAreasButton() {
        if (areasButton == null) return;
        areasButton.setMessage(areasLabel());
        areasButton.setTooltip(Tooltip.create(Component.literal(selectedPanel == null
                ? "Pick a panel first"
                : "Where the panel " + label(selectedPanel) + " may appear. "
                  + "Nothing selected: it keeps its built-in default.")));
    }

    private static String label(SafariHud.Panel panel) {
        String raw = panel.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(raw.charAt(0)) + raw.substring(1);
    }

    private Component showsLabel() {
        return Component.literal(mode().label);
    }

    private void rebuildContent() {
        content.clear();
        for (SafariHud.Panel panel : SafariHud.Panel.values()) {
            if (!editorShows(panel)) continue;
            content.put(panel, panel.build());
        }
        // Der ausgewaehlte Kasten darf nicht auf einen liegen, den man gerade nicht sieht
        if (!content.containsKey(selectedPanel)) {
            selectedPanel = content.isEmpty() ? SafariHud.Panel.PROGRESS : content.keySet().iterator().next();
        }
    }

    private void refreshColourReset() {
        if (colourReset == null) return;
        String own = design().colour;
        colourReset.active = bannerMode && own != null && !own.isBlank();
    }

    private int bannerColour() {
        return DropBanner.parseColour(design().colour, ModConfig.RareLootCategory.defaultTierColour(2));
    }

    private void openBannerColour() {
        if (minecraft == null) return;
        BannerDesign target = design();
        minecraft.setScreenAndShow(new ColorPickerScreen(this, bannerColour(), 255,
                (rgb, fillAlpha) -> target.colour = String.format("%06X", rgb & 0xFFFFFF)));
    }

    // ---- Lage des Banner-Rahmens ----

    private boolean freeAnchor() {
        return design().anchor == BannerDesign.Anchor.FREE;
    }

    private int bannerWidth() {
        return (int) (BANNER_BASE_WIDTH * design().scale);
    }

    private int bannerHeight() {
        return (int) (BANNER_BASE_HEIGHT * design().scale);
    }

    /** Freie Designs haengen an X/Y; feste bekommen einen Platz, der ihrer Verankerung entspricht */
    private int bannerCentreX() {
        BannerDesign d = design();
        return switch (d.anchor) {
            case RIGHT_EDGE -> width - bannerWidth() / 2 - 4;
            case FREE -> (int) (d.x * width);
            default -> width / 2;
        };
    }

    private int bannerCentreY() {
        BannerDesign d = design();
        return switch (d.anchor) {
            case TOP -> bannerHeight() / 2 + 4;
            case BAND -> height / 4 + bannerHeight() / 2;
            case HOTBAR -> (int) (height * 0.62f);
            case CENTER -> height / 2;
            case RIGHT_EDGE -> height / 3 + bannerHeight() / 2;
            default -> (int) (d.y * height);
        };
    }

    private int bannerLeft() {
        return bannerCentreX() - bannerWidth() / 2;
    }

    private int bannerTop() {
        return bannerCentreY() - bannerHeight() / 2;
    }

    private boolean isOverBanner(double mouseX, double mouseY) {
        if (!bannerMode) return false;
        int left = bannerLeft();
        int top = bannerTop();
        return mouseX >= left && mouseX <= left + bannerWidth()
                && mouseY >= top && mouseY <= top + bannerHeight();
    }

    /**
     * Zeigt der Editor diesen Kasten gerade?
     *
     * "Alle Kaesten zeigen" hilft beim Einrichten, soll aber nichts vorspiegeln: Der
     * Mob-Kasten haengt an den Mob-Visuals, und wer die aus hat, soll ihn hier nicht
     * sehen und sich fragen, warum er im Spiel fehlt.
     */
    private static boolean editorShows(SafariHud.Panel panel) {
        // Was sich nicht verschieben laesst, gehoert nicht in den Editor (Chocolate Factory: feste Lage)
        if (!panel.editable()) return false;
        // Die Kaesten von 26.3 fehlen auch mit "Show: All panels", solange der 26.3-Schalter aus ist: der Editor sieht aus wie vor 2.4.10
        if (panel.from263() && !FeatureGate.update263()) return false;
        // Gefragt wird nur beim Aufbau (Start, Klick auf den Knopf), nie je Bild - "showsHere" kostet hier nichts
        return mode().shows(panel.visible(), panel.showsHere(), panel == SafariHud.Panel.NEARBY);
    }

    private boolean isOver(SafariHud.Panel panel, double mouseX, double mouseY) {
        if (bannerMode) return false;
        HudPanel built = content.get(panel);
        if (built == null || built.isEmpty()) return false;

        int left = SafariHud.originX(panel);
        int top = SafariHud.originY(panel);
        return mouseX >= left && mouseX <= left + SafariHud.scaledWidth(panel, built, font)
                && mouseY >= top && mouseY <= top + SafariHud.scaledHeight(panel, built);
    }

    /** Der Kasten, fuer den gerade das kleine Menue offen ist - null heisst: keines */
    private SafariHud.Panel menuPanel = null;
    private int menuX = 0;
    private int menuY = 0;

    private static final int MENU_WIDTH = 108;
    private static final int MENU_ROW = 14;
    /** Die Zeilen des Menues: die drei Zeitpunkte, dann der Weg zu den Einstellungen */
    private static final String[] MENU_ROWS = {"Always", "Outside only", "Inventory only", "Settings ..."};
    /** Dieselben Zeilen mit "> " (die gewaehlte) und mit zwei Leerzeichen davor - einmal zusammengesetzt statt in jedem Bild */
    private static final String[] MENU_ROWS_GEWAEHLT = new String[MENU_ROWS.length];
    private static final String[] MENU_ROWS_FREI = new String[MENU_ROWS.length];

    static {
        for (int i = 0; i < MENU_ROWS.length; i++) {
            MENU_ROWS_GEWAEHLT[i] = "> " + MENU_ROWS[i];
            MENU_ROWS_FREI[i] = "  " + MENU_ROWS[i];
        }
    }

    // ---- Maus ----

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (menuPanel != null) {
            int zeile = (int) ((event.y() - menuY) / MENU_ROW);
            boolean drin = event.x() >= menuX && event.x() <= menuX + MENU_WIDTH
                    && zeile >= 0 && zeile < MENU_ROWS.length;
            SafariHud.Panel panel = menuPanel;
            menuPanel = null;   // ein Klick schliesst das Menue in jedem Fall
            if (drin) {
                if (zeile == MENU_ROWS.length - 1) {
                    ModConfig.INSTANCE.saveNow();
                    if (minecraft != null) ShokiMod.openConfigScreen(panel.settingsSearch());
                } else {
                    ModConfig.INSTANCE.hud.setWhen(panel.name(),
                            ModConfig.HudCategory.HudWhen.values()[zeile]);
                    ModConfig.INSTANCE.saveNow();
                }
                return true;
            }
        }
        if (isOverBanner(event.x(), event.y())) {
            draggingBanner = freeAnchor();
            grabX = (int) event.x() - bannerCentreX();
            grabY = (int) event.y() - bannerCentreY();
            return true;
        }
        for (SafariHud.Panel panel : SafariHud.Panel.values()) {
            if (!isOver(panel, event.x(), event.y())) continue;
            // Rechtsklick fragt, wann und wo der Kasten erscheinen soll (auf 26.3 ist rechts die Taste 3, nicht 1: MouseButtons fragt das Spiel)
            if (MouseButtons.isRight(event.button())) {
                selectedPanel = panel;
                refreshAreasButton();
                opacity.sync();
                menuPanel = panel;
                menuX = (int) event.x();
                menuY = (int) event.y();
                return true;
            }
            draggingPanel = panel;
            selectedPanel = panel;
            refreshAreasButton();
            opacity.sync();
            grabX = (int) event.x() - SafariHud.originX(panel);
            grabY = (int) event.y() - SafariHud.originY(panel);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (draggingBanner) {
            BannerDesign d = design();
            d.x = Math.clamp((float) (event.x() - grabX) / width, 0f, 1f);
            d.y = Math.clamp((float) (event.y() - grabY) / height, 0f, 1f);
            return true;
        }
        if (draggingPanel == null) return super.mouseDragged(event, dragX, dragY);

        float x = (float) (event.x() - grabX) / width;
        float y = (float) (event.y() - grabY) / height;
        draggingPanel.setPosition(Math.clamp(x, 0f, 0.98f), Math.clamp(y, 0f, 0.98f));
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        draggingPanel = null;
        draggingBanner = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (isOverBanner(mouseX, mouseY)) {
            BannerDesign d = design();
            d.scale = Math.clamp(d.scale + (float) scrollY * 0.1f, 0.3f, 3.0f);
            return true;
        }
        for (SafariHud.Panel panel : SafariHud.Panel.values()) {
            if (!isOver(panel, mouseX, mouseY)) continue;
            panel.setScale(panel.scale() + (float) scrollY * 0.1f);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    // ---- Zeichnen ----

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        if (bannerMode) {
            drawBanner(graphics, mouseX, mouseY);
        } else {
            drawPanels(graphics, mouseX, mouseY);
        }

        // Feste Texte: je Zeichenkette einmal gebaut und geteilt, nicht in jedem Bild
        graphics.centeredText(font, FensterText.text(bannerMode ? "Drop banners" : "Panels"), width / 2, 12, 0xFFFFFFFF);
        graphics.centeredText(font, hinweis(), width / 2, 26, 0xFFAAAAAA);
        drawPanelMenu(graphics);
    }

    /** Der graue Hinweis unter der Ueberschrift; nur der mit dem Namen der Verankerung ist zusammengesetzt und wird gemerkt */
    private Component hinweis() {
        if (!bannerMode) return FensterText.grau("Drag to move  ·  scroll to resize  ·  slider below for the background");
        if (freeAnchor()) return FensterText.grau("Drag to move  ·  scroll to resize  ·  pick the design below");
        String label = design().anchor.label;
        if (!ankerHinweis.gilt(0L, label)) {
            ankerHinweis.setze(0L, label, Component.literal(
                            "Anchor " + label + " has a fixed place  ·  scroll to resize  ·  pick the design below")
                    .withStyle(ChatFormatting.GRAY));
        }
        return ankerHinweis.component();
    }

    /** "progress   size 120%": gebaut nur, wenn sich der Kasten unter der Maus oder seine Groesse aendert (der Schluessel haelt die Bits der Groesse) */
    private Component panelGroesseText(SafariHud.Panel panel) {
        long schluessel = ((long) panel.ordinal() << 32) | (Float.floatToIntBits(panel.scale()) & 0xFFFFFFFFL);
        if (!panelGroesse.gilt(schluessel)) {
            panelGroesse.setze(schluessel, Component.literal(String.format("%s   size %.0f%%",
                    panel.name().toLowerCase(), panel.scale() * 100)).withStyle(ChatFormatting.YELLOW));
        }
        return panelGroesse.component();
    }

    /** Dasselbe fuer das Banner-Design: Name (ueber seine Identitaet verglichen) und Groesse bestimmen den Text */
    private Component bannerGroesseText() {
        BannerDesign d = design();
        long schluessel = Float.floatToIntBits(d.scale) & 0xFFFFFFFFL;
        if (!bannerGroesse.gilt(schluessel, d.name)) {
            bannerGroesse.setze(schluessel, d.name, Component.literal(String.format("%s   size %.0f%%", d.name, d.scale * 100))
                    .withStyle(ChatFormatting.YELLOW));
        }
        return bannerGroesse.component();
    }

    private void drawPanels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        // Der erste Kasten unter der Maus bekommt am Ende die Groessenangabe; die Frage "liegt die Maus drauf?" wird je Kasten nur einmal gestellt
        SafariHud.Panel unterMaus = null;
        for (SafariHud.Panel panel : PANELS) {
            HudPanel built = content.get(panel);
            if (built == null || built.isEmpty()) continue;

            int left = SafariHud.originX(panel);
            int top = SafariHud.originY(panel);
            int right = left + SafariHud.scaledWidth(panel, built, font);
            int bottom = top + SafariHud.scaledHeight(panel, built);
            boolean ueber = isOver(panel, mouseX, mouseY);
            if (ueber && unterMaus == null) unterMaus = panel;
            int colour = panel == selectedPanel ? 0xFFFFAA00 : ueber ? 0xC0FFFFFF : 0x50FFFFFF;
            frame(graphics, left, top, right, bottom, colour);
            SafariHud.draw(graphics, font, panel, built);
        }
        if (unterMaus != null) {
            graphics.centeredText(font, panelGroesseText(unterMaus), width / 2, 38, 0xFFFFFF55);
        }
    }

    private void drawBanner(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int left = bannerLeft();
        int top = bannerTop();
        int right = left + bannerWidth();
        int bottom = top + bannerHeight();
        int colour = 0xFF000000 | bannerColour();

        boolean ueber = isOverBanner(mouseX, mouseY);
        graphics.fill(left, top, right, bottom, 0xA0101010);
        frame(graphics, left, top, right, bottom, ueber ? 0xFFFFFFFF : 0xFFFFAA00);
        graphics.fill(left, top, left + 3, bottom, colour);
        graphics.centeredText(font, design().name, (left + right) / 2, (top + bottom) / 2 - 4, 0xFFFFFFFF);

        if (ueber) {
            graphics.centeredText(font, bannerGroesseText(), width / 2, 38, 0xFFFFFF55);
        }
    }

    private static void frame(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, int colour) {
        graphics.fill(left - 1, top - 1, right + 1, top, colour);
        graphics.fill(left - 1, bottom, right + 1, bottom + 1, colour);
        graphics.fill(left - 1, top, left, bottom, colour);
        graphics.fill(right, top, right + 1, bottom, colour);
    }

    private class OpacitySlider extends AbstractSliderButton {

        OpacitySlider(int x, int y, int width) {
            super(x, y, width, 20, Component.empty(), 0);
            sync();
        }

        void sync() {
            this.value = selectedPanel.alpha();
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(String.format("Background of %s: %.0f%%",
                    selectedPanel.name().toLowerCase(), selectedPanel.alpha() * 100)));
        }

        @Override
        protected void applyValue() {
            // Bis ganz nach unten: Null heisst kein Untergrund, die Schrift steht weiter
            selectedPanel.setAlpha((float) value);
            updateMessage();
        }
    }

    /** Das kleine Menue nach einem Rechtsklick auf einen Kasten */
    private void drawPanelMenu(GuiGraphicsExtractor graphics) {
        if (menuPanel == null) return;
        int hoehe = MENU_ROWS.length * MENU_ROW + 4;
        graphics.fill(menuX - 2, menuY - 2, menuX + MENU_WIDTH, menuY + hoehe, 0xE0101010);
        graphics.fill(menuX - 2, menuY - 2, menuX + MENU_WIDTH, menuY - 1, 0xFF808080);

        ModConfig.HudCategory.HudWhen jetzt = ModConfig.INSTANCE.hud.whenFor(menuPanel.name());
        for (int i = 0; i < MENU_ROWS.length; i++) {
            boolean gewaehlt = i < 3 && WHENS[i] == jetzt;
            int farbe = i == MENU_ROWS.length - 1 ? 0xFF55FFFF
                    : (gewaehlt ? 0xFFFFAA00 : 0xFFCCCCCC);
            // Die Zeilen mit und ohne "> " liegen fertig vor
            graphics.text(font, gewaehlt ? MENU_ROWS_GEWAEHLT[i] : MENU_ROWS_FREI[i],
                    menuX + 2, menuY + i * MENU_ROW + 2, farbe, false);
        }
    }

    @Override
    public void onClose() {
        ModConfig.INSTANCE.saveNow();
        if (minecraft != null) minecraft.setScreenAndShow(parent);
    }
}
