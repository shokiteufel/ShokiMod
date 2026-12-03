package com.shokiteufel.shokimod.util;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pest timer (2.9.8): Der Perk "Pest Eradicator" von Finnegan kommt aus den Wahldaten von Hypixel - als Perk des Buergermeisters oder des Ministers. */
class SkyBlockYearPerkTest {

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static final String FINNEGAN_MAYOR = "{\"success\":true,\"mayor\":{\"key\":\"finnegan\",\"name\":\"Finnegan\",\"perks\":["
            + "{\"name\":\"Farming Simulator\",\"description\":\"x\"},{\"name\":\"Pest Eradicator\",\"description\":\"y\"},{\"name\":\"GOATed\",\"description\":\"z\"}],"
            + "\"election\":{\"year\":400}}}";

    private static final String MINISTER = "{\"success\":true,\"mayor\":{\"key\":\"diana\",\"name\":\"Diana\",\"perks\":[{\"name\":\"Lucky!\",\"description\":\"x\"}],"
            + "\"minister\":{\"key\":\"finnegan\",\"name\":\"Finnegan\",\"perk\":{\"name\":\"Pest Eradicator\",\"description\":\"y\"}},\"election\":{\"year\":400}}}";

    @Test
    void theMayorsPerksAreStillReadAsBefore() {
        Map<String, String> out = SkyBlockYear.parse(json(FINNEGAN_MAYOR).getAsJsonObject());
        assertEquals("Finnegan", out.get("mayor"));
        assertEquals("Farming Simulator, Pest Eradicator, GOATed", out.get("perks"));
        assertNull(out.get("ministerPerk"));
    }

    @Test
    void theMinistersPerkIsReadToo() {
        Map<String, String> out = SkyBlockYear.parse(json(MINISTER).getAsJsonObject());
        assertEquals("Diana", out.get("mayor"));
        assertEquals("Lucky!", out.get("perks"));
        assertEquals("Pest Eradicator", out.get("ministerPerk"));
    }

    @Test
    void aMinisterWithoutAPerkOrOfTheWrongShapeIsIgnored() {
        assertNull(SkyBlockYear.parse(json("{\"mayor\":{\"name\":\"Diana\",\"minister\":{\"name\":\"X\"}}}")).get("ministerPerk"));
        assertNull(SkyBlockYear.parse(json("{\"mayor\":{\"name\":\"Diana\",\"minister\":\"X\"}}")).get("ministerPerk"));
        assertNull(SkyBlockYear.parse(json("{\"mayor\":{\"name\":\"Diana\",\"minister\":{\"perk\":\"text\"}}}")).get("ministerPerk"));
        assertNull(SkyBlockYear.parse(json("{\"mayor\":{\"name\":\"Diana\",\"minister\":{\"perk\":{}}}}")).get("ministerPerk"));
    }

    @Test
    void thePerkIsFoundInTheMayorsListIgnoringCase() {
        assertTrue(SkyBlockYear.perkIn("Farming Simulator, Pest Eradicator, GOATed", null, "Pest Eradicator"));
        assertTrue(SkyBlockYear.perkIn("Farming Simulator, Pest Eradicator, GOATed", null, "pest eradicator"));
        assertTrue(SkyBlockYear.perkIn("Pest Eradicator", null, "  Pest Eradicator  "));
        assertFalse(SkyBlockYear.perkIn("Farming Simulator, GOATed", null, "Pest Eradicator"));
        assertFalse(SkyBlockYear.perkIn("Pest Eradicator Plus", null, "Pest Eradicator"), "ein ganzer Name, kein Teil");
    }

    @Test
    void thePerkIsFoundAsTheMinistersToo() {
        assertTrue(SkyBlockYear.perkIn("Lucky!", "Pest Eradicator", "Pest Eradicator"));
        assertTrue(SkyBlockYear.perkIn("", "pest eradicator", "Pest Eradicator"));
        assertFalse(SkyBlockYear.perkIn("Lucky!", "Something Else", "Pest Eradicator"));
    }

    @Test
    void withoutDataNoPerkIsActive() {
        assertFalse(SkyBlockYear.perkIn(null, null, "Pest Eradicator"));
        assertFalse(SkyBlockYear.perkIn("", "", "Pest Eradicator"));
        assertFalse(SkyBlockYear.perkIn("Pest Eradicator", "Pest Eradicator", null));
        assertFalse(SkyBlockYear.perkIn("Pest Eradicator", "Pest Eradicator", " "));
    }
}
