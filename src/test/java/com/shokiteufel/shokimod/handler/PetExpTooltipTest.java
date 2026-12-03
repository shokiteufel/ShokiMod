package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.PetExpTooltip.Info;
import com.shokiteufel.shokimod.util.PetLevels;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pet exp tooltip (2.9.7, Wunsch des Users: "eine Anzeige, wie viel EXP das Pet hat von Lvl 100, sobald man ueber ein Pet hovert und Shift drueckt"): die Daten des Pets, auf
 * welche Stufe die Anzeige zielt, die Zeilen und wo sie in die Beschreibung kommen.
 */
class PetExpTooltipTest {

    /** Eine Tabelle, in der jede Stufe 10 kostet: bis Stufe 100 sind es 990, bis 200 sind es 1990 */
    private static PetLevels.Table table(int maxLevel) {
        return new PetLevels.Table(Collections.nCopies(maxLevel - 1, 10), 0, maxLevel);
    }

    // ------------------------------------------------------------------ petInfo lesen

    @Test
    void artRarityAndExperienceAreReadFromPetInfo() {
        Info info = PetExpTooltip.parse("{\"type\":\"GOLDEN_DRAGON\",\"active\":false,\"exp\":1.2345678E7,\"tier\":\"LEGENDARY\",\"hideInfo\":false,\"candyUsed\":0}");
        assertEquals("GOLDEN_DRAGON", info.type());
        assertEquals("LEGENDARY", info.tier());
        assertEquals(12_345_678.0, info.exp());
    }

    @Test
    void anExperienceWithDecimalsIsKept() {
        assertEquals(25_353_230.5, PetExpTooltip.parse("{\"type\":\"TIGER\",\"tier\":\"EPIC\",\"exp\":2.53532305E7}").exp());
        assertEquals(0.0, PetExpTooltip.parse("{\"type\":\"TIGER\",\"tier\":\"EPIC\",\"exp\":0}").exp());
    }

    @Test
    void textThatIsNoPetInfoGivesNone() {
        assertNull(PetExpTooltip.parse(null));
        assertNull(PetExpTooltip.parse(""));
        assertNull(PetExpTooltip.parse("   "));
        assertNull(PetExpTooltip.parse("not json"));
        assertNull(PetExpTooltip.parse("[1,2,3]"));
        assertNull(PetExpTooltip.parse("\"text\""));
        assertNull(PetExpTooltip.parse("{}"));
        assertNull(PetExpTooltip.parse("{\"type\":\"TIGER\",\"tier\":\"EPIC\"}"), "ohne Erfahrung");
        assertNull(PetExpTooltip.parse("{\"type\":\"TIGER\",\"exp\":5}"), "ohne Seltenheit");
        assertNull(PetExpTooltip.parse("{\"tier\":\"EPIC\",\"exp\":5}"), "ohne Art");
        assertNull(PetExpTooltip.parse("{\"type\":\"TIGER\",\"tier\":\"EPIC\",\"exp\":-1}"), "keine negative Erfahrung");
        assertNull(PetExpTooltip.parse("{\"type\":\"TIGER\",\"tier\":\"EPIC\",\"exp\":\"viel\"}"));
        assertNull(PetExpTooltip.parse("{\"type\":\"\",\"tier\":\"EPIC\",\"exp\":5}"));
        assertNull(PetExpTooltip.parse("{\"type\":{\"a\":1},\"tier\":\"EPIC\",\"exp\":5}"));
    }

    // ------------------------------------------------------------------ auf welche Stufe die Anzeige zielt

    @Test
    void aPetBelowLevelOneHundredAimsAtOneHundred() {
        PetLevels.Table t = table(100);
        assertEquals(100, PetExpTooltip.goalLevel(0, t));
        assertEquals(100, PetExpTooltip.goalLevel(500, t));
        assertEquals(100, PetExpTooltip.goalLevel(989.9, t));
    }

    @Test
    void aPetOnLevelOneHundredThatGoesNoFurtherAimsAtNothing() {
        PetLevels.Table t = table(100);
        assertEquals(0, PetExpTooltip.goalLevel(990, t), "genau das Ziel: fertig");
        assertEquals(0, PetExpTooltip.goalLevel(5_000, t), "mit Ueberschuss ebenso");
    }

    @Test
    void aPetThatGoesToTwoHundredAimsAtOneHundredFirstAndTwoHundredAfterwards() {
        PetLevels.Table t = table(200);
        assertEquals(100, PetExpTooltip.goalLevel(100, t));
        assertEquals(200, PetExpTooltip.goalLevel(990, t), "Stufe 100 erreicht: weiter zur 200");
        assertEquals(200, PetExpTooltip.goalLevel(1_500, t));
        assertEquals(0, PetExpTooltip.goalLevel(1_990, t), "Stufe 200 erreicht: fertig");
        assertEquals(0, PetExpTooltip.goalLevel(9_999, t));
    }

