package com.shokiteufel.shokimod.data;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Calendar real time: von Haus aus aus (24 Stunden an), speichern und laden, und - das Wichtige - keine Funktion der 26.3-Umstellung */
class ModConfigCalendarRealTimeTest {

    @Test
    void itIsOffFromTheStart() {
        assertFalse(new ModConfig().inventory.calendarRealTime.enabled, "neue Funktionen sind von Haus aus aus");
    }

    @Test
    void theTwentyFourHourClockIsTheDefault() {
        assertTrue(new ModConfig().inventory.calendarRealTime.hour24);
    }

    @Test
    void theChoicesSurviveSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.inventory.calendarRealTime.enabled = true;
        c.inventory.calendarRealTime.hour24 = false;
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertTrue(again.inventory.calendarRealTime.enabled);
        assertFalse(again.inventory.calendarRealTime.hour24);
    }

    @Test
    void aFileFromBeforeGetsTheDefault() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"auctions\":{},\"bazaar\":{}}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.calendarRealTime);
        assertFalse(loaded.inventory.calendarRealTime.enabled);
        assertTrue(loaded.inventory.calendarRealTime.hour24);
    }

    @Test
    void anExplicitNullBlockIsRepairedOnLoading() {
        ModConfig loaded = ModConfig.GSON.fromJson("{\"inventory\":{\"calendarRealTime\":null}}", ModConfig.class);
        ModConfig.repairInventory(loaded);
        assertNotNull(loaded.inventory.calendarRealTime);
        assertFalse(loaded.inventory.calendarRealTime.enabled);
    }

    // ------------------------------------------------------------------ keine 26.3-Funktion

    @Test
    void theCategoryIsNotInTheListOfThe263Menu() throws NoSuchFieldException {
        Field field = ModConfig.InventoryCategory.class.getField("calendarRealTime");
        assertFalse(Update263Scope.categoryFields().contains(field), "Calendar real time gehoert nicht zu 26.3: es darf mit dem Schalter nicht verschwinden");
    }

    @Test
    void theSwitchOf263DoesNotTouchIt() {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig c = new ModConfig();
            c.inventory.calendarRealTime.enabled = true;
            c.update263.enabled = false;
            ModConfig.INSTANCE = c;
            assertTrue(FeatureGate.calendarRealTime(), "mit dem 26.3-Schalter aus bleibt Calendar real time an");
            c.update263.enabled = true;
            assertTrue(FeatureGate.calendarRealTime());
            c.inventory.calendarRealTime.enabled = false;
            assertFalse(FeatureGate.calendarRealTime());
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }
}
