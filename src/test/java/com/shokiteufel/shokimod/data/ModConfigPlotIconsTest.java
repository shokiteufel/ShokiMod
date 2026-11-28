package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Die gemerkten Symbole der Plots (Garden > Garden Plots Widget): Vorgabe, Speichern und Laden, Reparatur einer alten oder von Hand bearbeiteten Datei */
class ModConfigPlotIconsTest {

    @Test
    void theListStartsEmptyWithTwentyFiveSlots() {
        String[] icons = new ModConfig().garden.plots.icons;
        assertNotNull(icons);
        assertEquals(25, icons.length, "die Scheune und 24 Plots");
        for (String icon : icons) assertNull(icon);
    }

    @Test
    void theIconsSurviveSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.garden.plots.icons[0] = "minecraft:oak_log";
        c.garden.plots.icons[15] = "minecraft:melon_slice";
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertEquals("minecraft:oak_log", again.garden.plots.icons[0]);
        assertEquals("minecraft:melon_slice", again.garden.plots.icons[15]);
        assertNull(again.garden.plots.icons[1]);
        assertEquals(25, again.garden.plots.icons.length);
    }

    @Test
    void aFileFromBeforeGetsAnEmptyList() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"garden\":{\"plots\":{\"enabled\":true}}}", ModConfig.class);
        ModConfig.repairGardenTools(loaded.garden);
        assertNotNull(loaded.garden.plots.icons);
        assertEquals(25, loaded.garden.plots.icons.length);
        assertTrue(loaded.garden.plots.enabled, "was in der Datei stand, bleibt");
    }

    @Test
    void anExplicitNullListIsRepairedAndReportedAsChanged() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"garden\":{\"plots\":{\"icons\":null}}}", ModConfig.class);
        assertTrue(ModConfig.repairGardenTools(loaded.garden), "die Reparatur meldet die Aenderung, damit gespeichert wird");
        assertEquals(25, loaded.garden.plots.icons.length);
    }

    @Test
    void aListOfTheWrongLengthKeepsWhatFits() {
        ModConfig shortList = ModConfig.GSON.fromJson("{\"garden\":{\"plots\":{\"icons\":[\"minecraft:dirt\",null,\"minecraft:coal_block\"]}}}", ModConfig.class);
        assertTrue(ModConfig.repairGardenTools(shortList.garden));
        assertEquals(25, shortList.garden.plots.icons.length);
        assertEquals("minecraft:dirt", shortList.garden.plots.icons[0]);
        assertEquals("minecraft:coal_block", shortList.garden.plots.icons[2]);

        StringBuilder many = new StringBuilder("{\"garden\":{\"plots\":{\"icons\":[");
        for (int i = 0; i < 40; i++) many.append(i == 0 ? "" : ",").append("\"minecraft:dirt\"");
        many.append("]}}}");
        ModConfig longList = ModConfig.GSON.fromJson(many.toString(), ModConfig.class);
        assertTrue(ModConfig.repairGardenTools(longList.garden));
        assertEquals(25, longList.garden.plots.icons.length, "was darueber hinausgeht, faellt weg");
    }

    @Test
    void aCorrectListIsLeftAloneAndNothingIsReportedAsChanged() {
        ModConfig c = new ModConfig();
        String[] before = c.garden.plots.icons.clone();
        assertFalse(ModConfig.repairGardenTools(c.garden));
        assertArrayEquals(before, c.garden.plots.icons);
    }
}