    @Test
    void aPetWithALowerHighestLevelNeverAimsFurtherThanThat() {
        PetLevels.Table t = table(80);
        assertEquals(80, PetExpTooltip.goalLevel(100, t));
        assertEquals(0, PetExpTooltip.goalLevel(790, t));
    }

    // ------------------------------------------------------------------ Zahlen

    @Test
    void thePercentageIsRoundedDownAndNeverShowsAHundredBeforeTheGoal() {
        assertEquals("0.0%", PetExpTooltip.percent(0));
        assertEquals("48.7%", PetExpTooltip.percent(0.4876));
        assertEquals("99.9%", PetExpTooltip.percent(0.99999), "knapp unter dem Ziel steht nicht 100.0%");
        assertEquals("100.0%", PetExpTooltip.percent(1.0));
        assertEquals("100.0%", PetExpTooltip.percent(2.5), "ueber dem Ziel gekappt");
        assertEquals("0.0%", PetExpTooltip.percent(-0.3), "nie negativ");
    }

    @Test
    void theBarFillsInWholeCharactersAndStaysInsideItsWidth() {
        assertEquals(0, PetExpTooltip.filled(0));
        assertEquals(9, PetExpTooltip.filled(0.4876));
        assertEquals(19, PetExpTooltip.filled(0.9999));
        assertEquals(PetExpTooltip.BAR_WIDTH, PetExpTooltip.filled(1.0));
        assertEquals(PetExpTooltip.BAR_WIDTH, PetExpTooltip.filled(7.0));
        assertEquals(0, PetExpTooltip.filled(-2.0));
    }

    @Test
    void numbersHaveThousandsSeparators() {
        assertEquals("12,345,678", PetExpTooltip.number(12_345_678.0));
        assertEquals("25,353,230", PetExpTooltip.number(25_353_230));
        assertEquals("0", PetExpTooltip.number(0));
        assertEquals("1,000", PetExpTooltip.number(999.6), "gerundet");
    }

    // ------------------------------------------------------------------ Zeilen

    @Test
    void theLinesShowTheProgressTheBarAndTheExperienceOutOfTheGoal() {
        List<String> lines = PetExpTooltip.linesFor(12_676_615, 100, 25_353_230);
        assertEquals(3, lines.size());
        assertEquals("§7Progress to Level 100: §e50.0%", lines.get(0));
        assertTrue(lines.get(1).endsWith(" §e12,676,615§6/§e25,353,230"), lines.get(1));
        assertEquals(" ", lines.get(2), "eine leere Zeile dahinter");
    }

    @Test
    void theBarIsMadeOfStruckThroughSpacesWithTheFilledPartGreen() {
        String bar = PetExpTooltip.linesFor(50, 100, 100).get(1);
        assertTrue(bar.startsWith("§2§l§m" + " ".repeat(10) + "§f§l§m" + " ".repeat(10) + "§r "), bar);
        String empty = PetExpTooltip.linesFor(0, 100, 100).get(1);
        assertTrue(empty.startsWith("§2§l§m§f§l§m" + " ".repeat(20) + "§r "), empty);
    }

    @Test
    void aGoalOfZeroDoesNotDivideByZero() {
        List<String> lines = PetExpTooltip.linesFor(100, 100, 0);
        assertEquals("§7Progress to Level 100: §e0.0%", lines.get(0));
    }

    @Test
    void theLevelInTheLineIsTheOneTheGoalNames() {
        assertTrue(PetExpTooltip.linesFor(1, 200, 100).get(0).contains("Level 200"));
    }

    // ------------------------------------------------------------------ wo die Zeilen hinkommen

    @Test
    void theyGoThreeLinesBehindProgressToLevel() {
        List<String> lines = List.of("[Lvl 87] Enderman", "Some stat", "", "Progress to Level 88: 63.3%", "bar 1,234/5,000", "", "Held item");
        assertEquals(6, PetExpTooltip.insertIndex(lines), "hinter dem Balken und der leeren Zeile, vor dem Rest");
    }

    @Test
    void theyGoTwoLinesBehindMaxLevel() {
        List<String> lines = List.of("[Lvl 150] Golden Dragon", "", "MAX LEVEL", "Total XP: 1,000", "", "More");
        assertEquals(4, PetExpTooltip.insertIndex(lines));
    }

    @Test
    void maxLevelCountsBeforeProgress() {
        List<String> lines = List.of("MAX LEVEL", "x", "Progress to Level 5: 1%");
        assertEquals(2, PetExpTooltip.insertIndex(lines));
    }

    @Test
    void withoutAnAnchorThereIsNoPlace() {
        assertEquals(-1, PetExpTooltip.insertIndex(List.of("[Lvl 87] Enderman", "Some stat")));
        assertEquals(-1, PetExpTooltip.insertIndex(List.of()));
    }
}
