package com.shokiteufel.shokimod.data;

import com.shokiteufel.shokimod.render.hud.SafariHud;

import io.github.notenoughupdates.moulconfig.processor.ConfigProcessorDriver;
import io.github.notenoughupdates.moulconfig.processor.MoulConfigProcessor;
import io.github.notenoughupdates.moulconfig.processor.ProcessedCategory;
import io.github.notenoughupdates.moulconfig.processor.ProcessedOption;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Garden > Visitor Shopping List, Visitor Reward Warning and Garden Plots Widget: off by default, SkyHanni's numbers, switches and gates, saving and loading, a file from
 * before, damaged values, the three boxes of the HUD editor - and how the editor reads the tabs and the accordion.
 */
class ModConfigGardenToolsTest {

    private static void with(Consumer<ModConfig> change, Runnable then) {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            change.accept(ModConfig.INSTANCE);
            then.run();
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    // ---- defaults ----

    @Test
    void everythingStartsOff() {
        ModConfig c = new ModConfig();
        assertFalse(c.garden.shoppingList.enabled);
        assertFalse(c.garden.rewardWarning.notifyInChat, "on in SkyHanni, off here");
        assertFalse(c.garden.rewardWarning.showOverName, "on in SkyHanni, off here");
        assertFalse(c.garden.rewardWarning.preventRefusing, "on in SkyHanni, off here");
        assertFalse(c.garden.rewardWarning.preventRefusingNew, "on in SkyHanni, off here");
        assertFalse(c.garden.rewardWarning.preventRefusingCopper);
        assertFalse(c.garden.rewardWarning.preventAcceptingCopper);
        assertFalse(c.garden.rewardWarning.preventRefusingLowLoss);
        assertFalse(c.garden.rewardWarning.preventAcceptingHighLoss);
        assertFalse(c.garden.plots.enabled, "on in Skyblocker, off here");
        with(x -> {
        }, () -> {
            assertFalse(FeatureGate.visitorShoppingList());
            assertFalse(FeatureGate.visitorRewardWarning());
            assertFalse(FeatureGate.visitorBlocking());
            assertFalse(FeatureGate.visitorBook());
            assertFalse(FeatureGate.gardenPlots());
        });
    }

    @Test
    void theSubOptionsKeepTheirSensibleDefaults() {
        ModConfig c = new ModConfig();
        assertTrue(c.garden.shoppingList.showPrice);
        assertTrue(c.garden.shoppingList.inBazaarAlley);
        assertFalse(c.garden.shoppingList.inFarmingAreas);
        assertFalse(c.garden.shoppingList.onlyWhenClose);
        assertTrue(c.garden.rewardWarning.optionOutline);
        assertFalse(c.garden.plots.closeScreenOnPlotClick);
    }

    @Test
    void theNumbersAreSkyHannis() {
        ModConfig.GardenRewardWarningCategory w = new ModConfig().garden.rewardWarning;
        assertEquals(6000, w.coinsPerCopperPrice);
        assertEquals(150_000, w.coinsLossThreshold);
        assertEquals(180, w.transparency);
        assertEquals(341, w.bypassKey, "Left Ctrl");
    }

    // ---- gates ----

    @Test
    void theShoppingListOpensTheBookAndTheLocation() {
        with(c -> c.garden.shoppingList.enabled = true, () -> {
            assertTrue(FeatureGate.visitorShoppingList());
            assertTrue(FeatureGate.visitorBook());
            assertTrue(FeatureGate.location(), "the list only applies in SkyBlock: the mod has to read the location");
            assertFalse(FeatureGate.visitorRewardWarning());
            assertFalse(FeatureGate.visitorBlocking());
            assertFalse(FeatureGate.gardenPlots());
        });
    }

    @Test
    void notifyAndShowOverNameOpenTheBookButBlockNothing() {
        with(c -> c.garden.rewardWarning.notifyInChat = true, () -> {
            assertTrue(FeatureGate.visitorRewardWarning());
            assertTrue(FeatureGate.visitorBook());
            assertTrue(FeatureGate.location());
            assertFalse(FeatureGate.visitorBlocking());
            assertFalse(FeatureGate.visitorShoppingList());
        });
        with(c -> c.garden.rewardWarning.showOverName = true, () -> {
            assertTrue(FeatureGate.visitorRewardWarning());
            assertTrue(FeatureGate.visitorBook());
            assertFalse(FeatureGate.visitorBlocking());
        });
    }

    @Test
    void eachBlockSwitchOpensTheBlockingGate() {
        List<Consumer<ModConfig>> blockers = List.of(c -> c.garden.rewardWarning.preventRefusing = true, c -> c.garden.rewardWarning.preventRefusingNew = true,
                c -> c.garden.rewardWarning.preventRefusingCopper = true, c -> c.garden.rewardWarning.preventAcceptingCopper = true,
                c -> c.garden.rewardWarning.preventRefusingLowLoss = true, c -> c.garden.rewardWarning.preventAcceptingHighLoss = true);
        for (int i = 0; i < blockers.size(); i++) {
            int index = i;
            with(blockers.get(i), () -> {
                assertTrue(FeatureGate.visitorBlocking(), "Block " + index);
                assertTrue(FeatureGate.visitorRewardWarning(), "Block " + index);
                assertTrue(FeatureGate.visitorBook(), "Block " + index);
                assertTrue(FeatureGate.location(), "Block " + index);
            });
        }
    }

    @Test
    void theNumbersAndTheKeyAloneSwitchNothingOn() {
        with(c -> {
            c.garden.rewardWarning.coinsPerCopperPrice = 1;
            c.garden.rewardWarning.coinsLossThreshold = 1;
            c.garden.rewardWarning.transparency = 0;
            c.garden.rewardWarning.bypassKey = 100;
            c.garden.rewardWarning.optionOutline = false;
            c.garden.rewardWarning.rewardDelicate = true;
            c.garden.shoppingList.showPrice = false;
            c.garden.shoppingList.onlyWhenClose = true;
            c.garden.plots.closeScreenOnPlotClick = true;
        }, () -> {
            assertFalse(FeatureGate.visitorBook());
            assertFalse(FeatureGate.visitorBlocking());
            assertFalse(FeatureGate.gardenPlots());
        });
    }

    @Test
    void thePlotsWidgetOpensItsGateAndTheLocation() {
        with(c -> c.garden.plots.enabled = true, () -> {
            assertTrue(FeatureGate.gardenPlots());
            assertTrue(FeatureGate.location(), "the infested ones are in the tab list: the mod has to read it");
            assertFalse(FeatureGate.visitorBook());
        });
    }

    // ---- saving and loading ----

    @Test
    void theChoicesSurviveSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.garden.shoppingList.enabled = true;
        c.garden.shoppingList.onlyWhenClose = true;
        c.garden.shoppingList.inBazaarAlley = false;
        c.garden.shoppingList.inFarmingAreas = true;
        c.garden.shoppingList.showPrice = false;
        c.garden.shoppingList.hudX = 0.4f;
        c.garden.shoppingList.hudScale = 2.0f;
        c.garden.rewardWarning.notifyInChat = true;
        c.garden.rewardWarning.showOverName = true;
        c.garden.rewardWarning.preventRefusing = true;
        c.garden.rewardWarning.preventRefusingNew = true;
        c.garden.rewardWarning.bypassKey = 345;
        c.garden.rewardWarning.rewardDelicate = true;
        c.garden.rewardWarning.rewardDedication = false;
        c.garden.rewardWarning.coinsPerCopperPrice = 7500;
        c.garden.rewardWarning.coinsLossThreshold = 200_000;
        c.garden.rewardWarning.preventRefusingCopper = true;
        c.garden.rewardWarning.preventAcceptingCopper = true;
        c.garden.rewardWarning.preventRefusingLowLoss = true;
        c.garden.rewardWarning.preventAcceptingHighLoss = true;
        c.garden.rewardWarning.transparency = 90;
        c.garden.rewardWarning.optionOutline = false;
        c.garden.plots.enabled = true;
        c.garden.plots.closeScreenOnPlotClick = true;
        c.garden.plots.hudY = 0.6f;

        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        ModConfig.repairGardenTools(again.garden);
        assertTrue(again.garden.shoppingList.enabled);
        assertTrue(again.garden.shoppingList.onlyWhenClose);
        assertFalse(again.garden.shoppingList.inBazaarAlley, "an own No stays");
        assertTrue(again.garden.shoppingList.inFarmingAreas);
        assertFalse(again.garden.shoppingList.showPrice);
        assertEquals(0.4f, again.garden.shoppingList.hudX);
        assertEquals(2.0f, again.garden.shoppingList.hudScale);
        assertTrue(again.garden.rewardWarning.notifyInChat);
        assertTrue(again.garden.rewardWarning.showOverName);
        assertTrue(again.garden.rewardWarning.preventRefusing);
        assertTrue(again.garden.rewardWarning.preventRefusingNew);
        assertEquals(345, again.garden.rewardWarning.bypassKey);
        assertTrue(again.garden.rewardWarning.rewardDelicate);
        assertFalse(again.garden.rewardWarning.rewardDedication, "a deselected reward stays deselected");
        assertEquals(7500, again.garden.rewardWarning.coinsPerCopperPrice);
        assertEquals(200_000, again.garden.rewardWarning.coinsLossThreshold);
        assertTrue(again.garden.rewardWarning.preventRefusingCopper);
        assertTrue(again.garden.rewardWarning.preventAcceptingCopper);
        assertTrue(again.garden.rewardWarning.preventRefusingLowLoss);
        assertTrue(again.garden.rewardWarning.preventAcceptingHighLoss);
        assertEquals(90, again.garden.rewardWarning.transparency);
        assertFalse(again.garden.rewardWarning.optionOutline);
        assertTrue(again.garden.plots.enabled);
        assertTrue(again.garden.plots.closeScreenOnPlotClick);
        assertEquals(0.6f, again.garden.plots.hudY);
    }

