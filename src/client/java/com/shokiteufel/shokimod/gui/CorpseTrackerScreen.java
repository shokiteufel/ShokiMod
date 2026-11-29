package com.shokiteufel.shokimod.gui;

import com.shokiteufel.shokimod.chat.LegacyChat;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.CorpseTrackerCategory;
import com.shokiteufel.shokimod.util.CorpseLedger;
import com.shokiteufel.shokimod.util.CorpseView;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Das Fenster des Corpse trackers (/shoki corpsetracker): was die Leichen der Glacite Mineshafts gebracht haben, in vier Reitern - All, Vanguard, Lapis, Tungsten / Umber.
 *
 * <p>Wunsch des Users (29.11.): "bei /shoki corpsetracker soll sich ein extra Fenster oeffnen mit dem Loot mit 4 Tabs All - Vanguard - Lapis - Tungsten / Umber". Aufbau wie
 * {@link DayItemScreen} (Spalten Item, Count, Worth, Seiten) und {@link EffectsScreen} (Reiter oben, der gewaehlte ist abgeschaltet). Gerechnet wird in {@link CorpseView}; hier
 * steht nur das Zeichnen. Die Zeilen und Texte werden einmal je Neuaufbau gebaut - beim Oeffnen, bei jedem Klick und im Tick, wenn der Tracker eine Leiche dazugezaehlt hat
 * (eine kann aufgehen, solange das Fenster offen ist) -, nicht in jedem Bild.
 */
public class CorpseTrackerScreen extends Screen {

    private static final int ROW_HEIGHT = 18;
    private static final int LIST_WIDTH = 420;
    private static final int NAME_WIDTH = 224;
    private static final int TAB_Y = 44;
    private static final int TAB_GAP = 4;
    /** Die Texte unter den Reitern: zwei Zeilen Summen, darunter die Hinweise */
    private static final int SUMMARY_Y = 70;
    private static final int LIST_TOP = 112;

    /** Welcher Reiter gilt - ueberdauert das Schliessen */
    private static CorpseView.Tab tab = CorpseView.Tab.ALL;

    private final Screen parent;
    private int page;

    /** Eine Zeile, fertig zum Zeichnen: der Name auf die Spaltenbreite gekuerzt, die Texte und die Farbe des Werts */
    private static final class Row {
        final String name;
        final String amount;
        final String value;
        final int valueColour;

        Row(String name, String amount, String value, int valueColour) {
            this.name = name;
            this.amount = amount;
            this.value = value;
            this.valueColour = valueColour;
        }
    }

    private List<Row> rows = List.of();
    private Component headline = Component.empty();
    private Component totals = Component.empty();
    private List<Component> notes = List.of();
    private boolean empty = true;
    /** Woran der Tick merkt, dass der Tracker etwas dazugezaehlt hat: Zahl der Leichen und Wert der Beute beim letzten Bau */
    private long seen = 0L;

    public CorpseTrackerScreen(Screen parent) {
        super(Component.literal("Corpse tracker"));
        this.parent = parent;
    }

    private static CorpseTrackerCategory cfg() {
        return ModConfig.INSTANCE.mining.corpseTracker;
    }

    /** Ein Wert, der sich aendert, sobald der Tracker eine Leiche dazugezaehlt oder zurueckgenommen hat */
    private static long stand() {
        CorpseTrackerCategory c = cfg();
        return CorpseLedger.totalCorpses(c) * 31L + Double.doubleToLongBits(c.itemsValue) + Double.doubleToLongBits(c.keysCost) * 7L + c.keysSaved;
    }

    private int left() {
        return (width - LIST_WIDTH) / 2;
    }

    private int perPage() {
        return Math.max(1, (height - 60 - LIST_TOP) / ROW_HEIGHT);
    }

    private int pageCount() {
        return Math.max(1, (rows.size() + perPage() - 1) / perPage());
    }

