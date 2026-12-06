package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.gui.BannerDesignScreen;
import com.shokiteufel.shokimod.gui.HudEditorScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Die Kaesten ueber einem offenen Fenster.
 *
 * Sobald ein Fenster offen ist, legt Minecraft einen dunklen Schleier ueber alles,
 * was vorher gezeichnet wurde - Welt und HUD gleichermassen. Ein Kasten aus dem
 * normalen HUD-Durchgang liegt darunter und wirkt dann grau, obwohl seine Schrift
 * weiss ist. Deshalb werden hier alle Kaesten noch einmal darueber gezeichnet.
 *
 * Bewusst eine gewoehnliche Klasse und kein Mixin: die beiden Mixins - einer fuers
 * Zeichnen, einer fuer den Klick - rufen von hier aus auf. Mixin-Klassen sollten
 * sich nicht gegenseitig aufrufen, ihre Inhalte werden ja in die Zielklassen
 * verschoben.
 */
public final class NearbyOverlay {

    private NearbyOverlay() {
    }

    public static boolean shown() {
        return ModConfig.INSTANCE.mobVisuals.masterEnabled && ModConfig.INSTANCE.mobVisuals.showNearbyHud
                && !(Minecraft.getInstance().gui.screen() instanceof HudEditorScreen);
    }

    /**
     * Ist ueberhaupt ein Kasten eingeschaltet?
     *
     * Diese Frage steht vor jedem Bild mit offenem Fenster. Sind alle Kaesten aus,
     * endet der Durchgang hier, ohne die Zeichenroutine anzustossen.
     */
    public static boolean anyPanel() {
        // Auch dann zeichnen, wenn kein einziger Kasten an ist: Der Hinweis ueber der
        // Hunting-Box haengt nicht an ihnen
        if (HuntingBoxOverlay.shown()) return true;
        // Auch die Funny Map: Sie bleibt stehen, wenn man das Inventar oder einen Behaelter oeffnet
        if (com.shokiteufel.shokimod.dungeonkarte.FunnyKarte.sichtbar()) return true;
        for (SafariHud.Panel panel : SafariHud.panels()) {
            if (panel.visible()) return true;
        }
        return false;
    }

    /** Hat der gewoehnliche Weg (der Einsprung am Ende von Screen.extractRenderState) in diesem Bild gezeichnet? Der Rueckfall ({@link #drawIfMissed}) fragt danach. */
    private static boolean drawnThisFrame = false;
    private static boolean fallbackNoted = false;

    /** Vom Einsprung am Anfang jedes Bildes eines Fensters gerufen: In diesem Bild ist noch nichts gezeichnet */
    public static void frameStart() {
        drawnThisFrame = false;
        behindDrawnThisFrame = false;
    }

    /** Gemerkt, dass in diesem Bild gezeichnet wurde */
    static void markDrawn() {
        drawnThisFrame = true;
    }

    static boolean drawnThisFrame() {
        return drawnThisFrame;
    }

    /**
     * Vom Einsprung am Ende jedes Bildes eines Fensters gerufen (ScreenFallbackMixin): Hat der gewoehnliche Weg die Kaesten in diesem Bild nicht gezeichnet - weil ein Fenster ihn
     * abbricht, wie Skysofts Lager-Uebersicht -, zeichnet sie dieser Rueckfall, in einer neuen Ebene ueber allem. Nur ueber Behaelter-Fenstern und nur, wenn ein Kasten an ist.
     * Lief der gewoehnliche Weg, kostet der Aufruf zwei Abfragen.
     */
    public static void drawIfMissed(GuiGraphicsExtractor graphics, net.minecraft.client.gui.screens.Screen screen) {
        if (!(screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) || !anyPanel()) return;
        if (drawnThisFrame) {
            // Der gewoehnliche Weg lief: Die Uebersicht bricht ihn nicht mehr ab (sie wurde ausgeschaltet) - die Kaesten liegen wieder, wie sonst
            if (behindOverlay(screen)) forgetOverlay();
            return;
        }
        // Eine Uebersicht bricht den gewoehnlichen Weg ab: Ab dem naechsten Bild zeichnet drawBehindOverlay die Kaesten HINTER ihr; hier, ueber allem, nur Chest value
        rememberOverlay(screen);
        if (!fallbackNoted) {
            fallbackNoted = true;
            com.shokiteufel.shokimod.ShokiMod.LOGGER.info("[Hud] a window ({}) cancels the normal drawing: the panels lie behind it, only Chest value in front of it", screen.getClass().getName());
        }
        graphics.nextStratum();
        drawFront(graphics);
    }

