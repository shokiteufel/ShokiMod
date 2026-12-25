package com.shokiteufel.shokimod.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class HiddenCritterKindTest {

    @Test
    void theNameDecidesTheCritter() {
        assertEquals(HiddenCritterRenderer.Kind.HIDEONWALL, HiddenCritterRenderer.kindOf("§cHideonwall"));
        assertEquals(HiddenCritterRenderer.Kind.HIDEONFLOOR, HiddenCritterRenderer.kindOf("Hideonfloor"));
        assertEquals(HiddenCritterRenderer.Kind.DUPLICO, HiddenCritterRenderer.kindOf("§c§lDuplico"));
        assertNull(HiddenCritterRenderer.kindOf("Hideyho"));
    }
}
