package com.shokiteufel.shokimod.data;

import com.shokiteufel.shokimod.render.hud.SafariHud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Wann ein Kasten erscheint (HUD-Editor: Always, Outside only, Inventory only): Vorgabe je Kasten. Die Karte der Plots steht von Haus aus nur bei offenem Inventar (Wunsch des
 * Users, 28.11.: "standardmaessig nur im Garten und nur wenn das Inventar offen ist"), alle anderen Kaesten immer.
 */
class HudWhenDefaultTest {

    private static ModConfig.HudCategory hud() {
        return new ModConfig().hud;
    }

    @Test
    void thePlotMapIsShownOnlyWithTheInventoryOpenFromTheStart() {
        assertEquals(ModConfig.HudCategory.HudWhen.INVENTORY, hud().whenFor(SafariHud.Panel.GARDEN_PLOTS.name()));
    }

    @Test
    void everyOtherBoxIsShownAlwaysFromTheStart() {
        ModConfig.HudCategory hud = hud();
        for (SafariHud.Panel panel : SafariHud.Panel.values()) {
            if (panel == SafariHud.Panel.GARDEN_PLOTS) continue;
            assertEquals(ModConfig.HudCategory.HudWhen.ALWAYS, hud.whenFor(panel.name()), panel + " soll sich nicht aendern");
        }
    }

    @Test
    void theDefaultIsNotStoredAsAChoice() {
        ModConfig.HudCategory hud = hud();
        assertTrue(hud.panelWhen.isEmpty());
        hud.setWhen("GARDEN_PLOTS", ModConfig.HudCategory.HudWhen.INVENTORY);
        assertTrue(hud.panelWhen.isEmpty(), "die Vorgabe ist keine eigene Wahl");
        hud.setWhen("PROFIT", ModConfig.HudCategory.HudWhen.ALWAYS);
        assertTrue(hud.panelWhen.isEmpty());
    }

    @Test
    void choosingAlwaysForThePlotMapIsStoredBecauseItIsNoLongerTheDefault() {
        ModConfig.HudCategory hud = hud();
        hud.setWhen("GARDEN_PLOTS", ModConfig.HudCategory.HudWhen.ALWAYS);
        assertEquals("ALWAYS", hud.panelWhen.get("GARDEN_PLOTS"));
        assertEquals(ModConfig.HudCategory.HudWhen.ALWAYS, hud.whenFor("GARDEN_PLOTS"));
        hud.setWhen("GARDEN_PLOTS", ModConfig.HudCategory.HudWhen.WORLD);
        assertEquals(ModConfig.HudCategory.HudWhen.WORLD, hud.whenFor("GARDEN_PLOTS"));
    }

    @Test
    void goingBackToTheDefaultRemovesTheEntry() {
        ModConfig.HudCategory hud = hud();
        hud.setWhen("GARDEN_PLOTS", ModConfig.HudCategory.HudWhen.ALWAYS);
        assertFalse(hud.panelWhen.isEmpty());
        hud.setWhen("GARDEN_PLOTS", ModConfig.HudCategory.HudWhen.INVENTORY);
        assertTrue(hud.panelWhen.isEmpty());
        assertEquals(ModConfig.HudCategory.HudWhen.INVENTORY, hud.whenFor("GARDEN_PLOTS"));
    }

    @Test
    void anotherBoxKeepsItsOwnChoiceAsBefore() {
        ModConfig.HudCategory hud = hud();
        hud.setWhen("PROFIT", ModConfig.HudCategory.HudWhen.INVENTORY);
        assertEquals("INVENTORY", hud.panelWhen.get("PROFIT"));
        assertEquals(ModConfig.HudCategory.HudWhen.INVENTORY, hud.whenFor("PROFIT"));
        hud.setWhen("PROFIT", ModConfig.HudCategory.HudWhen.ALWAYS);
        assertFalse(hud.panelWhen.containsKey("PROFIT"), "Always ist bei den anderen Kaesten weiter die Vorgabe");
    }

    @Test
    void aStoredChoiceSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.hud.setWhen("GARDEN_PLOTS", ModConfig.HudCategory.HudWhen.ALWAYS);
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertEquals(ModConfig.HudCategory.HudWhen.ALWAYS, again.hud.whenFor("GARDEN_PLOTS"));
    }

    @Test
    void aFileFromBeforeWithoutAChoiceGetsTheNewDefault() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"hud\":{\"panelWhen\":{}}}", ModConfig.class);
        assertEquals(ModConfig.HudCategory.HudWhen.INVENTORY, loaded.hud.whenFor("GARDEN_PLOTS"));
        assertEquals(ModConfig.HudCategory.HudWhen.ALWAYS, loaded.hud.whenFor("PROFIT"));
    }

    @Test
    void anUnreadableChoiceFallsBackToTheDefaultOfThatBox() {
        ModConfig.HudCategory hud = hud();
        hud.panelWhen.put("GARDEN_PLOTS", "NONSENSE");
        hud.panelWhen.put("PROFIT", "NONSENSE");
        assertEquals(ModConfig.HudCategory.HudWhen.INVENTORY, hud.whenFor("GARDEN_PLOTS"));
        assertEquals(ModConfig.HudCategory.HudWhen.ALWAYS, hud.whenFor("PROFIT"));
    }

    @Test
    void aMissingMapIsRepairedByTheQuestion() {
        ModConfig.HudCategory hud = hud();
        hud.panelWhen = null;
        assertEquals(ModConfig.HudCategory.HudWhen.INVENTORY, hud.whenFor("GARDEN_PLOTS"));
        hud.panelWhen = null;
        hud.setWhen("GARDEN_PLOTS", ModConfig.HudCategory.HudWhen.WORLD);
        assertEquals(ModConfig.HudCategory.HudWhen.WORLD, hud.whenFor("GARDEN_PLOTS"));
    }

    @Test
    void theDefaultIsTheSameQuestionAsTheOneTheBoxAsks() {
        assertEquals(ModConfig.HudCategory.HudWhen.INVENTORY, ModConfig.HudCategory.defaultWhen("GARDEN_PLOTS"));
        assertEquals(ModConfig.HudCategory.HudWhen.ALWAYS, ModConfig.HudCategory.defaultWhen("RECIPE_COST"));
        assertEquals(ModConfig.HudCategory.HudWhen.ALWAYS, ModConfig.HudCategory.defaultWhen("SACK_VALUE"));
        assertEquals(ModConfig.HudCategory.HudWhen.ALWAYS, ModConfig.HudCategory.defaultWhen("HUNTING_BOX_VALUE"));
        assertEquals(ModConfig.HudCategory.HudWhen.ALWAYS, ModConfig.HudCategory.defaultWhen("CRYSTAL_MAP"));
        assertEquals(ModConfig.HudCategory.HudWhen.ALWAYS, ModConfig.HudCategory.defaultWhen("CHEST_VALUE"));
        assertEquals(ModConfig.HudCategory.HudWhen.ALWAYS, ModConfig.HudCategory.defaultWhen("PEST_TIMER"));
        assertEquals(ModConfig.HudCategory.HudWhen.ALWAYS, ModConfig.HudCategory.defaultWhen(null));
    }
}
