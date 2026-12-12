package com.shokiteufel.shokimod.data;

import io.github.notenoughupdates.moulconfig.processor.ConfigProcessorDriver;
import io.github.notenoughupdates.moulconfig.processor.MoulConfigProcessor;
import io.github.notenoughupdates.moulconfig.processor.ProcessedCategory;
import io.github.notenoughupdates.moulconfig.processor.ProcessedOption;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.LinkedHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * How the editor sees the configuration (the same way as when opening the window): ikohS has the subcategories Dungeon and The Mist; the
 * Funny Map and the star mobs are collapsible groups in Dungeon, not categories. MoulConfig only knows two levels of categories and
 * reports a third as a warning ("double recursive sub category"), whereas groups may be nested.
 */
class ModConfigDungeonStrukturTest {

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

    @Test
    void dungeonIsASubCategoryOfIkohSAndFunnyMapAndStarMobsAreNoCategories() {
        Ergebnis e = verarbeiten();
        ProcessedCategory ikohS = nach(e, "ModConfig.ikohS");
        ProcessedCategory dungeon = nach(e, "IkohSCategory.dungeon");
        assertNotNull(ikohS, "the ikohS tab");
        assertNotNull(dungeon, "the Dungeon subcategory");
        assertEquals(ikohS.getIdentifier(), dungeon.getParentCategoryId(), "Dungeon is under ikohS");
        assertNotNull(nach(e, "IkohSCategory.mist"), "The Mist stays next to Dungeon");

        assertEquals(null, nach(e, "DungeonCategory.funnyMap"), "the Funny Map is no longer a category");
        assertEquals(null, nach(e, "DungeonCategory.starMobs"), "the star mobs are no longer a category");
        assertEquals(null, nach(e, "IkohSCategory.funnyMap"), "and the old place is not in the editor");
        assertEquals(null, nach(e, "IkohSCategory.starMobs"), "and the old place is not in the editor");
    }

    @Test
    void noWarningsAboutTheStructureAreRaised() {
        Ergebnis e = verarbeiten();
        assertFalse(e.fehlerausgabe.contains("double recursive"), e.fehlerausgabe);
        assertFalse(e.fehlerausgabe.contains("sub categories inside of an accordion"), e.fehlerausgabe);
        assertFalse(e.fehlerausgabe.contains("Cannot mix"), e.fehlerausgabe);
    }

    @Test
    void theGroupsAreFoldersInsideDungeonAndTheirOptionsSitInsideThem() {
        Ergebnis e = verarbeiten();
        ProcessedCategory dungeon = nach(e, "IkohSCategory.dungeon");
        assertNotNull(dungeon);

        int gruppen = 0;
        int optionenInGruppen = 0;
        for (ProcessedOption o : dungeon.getOptions()) {
            String editor = o.getEditor() == null ? "" : o.getEditor().getClass().getSimpleName();
            if (editor.contains("Accordion") && o.getAccordionId() < 0) gruppen++;
            if (o.getAccordionId() >= 0) optionenInGruppen++;
        }
        assertTrue(gruppen >= 3, "Funny Map, star mobs and I hate doors: counted " + gruppen);
        assertTrue(optionenInGruppen > 10, "the options are in the groups: " + optionenInGruppen);
    }

    @Test
    void theNestedFoldersOfTheFunnyMapStayInsideItsGroup() {
        Ergebnis e = verarbeiten();
        ProcessedCategory dungeon = nach(e, "IkohSCategory.dungeon");
        assertNotNull(dungeon);
        // The groups of the Funny Map (Position and size, General ...) are inside the Funny Map group: their accordionId is that of the outer group
        int verschachtelt = 0;
        for (ProcessedOption o : dungeon.getOptions()) {
            String editor = o.getEditor() == null ? "" : o.getEditor().getClass().getSimpleName();
            if (editor.contains("Accordion") && o.getAccordionId() >= 0) verschachtelt++;
        }
        assertTrue(verschachtelt >= 2, "the folders of the Funny Map are groups within the group: " + verschachtelt);
    }
}
