package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.VisitorChat.Reward;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Visitor chat (2.10.2, Wunsch des Users: "Visitor-Nachrichten ausblenden, den Reward kuerzer aufgelistet, hinter dem Copper-Wert die Coins pro Copper"): die Zeilen erkennen, die kurze Zeile
 * bauen, die Preise rechnen. Der Chatweg selbst braucht das Spiel und ist hier nicht pruefbar.
 */
class VisitorChatTest {

    // ------------------------------------------------------------------ Zeilen erkennen

    @Test
    void theSpeechOfAVisitorIsRecognised() {
        var m = VisitorChat.SPEECH.matcher("[NPC] Jacobus: A recipe has no soul. It is up to the cook to bring that ingredient to the table.");
        assertTrue(m.matches());
        assertEquals("Jacobus", m.group(1));
        assertFalse(VisitorChat.SPEECH.matcher("Jacobus has arrived on your Garden!").matches());
        assertFalse(VisitorChat.SPEECH.matcher("[VIP] Someone: hello").matches());
    }

    @Test
    void theAcceptedLineIsRecognisedWithTheNameAndTheRarity() {
        var m = VisitorChat.ACCEPTED.matcher("OFFER ACCEPTED with Jacobus (UNCOMMON)");
        assertTrue(m.matches());
        assertEquals("Jacobus", m.group(1));
        assertEquals("UNCOMMON", m.group(2));
        var two = VisitorChat.ACCEPTED.matcher("OFFER ACCEPTED with Farmer Jon (VERY SPECIAL)");
        assertTrue(two.matches());
        assertEquals("Farmer Jon", two.group(1));
        assertFalse(VisitorChat.ACCEPTED.matcher("OFFER ACCEPTED w/ Jacobus! 15").matches(), "die eigene kurze Zeile ist keine");
    }

    // ------------------------------------------------------------------ Belohnungen

    @Test
    void theRewardLinesOfTheScreenshotAreRead() {
        Reward xp = VisitorChat.parseReward("+15 Garden Experience");
        assertEquals("15", xp.amount());
        assertEquals("Garden Experience", xp.name());
        Reward farming = VisitorChat.parseReward("+5.7k Farming XP");
        assertEquals("5.7k", farming.amount());
        assertEquals("Farming XP", farming.name());
        Reward copper = VisitorChat.parseReward("+27 Copper");
        assertEquals("27", copper.amount());
        assertEquals("Copper", copper.name());
        Reward bits = VisitorChat.parseReward("  +14 Bits  ");
        assertEquals("14", bits.amount());
        assertEquals("Bits", bits.name());
    }

    @Test
    void itemRewardsKeepTheirNames() {
        Reward essence = VisitorChat.parseReward("+2x Gold Essence");
        assertEquals("2", essence.amount());
        assertEquals("Gold Essence", essence.name());
        Reward flour = VisitorChat.parseReward("Fine Flour x3");
        assertNull(flour.amount());
        assertEquals("Fine Flour", flour.name());
        assertEquals("3", flour.alt());
        Reward jar = VisitorChat.parseReward("Honey Jar");
        assertNull(jar.amount());
        assertEquals("Honey Jar", jar.name());
        assertEquals("Gemstone Powder", VisitorChat.parseReward("+1,241 Gemstone Powder").name());
        assertEquals("1,241", VisitorChat.parseReward("+1,241 Gemstone Powder").amount());
        assertEquals("Crystal Hollows Pass", VisitorChat.parseReward("+Crystal Hollows Pass").name());
        assertEquals("Turbo-Carrot I Book", VisitorChat.parseReward("Turbo-Carrot I Book").name());
    }

    @Test
    void nothingIsNoReward() {
        assertNull(VisitorChat.parseReward(null));
        assertNull(VisitorChat.parseReward(""));
        assertNull(VisitorChat.parseReward("   "));
        assertNull(VisitorChat.parseReward("+"));
    }

    @Test
    void onlyTheNumberStandsForTheCommonRewards() {
        assertTrue(VisitorChat.isAmountOnly("Copper"));
        assertTrue(VisitorChat.isAmountOnly("Farming XP"));
        assertTrue(VisitorChat.isAmountOnly("farming experience"));
        assertTrue(VisitorChat.isAmountOnly("Garden Experience"));
        assertTrue(VisitorChat.isAmountOnly("Bits"));
        assertFalse(VisitorChat.isAmountOnly("Gold Essence"));
        assertFalse(VisitorChat.isAmountOnly(null));
    }

