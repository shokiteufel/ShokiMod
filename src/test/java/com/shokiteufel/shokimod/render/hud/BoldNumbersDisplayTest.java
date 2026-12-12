package com.shokiteufel.shokimod.render.hud;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * HUD > Bold numbers at the display spots that receive finished texts: the examples of the boxes (shopping list, Estimated Item Value, Best sell method) and the
 * line of the NPC Daily Limit. The texts of the examples themselves stay the old ones; they only become bold when the box is built.
 */
class BoldNumbersDisplayTest {

    @Test
    void theShoppingListSampleIsUnchangedAndHasABoldVariant() {
        assertEquals(List.of(
                "§7Visitor Shopping List: §7(§6125k§7)",
                " §7- §fEnchanted Carrot §ex160 §7(§6100k§7)",
                " §7- §fEnchanted Cocoa Bean §ex48 §7(§625k§7)",
                "",
                "§e2 §7New Visitors:",
                " §7- §fSpaceman",
                " §7- §fJacob"), VisitorShoppingHud.SAMPLE);

        List<String> bold = VisitorShoppingHud.sample(HudNumbers::bolden);
        assertEquals("§7Visitor Shopping List: §7(§6§l125k§7)", bold.get(0));
        assertEquals(" §7- §fEnchanted Carrot §ex§l160 §7(§6§l100k§7)", bold.get(1), "amount and price bold, the name not");
        assertEquals(VisitorShoppingHud.SAMPLE.size(), bold.size());
        assertEquals(VisitorShoppingHud.SAMPLE.get(5), bold.get(5), "names of the visitors stay plain");
    }

    @Test
    void theItemValueSampleKeepsItsTextAndGetsBoldAmountsOnlyAtDisplay() {
        List<String> sample = EstimatedItemValueHud.SAMPLE;
        assertEquals("§7Base item: §6Hyperion §7(§6850M§7)", sample.get(1));
        assertEquals("§aTotal: §6§l1.1B coins", sample.get(7));

        UnaryOperator<String> shown = HudNumbers::boldCoins;
        assertEquals("§7Base item: §6Hyperion §7(§6§l850M§7)", shown.apply(sample.get(1)));
        assertEquals(" §7Stone: §6Wither Blood §7(§6§l300k§7)", shown.apply(sample.get(3)));
        assertEquals("§7Enchantments: §6§l120M", shown.apply(sample.get(5)));
        assertEquals(sample.get(2), shown.apply(sample.get(2)), "a line without an amount stays");
        assertEquals(sample.get(7), shown.apply(sample.get(7)), "the total is already bold");
    }

    @Test
    void theBestSellMethodSampleGetsABoldAmount() {
        assertEquals("§fEnchanted Coal§7 sell difference: §6120k coins", BazaarSellHud.SAMPLE);
        assertEquals("§fEnchanted Coal§7 sell difference: §6§l120k coins", HudNumbers.boldCoins(BazaarSellHud.SAMPLE));
    }

    @Test
    void theNpcLimitLineIsBoldInFullAndMeasuredLikeThat() {
        String line = "§6400k§f/§6500m";
        String bold = HudNumbers.bolden(line);
        assertEquals("§6§l400k§f§l/§6§l500m", bold);

        // Calculated with the width of a line: "400k/500m" is nine characters, each one pixel wider in bold
        HudPanel plain = new HudPanel(false);
        plain.line(line, 0xFFFFFFFF);
        HudPanel boldPanel = new HudPanel(true);
        boldPanel.line(bold, 0xFFFFFFFF);
        int plainWidth = plain.contentWidth(text -> widthOf(text));
        int boldWidth = boldPanel.contentWidth(text -> widthOf(text));
        assertEquals(9 * 6, plainWidth);
        assertEquals(9 * 7, boldWidth);
        assertTrue(boldWidth > plainWidth);
    }

    /** Six pixels per visible character, seven in bold; color codes remove bold, "§l" sets it */
    private static int widthOf(String text) {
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
    }
}