    /**
     * Das Fenster, dessen gewoehnlicher Weg in einem frueheren Bild abgebrochen wurde - Skysofts Lager-Uebersicht (Storage Overlay) zeichnet ihr Bild in einer eigenen Ebene ueber dem Fenster und
     * bricht {@code Screen.extractRenderState} ab. Bei ihm liegen die Kaesten HINTER der Uebersicht, nur Chest value davor (Wunsch des Users, 5.12.: "von dem ganzen HUD soll alles hinter dem Storage
     * overlay sein, nur die Chest value davor"). Schwach gehalten: Ein geschlossenes Fenster bleibt nicht haengen, ein neues ist ein anderes Fenster.
     */
    private static java.lang.ref.WeakReference<Object> overlayScreen = null;

    /** Hat drawBehindOverlay in diesem Bild die Kaesten schon gezeichnet? Dann zeichnet der gewoehnliche Weg, falls er doch lief, nur noch Chest value */
    private static boolean behindDrawnThisFrame = false;

    /** Merkt das Fenster, dessen gewoehnlicher Weg abgebrochen wurde */
    static void rememberOverlay(Object screen) {
        if (screen == null) return;
        java.lang.ref.WeakReference<Object> current = overlayScreen;
        if (current == null || current.get() != screen) overlayScreen = new java.lang.ref.WeakReference<>(screen);
    }

    /** Vergisst es: Der gewoehnliche Weg lief wieder */
    static void forgetOverlay() {
        overlayScreen = null;
    }

    /** Liegen die Kaesten bei diesem Fenster hinter einer Uebersicht, die den gewoehnlichen Weg abbricht? */
    static boolean behindOverlay(Object screen) {
        java.lang.ref.WeakReference<Object> current = overlayScreen;
        return screen != null && current != null && current.get() == screen;
    }

    /**
     * Vom Einsprung vor dem Zeichnen des Fensters selbst gerufen (ScreenFallbackMixin: nach dem Hintergrund, vor {@code Screen.extractRenderState} und damit VOR Skysofts Ebene, die vor den
     * verzoegerten Elementen folgt): Bei einem Fenster, dessen gewoehnlicher Weg in einem Bild davor abgebrochen wurde, kommen hier alle Kaesten ausser Chest value und die Funny Map - sie liegen
     * dann unter der Uebersicht. Chest value zeichnet danach der Rueckfall ({@link #drawIfMissed}) darueber. Im ersten Bild eines solchen Fensters weiss noch niemand, dass die Uebersicht den Weg
     * abbricht: Dort fehlen die Kaesten ein einziges Bild lang.
     */
    public static void drawBehindOverlay(GuiGraphicsExtractor graphics, net.minecraft.client.gui.screens.Screen screen) {
        if (!behindOverlay(screen) || !anyPanel()) return;
        behindDrawnThisFrame = true;
        SafariHud.renderBehindOverlay(graphics);
        com.shokiteufel.shokimod.dungeonkarte.FunnyKarteHud.render(graphics);
    }

    /** Was ueber der Lager-Uebersicht steht: der Hinweis ueber der Hunting-Box, Chest value und die Hover-Pruefungen der Listen - die anderen Kaesten liegen dahinter */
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
        // Der Kasten ueber der Hunting-Box gehoert nicht zu den Kaesten des Spiels
        // und folgt deren Regeln nicht: Er erscheint genau dort, wo er gebraucht wird
        HuntingBoxOverlay.draw(graphics);