    @Test
    void aFileFromBeforeKeepsTheDefaults() {
        // A file from before 2.5.4 does not know the three parts; Gson creates them with the defaults, or they are there as null
        ModConfig loaded = ModConfig.GSON.fromJson("{\"garden\":{\"traps\":{\"warnAt\":2}}}", ModConfig.class);
        assertFalse(ModConfig.repairGardenTools(loaded.garden), "nothing was damaged");
        assertEquals(2, loaded.garden.traps.warnAt, "what was in the file stays");
        assertFalse(loaded.garden.shoppingList.enabled);
        assertEquals(150_000, loaded.garden.rewardWarning.coinsLossThreshold);
        assertFalse(loaded.garden.plots.enabled);

        ModConfig nulls = ModConfig.GSON.fromJson("{\"garden\":{\"shoppingList\":null,\"rewardWarning\":null,\"plots\":null}}", ModConfig.class);
        assertEquals(null, nulls.garden.shoppingList);
        ModConfig.repairGardenTools(nulls.garden);
        assertNotNull(nulls.garden.shoppingList);
        assertNotNull(nulls.garden.rewardWarning);
        assertNotNull(nulls.garden.plots);
        assertEquals(6000, nulls.garden.rewardWarning.coinsPerCopperPrice);
        assertEquals(0.80f, nulls.garden.plots.hudX);
    }

