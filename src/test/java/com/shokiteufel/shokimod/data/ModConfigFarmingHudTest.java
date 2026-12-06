package com.shokiteufel.shokimod.data;

import com.shokiteufel.shokimod.render.hud.SafariHud;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Farming HUD (Garden > Farming HUD): von Haus aus aus, die Zeilen, speichern und laden, kaputte Dateien, und keine Funktion der 26.3-Umstellung */
class ModConfigFarmingHudTest {

    private static void withConfig(java.util.function.Consumer<ModConfig> change, Runnable then) {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            change.accept(c);
            ModConfig.INSTANCE = c;
            then.run();
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void itIsOffFromTheStart() {
        ModConfig.GardenFarmingHudCategory c = new ModConfig().garden.farmingHud;
        assertFalse(c.enabled);
        withConfig(x -> {
        }, () -> {
            assertFalse(FeatureGate.farmingHud(), "das Zaehlen der Schlaege und das Lesen von Winkel und Tempo");
            assertFalse(SafariHud.Panel.FARMING_HUD.visible());
        });
    }

    @Test
    void theLinesAreYawPitchAndBpsFromTheStart() {
        ModConfig.GardenFarmingHudCategory c = new ModConfig().garden.farmingHud;
        assertTrue(c.showYaw);
        assertTrue(c.showPitch);
        assertTrue(c.showBps);
        assertFalse(c.showBlocks);
        assertFalse(c.showSpeed);
        assertTrue(c.onlyWithTool, "nur mit einem Farming-Werkzeug, wie bei SkyHanni");
        assertEquals(2, c.decimals);
        assertEquals(5, c.bpsSeconds);
        assertEquals(ModConfig.HudArrangement.STACKED, c.arrangement);
    }

    /** Die Karte der Tab-Liste auf einen Wert stellen, solange die Pruefung laeuft */
    private static void inArea(String map, Runnable then) {
        String saved = GameState.Server.map;
        try {
            GameState.Server.map = map;
            then.run();
        } finally {
            GameState.Server.map = saved;
        }
    }

    @Test
    void theSwitchOfTheBoxTurnsOnTheReading() {
        withConfig(c -> {
            c.garden.farmingHud.enabled = true;
            c.garden.farmingHud.onlyWithTool = false;
        }, () -> {
            assertTrue(FeatureGate.farmingHud());
            assertTrue(FeatureGate.location(), "der Garden kommt aus der Tab-Liste: sie muss mitgelesen werden");
            inArea("Garden", () -> assertTrue(SafariHud.Panel.FARMING_HUD.visible(), "im Garden steht der Kasten"));
            inArea("Hub", () -> assertFalse(SafariHud.Panel.FARMING_HUD.visible(), "ausserhalb des Gartens nicht"));
        });
    }

    @Test
    void itSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.garden.farmingHud.enabled = true;
        c.garden.farmingHud.onlyWithTool = false;
        c.garden.farmingHud.showYaw = false;
        c.garden.farmingHud.showBlocks = true;
        c.garden.farmingHud.showSpeed = true;
        c.garden.farmingHud.decimals = 4;
        c.garden.farmingHud.bpsSeconds = 9;
        c.garden.farmingHud.arrangement = ModConfig.HudArrangement.INLINE;
        c.garden.farmingHud.hudX = 0.3f;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        ModConfig.GardenFarmingHudCategory f = again.garden.farmingHud;
        assertTrue(f.enabled);
        assertFalse(f.onlyWithTool);
        assertFalse(f.showYaw);
        assertTrue(f.showPitch);
        assertTrue(f.showBlocks);
        assertTrue(f.showSpeed);
        assertEquals(4, f.decimals);
        assertEquals(9, f.bpsSeconds);
        assertEquals(ModConfig.HudArrangement.INLINE, f.arrangement);
        assertEquals(0.3f, f.hudX);
    }

    @Test
    void theInfoTextIsNotSaved() {
        String json = ModConfig.GSON.toJson(new ModConfig());
        assertTrue(json.contains("\"farmingHud\""));
        assertTrue(json.contains("\"bpsSeconds\""));
        assertFalse(json.contains("\"about\""));
    }