        // Ueber einem Spielmenue gehoeren die Kaesten hin - ueber einem Fenster einer
        // Mod nicht. Wer die Gewinnliste oder die Einstellungen offen hat, will sie
        // lesen und nicht durch Kaesten hindurchschauen; im Einrichtungsfenster
        // zeichnen sie sich ohnehin selbst, an der Stelle, an die man sie zieht.
        net.minecraft.client.gui.screens.Screen offen = Minecraft.getInstance().gui.screen();
        // Der Chat gehoert dazu: Bei ihm hoert der gewoehnliche Weg auf zu zeichnen
        // (dort zaehlt jedes offene Fenster), und hier kam er bisher auch nicht durch,
        // weil er kein Behaelter-Fenster ist. So fielen die Kaesten zwischen beiden
        // Wegen hindurch und verschwanden, sobald jemand etwas tippen wollte
        if (offen != null && !panelsDrawnOver(offen)) {
            return;
        }
        // Dieselbe Auswahl wie beim Spielen - was eingeschaltet ist und hierher gehoert. Bei offenem Chat hat sie schon der Einsprung am Anfang
        // des Chat-Fensters gezeichnet (drawUnderChat), unter dem Chat; nur wenn der nicht griff, kommen sie hier, ueber dem Chat
        boolean schonUnterDemChat = panelsUnderChat;
        panelsUnderChat = false;
        if (!(offen instanceof net.minecraft.client.gui.screens.ChatScreen && schonUnterDemChat)) {
            // Haben drawBehindOverlay in diesem Bild die anderen Kaesten schon hinter das Fenster gelegt (die Uebersicht brach den Weg im Bild davor ab, jetzt lief er), kommt hier nur Chest value
            if (behindDrawnThisFrame) SafariHud.renderFrontOverlay(graphics);
            else SafariHud.render(graphics);
            // NPC Shop Values: auf welches Stueck des Fensters zeigt die Zeile unter dem Zeiger? Im naechsten Bild leuchtet es auf
            ShopValueHud.updateHover();
            // Sack value: auf welchen Posten des Sacks zeigt die Zeile unter dem Zeiger? Im naechsten Bild leuchtet er auf
            SackValueHud.updateHover();
            // Hunting Box value: auf welchen Shard der Box zeigt die Zeile unter dem Zeiger? Im naechsten Bild leuchtet er auf
            HuntingBoxValueHud.updateHover();
            // Die Funny Map nach den Kaesten, wie im Spiel (HudRenderer): bei offenem Inventar oder Behaelter bleibt sie sichtbar
            if (!behindDrawnThisFrame) com.shokiteufel.shokimod.dungeonkarte.FunnyKarteHud.render(graphics);
        }
        drawNegativeTooltip(graphics);
    }

    /**
     * Zeichnen die Kaesten ueber dieses Fenster? Nur ueber Behaelter-Fenster (Inventar, Kisten, Basar ...) und den Chat. Was nicht gezeichnet wird, darf auch keinen Klick
     * schlucken: Die Einkaufsliste der Besucher stand unsichtbar ueber dem Einstellungsfenster (/shoki) und nahm dort Klicks auf ihre Zeilen weg (seit 2.6.4 nicht mehr).
     */
    static boolean panelsDrawnOver(net.minecraft.client.gui.screens.Screen screen) {
        return screen != null && panelsDrawnOver(screen.getClass());
    }

    /** Wie {@link #panelsDrawnOver(net.minecraft.client.gui.screens.Screen)}, nach der Klasse des Fensters - so ohne Spiel pruefbar */
    static boolean panelsDrawnOver(Class<?> screen) {
        return screen != null
                && (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class.isAssignableFrom(screen)
                || net.minecraft.client.gui.screens.ChatScreen.class.isAssignableFrom(screen));
    }

    /** Hat der Einsprung am Anfang des Chat-Fensters in diesem Bild die Kaesten schon gezeichnet? Wird in {@link #draw} zurueckgesetzt */
    private static boolean panelsUnderChat = false;
    private static boolean underChatNoted = false;

    /**
     * Bei offenem Chat die Kaesten vor dem Chat zeichnen, damit der Chat ueber ihnen liegt (siehe ChatScreenPanelsMixin). Dieselbe Auswahl und
     * dieselben Bedingungen wie beim Spielen (SafariHud.render fragt selbst nach SkyBlock, ausgeblendeter Oberflaeche und dem, was eingeschaltet ist).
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

    /** Zeiger auf "Negative:" im Profit-Tracker: zeigt, was wie viel abgezogen hat */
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
                panel.scale(), mouseX, mouseY);
        if (row < 0) return;
        // Zeiger auf "+N more": welche Waren die Zeile zusammenfasst, mit ihrem Wert
        if (row == ProfitHud.moreRow()) {
            drawRestTooltip(graphics, client, mouseX, mouseY);
            return;
        }
        if (row != ProfitHud.negativeRow()) return;

        // Die Zeilen gelten, solange der Kasten derselbe ist: SafariHud baut ihn nur neu, wenn sich sein Inhalt aendert - nicht in jedem Bild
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

    /** So viele Waren nennt der Tooltip ueber "+N more" hoechstens */
    private static final int REST_LINES = 25;

    /**
     * Zeiger auf "+N more" im Profit-Tracker: die Waren, die die Zeile zusammenfasst, jede mit ihrem Wert (Wunsch des Users, 4.12.: "bei +x Other noch den Wert der Other Items auflisten, und
     * wenn man das Inventar aufhat und drueberhovert, soll aufgelistet werden, welche Items mit welchem Wert"). Die Namen in der Farbe ihrer Ware, die Werte rechts in Gold.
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

    /** Haelt der Spieler gerade eine Umschalttaste? */
    private static boolean shiftDown() {
        return com.mojang.blaze3d.platform.InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_LSHIFT)
                || com.mojang.blaze3d.platform.InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_RSHIFT);
    }

    /**
     * Nimmt ein Kasten gerade Klicks an?
     *
     * Nur im eigenen Inventar. Die Kaesten werden ueber jedem Behaelter gezeichnet, und
     * das soll auch so bleiben - aber ein Klick in einem fremden Fenster gehoert dem
     * Fenster. Ein Profilbuch, eine Kiste oder das SkyBlock-Menue haben an derselben
     * Stelle einen Knopf, und dann stand der Zaehler auf null, ohne dass jemand ihn
     * angefasst hatte.
     */
    public static boolean interactive() {
        return Minecraft.getInstance().gui.screen()
                instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen;
    }

    /** Gibt es bei offenem Fenster ueberhaupt etwas Anklickbares? */
    public static boolean anyClickable() {
        boolean own = interactive();
        boolean hunting = HuntingBoxOverlay.shown();
        // Die Einkaufsliste der Besucher steht auch vor dem Chat, dem Fenster eines Besuchers und dem Basar (siehe VisitorWindow.screenAllowsList)
        // ... aber nur, wo sie auch gezeichnet wird: nicht ueber dem Einstellungsfenster, dem HUD-Editor und anderen Fenstern der Mod
        // ... und die Preisart im Kasten Recipe cost (sein Fenster ist immer ein Behaelter-Fenster; er ist nur im Rezept-Fenster sichtbar)
        // ... und die Preisart im Kasten Sack value (er steht nur im Fenster eines Sacks, ebenfalls ein Behaelter-Fenster)
        // ... und im Kasten Hunting Box value (steht nur in der Hunting Box, ebenfalls ein Behaelter-Fenster)
        boolean visitors = (SafariHud.Panel.VISITOR_LIST.visible() || SafariHud.Panel.RECIPE_COST.visible() || SafariHud.Panel.SACK_VALUE.visible()
                || SafariHud.Panel.HUNTING_BOX_VALUE.visible())
                && panelsDrawnOver(Minecraft.getInstance().gui.screen())
                // Was hinter der Lager-Uebersicht liegt, nimmt keine Klicks: Sie gehoeren der Uebersicht
                && !behindOverlay(Minecraft.getInstance().gui.screen());
        if (!own) return anyClickable(false, hunting, false, false, false, false, visitors, false, false);
        return anyClickable(true, hunting, shown(), SafariHud.Panel.PROFIT.visible(), SafariHud.Panel.SEATRACKER.visible(),
                SafariHud.Panel.SKILL_XP.visible(), visitors, SafariHud.Panel.GARDEN_PLOTS.visible(), SafariHud.Panel.PARTY_LIST.visible());
    }

    /**
     * Rein: Gibt es etwas Anklickbares? Im eigenen Inventar zaehlt jeder Kasten, der steht; in jedem anderen Fenster gehoert ein Klick dem Fenster - ausser auf dem
     * Jagd-Knopf, auf der Einkaufsliste der Besucher und auf dem Preisart-Knopf von Recipe cost ({@code visitorList} steht fuer beide Kaesten, die auch ueber fremden
     * Fenstern Klicks annehmen; {@code partyList}: der Party-Kasten, nur im eigenen Inventar). Die Einkaufsliste steht dort, wo man auf ihre Gegenstaende wartet (beim Besucher, im Basar), und ihr Klick schluckt nur, wenn er auf einer
     * Zeile mit Besucher oder Gegenstand liegt; der von Recipe cost nur, wenn er auf dem Knopf in der Ueberschrift liegt.
     */
    static boolean anyClickable(boolean ownInventory, boolean hunting, boolean nearby, boolean profit, boolean seaTracker, boolean skillXp,
                                boolean visitorList, boolean gardenPlots, boolean partyList) {
        if (!ownInventory) return hunting || visitorList;
        return hunting || nearby || profit || seaTracker || skillXp || visitorList || gardenPlots || partyList;
    }

    /** Sitzt der Zeiger auf einer Zeile? Dann handeln und den Klick schlucken (jede Maustaste, ausser beim Party-Kasten: dort entscheidet die Taste) */
    public static boolean handleClick(double mouseX, double mouseY) {
        return handleClick(mouseX, mouseY, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
    }

    /** Wie {@link #handleClick(double, double)}, mit der gedrueckten Taste: Der Party-Kasten oeffnet sein Menue mit der rechten, der Rest fragt nicht danach */
    public static boolean handleClick(double mouseX, double mouseY, int button) {
        if (Minecraft.getInstance().gui.screen() instanceof HudEditorScreen) return false;
        // Das Menue des Party-Kastens liegt ueber allem, auch ueber dem Knopf der Box: Es bekommt den Klick als erstes (nur im eigenen Inventar, dort geht es auf)
        if (interactive() && PartyHud.handleMenuClick(mouseX, mouseY, button)) return true;
        // Zuerst der Knopf ueber der Box: Er liegt ueber allem anderen, also bekommt
        // er den Klick auch zuerst
        if (HuntingBoxOverlay.handleClick(mouseX, mouseY)) return true;

        // Alles Weitere gehoert dem eigenen Inventar - bis auf die Einkaufsliste der Besucher: Sie steht auch vor dem Chat, dem Fenster eines Besuchers und dem
        // Basar. Ihr Klick auf einen Gegenstand sucht ihn im Basar; liegt der Klick auf keiner Zeile mit Besucher oder Gegenstand, bleibt er beim Fenster
        if (!interactive()) {
            if (!panelsDrawnOver(Minecraft.getInstance().gui.screen())) return false;
            // Hinter der Lager-Uebersicht: Ein Klick gehoert der Uebersicht, nicht dem Kasten darunter
            if (behindOverlay(Minecraft.getInstance().gui.screen())) return false;
            // Der Knopf in der Ueberschrift von Recipe cost (ueber dem Rezept-Fenster): wechselt Insta Buy und Buy Order; ein Klick daneben bleibt beim Fenster
            if (SafariHud.Panel.RECIPE_COST.visible() && RecipeCostHud.handleClick(mouseX, mouseY)) return true;
            // Der Knopf in der Ueberschrift von Sack value (neben dem Fenster eines Sacks): wechselt Insta Sell und Sell Order; ein Klick daneben bleibt beim Fenster
            if (SafariHud.Panel.SACK_VALUE.visible() && SackValueHud.handleClick(mouseX, mouseY)) return true;
            // Der Knopf in der Ueberschrift von Hunting Box value (neben dem Fenster der Box): wechselt Insta Sell und Sell Order; ein Klick daneben bleibt beim Fenster
            if (SafariHud.Panel.HUNTING_BOX_VALUE.visible() && HuntingBoxValueHud.handleClick(mouseX, mouseY)) return true;
            return SafariHud.Panel.VISITOR_LIST.visible() && VisitorShoppingHud.handleClick(mouseX, mouseY);
        }

        if (shown()) {
            SafariHud.Panel panel = SafariHud.Panel.NEARBY;
            HudPanel content = NearbyHud.build();
            int row = content.rowAt(Minecraft.getInstance().font,
                    SafariHud.originX(panel), SafariHud.originY(panel), panel.scale(), mouseX, mouseY);
            if (row >= 0 && NearbyHud.click(row)) return true;
        }

        if (SafariHud.Panel.PROFIT.visible()) {
            SafariHud.Panel panel = SafariHud.Panel.PROFIT;
            HudPanel content = panel.build();
            int row = content.rowAt(Minecraft.getInstance().font,
                    SafariHud.originX(panel), SafariHud.originY(panel), panel.scale(), mouseX, mouseY);
            // In der Ueberschrift: dahinter der Reset-Knopf (nur im laufenden Lauf), sonst wechselt ein
            // Klick den Zeitraum - Lauf, Tag, alles
            if (row == 0) {
                double titleX = (mouseX - SafariHud.originX(panel)) / panel.scale() - HudPanel.padding();
                // [Add]: der Auswahlmodus, in dem ein Klick auf einen Stapel im Inventar ihn in den Tracker nimmt
                if (ProfitHud.addAt(Minecraft.getInstance().font, titleX)) {
                    com.shokiteufel.shokimod.handler.InventoryPick.toggle();
                    SafariHud.invalidate(panel);
                    return true;
                }
                if (ProfitHud.resetAt(Minecraft.getInstance().font, titleX)) {
                    com.shokiteufel.shokimod.handler.ProfitTracker.askReset();
                    return true;
                }
                com.shokiteufel.shokimod.handler.ProfitTracker.cycleView();
                SafariHud.invalidate(panel);
                return true;
            }

            // Vor jeder Ware stehen zwei Knoepfe. Welcher gemeint ist, sagt der Abstand
            // vom linken Rand der Schrift - gerechnet in den Massen des Kastens, denn
            // gezeichnet wird er vergroessert
            String itemId = ProfitHud.itemAt(row);
            if (itemId != null && panel.scale() > 0) {
                double localX = (mouseX - SafariHud.originX(panel)) / panel.scale() - HudPanel.padding();
                int direction = ProfitHud.buttonAt(Minecraft.getInstance().font, localX);
                if (direction == 2) {
                    // Das rote Kreuz nimmt die Ware ganz heraus - aber erst nach der
                    // Rueckfrage im Fenster
                    com.shokiteufel.shokimod.handler.ProfitTracker.askRemove(itemId);
                    return true;
                }
                if (direction != 0) {
                    // Zehnerschritte mit Umschalt: dreissig Stueck einzeln wegzuklicken
                    // waere kein Nachbessern mehr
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
                    SafariHud.originX(panel), SafariHud.originY(panel), panel.scale(), mouseX, mouseY);
            // Die Ueberschrift wechselt zwischen Total und Session
            if (row == 0) {
                double localX = (mouseX - SafariHud.originX(panel)) / panel.scale() - HudPanel.padding();
                if (SeaTrackerHud.resetAt(Minecraft.getInstance().font, localX)) {
                    com.shokiteufel.shokimod.handler.SeaCreatureTracker.askReset();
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
                    SafariHud.originX(panel), SafariHud.originY(panel), panel.scale(), mouseX, mouseY);
            // Der Reset-Knopf sitzt in der Ueberschrift, neben dem Namen
            double titleX = (mouseX - SafariHud.originX(panel)) / panel.scale() - HudPanel.padding();
            if (row == 0 && SkillXpHud.resetAt(Minecraft.getInstance().font, titleX)) {
                com.shokiteufel.shokimod.handler.SkillXpTracker.askReset();
                SafariHud.invalidate(panel);
                return true;
            }
        }

        // Garden: ein Klick auf eine Nummer der Karte der Plots teleportiert; einer auf die Liste der Besucher nimmt einen Namen heraus oder sucht einen Gegenstand im Basar
        if (SafariHud.Panel.GARDEN_PLOTS.visible() && GardenPlotsHud.handleClick(mouseX, mouseY)) return true;
        if (SafariHud.Panel.VISITOR_LIST.visible() && VisitorShoppingHud.handleClick(mouseX, mouseY)) return true;
        // Party: ein Rechtsklick auf einen Namen der Party oeffnet dessen Menue (Kick, PV, Trade)
        if (SafariHud.Panel.PARTY_LIST.visible() && PartyHud.handleClick(mouseX, mouseY, button)) return true;

        // Zuletzt: Ist der Auswahlmodus an, nimmt ein Klick auf einen Stapel im eigenen Inventar ihn in den Profit Tracker. Erst hier,
        // damit ein Kasten, der ueber dem Inventar liegt, seine Klicks behaelt
        return com.shokiteufel.shokimod.handler.InventoryPick.handleClick(shiftDown());
    }
}
