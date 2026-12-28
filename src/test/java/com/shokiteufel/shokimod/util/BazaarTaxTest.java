package com.shokiteufel.shokimod.util;

import com.shokiteufel.shokimod.data.ModConfig;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BazaarTaxTest {

    @Test
    void readsTheTierFromTheMenu() {
        assertEquals(ModConfig.SellTax.PLAIN, BazaarTax.parse(List.of("Current tax: 1.25%")));
        assertEquals(1.125, BazaarTax.parse(List.of("Total: 5 coins", "Current tax: 1.1%")).percent);
        assertEquals(1.0, BazaarTax.parse(List.of("Current tax: 1%")).percent);
        // Derpy
        assertEquals(1.0, BazaarTax.parse(List.of("Current tax: 4%")).percent);
        assertNull(BazaarTax.parse(List.of("Right-Click to pick amount!")));
    }
}
