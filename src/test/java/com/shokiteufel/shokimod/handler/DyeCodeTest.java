package com.shokiteufel.shokimod.handler;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class DyeCodeTest {

    @Test
    void theCodeIsTheOneTheBotExpects() {
        Map<String, Integer> drops = new LinkedHashMap<>();
        drops.put("Aquamarine", 8);
        drops.put("Brick Red", 1);
        assertEquals("SHOKIDYE1.eyJ2IjoxLCJuIjoiVGVzdFBsYXllciIsInUiOiIwMDAwMDAwMDAwMDA0MDAwODAwMDAwMDAwMDAwMDAwMCIsInQiOjE3OTgwNzA0MDAsImQiOnsiQXF1YW1hcmluZSI6OCwiQnJpY2sgUmVkIjoxfX0.e24a5156",
                DyeCode.encode("TestPlayer", "00000000-0000-4000-8000-000000000000", 1798070400L, drops));
    }

    @Test
    void onlyTheListedDyesCount() {
        assertEquals("Pure Black", DyeCode.listed("Pure Black Dye"));
        assertEquals("Bingo Blue", DyeCode.listed("Bingo Blue Dye"));
        assertEquals("Brass", DyeCode.listed("Copper Dye"));
        assertNull(DyeCode.listed("Aurora Dye"));
        assertNull(DyeCode.listed("Bucket of Dye"));
    }

    @Test
    void theNumberOfDropsIsReadFromTheDescription() {
        assertEquals(2, DyeCode.droppedIn(List.of("Global sales: 374", "You've bought: 2")));
        assertEquals(1, DyeCode.droppedIn(List.of("Global drops: 331", "You've dropped: 1")));
        assertEquals(0, DyeCode.droppedIn(List.of("You've dropped: 0")));
        assertEquals(-1, DyeCode.droppedIn(List.of("Global sales: 40,000")));
    }
}
