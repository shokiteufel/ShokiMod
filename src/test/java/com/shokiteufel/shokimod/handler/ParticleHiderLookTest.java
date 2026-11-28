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
 * Wie ein Partikel-Paket aussieht und zu welcher Regel es gehoert: der Name der Art (einmal je Art gemerkt statt je Paket gebaut),
 * die Farbe des Staubs und der Vergleich mit den Regeln (mit einzelnen Werten statt eines neuen Objekts je Paket).
 */
class ParticleHiderLookTest {

    /** Die Partikel-Arten stehen in Minecrafts Register. */
    @BeforeAll
    static void minecraftStarten() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** Der Weg davor: je Paket die Kennung aus dem Register als Text, ohne "minecraft:". */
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
            // Beim zweiten Mal aus dem Gemerkten: derselbe Text, dasselbe Objekt
            assertSame(ParticleHider.typeName(type), ParticleHider.typeName(type));
            assertEquals(alt, ParticleHider.typeName(type));
        }
        assertEquals(true, arten > 50, "das Register ist gefuellt: " + arten);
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
        // Staub: Anzahl 0, Tempo 1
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
        assertNull(ParticleHider.ruleFor("dust", 1, 1.0, 0xFFFF00), "andere Anzahl");
        assertNull(ParticleHider.ruleFor("dust", 0, 0.5, 0xFFFF00), "anderes Tempo");
        assertNull(ParticleHider.ruleFor("dust", 0, 1.0, 0x00FF00), "andere Farbe");
        assertNull(ParticleHider.ruleFor("dust", 0, 1.0, -1), "Staub ohne Farbe");
        assertNull(ParticleHider.ruleFor("enchant", 9, -2.0, -1));
        assertNull(ParticleHider.ruleFor("enchant", 10, 2.0, -1));
        assertNull(ParticleHider.ruleFor("witch", 1, 0.5, -1));
        assertNull(ParticleHider.ruleFor("minecraft:dust", 0, 1.0, 0xFFFF00), "die Regeln schreiben den Namen ohne minecraft:");
        // Eine Regel ohne Farbe fragt nicht nach ihr
        assertEquals("Spade", ParticleHider.ruleFor("enchant", 10, -2.0, 0x123456));
    }

    @Test
    void farbeUndTempoDuerfenUmDieRundungAbweichen() {
        // Je Farbkanal bis zu drei Stufen
        assertEquals("Divan", ParticleHider.ruleFor("dust", 0, 1.0, 0xFC9C03));
        assertEquals("Divan", ParticleHider.ruleFor("dust", 0, 1.0, 0xFF9600));
        assertNull(ParticleHider.ruleFor("dust", 0, 1.0, 0xFF9D00), "vier Stufen im gruenen Kanal");
        assertNull(ParticleHider.ruleFor("dust", 0, 1.0, 0xFF9904), "vier Stufen im blauen Kanal");
        assertEquals("Flay", ParticleHider.ruleFor("dust", 0, 1.0, 0xFCFC03));
        // Das Tempo bis 0,011
        assertEquals("Flay", ParticleHider.ruleFor("dust", 0, 1.01, 0xFFFF00));
        assertEquals("Flay", ParticleHider.ruleFor("dust", 0, 0.99, 0xFFFF00));
        assertNull(ParticleHider.ruleFor("dust", 0, 1.02, 0xFFFF00));
        assertEquals("Spade", ParticleHider.ruleFor("dripping_lava", 2, -0.51, -1));
        assertNull(ParticleHider.ruleFor("dripping_lava", 2, -0.52, -1));
    }
}
