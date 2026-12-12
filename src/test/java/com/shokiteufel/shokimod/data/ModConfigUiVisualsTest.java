package com.shokiteufel.shokimod.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import io.github.notenoughupdates.moulconfig.annotations.Category;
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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The UI & Visuals tab (after Skyblocker): repair of a file from before, what is in the file, how the editor reads it - directly after Misc, before ikohS, with its one
 * subcategory (Input Calculator, whose switch ModConfigInputCalculatorTest checks).
 *
 * <p>Up to 2.5.13 this also had "Skyblock Inventory Screen" with "Show Equipment in Inventory" (2.5.7). That was removed at the user's request (another mod does it better);
 * the checks for it were dropped along with it, and {@link #showEquipmentInInventoryIsGoneForGood} records that nothing of it was left behind.
 */
class ModConfigUiVisualsTest {

    // ---- setting ----

    @Test
    void theCategoryHoldsTheCalculatorAndIsOffFromTheStart() {
        ModConfig c = new ModConfig();
        assertNotNull(c.uiVisuals);
        assertNotNull(c.uiVisuals.inputCalculator);
        assertFalse(c.uiVisuals.inputCalculator.enabled, "everything new is off");
    }

    @Test
    void showEquipmentInInventoryIsGoneForGood() {
        assertThrows(NoSuchFieldException.class, () -> ModConfig.UiVisualsCategory.class.getField("inventoryScreen"), "the subcategory is removed");
        assertThrows(NoSuchMethodException.class, () -> FeatureGate.class.getMethod("equipmentInInventory"), "the gate is removed");
        assertThrows(ClassNotFoundException.class, () -> Class.forName("com.shokiteufel.shokimod.equipment.EquipmentInventory"), "the classes are removed");
        assertThrows(ClassNotFoundException.class, () -> Class.forName("com.shokiteufel.shokimod.paket.mixin.InventoryEquipmentMixin"), "the injection is removed");
    }

    @Test
    void theFileHoldsOnlyTheCalculatorAndNoInfoText() {
        JsonObject root = JsonParser.parseString(ModConfig.GSON.toJson(new ModConfig())).getAsJsonObject();
        JsonObject ui = root.getAsJsonObject("uiVisuals");
        assertNotNull(ui, "uiVisuals is in the file");
        assertEquals(List.of("inputCalculator"), new ArrayList<>(ui.keySet()), "only the subcategory, no info text");
        JsonObject calculator = ui.getAsJsonObject("inputCalculator");
        assertEquals(List.of("enabled"), new ArrayList<>(calculator.keySet()), "only the switch");
        assertFalse(calculator.get("enabled").getAsBoolean());
    }

    @Test
    void aFileFromBeforeKeepsTheDefaults() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"misc\":{\"shortenWarp\":true}}", ModConfig.class);
        ModConfig.repairUiVisuals(loaded);
        assertTrue(loaded.misc.shortenWarp, "what was in the file stays");
        assertNotNull(loaded.uiVisuals);
        assertNotNull(loaded.uiVisuals.inputCalculator);
        assertFalse(loaded.uiVisuals.inputCalculator.enabled);
    }

    @Test
    void aFileOfTheEquipmentTimeStillLoadsAndItsLeftoverIsIgnored() {
        // A file from 2.5.7 to 2.5.13 still knows "inventoryScreen": Gson skips the entry, the rest of the file stays, and the calculator's switch is not touched
        ModConfig loaded = assertDoesNotThrow(() -> ModConfig.GSON.fromJson(
                "{\"misc\":{\"shortenWarp\":true},\"uiVisuals\":{\"inventoryScreen\":{\"showEquipment\":true},\"inputCalculator\":{\"enabled\":true}}}", ModConfig.class));
        ModConfig.repairUiVisuals(loaded);
        assertTrue(loaded.misc.shortenWarp, "the rest of the file stays");
        assertTrue(loaded.uiVisuals.inputCalculator.enabled, "an own Yes for the calculator stays");
        // On the next save the old entry is gone
        JsonObject again = JsonParser.parseString(ModConfig.GSON.toJson(loaded)).getAsJsonObject().getAsJsonObject("uiVisuals");
        assertFalse(again.has("inventoryScreen"), "the removed entry is no longer written");
    }

    @Test
    void aNullCategoryInTheFileIsRepaired() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"uiVisuals\":null}", ModConfig.class);
        assertNull(loaded.uiVisuals, "Gson takes over the null: the editor would get it, therefore repairUiVisuals removes it");
        ModConfig.repairUiVisuals(loaded);
        assertNotNull(loaded.uiVisuals);
        assertNotNull(loaded.uiVisuals.inputCalculator);
        assertFalse(loaded.uiVisuals.inputCalculator.enabled);

        ModConfig second = ModConfig.GSON.fromJson("{\"uiVisuals\":{\"inputCalculator\":null}}", ModConfig.class);
        assertNull(second.uiVisuals.inputCalculator);
        ModConfig.repairUiVisuals(second);
        assertNotNull(second.uiVisuals.inputCalculator);
        assertFalse(second.uiVisuals.inputCalculator.enabled);
    }

    @Test
    void repairingKeepsAChoiceAndToleratesNull() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"uiVisuals\":{\"inputCalculator\":{\"enabled\":true}}}", ModConfig.class);
        ModConfig.repairUiVisuals(loaded);
        assertTrue(loaded.uiVisuals.inputCalculator.enabled, "an own Yes stays");
        assertDoesNotThrow(() -> ModConfig.repairUiVisuals(null));
    }

    // ---- names and description (as they appear in the editor) ----

    @Test
    void theNameAndTheDescriptionOfTheTabAreTheOnesAskedFor() throws NoSuchFieldException {
        Category top = ModConfig.class.getField("uiVisuals").getAnnotation(Category.class);
        assertNotNull(top);
        assertEquals("UI & Visuals", top.name());
        assertTrue(top.desc().contains("Idea from Skyblocker."), top.desc());
        assertFalse(top.desc().toLowerCase().contains("equipment"), "the tab does not advertise a removed feature: " + top.desc());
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

    private static int stelle(Ergebnis e, String teilDesFeldnamens) {
        int i = 0;
        for (String key : e.kategorien.keySet()) {
            if (key.contains(teilDesFeldnamens)) return i;
            i++;
        }
        return -1;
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

    @Test
    void theEditorReadsTheCategoryWithoutWarnings() {
        Ergebnis e = verarbeiten();
        assertFalse(e.fehlerausgabe.toLowerCase().contains("exception"), e.fehlerausgabe);
        assertFalse(e.fehlerausgabe.toLowerCase().contains("duplicate"), e.fehlerausgabe);
        assertFalse(e.fehlerausgabe.contains("double recursive"), e.fehlerausgabe);
        assertFalse(e.fehlerausgabe.contains("sub categories inside of an accordion"), e.fehlerausgabe);
        assertFalse(e.fehlerausgabe.contains("Cannot mix"), e.fehlerausgabe);
    }

    @Test
    void uiAndVisualsIsATabRightAfterMiscAndBeforeIkohS() {
        Ergebnis e = verarbeiten();
        int misc = stelle(e, "ModConfig.misc");
        int ui = stelle(e, "ModConfig.uiVisuals");
        int ikohS = stelle(e, "ModConfig.ikohS");
        assertTrue(misc >= 0, "Misc");
        assertTrue(ui >= 0, "UI & Visuals");
        assertTrue(ikohS >= 0, "ikohS");
        assertTrue(misc < ui && ui < ikohS, "order of the tabs (Misc " + misc + ", UI & Visuals " + ui + ", ikohS " + ikohS + "): " + e.kategorien.keySet());

        ProcessedCategory miscCategory = nach(e, "ModConfig.misc");
        ProcessedCategory uiCategory = nach(e, "ModConfig.uiVisuals");
        assertNotNull(miscCategory);
        assertNotNull(uiCategory);
        assertFalse(miscCategory.getIdentifier().equals(uiCategory.getParentCategoryId()), "a tab of its own, not under Misc");

        // Directly after Misc and before ikohS: between the three there are only sub-tabs of Misc or of UI & Visuals, no other tab
        int i = 0;
        for (ProcessedCategory category : e.kategorien.values()) {
            if (i > misc && i < ui) {
                assertEquals(miscCategory.getIdentifier(), category.getParentCategoryId(), "between Misc and UI & Visuals there is only a sub-tab of Misc: " + e.kategorien.keySet());
            }
            if (i > ui && i < ikohS) {
                assertEquals(uiCategory.getIdentifier(), category.getParentCategoryId(), "between UI & Visuals and ikohS there is only a sub-tab of UI & Visuals: " + e.kategorien.keySet());
            }
            i++;
        }
    }

    /**
     * Since 2.5.14 UI & Visuals has exactly one subcategory, the Input Calculator (2.5.8 to 2.5.13: two, plus Skyblock Inventory Screen). The number is that of today's
     * requirement: the removed subcategory must not appear anywhere in the editor, the remaining one keeps the info text and one switch, off by default.
     */
    @Test
    void uiAndVisualsHasOneSubCategoryWithExactlyOneSwitch() {
        Ergebnis e = verarbeiten();
        ProcessedCategory ui = nach(e, "ModConfig.uiVisuals");
        assertNotNull(ui, "the UI & Visuals tab");
        assertNull(nach(e, "UiVisualsCategory.inventoryScreen"), "the Skyblock Inventory Screen subcategory is removed");

        int children = 0;
        for (ProcessedCategory category : e.kategorien.values()) {
            if (ui.getIdentifier().equals(category.getParentCategoryId())) children++;
        }
        assertEquals(1, children, "one subcategory");

        ProcessedCategory calculator = nach(e, "UiVisualsCategory.inputCalculator");
        assertNotNull(calculator, "the Input Calculator subcategory");
        assertEquals(ui.getIdentifier(), calculator.getParentCategoryId(), "is under UI & Visuals");
        List<String> calculatorNames = optionNames(calculator);
        assertEquals(List.of("Input Calculator", "Calculate in Number Signs"), calculatorNames, "info text and one switch");
        ProcessedOption calculatorOption = calculator.getOptions().get(calculatorNames.indexOf("Calculate in Number Signs"));
        assertEquals("GuiOptionEditorBoolean", calculatorOption.getEditor().getClass().getSimpleName());
        assertEquals(Boolean.FALSE, calculatorOption.get(), "off by default");

        assertEquals(List.of("UI & Visuals"), optionNames(ui), "only the info text in the tab itself");
        for (ProcessedCategory category : e.kategorien.values()) {
            for (String name : optionNames(category)) {
                assertFalse(name.contains("Show Equipment in Inventory"), "no switch of the removed feature: " + name);
            }
        }
    }
}
