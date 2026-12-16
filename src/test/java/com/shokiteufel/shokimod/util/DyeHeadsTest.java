package com.shokiteufel.shokimod.util;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DyeHeadsTest {

    @Test
    void theFishingDyesHaveAHead() {
        for (String id : new String[] {"DYE_AQUAMARINE", "DYE_CARMINE", "DYE_ICEBERG", "DYE_MIDNIGHT", "DYE_BONE", "DYE_TREASURE", "DYE_PERIWINKLE"}) {
            String json = new String(Base64.getDecoder().decode(DyeHeads.texture(id)), StandardCharsets.UTF_8);
            assertTrue(json.matches(".*textures\\.minecraft\\.net/texture/[0-9a-f]{50,64}\".*"), json);
        }
        assertNull(DyeHeads.texture("DYE_OF_NOBODY"));
        assertNull(DyeHeads.texture("COAL"));
    }
}
