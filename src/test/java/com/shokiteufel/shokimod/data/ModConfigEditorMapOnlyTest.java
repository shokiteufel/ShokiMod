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
 * /shoki hud, button "Show": the third choice "Show: Map active" (the user's request, 7.12.). Active only and All work as before; the new choice only shows boxes that are on
 * and are allowed to appear on the current map.
 */
class ModConfigEditorMapOnlyTest {

    private static final ModConfig.HudCategory.EditorShows ACTIVE = ModConfig.HudCategory.EditorShows.ACTIVE;
    private static final ModConfig.HudCategory.EditorShows ALL = ModConfig.HudCategory.EditorShows.ALL;
    private static final ModConfig.HudCategory.EditorShows MAP = ModConfig.HudCategory.EditorShows.MAP;

    @Test
    void theNewChoiceIsOffFromTheStart() {
        assertFalse(new ModConfig().hud.editorMapOnly);
        assertEquals(ACTIVE, new ModConfig().hud.editorMode(), "by default only the active boxes");
        ModConfig empty = ModConfig.GSON.fromJson("{}", ModConfig.class);
        assertFalse(empty.hud.editorMapOnly);
        assertEquals(ACTIVE, empty.hud.editorMode());
    }

    @Test
    void aFileFromBeforeKeepsItsChoice() {
        ModConfig all = ModConfig.GSON.fromJson("{\"hud\":{\"editorShowsAll\":true}}", ModConfig.class);
        assertEquals(ALL, all.hud.editorMode(), "whoever was on All panels stays there");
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
        assertEquals(ALL, both.hud.editorMode(), "if the Map choice is taken away, All applies again");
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
        assertEquals(ACTIVE, c.hud.editorMode(), "two full rounds end up at Active only again");
    }

    @Test
    void activeOnlyShowsOnlyThePanelsThatAreOn() {
        assertTrue(ACTIVE.shows(true, true, false));
        assertTrue(ACTIVE.shows(true, false, false), "the map does not count here");
        assertFalse(ACTIVE.shows(false, true, false));
        assertFalse(ACTIVE.shows(false, false, false));
    }

    @Test
    void allShowsEverythingExceptTheSwitchedOffMobBox() {
        assertTrue(ALL.shows(false, false, false), "even a switched-off box, on every map");
        assertTrue(ALL.shows(true, false, false));
        assertFalse(ALL.shows(false, true, true), "the mob box only when it is on");
        assertTrue(ALL.shows(true, true, true));
    }

    @Test
    void mapActiveNeedsBothOnAndAllowedOnThisMap() {
        assertTrue(MAP.shows(true, true, false));
        assertFalse(MAP.shows(true, false, false), "on, but not on this map: not shown");
        assertFalse(MAP.shows(false, true, false), "allowed on the map, but off: not shown");
        assertFalse(MAP.shows(false, false, false));
        assertTrue(MAP.shows(true, true, true), "the mob box too, when it is on and belongs here");
    }

    @Test
    void theLabelsAreDistinctAndFitTheButton() {
        Set<String> seen = new HashSet<>();
        for (ModConfig.HudCategory.EditorShows mode : ModConfig.HudCategory.EditorShows.values()) {
            assertTrue(mode.label.startsWith("Show: "), mode.label);
            assertTrue(mode.label.length() <= 17, "the button is 103 wide; longest so far: Show: Active only - " + mode.label);
            assertTrue(seen.add(mode.label), "duplicate name " + mode.label);
        }
        assertEquals("Show: Map active", MAP.label);
    }

    @Test
    void theMenuOptionHasANameAndAShortDescription() throws NoSuchFieldException {
        ConfigOption option = ModConfig.HudCategory.class.getField("editorMapOnly").getAnnotation(ConfigOption.class);
        assertNotNull(option, "the setting is in the menu");
        assertEquals("Editor map only", option.name());
        assertTrue(option.desc().length() <= 140, "descriptions stay short: " + option.desc().length());
    }
}
