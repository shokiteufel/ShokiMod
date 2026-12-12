package com.shokiteufel.shokimod.data;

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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * HUD > Bold numbers: a switch in the HUD tab, on by default, it survives saving and loading, and a file from before (without the field) gets the default -
 * a boolean needs no repair.
 */
class ModConfigBoldNumbersTest {

    @Test
    void theSwitchIsOnFromTheStart() {
        assertTrue(new ModConfig().hud.boldNumbers);
    }

    @Test
    void aFileFromBeforeKeepsTheDefault() {
        ModConfig noHud = ModConfig.GSON.fromJson("{}", ModConfig.class);
        assertTrue(noHud.hud.boldNumbers);
        ModConfig oldHud = ModConfig.GSON.fromJson("{\"hud\":{\"glowingHudText\":false,\"editorShowsAll\":true}}", ModConfig.class);
        assertTrue(oldHud.hud.boldNumbers, "the field is missing in the old file: the default applies (on)");
        assertFalse(oldHud.hud.glowingHudText, "what was in the file stays");
    }

    @Test
    void anOwnNoSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.hud.boldNumbers = false;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertFalse(again.hud.boldNumbers);
        ModConfig on = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(new ModConfig()), ModConfig.class);
        assertTrue(on.hud.boldNumbers);
    }

    @Test
    void theFieldIsWrittenToTheFile() {
        assertTrue(ModConfig.GSON.toJson(new ModConfig()).contains("\"boldNumbers\": true"), "@Expose: the field is in the file");
    }

    // ---- how the editor reads the tab ----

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
    void theOptionStandsInTheHudTabBehindGlowingTextAndIsASwitch() {
        Ergebnis e = verarbeiten();
        assertFalse(e.fehlerausgabe.toLowerCase().contains("exception"), e.fehlerausgabe);
        assertFalse(e.fehlerausgabe.toLowerCase().contains("duplicate"), e.fehlerausgabe);

        ProcessedCategory hud = null;
        for (var k : e.kategorien.entrySet()) {
            if (hud == null && k.getKey().contains("ModConfig.hud")) hud = k.getValue();
        }
        assertNotNull(hud, "the HUD tab");
        List<String> names = optionNames(hud);
        int glow = names.indexOf("Glowing text");
        int bold = names.indexOf("Bold numbers");
        assertTrue(glow >= 0, "Glowing text: " + names);
        assertTrue(bold > glow, "Bold numbers comes after Glowing text: " + names);

        ProcessedOption option = hud.getOptions().get(bold);
        assertEquals("GuiOptionEditorBoolean", option.getEditor().getClass().getSimpleName());
        assertEquals(Boolean.TRUE, option.get(), "on by default in the editor");
    }
}
