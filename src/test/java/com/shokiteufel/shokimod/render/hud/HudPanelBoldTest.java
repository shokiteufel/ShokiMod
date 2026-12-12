package com.shokiteufel.shokimod.render.hud;

import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.render.hud.HudPanel.Segment;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * HUD > Bold numbers in the box: The value of a marked line is drawn AND measured in bold, the stored text stays, a bold character is one
 * pixel wider - and with the switch off everything is byte for byte as before.
 *
 * There is no font in the test; {@link #FONT} calculates like Minecraft in the simplest form: six pixels per visible character, a character in bold one more.
 */
class HudPanelBoldTest {

    /** "§l" sets bold; every color code and "§r" removes it; codes themselves have no width */
    private static final ToIntFunction<String> FONT = text -> {
        int width = 0;
        boolean bold = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '§' && i + 1 < text.length()) {
                char code = Character.toLowerCase(text.charAt(++i));
                if (code == 'l') bold = true;
                else if (code == 'r' || (code >= '0' && code <= '9') || (code >= 'a' && code <= 'f')) bold = false;
                continue;
            }
            width += 6 + (bold ? 1 : 0);
        }
        return width;
    };

    private static final char SPLIT = HudPanel.CELL_SPLIT;
    private static final int COLOUR = 0xFFFFFFFF;

    private static HudPanel pairPanel(boolean switchOn, boolean marked) {
        HudPanel panel = new HudPanel(switchOn);
        panel.pair("Total:", "1.5m", COLOUR, COLOUR);
        if (marked) panel.boldValue();
        return panel;
    }

    // ---- Switch off: as before ----

    @Test
    void withTheSwitchOffTheTextsAndTheWidthAreExactlyWhatTheyWere() {
        HudPanel off = new HudPanel(false);
        off.pair("Total:", "1.5m", COLOUR, COLOUR).boldValue();
        off.table("Name", "§f4" + SPLIT + "§7 5%", "§f3" + SPLIT + "§7 1%", COLOUR, COLOUR).boldValue();
        off.segments(1.0f, List.of(Segment.withNumber("DH: ", "4", " 14,29%", COLOUR)));
        off.aligned("Held:", "12k", COLOUR, COLOUR).boldValue();

        // The same, only without a single call of boldValue/withNumber: the measurement of the old way
        HudPanel plain = new HudPanel(false);
        plain.pair("Total:", "1.5m", COLOUR, COLOUR);
        plain.table("Name", "§f4" + SPLIT + "§7 5%", "§f3" + SPLIT + "§7 1%", COLOUR, COLOUR);
        plain.segments(1.0f, List.of(new Segment("DH: 4 14,29%", COLOUR)));
        plain.aligned("Held:", "12k", COLOUR, COLOUR);

        assertEquals(plain.contentWidth(FONT), off.contentWidth(FONT));
        assertEquals("1.5m", off.shownValue(0));
        assertEquals("§f4" + SPLIT + "§7 5%", off.shownValue(1));
        assertEquals("§f3" + SPLIT + "§7 1%", off.shownExtra(1));
        assertEquals("DH: 4 14,29%", off.shownPart(2, 0));
        assertEquals("12k", off.shownValue(3));
    }

    @Test
    void theDefaultConstructorReadsTheSwitchOfTheConfig() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            ModConfig.INSTANCE.hud.boldNumbers = false;
            HudPanel off = new HudPanel();
            off.pair("Total:", "1.5m", COLOUR, COLOUR).boldValue();
            off.contentWidth(FONT);
            assertEquals("1.5m", off.shownValue(0));

            ModConfig.INSTANCE.hud.boldNumbers = true;
            HudPanel on = new HudPanel();
            on.pair("Total:", "1.5m", COLOUR, COLOUR).boldValue();
            on.contentWidth(FONT);
            assertEquals("§l1.5m", on.shownValue(0));
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    // ---- Switch on ----

    @Test
    void aMarkedPairHasABoldValueAndTheLabelStaysPlain() {
        HudPanel on = pairPanel(true, true);
        int plainWidth = pairPanel(true, false).contentWidth(FONT);
        int boldWidth = on.contentWidth(FONT);

        assertEquals("§l1.5m", on.shownValue(0));
        // "Total:" 6 characters (36) + gap 8 + "1.5m" 4 characters: plain 24, bold 28. If the label were bold too, 6 would be added
        assertEquals(36 + 8 + 24, plainWidth);
        assertEquals(36 + 8 + 28, boldWidth);
    }

    @Test
    void aPairWithoutTheMarkStaysPlainEvenWithTheSwitchOn() {
        HudPanel panel = pairPanel(true, false);
        panel.contentWidth(FONT);
        assertEquals("1.5m", panel.shownValue(0));
    }

    @Test
    void theMarkIsOnlyForTheLastRow() {
        HudPanel panel = new HudPanel(true);
        panel.pair("A:", "1k", COLOUR, COLOUR).boldValue();
        panel.pair("Time:", "1:23", COLOUR, COLOUR);
        panel.contentWidth(FONT);
        assertEquals("§l1k", panel.shownValue(0));
        assertEquals("1:23", panel.shownValue(1), "a time is not an amount and is not marked");
    }

    @Test
    void colourCodesInsideAValueKeepItBold() {
        HudPanel panel = new HudPanel(true);
        panel.pair("L:", "§6100k", COLOUR, COLOUR).boldValue();
        panel.contentWidth(FONT);
        // "§l§6100k" would not be bold: the color code removes the bold again
        assertEquals("§6§l100k", panel.shownValue(0));
        // "L:" 2 characters (12) + gap 8 + "100k" bold (28); the color codes themselves have no width
        assertEquals(12 + 8 + 28, panel.contentWidth(FONT));
    }

    @Test
    void anAlignedRowIsMeasuredWithItsBoldValue() {
        HudPanel off = new HudPanel(true);
        off.aligned("Held:", "12k", COLOUR, COLOUR);
        HudPanel on = new HudPanel(true);
        on.aligned("Held:", "12k", COLOUR, COLOUR).boldValue();
        assertEquals(off.contentWidth(FONT) + 3, on.contentWidth(FONT));
        assertEquals("§l12k", on.shownValue(0));
    }

    // ---- Tables: columns follow the bold number ----

    @Test
    void theTableColumnsGrowWithTheBoldNumbersButTheShareStaysPlain() {
        HudPanel plain = tablePanel(true, false);
        HudPanel bold = tablePanel(true, true);
        int plainWidth = plain.contentWidth(FONT);
        int boldWidth = bold.contentWidth(FONT);

        // Line 1: "Name" (24) + 8 + first column + 8 + second column.
        // plain: numbers 12 and 6 -> 12, shares " 5%" (18) and " 50%" (24) -> 24, column = max(12 + 4 + 24, "12 5%" width 36) = 40;
        //           second column: number 6, share 18, combined "3 1%" with a space 30 -> 30  => 24 + 8 + 40 + 8 + 30 = 110
        // bold:     numbers 14 and 7 -> 14, shares equal 24, column = max(14 + 4 + 24, 39) = 42;
        //           second column: number 7, share 18, combined (bold space) 32 -> 32 => 24 + 8 + 42 + 8 + 32 = 114
        assertEquals(110, plainWidth);
        assertEquals(114, boldWidth);

        assertEquals("§f§l12" + SPLIT + "§7 5%", bold.shownValue(0), "the number bold, the share behind the separator unchanged");
        assertEquals("§f§l3" + SPLIT + "§7 1%", bold.shownExtra(0));
        assertEquals("§f§l3" + SPLIT + "§7 50%", bold.shownValue(1));
        assertEquals("", bold.shownExtra(1), "an empty cell stays empty");
    }

    private static HudPanel tablePanel(boolean switchOn, boolean marked) {
        HudPanel panel = new HudPanel(switchOn);
        panel.table("Name", "§f12" + SPLIT + "§7 5%", "§f3" + SPLIT + "§7 1%", COLOUR, COLOUR);
        if (marked) panel.boldValue();
        panel.table("X", "§f3" + SPLIT + "§7 50%", "", COLOUR, COLOUR);
        if (marked) panel.boldValue();
        return panel;
    }

    @Test
    void aTableRowThatIsNotMarkedKeepsItsCells() {
        HudPanel panel = new HudPanel(true);
        panel.table("Time:", "1:23", "", COLOUR, COLOUR);
        panel.contentWidth(FONT);
        assertEquals("1:23", panel.shownValue(0));
        assertEquals("", panel.shownExtra(0));
    }

    // ---- Segments: only the number ----

    @Test
    void aSegmentBoldensOnlyItsNumberAndTheTextStaysTheSame() {
        Segment dh = Segment.withNumber("DH: ", "4", " 14,29%", COLOUR);
        assertEquals("DH: 4 14,29%", dh.text(), "the stored text is the old one");
        assertEquals("DH: 4 14,29%", dh.shown(false));
        assertEquals("DH: §l4§r 14,29%", dh.shown(true));

        Segment total = Segment.withNumber("Total: ", "5", "", COLOUR);
        assertEquals("Total: §l5", total.shown(true), "at the end no reset is needed");

        Segment plain = new Segment("Sea", COLOUR);
        assertEquals("Sea", plain.shown(true), "a piece without a number stays as it is");
    }

    @Test
    void aSegmentRowIsMeasuredWithTheBoldNumber() {
        HudPanel off = new HudPanel(true);
        off.segments(1.0f, List.of(new Segment("DH: 4 14,29%", COLOUR)));
        HudPanel on = new HudPanel(true);
        on.segments(1.0f, List.of(Segment.withNumber("DH: ", "4", " 14,29%", COLOUR)));

        // 12 plain characters = 72; the one bold digit is one pixel wider
        assertEquals(72, off.contentWidth(FONT));
        assertEquals(73, on.contentWidth(FONT));
        assertEquals("DH: §l4§r 14,29%", on.shownPart(0, 0));
    }

    @Test
    void theOutlineOfASegmentKeepsTheResetThatEndsTheBold() {
        // stripColours takes "§r" along; without it the outline behind the number would continue in bold
        assertEquals("DH: §l4§r 14,29%", HudPanel.outlineOfBold("DH: §l4§r 14,29%"));
        assertEquals("X§l4§r", HudPanel.outlineOfBold("§cX§l4§r"));
        assertEquals("", HudPanel.outlineOfBold(null));
    }

    // ---- Line types without a value column ----

    @Test
    void aMarkOnATextLineATitleOrABarChangesNothing() {
        HudPanel plain = new HudPanel(true);
        plain.title("Profit", COLOUR);
        plain.line("Total: 5", COLOUR);
        plain.bar("Party", 3, 10, COLOUR, COLOUR);
        plain.blank();

        HudPanel marked = new HudPanel(true);
        marked.title("Profit", COLOUR).boldValue();
        marked.line("Total: 5", COLOUR).boldValue();
        marked.bar("Party", 3, 10, COLOUR, COLOUR).boldValue();
        marked.blank().boldValue();

        assertEquals(plain.contentWidth(FONT), marked.contentWidth(FONT));
        for (int row = 0; row < 4; row++) {
            assertEquals(plain.shownValue(row), marked.shownValue(row), "row " + row);
        }
        assertEquals("3/10", marked.shownValue(2), "the value of a bar is 'x/y' and stays");
    }

    @Test
    void markingWithoutAnyRowDoesNothing() {
        HudPanel panel = new HudPanel(true);
        panel.boldValue();
        assertTrue(panel.isEmpty());
    }

    @Test
    void theWidthIsMeasuredAgainAfterTheMark() {
        // Measure first, then mark: the width must not stay the same
        HudPanel panel = new HudPanel(true);
        panel.pair("Total:", "1.5m", COLOUR, COLOUR);
        int before = panel.contentWidth(FONT);
        panel.boldValue();
        assertNotEquals(before, panel.contentWidth(FONT));
    }
}