    @Test
    void aFileFromBeforeGetsTheDefaults() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"garden\":{\"traps\":{}}}", ModConfig.class);
        ModConfig.repairGardenTools(loaded.garden);
        assertNotNull(loaded.garden.farmingHud);
        assertFalse(loaded.garden.farmingHud.enabled);
        assertTrue(loaded.garden.farmingHud.showBps);
        assertEquals(2, loaded.garden.farmingHud.decimals);
    }

    @Test
    void anExplicitNullBlockIsRepairedOnLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"garden\":{\"farmingHud\":null}}", ModConfig.class);
        assertTrue(ModConfig.repairGardenTools(loaded.garden), "etwas wurde zurechtgerueckt: zu speichern");
        assertNotNull(loaded.garden.farmingHud);
        assertEquals(5, loaded.garden.farmingHud.bpsSeconds);
    }

    @Test
    void damagedNumbersAreBroughtBackIntoRange() {
        ModConfig loaded = ModConfig.GSON.fromJson(
                "{\"garden\":{\"farmingHud\":{\"decimals\":99,\"bpsSeconds\":0,\"hudX\":7.0,\"hudScale\":0,\"arrangement\":null}}}", ModConfig.class);
        assertTrue(ModConfig.repairGardenTools(loaded.garden));
        ModConfig.GardenFarmingHudCategory f = loaded.garden.farmingHud;
        assertEquals(6, f.decimals);
        assertEquals(2, f.bpsSeconds);
        assertTrue(f.hudX >= 0f && f.hudX <= 1f);
        assertTrue(f.hudScale >= 0.5f);
        assertEquals(ModConfig.HudArrangement.STACKED, f.arrangement);
    }

    @Test
    void anUnreadableOpacityBecomesTheDefault() {
        ModConfig c = new ModConfig();
        c.garden.farmingHud.hudAlpha = Float.NaN;
        ModConfig.repairGardenTools(c.garden);
        assertEquals(0.0f, c.garden.farmingHud.hudAlpha);
    }

    // ------------------------------------------------------------------ keine 26.3-Funktion

    @Test
    void theCategoryIsNotInTheListsOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.GardenCategory.class.getField("farmingHud");
        assertFalse(Update263Scope.categoryFields().contains(field), "Farming HUD gehoert nicht zu 26.3: es darf mit dem Schalter nicht verschwinden");
        assertFalse(Update263Scope.optionFields().contains(field));
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        withConfig(c -> {
            c.garden.farmingHud.enabled = true;
            c.garden.farmingHud.onlyWithTool = false;
            c.update263.enabled = false;
        }, () -> {
            assertTrue(FeatureGate.farmingHud(), "mit dem 26.3-Schalter aus bleibt das Farming HUD an");
            inArea("Garden", () -> assertTrue(SafariHud.Panel.FARMING_HUD.visible()));
        });
    }

    @Test
    void theBoxIsNoBoxOfThe263Functions() {
        assertFalse(SafariHud.Panel.FARMING_HUD.from263());
    }

    @Test
    void theBoxCarriesItsOwnPositionAndSize() {
        withConfig(c -> {
        }, () -> {
            SafariHud.Panel panel = SafariHud.Panel.FARMING_HUD;
            panel.setPosition(0.3f, 0.4f);
            panel.setScale(1.5f);
            panel.setAlpha(0.5f);
            assertEquals(0.3f, ModConfig.INSTANCE.garden.farmingHud.hudX);
            assertEquals(0.4f, ModConfig.INSTANCE.garden.farmingHud.hudY);
            assertEquals(1.5f, panel.scale());
            assertEquals(0.5f, panel.alpha());
            assertEquals(0.3f, panel.x());
            assertEquals(0.4f, panel.y());
            assertEquals("Farming HUD", panel.settingsSearch());
        });
    }

    @Test
    void theBoxStartsWithoutABackgroundAndAlwaysShowsWhereItIsAllowed() {
        withConfig(c -> {
        }, () -> {
            assertEquals(0.0f, SafariHud.Panel.FARMING_HUD.alpha());
            assertEquals(ModConfig.HudCategory.HudWhen.ALWAYS, ModConfig.HudCategory.defaultWhen("FARMING_HUD"));
        });
    }
}
