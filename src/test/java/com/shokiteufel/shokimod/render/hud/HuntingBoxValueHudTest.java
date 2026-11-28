package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.handler.HuntingBoxValue;
import com.shokiteufel.shokimod.handler.SackValue;
import com.shokiteufel.shokimod.render.hud.SackValueHud.Entry;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Der Kasten von Hunting Box value: was in ihm steht, welche Zeile zu welchem Platz gehoert und wie gross er neben dem Fenster wird */
class HuntingBoxValueHudTest {

    private static SackValue.Row row(int slot, String name, String colour, long amount, long value) {
        return new SackValue.Row(new SackValue.Stack(slot, name, colour, amount, List.of()), 1.0, value);
    }

    private static HuntingBoxValue.Report report(SackValue.Result page, long allTotal, int allUnpriced, int read, int total) {
        return new HuntingBoxValue.Report(page, allTotal, allUnpriced, read, total);
    }

    // ------------------------------------------------------------------ Zeilen

    @Test
    void everyShardOfThePageGetsALineThenThePageTotal() {
        SackValue.Result page = new SackValue.Result(List.of(row(10, "Strongarm", "§f", 567, 32_000), row(11, "Ghost", "§a", 12, 6_000)), 38_000, 0, 2);
        List<Entry> entries = HuntingBoxValueHud.entries(report(page, 38_000, 0, 1, 1), false);
        assertEquals(3, entries.size(), "eine Seite: keine Zeile fuer alle Seiten");
        assertEquals("§7567x §r§fStrongarm", entries.get(0).label());
        assertEquals("32k", entries.get(0).value());
        assertEquals(HudColours.GOLD, entries.get(0).valueColour());
        assertEquals(10, entries.get(0).slot());
        assertEquals("§712x §r§aGhost", entries.get(1).label());
        assertEquals(11, entries.get(1).slot());
        assertEquals("Page total:", entries.get(2).label());
        assertEquals("38k", entries.get(2).value());
        assertEquals(-1, entries.get(2).slot(), "die Summe gehoert zu keinem Platz");
    }

    @Test
    void severalPagesAddTheTotalOfAllReadPagesAndAHintWhilePagesAreMissing() {
        SackValue.Result page = new SackValue.Result(List.of(row(10, "A", "§f", 1, 32_000)), 32_000, 0, 1);
        List<Entry> entries = HuntingBoxValueHud.entries(report(page, 100_000, 0, 2, 5), false);
        assertEquals(4, entries.size());
        assertEquals("All read pages (2/5):", entries.get(2).label());
        assertEquals("100k", entries.get(2).value());
        assertEquals(HudColours.GOLD, entries.get(2).valueColour());
        assertEquals("page on to read the rest", entries.get(3).label());
        assertEquals(-1, entries.get(3).slot());
    }

    @Test
    void whenEveryPageIsReadThereIsNoHint() {
        SackValue.Result page = new SackValue.Result(List.of(row(10, "A", "§f", 1, 32_000)), 32_000, 0, 1);
        List<Entry> entries = HuntingBoxValueHud.entries(report(page, 200_000, 0, 5, 5), false);
        assertEquals(3, entries.size());
        assertEquals("All read pages (5/5):", entries.get(2).label());
        assertFalse(entries.stream().anyMatch(e -> e.label().startsWith("page on")));
    }

    @Test
    void shardsWithoutAPriceAreSaidAndMarkTheTotalsIncomplete() {
        SackValue.Result page = new SackValue.Result(List.of(row(10, "A", "§f", 1, 32_000)), 32_000, 2, 3);
        List<Entry> entries = HuntingBoxValueHud.entries(report(page, 50_000, 4, 2, 2), false);
        // A, "Page total:", "2 without a price", "All read pages"
        assertEquals(4, entries.size());
        assertEquals("32k+?", entries.get(1).value(), "eine zu kleine Zahl wird nicht als die ganze ausgegeben");
        assertEquals(HudColours.YELLOW, entries.get(1).valueColour());
        assertEquals("2 without a price", entries.get(2).label());
        assertEquals("50k+?", entries.get(3).value());
        assertEquals(HudColours.YELLOW, entries.get(3).valueColour());
    }