    @Test
    void aRewardIsWrittenShort() {
        assertEquals("§c27", VisitorChat.rewardText(new Reward("27", "Copper", null, "§c"), null));
        assertEquals("§b14", VisitorChat.rewardText(new Reward("14", "Bits", null, "§b"), null));
        assertEquals("§52 Gold Essence", VisitorChat.rewardText(new Reward("2", "Gold Essence", null, "§5"), null));
        assertEquals("§a3 Fine Flour", VisitorChat.rewardText(new Reward(null, "Fine Flour", "3", "§a"), null));
        assertEquals("§aHoney Jar", VisitorChat.rewardText(new Reward(null, "Honey Jar", null, "§a"), null));
        assertEquals("§cCopper", VisitorChat.rewardText(new Reward(null, "Copper", null, "§c"), null), "ohne Zahl der Name");
    }

    @Test
    void theCoinsPerCopperStandBehindTheCopper() {
        assertEquals("§c27 §8(§66,543 §7coins/copper§8)", VisitorChat.rewardText(new Reward("27", "Copper", null, "§c"), VisitorChat.perCopperSuffix(6_543)));
    }

    @Test
    void theShortLineHasTheVisitorAndTheRewards() {
        String line = VisitorChat.compactLine("§a", "Jacobus", List.of("§715", "§35.7k", "§c27", "§b14"));
        assertEquals("§6§lOFFER ACCEPTED §7w/ §aJacobus§6§l!§r §715§7, §35.7k§7, §c27§7, §b14", line);
        assertTrue(VisitorChat.compactLine(null, "Jon", List.of()).startsWith("§6§lOFFER ACCEPTED §7w/ §7Jon"), "ohne Farbe grau");
    }

    // ------------------------------------------------------------------ Zahlen und Preise

    @Test
    void theCountsOfTheRewardLinesAreRead() {
        assertEquals(27, VisitorChat.parseCount("27"));
        assertEquals(1241, VisitorChat.parseCount("1,241"));
        assertEquals(5700, VisitorChat.parseCount("5.7k"));
        assertEquals(-1, VisitorChat.parseCount(null));
        assertEquals(-1, VisitorChat.parseCount(""));
        assertEquals(-1, VisitorChat.parseCount("many"));
    }

    @Test
    void theCostIsTheSumOfEveryItemTimesItsPrice() {
        Map<String, Integer> required = new LinkedHashMap<>();
        required.put("Enchanted Sugar", 419);
        required.put("Honey Jar", 2);
        double cost = VisitorChat.costOf(required, name -> name.equals("Enchanted Sugar") ? 600.0 : 1_000.0);
        assertEquals(419 * 600.0 + 2 * 1_000.0, cost);
    }

    @Test
    void anItemWithoutAPriceMakesTheCostUnknown() {
        Map<String, Integer> required = new LinkedHashMap<>();
        required.put("Enchanted Sugar", 419);
        required.put("Mystery", 1);
        assertEquals(-1.0, VisitorChat.costOf(required, name -> name.equals("Mystery") ? -1.0 : 600.0));
        assertEquals(-1.0, VisitorChat.costOf(Map.of(), name -> 5.0));
        assertEquals(-1.0, VisitorChat.costOf(null, name -> 5.0));
    }

    @Test
    void theExtraItemsOfTheRewardAreWorthTheirPriceTimesTheirAmount() {
        List<Reward> rewards = List.of(
                new Reward("43", "Copper", null, "§c"),
                new Reward("888", "Farming XP", null, "§3"),
                new Reward(null, "Honey Jar", null, "§a"),
                new Reward("2", "Gold Essence", null, "§5"),
                new Reward(null, "Fine Flour", "3", "§a"));
        double value = VisitorChat.extraValue(rewards, name -> switch (name) {
            case "Honey Jar" -> 1_000.0;
            case "Gold Essence" -> 500.0;
            case "Fine Flour" -> 10.0;
            default -> 99_999.0;
        });
        assertEquals(1_000.0 + 2 * 500.0 + 3 * 10.0, value, "Copper und Farming XP sind keine Extra-Items, egal was ihr Preis waere");
    }

