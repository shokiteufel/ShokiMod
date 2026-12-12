package com.shokiteufel.shokimod.handler;

import net.minecraft.SharedConstants;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * What a particle packet looks like and which rule it belongs to: the name of the type (remembered once per type instead of being built per packet),
 * the colour of the dust and the comparison with the rules (with single values instead of a new object per packet).
 */
class ParticleHiderLookTest {

    /** The particle types are in Minecraft's registry. */
    @BeforeAll
    static void minecraftStarten() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** The previous way: per packet the identifier from the registry as text, without "minecraft:". */
    private static String typeNameAlt(ParticleType<?> type) {
        return String.valueOf(BuiltInRegistries.PARTICLE_TYPE.getKey(type)).replace("minecraft:", "");
    }

    @Test
    void derNameJederArtIstDerAusDemRegister() {
        int arten = 0;
        for (ParticleType<?> type : BuiltInRegistries.PARTICLE_TYPE) {
            arten++;
            String alt = typeNameAlt(type);
            assertEquals(alt, ParticleHider.typeName(type));
            // The second time from what was remembered: the same text, the same object
            assertSame(ParticleHider.typeName(type), ParticleHider.typeName(type));
            assertEquals(alt, ParticleHider.typeName(type));
        }
        assertEquals(true, arten > 50, "the registry is filled: " + arten);
    }

    @Test
    void dieArtenDerRegelnHeissenWieDieRegelnSieSchreiben() {
        assertEquals("dust", ParticleHider.typeName(ParticleTypes.DUST));
        assertEquals("enchant", ParticleHider.typeName(ParticleTypes.ENCHANT));
        assertEquals("firework", ParticleHider.typeName(ParticleTypes.FIREWORK));
        assertEquals("dripping_lava", ParticleHider.typeName(ParticleTypes.DRIPPING_LAVA));
        assertEquals("explosion", ParticleHider.typeName(ParticleTypes.EXPLOSION));
        assertEquals("witch", ParticleHider.typeName(ParticleTypes.WITCH));
        assertEquals("flame", ParticleHider.typeName(ParticleTypes.FLAME));
    }

    @Test
    void dieFarbeDesStaubsWirdAufGanzeStufenGerundet() {
        assertEquals(0xFF9900, ParticleHider.dustRgb(1.0f, 0.6f, 0.0f));
        assertEquals(0xFFFFFF, ParticleHider.dustRgb(1.0f, 1.0f, 1.0f));
        assertEquals(0xFFFF00, ParticleHider.dustRgb(1.0f, 1.0f, 0.0f));
        assertEquals(0xFF0000, ParticleHider.dustRgb(1.0f, 0.0f, 0.0f));
        assertEquals(0x000000, ParticleHider.dustRgb(0.0f, 0.0f, 0.0f));
        assertEquals(0x808080, ParticleHider.dustRgb(0.5f, 0.5f, 0.5f));
    }

    @Test
    void dieGemessenenPartikelGehoerenZuIhrerRegel() {
        // Dust: count 0, speed 1
        assertEquals("Flay", ParticleHider.ruleFor("dust", 0, 1.0, 0xFFFF00));
        assertEquals("Flay", ParticleHider.ruleFor("dust", 0, 1.0, 0xFF0000));
        assertEquals("Divan", ParticleHider.ruleFor("dust", 0, 1.0, 0xFF9900));
        assertEquals("Divan", ParticleHider.ruleFor("dust", 0, 1.0, 0xFFFFFF));
        assertEquals("Spade", ParticleHider.ruleFor("enchant", 10, -2.0, -1));
        assertEquals("Spade", ParticleHider.ruleFor("firework", 1, 0.0, -1));
        assertEquals("Spade", ParticleHider.ruleFor("dripping_lava", 2, -0.5, -1));
        assertEquals("Hyperion", ParticleHider.ruleFor("explosion", 8, 8.0, -1));
        assertEquals("Hyperion", ParticleHider.ruleFor("witch", 1, 0.0, -1));
    }

    @Test
    void andereArtAnzahlTempoOderFarbeGehoerenZuKeinerRegel() {
        assertNull(ParticleHider.ruleFor("flame", 0, 1.0, -1));
        assertNull(ParticleHider.ruleFor("dust", 1, 1.0, 0xFFFF00), "different count");
        assertNull(ParticleHider.ruleFor("dust", 0, 0.5, 0xFFFF00), "different speed");
        assertNull(ParticleHider.ruleFor("dust", 0, 1.0, 0x00FF00), "different colour");
        assertNull(ParticleHider.ruleFor("dust", 0, 1.0, -1), "dust without a colour");
        assertNull(ParticleHider.ruleFor("enchant", 9, -2.0, -1));
        assertNull(ParticleHider.ruleFor("enchant", 10, 2.0, -1));
        assertNull(ParticleHider.ruleFor("witch", 1, 0.5, -1));
        assertNull(ParticleHider.ruleFor("minecraft:dust", 0, 1.0, 0xFFFF00), "the rules write the name without minecraft:");
        // A rule without a colour does not ask for it
        assertEquals("Spade", ParticleHider.ruleFor("enchant", 10, -2.0, 0x123456));
    }

    @Test
    void farbeUndTempoDuerfenUmDieRundungAbweichen() {
        // Up to three steps per colour channel
        assertEquals("Divan", ParticleHider.ruleFor("dust", 0, 1.0, 0xFC9C03));
        assertEquals("Divan", ParticleHider.ruleFor("dust", 0, 1.0, 0xFF9600));
        assertNull(ParticleHider.ruleFor("dust", 0, 1.0, 0xFF9D00), "four steps in the green channel");
        assertNull(ParticleHider.ruleFor("dust", 0, 1.0, 0xFF9904), "four steps in the blue channel");
        assertEquals("Flay", ParticleHider.ruleFor("dust", 0, 1.0, 0xFCFC03));
        // The speed up to 0.011
        assertEquals("Flay", ParticleHider.ruleFor("dust", 0, 1.01, 0xFFFF00));
        assertEquals("Flay", ParticleHider.ruleFor("dust", 0, 0.99, 0xFFFF00));
        assertNull(ParticleHider.ruleFor("dust", 0, 1.02, 0xFFFF00));
        assertEquals("Spade", ParticleHider.ruleFor("dripping_lava", 2, -0.51, -1));
        assertNull(ParticleHider.ruleFor("dripping_lava", 2, -0.52, -1));
    }
}
