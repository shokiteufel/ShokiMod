package com.shokiteufel.shokimod.data;

import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * /shoki hud, Knopf "Show": die dritte Wahl "Show: Map active" (Wunsch des Users, 7.12.). Active only und All laufen wie vorher; die neue Wahl zeigt nur Kaesten, die an sind
 * und auf der aktuellen Map erscheinen duerfen.
 */
class ModConfigEditorMapOnlyTest {

    private static final ModConfig.HudCategory.EditorShows ACTIVE = ModConfig.HudCategory.EditorShows.ACTIVE;
    private static final ModConfig.HudCategory.EditorShows ALL = ModConfig.HudCategory.EditorShows.ALL;
    private static final ModConfig.HudCategory.EditorShows MAP = ModConfig.HudCategory.EditorShows.MAP;

    @Test
    void theNewChoiceIsOffFromTheStart() {
        assertFalse(new ModConfig().hud.editorMapOnly);
        assertEquals(ACTIVE, new ModConfig().hud.editorMode(), "von Haus aus nur die aktiven Kaesten");
        ModConfig empty = ModConfig.GSON.fromJson("{}", ModConfig.class);
        assertFalse(empty.hud.editorMapOnly);
        assertEquals(ACTIVE, empty.hud.editorMode());
    }

    @Test
    void aFileFromBeforeKeepsItsChoice() {
        ModConfig all = ModConfig.GSON.fromJson("{\"hud\":{\"editorShowsAll\":true}}", ModConfig.class);
        assertEquals(ALL, all.hud.editorMode(), "wer auf All panels stand, bleibt dabei");
        assertFalse(all.hud.editorMapOnly);
        ModConfig active = ModConfig.GSON.fromJson("{\"hud\":{\"editorShowsAll\":false}}", ModConfig.class);
        assertEquals(ACTIVE, active.hud.editorMode());
    }

    @Test
    void theMapChoiceSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.hud.setEditorMode(MAP);
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.hud.editorMapOnly);
        assertEquals(MAP, again.hud.editorMode());
    }

    @Test
    void theMapChoiceBeatsAllWhenBothAreSet() {
        ModConfig both = ModConfig.GSON.fromJson("{\"hud\":{\"editorShowsAll\":true,\"editorMapOnly\":true}}", ModConfig.class);
        assertEquals(MAP, both.hud.editorMode());
        both.hud.editorMapOnly = false;
        assertEquals(ALL, both.hud.editorMode(), "nimmt man die Map-Wahl weg, gilt wieder All");
    }

    @Test
    void settingAModeLeavesExactlyOneSwitchOn() {
        ModConfig c = new ModConfig();
        c.hud.setEditorMode(ALL);
        assertTrue(c.hud.editorShowsAll);
        assertFalse(c.hud.editorMapOnly);
        c.hud.setEditorMode(MAP);
        assertFalse(c.hud.editorShowsAll);
        assertTrue(c.hud.editorMapOnly);
        c.hud.setEditorMode(ACTIVE);
        assertFalse(c.hud.editorShowsAll);
        assertFalse(c.hud.editorMapOnly);
    }

    @Test
    void theButtonGoesActiveAllMapAndBackToActive() {
        assertEquals(ALL, ACTIVE.next());
        assertEquals(MAP, ALL.next());
        assertEquals(ACTIVE, MAP.next());
        ModConfig c = new ModConfig();
        for (int i = 0; i < 6; i++) c.hud.setEditorMode(c.hud.editorMode().next());
        assertEquals(ACTIVE, c.hud.editorMode(), "zwei volle Runden enden wieder bei Active only");
    }

    @Test
    void activeOnlyShowsOnlyThePanelsThatAreOn() {
        assertTrue(ACTIVE.shows(true, true, false));
        assertTrue(ACTIVE.shows(true, false, false), "die Map zaehlt hier nicht");
        assertFalse(ACTIVE.shows(false, true, false));
        assertFalse(ACTIVE.shows(false, false, false));
    }

    @Test
    void allShowsEverythingExceptTheSwitchedOffMobBox() {
        assertTrue(ALL.shows(false, false, false), "auch ein abgeschalteter Kasten, auf jeder Map");
        assertTrue(ALL.shows(true, false, false));
        assertFalse(ALL.shows(false, true, true), "der Mob-Kasten nur, wenn er an ist");
        assertTrue(ALL.shows(true, true, true));
    }

    @Test
    void mapActiveNeedsBothOnAndAllowedOnThisMap() {
        assertTrue(MAP.shows(true, true, false));
        assertFalse(MAP.shows(true, false, false), "an, aber nicht auf dieser Map: nicht gezeigt");
        assertFalse(MAP.shows(false, true, false), "auf der Map erlaubt, aber aus: nicht gezeigt");
        assertFalse(MAP.shows(false, false, false));
        assertTrue(MAP.shows(true, true, true), "auch der Mob-Kasten, wenn er an ist und hierher gehoert");
    }

    @Test
    void theLabelsAreDistinctAndFitTheButton() {
        Set<String> seen = new HashSet<>();
        for (ModConfig.HudCategory.EditorShows mode : ModConfig.HudCategory.EditorShows.values()) {
            assertTrue(mode.label.startsWith("Show: "), mode.label);
            assertTrue(mode.label.length() <= 17, "der Knopf ist 103 breit; laengste bisher: Show: Active only - " + mode.label);
            assertTrue(seen.add(mode.label), "doppelter Name " + mode.label);
        }
        assertEquals("Show: Map active", MAP.label);
    }

    @Test
    void theMenuOptionHasANameAndAShortDescription() throws NoSuchFieldException {
        ConfigOption option = ModConfig.HudCategory.class.getField("editorMapOnly").getAnnotation(ConfigOption.class);
        assertNotNull(option, "die Einstellung steht im Menue");
        assertEquals("Editor map only", option.name());
        assertTrue(option.desc().length() <= 140, "Beschreibungen bleiben kurz: " + option.desc().length());
    }
}