    @Test
    void anExtraItemWithoutAPriceIsLeftOut() {
        List<Reward> rewards = List.of(new Reward(null, "Honey Jar", null, "§a"), new Reward(null, "Mystery", null, "§f"));
        assertEquals(1_000.0, VisitorChat.extraValue(rewards, name -> name.equals("Honey Jar") ? 1_000.0 : -1.0));
        assertEquals(0.0, VisitorChat.extraValue(List.of(), name -> 5.0));
        assertEquals(0.0, VisitorChat.extraValue(null, name -> 5.0));
    }

    @Test
    void theExtraItemsComeOffTheCostButNeverBelowZero() {
        assertEquals(700.0, VisitorChat.netCost(1_000.0, 300.0));
        assertEquals(0.0, VisitorChat.netCost(1_000.0, 5_000.0), "mehr Extras als Kosten: null, nicht minus");
        assertEquals(-1.0, VisitorChat.netCost(-1.0, 300.0), "unbekannte Kosten bleiben unbekannt");
        assertEquals(1_000.0, VisitorChat.netCost(1_000.0, 0.0));
    }

    @Test
    void theRateOfTheExampleCountsTheHoneyJar() {
        // 7 Enchanted Melon zu je 5.000 = 35.000 Kosten, 43 Copper; ein Honey Jar zu 8.000 gleicht es zum Teil aus
        double cost = 7 * 5_000.0;
        long without = VisitorChat.perCopper(cost, 43);
        long with = VisitorChat.perCopper(VisitorChat.netCost(cost, 8_000.0), 43);
        assertEquals(814L, without);
        assertEquals(628L, with);
    }

    @Test
    void extrasThatCoverTheWholeCostGiveZeroCoinsPerCopper() {
        assertEquals(0L, VisitorChat.perCopper(0.0, 32));
        assertEquals(" §8(§60 §7coins/copper§8)", VisitorChat.perCopperSuffix(0L));
    }

    @Test
    void theCoinsPerCopperAreRounded() {
        assertEquals(7_856L, VisitorChat.perCopper(251_400.0, 32), "419 x 600 / 32 = 7.856,25");
        assertEquals(100L, VisitorChat.perCopper(1_000.0, 10));
        assertEquals(-1L, VisitorChat.perCopper(-1.0, 10), "unbekannte Kosten");
        assertEquals(-1L, VisitorChat.perCopper(1_000.0, 0), "keine Copper");
        assertNull(VisitorChat.perCopperSuffix(-1L));
        assertNotNull(VisitorChat.perCopperSuffix(0L));
    }

    @Test
    void numbersGetTheirThousandsComma() {
        assertEquals("1,234,567", VisitorChat.number(1_234_567L));
        assertEquals("7", VisitorChat.number(7L));
    }

    // ------------------------------------------------------------------ Kurs im Tooltip

    @Test
    void theCopperLineOfTheAcceptOfferTooltipIsFound() {
        List<String> lines = List.of("Accept Offer", "Items Required:", " Enchanted Melon x7", "", "Rewards:", " +888 Farming XP", " +15 Garden Experience", " +43 Copper", " +10 Bits", " Honey Jar", "", "Click to give!");
        assertEquals(7, VisitorChat.copperLineIndex(lines));
        assertEquals(0, VisitorChat.copperLineIndex(List.of("+1,200 Copper")));
        assertEquals(0, VisitorChat.copperLineIndex(List.of("  +1.2k Copper  ")));
    }

    @Test
    void otherLinesAreNotTheCopperLine() {
        assertEquals(-1, VisitorChat.copperLineIndex(List.of("Copper Dye", " +1 Copper Dye", "Copper", " Honey Jar")));
        assertEquals(-1, VisitorChat.copperLineIndex(List.of()));
        assertEquals(-1, VisitorChat.copperLineIndex(null));
    }

    @Test
    void theRateStandsInBracketsBehindTheCopper() {
        assertEquals(" §8(§66,543§8)", VisitorChat.rateSuffix(6_543));
        assertEquals(" §8(§61§8)", VisitorChat.rateSuffix(1));
        assertNull(VisitorChat.rateSuffix(0), "ohne Kurs nichts");
        assertNull(VisitorChat.rateSuffix(-5));
    }