    /** Alles neu bauen, was das Bild braucht: die Zeilen und die Texte des gewaehlten Reiters */
    private void build() {
        seen = stand();
        CorpseView.View view = CorpseView.build(cfg(), tab);
        List<Row> out = new ArrayList<>(view.lines().size());
        for (CorpseView.Line line : view.lines()) {
            int colour = line.noPrice() ? 0xFFFF5555 : line.value() > 0 ? 0xFFFFAA00 : 0xFF888888;
            out.add(new Row(font.plainSubstrByWidth(line.name(), NAME_WIDTH), line.amountText(), line.valueText(), colour));
        }
        rows = out;
        empty = view.corpses() == 0;
        headline = LegacyChat.of(CorpseView.headline(view));
        totals = LegacyChat.of(CorpseView.totals(view));
        List<Component> hints = new ArrayList<>();
        for (String note : CorpseView.notes(view)) hints.add(LegacyChat.of(note));
        notes = hints;
        page = Math.clamp(page, 0, pageCount() - 1);
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    @Override
    protected void init() {
        build();
        int left = left();

        // Die Reiter, in der Mitte; die Zahl sagt, wie viele Leichen darin stehen. Der gewaehlte ist abgeschaltet
        CorpseView.Tab[] tabs = CorpseView.Tab.values();
        int[] widths = new int[tabs.length];
        String[] labels = new String[tabs.length];
        int total = (tabs.length - 1) * TAB_GAP;
        for (int i = 0; i < tabs.length; i++) {
            labels[i] = tabs[i].label + " (" + CorpseView.corpseCount(cfg(), tabs[i]) + ")";
            widths[i] = font.width(labels[i]) + 16;
            total += widths[i];
        }
        int x = Math.max(4, (width - total) / 2);
        for (int i = 0; i < tabs.length; i++) {
            CorpseView.Tab entry = tabs[i];
            Button button = Button.builder(Component.literal(labels[i]), b -> {
                tab = entry;
                page = 0;
                rebuild();
            }).bounds(x, TAB_Y, widths[i], 18).build();
            button.active = tab != entry;
            addRenderableWidget(button);
            x += widths[i] + TAB_GAP;
        }

        int bottom = height - 30;
        if (pageCount() > 1) {
            addRenderableWidget(Button.builder(Component.literal("◀"), button -> {
                page = (page - 1 + pageCount()) % pageCount();
                rebuild();
            }).bounds(left, bottom, 20, 20).build());
            addRenderableWidget(Button.builder(Component.literal("▶"), button -> {
                page = (page + 1) % pageCount();
                rebuild();
            }).bounds(left + 24, bottom, 20, 20).build());
        }
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(left + LIST_WIDTH - 90, bottom, 90, 20).build());
    }

    /** Hat der Tracker etwas dazugezaehlt, seit das Fenster gebaut wurde? Dann neu bauen (Zeilen, Texte, die Zahlen in den Reitern) */
    @Override
    public void tick() {
        super.tick();
        if (stand() != seen) rebuild();
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreenAndShow(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        int centerX = width / 2;
        int left = left();

        graphics.centeredText(font, FensterText.gold("Corpse tracker"), centerX, 14, 0xFFFFAA00);
        if (!cfg().enabled) {
            graphics.centeredText(font, FensterText.rot("The tracker is off - switch it on under Mining > Corpse tracker > Enabled"), centerX, 28, 0xFFFF5555);
        } else {
            graphics.centeredText(font, FensterText.dunkelgrau("Loot priced when it was found - the key is already taken off every corpse"), centerX, 28, 0xFF888888);
        }

        if (empty) {
            graphics.centeredText(font, FensterText.grau("No corpse counted in this tab yet"), centerX, SUMMARY_Y + 20, 0xFFAAAAAA);
            for (int i = 0; i < notes.size(); i++) {
                graphics.centeredText(font, notes.get(i), centerX, SUMMARY_Y + 38 + i * 12, 0xFF888888);
            }
            return;
        }

        graphics.centeredText(font, headline, centerX, SUMMARY_Y, 0xFFFFFFFF);
        graphics.centeredText(font, totals, centerX, SUMMARY_Y + 12, 0xFFFFFFFF);
        for (int i = 0; i < notes.size(); i++) {
            graphics.centeredText(font, notes.get(i), centerX, SUMMARY_Y + 26 + i * 11, 0xFF888888);
        }

        graphics.text(font, "Item", left + 4, LIST_TOP - 12, 0xFF888888, false);
        graphics.text(font, "Count", left + 240, LIST_TOP - 12, 0xFF888888, false);
        graphics.text(font, "Worth", left + 330, LIST_TOP - 12, 0xFF888888, false);

        int start = page * perPage();
        for (int i = 0; i < perPage() && start + i < rows.size(); i++) {
            Row row = rows.get(start + i);
            int y = LIST_TOP + i * ROW_HEIGHT;
            if ((i & 1) == 0) graphics.fill(left, y - 3, left + LIST_WIDTH, y + ROW_HEIGHT - 4, 0x30000000);
            graphics.text(font, row.name, left + 4, y, 0xFFFFFFFF, false);
            graphics.text(font, row.amount, left + 240, y, 0xFFCCCCCC, false);
            graphics.text(font, row.value, left + 330, y, row.valueColour, false);
        }

        if (pageCount() > 1) {
            graphics.centeredText(font, FensterText.seite(page, pageCount()), centerX, height - 44, 0xFFAAAAAA);
        }
    }
}