    @Test
    void anEmptyPageSaysSoAndStillHasATotal() {
        List<Entry> entries = HuntingBoxValueHud.entries(report(new SackValue.Result(List.of(), 0, 0, 0), 0, 0, 1, 1), false);
        assertEquals("No shards on this page", entries.get(0).label());
        assertEquals("Page total:", entries.get(1).label());
    }

    @Test
    void whilePricesAreLoadingAHintComesLast() {
        SackValue.Result page = new SackValue.Result(List.of(row(10, "A", "§f", 1, 1_000)), 1_000, 0, 1);
        List<Entry> entries = HuntingBoxValueHud.entries(report(page, 1_000, 0, 1, 1), true);
        assertEquals("Loading prices...", entries.get(entries.size() - 1).label());
        assertFalse(HuntingBoxValueHud.entries(report(page, 1_000, 0, 1, 1), false).stream().anyMatch(e -> e.label().startsWith("Loading")));
    }

    // ------------------------------------------------------------------ Ueberschrift und Beispiel

    @Test
    void theTitleCarriesTheUnderlinedPriceKind() {
        assertEquals("Hunting Box value  §nInsta Sell§r", HuntingBoxValueHud.titleText(ModConfig.SackValueMode.INSTANT_SELL));
        assertEquals("Hunting Box value  §nSell Order§r", HuntingBoxValueHud.titleText(ModConfig.SackValueMode.SELL_ORDER));
    }

    @Test
    void theSampleForTheEditorAddsUpAndShowsTheLineOfAllPages() {
        HuntingBoxValue.Report sample = HuntingBoxValueHud.sample();
        long sum = 0;
        for (SackValue.Row r : sample.page().rows()) sum += r.value();
        assertEquals(sum, sample.page().total(), "das Beispiel rechnet in sich auf");
        assertTrue(sample.pagesTotal() > 1);
        assertTrue(HuntingBoxValueHud.entries(sample, false).stream().anyMatch(e -> e.label().startsWith("All read pages")));
    }

    // ------------------------------------------------------------------ Groesse

    @Test
    void theBoxKeepsTheChosenSizeWhenItFits() {
        assertEquals(1.0f, HuntingBoxValueHud.fitted(1.0f, 100, 200, 150, 300), 1e-6f);
    }

    @Test
    void aTallListIsMadeSmallerToFitTheScreenHeight() {
        // Breite passt (100 von 150), die Hoehe nicht (400 von 200): halb so gross
        assertEquals(0.5f, HuntingBoxValueHud.fitted(1.0f, 100, 400, 150, 200), 1e-6f);
    }

    @Test
    void aWideListIsMadeSmallerToFitNextToTheWindow() {
        // Hoehe passt, die Breite nicht (200 von 100): halb so gross
        assertEquals(0.5f, HuntingBoxValueHud.fitted(1.0f, 200, 100, 100, 300), 1e-6f);
    }

    @Test
    void theSmallerOfBothSizesCounts() {
        // Breite verlangt 0.5, Hoehe 0.4
        assertEquals(0.4f, HuntingBoxValueHud.fitted(1.0f, 200, 500, 100, 200), 1e-6f);
    }

    @Test
    void theListNeverGetsSmallerThanTheFloorEvenWhenThereIsNoRoom() {
        assertEquals(0.35f, HuntingBoxValueHud.fitted(1.0f, 100, 1000, 100, 10), 1e-6f, "unter der Untergrenze wird er nicht kleiner");
    }

    @Test
    void theListIsNeverLargerThanChosen() {
        assertEquals(0.8f, HuntingBoxValueHud.fitted(0.8f, 10, 10, 1000, 1000), 1e-6f);
    }
}