    // ------------------------------------------------------------------ Welche Belohnung bleibt

    @Test
    void everyRewardBelongsToOneKind() {
        assertEquals(VisitorChat.Kind.GARDEN_EXP, VisitorChat.kindOf("Garden Experience"));
        assertEquals(VisitorChat.Kind.FARMING_XP, VisitorChat.kindOf("Farming XP"));
        assertEquals(VisitorChat.Kind.FARMING_XP, VisitorChat.kindOf("farming experience"));
        assertEquals(VisitorChat.Kind.COPPER, VisitorChat.kindOf("Copper"));
        assertEquals(VisitorChat.Kind.BITS, VisitorChat.kindOf(" Bits "));
        assertEquals(VisitorChat.Kind.EXTRA, VisitorChat.kindOf("Honey Jar"));
        assertEquals(VisitorChat.Kind.EXTRA, VisitorChat.kindOf("Gold Essence"));
        assertEquals(VisitorChat.Kind.EXTRA, VisitorChat.kindOf(null));
    }

    @Test
    void theSettingsDecideWhichKindsStand() {
        com.shokiteufel.shokimod.data.ModConfig.GardenVisitorChatCategory c = new com.shokiteufel.shokimod.data.ModConfig.GardenVisitorChatCategory();
        for (VisitorChat.Kind kind : VisitorChat.Kind.values()) assertTrue(VisitorChat.shown(kind, c), "von Haus aus bleibt alles: " + kind);
        c.showGardenExp = false;
        c.showFarmingXp = false;
        c.showBits = false;
        assertFalse(VisitorChat.shown(VisitorChat.Kind.GARDEN_EXP, c));
        assertFalse(VisitorChat.shown(VisitorChat.Kind.FARMING_XP, c));
        assertFalse(VisitorChat.shown(VisitorChat.Kind.BITS, c));
        assertTrue(VisitorChat.shown(VisitorChat.Kind.COPPER, c));
        assertTrue(VisitorChat.shown(VisitorChat.Kind.EXTRA, c));
        c.showExtraItems = false;
        c.showCopper = false;
        assertFalse(VisitorChat.shown(VisitorChat.Kind.EXTRA, c));
        assertFalse(VisitorChat.shown(VisitorChat.Kind.COPPER, c));
    }

    // ------------------------------------------------------------------ Wann die kurze Zeile geht

    @Test
    void beforeTheRewardsLineIsThereTheLineWaitsThreeSeconds() {
        assertFalse(VisitorChat.shouldFlush(false, 1_250L, 1_000L), "eine Viertelsekunde reicht vor REWARDS nicht (Meldung des Users 4.12.)");
        assertFalse(VisitorChat.shouldFlush(false, 3_999L, 1_000L));
        assertTrue(VisitorChat.shouldFlush(false, 4_000L, 1_000L));
    }

    @Test
    void afterTheRewardsLineAQuarterSecondIsEnough() {
        assertFalse(VisitorChat.shouldFlush(true, 1_249L, 1_000L));
        assertTrue(VisitorChat.shouldFlush(true, 1_250L, 1_000L));
        assertTrue(VisitorChat.shouldFlush(true, 9_999L, 1_000L));
    }

    // ------------------------------------------------------------------ Farben

    @Test
    void theColourOfARewardIsTheColourOfItsName() {
        Component line = Component.literal("    +").withStyle(ChatFormatting.DARK_GRAY)
                .append(Component.literal("27 ").withStyle(ChatFormatting.RED))
                .append(Component.literal("Copper").withStyle(ChatFormatting.RED));
        assertEquals("§c", VisitorChat.rewardColour(line, new Reward("27", "Copper", null, "§f")));
    }

    @Test
    void aGreyNameTakesTheColourOfTheNumber() {
        Component line = Component.literal("    +").withStyle(ChatFormatting.DARK_GRAY)
                .append(Component.literal("15").withStyle(ChatFormatting.DARK_GREEN))
                .append(Component.literal(" Garden Experience").withStyle(ChatFormatting.GRAY));
        assertEquals("§2", VisitorChat.rewardColour(line, new Reward("15", "Garden Experience", null, "§f")));
    }
}