    @Test
    void damagedNumbersAreStraightenedOnce() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"garden\":{\"rewardWarning\":{\"coinsPerCopperPrice\":-5,\"coinsLossThreshold\":0,\"transparency\":999},"
                + "\"shoppingList\":{\"hudX\":7,\"hudY\":-2,\"hudScale\":0,\"hudAlpha\":3},\"plots\":{\"hudScale\":50}}}", ModConfig.class);
        assertTrue(ModConfig.repairGardenTools(loaded.garden), "something was corrected: save");
        assertEquals(1, loaded.garden.rewardWarning.coinsPerCopperPrice);
        assertEquals(1, loaded.garden.rewardWarning.coinsLossThreshold);
        assertEquals(255, loaded.garden.rewardWarning.transparency);
        assertEquals(1.0f, loaded.garden.shoppingList.hudX);
        assertEquals(0.0f, loaded.garden.shoppingList.hudY);
        assertEquals(0.5f, loaded.garden.shoppingList.hudScale);
        assertEquals(1.0f, loaded.garden.shoppingList.hudAlpha);
        assertEquals(3.0f, loaded.garden.plots.hudScale);
        assertFalse(ModConfig.repairGardenTools(loaded.garden), "a second time there is nothing more");

        ModConfig big = ModConfig.GSON.fromJson("{\"garden\":{\"rewardWarning\":{\"coinsPerCopperPrice\":99999999,\"coinsLossThreshold\":99999999,\"transparency\":-1}}}", ModConfig.class);
        ModConfig.repairGardenTools(big.garden);
        assertEquals(50_000, big.garden.rewardWarning.coinsPerCopperPrice);
        assertEquals(500_000, big.garden.rewardWarning.coinsLossThreshold);
        assertEquals(0, big.garden.rewardWarning.transparency);
    }

    @Test
    void anUnreadableHudValueBecomesTheDefault() {
        assertEquals(0.5f, ModConfig.clampHud(Float.NaN, 0f, 1f, 0.5f));
        assertEquals(0.5f, ModConfig.clampHud(Float.POSITIVE_INFINITY, 0f, 1f, 0.5f));
        assertEquals(0.25f, ModConfig.clampHud(0.25f, 0f, 1f, 0.5f));
    }

    // ---- the boxes of the HUD editor ----

    @Test
    void theTwoNewBoxesAreBoxesOfTheHudEditor() {
        with(c -> {
        }, () -> {
            SafariHud.Panel list = SafariHud.Panel.VISITOR_LIST;
            assertEquals("Visitor Shopping List", list.settingsSearch());
            assertEquals(0.12f, list.x());
            assertEquals(0.20f, list.y());
            assertEquals(1.0f, list.scale());
            assertEquals(0.0f, list.alpha(), "no background without an own choice");
            assertFalse(list.visible(), "without the switch it is never shown");

            list.setPosition(0.5f, 0.25f);
            list.setScale(2.0f);
            list.setAlpha(0.5f);
            assertEquals(0.5f, ModConfig.INSTANCE.garden.shoppingList.hudX);
            assertEquals(0.25f, ModConfig.INSTANCE.garden.shoppingList.hudY);
            assertEquals(2.0f, ModConfig.INSTANCE.garden.shoppingList.hudScale);
            assertEquals(0.5f, ModConfig.INSTANCE.garden.shoppingList.hudAlpha);
            list.setScale(9.0f);
            assertEquals(3.0f, list.scale(), "the editor's limit");
            list.setAlpha(7.0f);
            assertEquals(1.0f, list.alpha());

            SafariHud.Panel plots = SafariHud.Panel.GARDEN_PLOTS;
            assertEquals("Garden Plots Widget", plots.settingsSearch());
            assertEquals(0.80f, plots.x());
            assertEquals(0.35f, plots.y());
            assertFalse(plots.visible(), "without the switch it is never shown");
            plots.setPosition(0.1f, 0.9f);
            plots.setScale(0.1f);
            plots.setAlpha(-1f);
            assertEquals(0.1f, ModConfig.INSTANCE.garden.plots.hudX);
            assertEquals(0.9f, ModConfig.INSTANCE.garden.plots.hudY);
            assertEquals(0.5f, plots.scale(), "the editor's limit");
            assertEquals(0.0f, plots.alpha());
        });
    }

    @Test
    void thePlotsBoxStandsInTheGardenAndInTheEditorOnly() {
        String saved = GameState.Server.map;
        try {
            with(c -> c.garden.plots.enabled = true, () -> {
                GameState.Server.map = "Garden";
                assertTrue(SafariHud.Panel.GARDEN_PLOTS.visible());
                GameState.Server.map = "Hub";
                assertFalse(SafariHud.Panel.GARDEN_PLOTS.visible(), "not outside the Garden");
                GameState.Server.map = "Unknown";
                assertFalse(SafariHud.Panel.GARDEN_PLOTS.visible());
            });
        } finally {
            GameState.Server.map = saved;
        }
    }

    // ---- how the editor reads the tabs ----

    private static final class Ergebnis {
        LinkedHashMap<String, ? extends ProcessedCategory> kategorien;
        String fehlerausgabe;
    }

    private static Ergebnis verarbeiten() {
        ModConfig config = new ModConfig();
        PrintStream alt = System.err;
        ByteArrayOutputStream puffer = new ByteArrayOutputStream();
        Ergebnis e = new Ergebnis();
        try {
            System.setErr(new PrintStream(puffer, true));
            MoulConfigProcessor<ModConfig> prozessor = MoulConfigProcessor.withDefaults(config);
            new ConfigProcessorDriver(prozessor).processConfig(config);
            e.kategorien = prozessor.getAllCategories();
        } finally {
            System.setErr(alt);
        }
        e.fehlerausgabe = puffer.toString();
        return e;
    }

    private static ProcessedCategory nach(Ergebnis e, String teilDesFeldnamens) {
        for (var k : e.kategorien.entrySet()) {
            if (k.getKey().contains(teilDesFeldnamens)) return k.getValue();
        }
        return null;
    }

    private static List<String> optionNames(ProcessedCategory category) {
        List<String> names = new ArrayList<>();
        // The name is a StructuredText; its toString() is "MoulConfigText(text=Name)"
        for (ProcessedOption o : category.getOptions()) {
            String shown = String.valueOf(o.getName());
            names.add(shown.startsWith("MoulConfigText(text=") && shown.endsWith(")") ? shown.substring("MoulConfigText(text=".length(), shown.length() - 1) : shown);
        }
        return names;
    }

    private static ProcessedOption option(ProcessedCategory category, String name) {
        int at = optionNames(category).indexOf(name);
        assertTrue(at >= 0, name + " is missing: " + optionNames(category));
        return category.getOptions().get(at);
    }

    private static void assertInOrder(List<String> names, String... expected) {
        int last = -1;
        for (String name : expected) {
            int at = names.indexOf(name);
            assertTrue(at > last, name + " comes after the previous one (position " + at + ", previous " + last + "): " + names);
            last = at;
        }
    }

    private static int optionsInFoldOut(ProcessedCategory category, int accordionId) {
        int n = 0;
        for (ProcessedOption o : category.getOptions()) {
            if (o.getAccordionId() == accordionId) n++;
        }
        return n;
    }

    @Test
    void theEditorReadsTheWholeConfigWithoutWarnings() {
        Ergebnis e = verarbeiten();
        assertFalse(e.fehlerausgabe.contains("double recursive"), e.fehlerausgabe);
        assertFalse(e.fehlerausgabe.contains("sub categories inside of an accordion"), e.fehlerausgabe);
        assertFalse(e.fehlerausgabe.contains("Cannot mix"), e.fehlerausgabe);
        assertFalse(e.fehlerausgabe.toLowerCase().contains("exception"), e.fehlerausgabe);
        assertFalse(e.fehlerausgabe.toLowerCase().contains("duplicate"), e.fehlerausgabe);
    }

    @Test
    void theGardenHasTheThreeNewSubTabsNextToTheOldOnes() {
        Ergebnis e = verarbeiten();
        ProcessedCategory garden = nach(e, "ModConfig.garden");
        assertNotNull(garden, "the Garden tab");
        for (String name : new String[] {"GardenCategory.traps", "GardenCategory.visitors", "GardenCategory.pests", "GardenCategory.shoppingList", "GardenCategory.rewardWarning",
                "GardenCategory.plots"}) {
            ProcessedCategory sub = nach(e, name);
            assertNotNull(sub, name);
            assertEquals(garden.getIdentifier(), sub.getParentCategoryId(), name + " is under Garden");
        }
    }

    @Test
    void theShoppingListHasTheOptionsOfSkyHanniThatTheModCanDo() {
        Ergebnis e = verarbeiten();
        ProcessedCategory list = nach(e, "GardenCategory.shoppingList");
        assertNotNull(list);
        assertEquals(List.of("Visitor Shopping List", "Enable", "Only when Close", "Bazaar Alley", "Farming Areas", "Show Price"), optionNames(list),
                "without Show Sack Count, Show Super Craft and Item Preview: there is no source for them");
        for (String name : new String[] {"Enable", "Only when Close", "Bazaar Alley", "Farming Areas", "Show Price"}) {
            assertEquals("GuiOptionEditorBoolean", option(list, name).getEditor().getClass().getSimpleName(), name);
        }
        assertEquals(Boolean.FALSE, option(list, "Enable").get());
        assertEquals(Boolean.TRUE, option(list, "Show Price").get());
    }

    @Test
    void theRewardWarningHasSkyHannisOptionsInTheirOrderAndAFoldOutWithEveryReward() {
        Ergebnis e = verarbeiten();
        ProcessedCategory warning = nach(e, "GardenCategory.rewardWarning");
        assertNotNull(warning);
        List<String> names = optionNames(warning);
        assertInOrder(names, "Visitor Reward Warning", "Notify in Chat", "Show over Name", "Block Refusing Reward", "Bypass Key", "Items", "Coins per Brass",
                "Block Refusing Brass", "Block Accepting Brass", "Acceptable Coin Loss", "Block Refusing Low Loss", "Block Accepting High Loss",
                "Block Refusing New Visitors", "Transparency", "Outline");
        assertEquals(32, optionsInFoldOut(warning, 140), "one switch per reward");
        for (String reward : new String[] {"Overgrown Grass", "Dedication IV", "Copper Dye", "Jelly Garden Greenhouse Skin"}) {
            assertTrue(names.contains(reward), reward);
            assertEquals(140, option(warning, reward).getAccordionId(), reward + " is in the accordion");
        }
        assertTrue(option(warning, "Bypass Key").getEditor().getClass().getSimpleName().contains("Keybind"), "a key selector");
        assertEquals(341, option(warning, "Bypass Key").get());
        for (String slider : new String[] {"Coins per Brass", "Acceptable Coin Loss", "Transparency"}) {
            assertEquals("GuiOptionEditorSlider", option(warning, slider).getEditor().getClass().getSimpleName(), slider);
        }
        assertEquals(6000, option(warning, "Coins per Brass").get());
        assertEquals(150_000, option(warning, "Acceptable Coin Loss").get());
        assertEquals(180, option(warning, "Transparency").get());
        assertEquals(Boolean.FALSE, option(warning, "Notify in Chat").get());
        assertEquals(Boolean.TRUE, option(warning, "Overgrown Grass").get(), "SkyHanni's preselection");
        assertEquals(Boolean.FALSE, option(warning, "Delicate V").get());
    }

    @Test
    void theAccordionIdOfTheRewardsIsNotUsedAnywhereElse() {
        Ergebnis e = verarbeiten();
        int owners = 0;
        for (var k : e.kategorien.entrySet()) {
            if (optionsInFoldOut(k.getValue(), 140) > 0) owners++;
        }
        assertEquals(1, owners, "only the Visitor Reward Warning tab has an accordion 140");
    }

    @Test
    void thePlotsWidgetHasItsOptions() {
        Ergebnis e = verarbeiten();
        ProcessedCategory plots = nach(e, "GardenCategory.plots");
        assertNotNull(plots);
        assertEquals(List.of("Garden Plots Widget", "Enable Garden Plots Widget", "Close Inventory on Teleport"), optionNames(plots));
        assertEquals(Boolean.FALSE, option(plots, "Enable Garden Plots Widget").get());
    }
}
