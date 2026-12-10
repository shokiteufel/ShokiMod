package com.shokiteufel.shokimod.util;

import net.minecraft.nbt.CompoundTag;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ein Trank bekommt einen Preis: Die Auktionsliste führt ihn als {@code HARVEST_HARBINGER_POTION_5}, die Kennung aus den Daten des Stapels lautet
 * {@code POTION_HARVEST_HARBINGER;5} - ohne die Umrechnung fand kein Preis und keine Suche den Harvest Harbinger V Potion (Meldung des Users, 10.12.).
 */
class PotionPriceKeyTest {

    private static CompoundTag potion(String name, int level) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "POTION");
        tag.putString("potion", name);
        tag.putInt("potion_level", level);
        return tag;
    }

    @Test
    void einTrankOhneZusaetzeBleibtBeiSeinerKennung() {
        assertEquals("POTION_HARVEST_HARBINGER;5", SkyBlockItems.idFromTag(potion("harvest_harbinger", 5)));
    }

    @Test
    void zusaetzeStehenHinterDerStufeInDerReihenfolgeDerListe() {
        CompoundTag tag = potion("speed", 7);
        tag.putByte("splash", (byte) 1);
        tag.putByte("enhanced", (byte) 1);
        tag.putByte("extended", (byte) 1);
        assertEquals("POTION_SPEED;7_ENHANCED_EXTENDED_SPLASH", SkyBlockItems.idFromTag(tag));

        CompoundTag nurGeworfen = potion("speed", 7);
        nurGeworfen.putByte("splash", (byte) 1);
        assertEquals("POTION_SPEED;7_SPLASH", SkyBlockItems.idFromTag(nurGeworfen));
    }

    @Test
    void einZusatzMitNullZaehltNicht() {
        CompoundTag tag = potion("speed", 7);
        tag.putByte("splash", (byte) 0);
        tag.putByte("enhanced", (byte) 1);
        assertEquals("POTION_SPEED;7_ENHANCED", SkyBlockItems.idFromTag(tag));
    }

    @Test
    void dieAuktionsformStehtAnErsterStelle() {
        List<String> candidates = SkyBlockItems.priceCandidates("POTION_HARVEST_HARBINGER;5");
        assertEquals("HARVEST_HARBINGER_POTION_5", candidates.get(0));
        assertTrue(candidates.contains("POTION_HARVEST_HARBINGER;5"), "die eigene Kennung bleibt Kandidat");
        assertTrue(candidates.contains("POTION_HARVEST_HARBINGER"), "und der Stamm ohne Stufe");
    }

    @Test
    void zusaetzeGehenIndieAuktionsformMit() {
        assertEquals("SPEED_POTION_7_ENHANCED_SPLASH", SkyBlockItems.priceCandidates("POTION_SPEED;7_ENHANCED_SPLASH").get(0));
        assertEquals("ABSORPTION_POTION_5_EXTENDED", SkyBlockItems.potionAuctionKey("POTION_ABSORPTION;5_EXTENDED"));
    }

    @Test
    void keinTrankIstKeinPet() {
        // "POTION_X;5" passt auf die Form eines Pets mit Seltenheit 5, ist aber keins
        assertTrue(SkyBlockItems.priceCandidates("POTION_HARVEST_HARBINGER;5").stream().noneMatch(c -> c.startsWith("LVL_")));
        assertNull(SkyBlockItems.petAuctionKey("POTION_HARVEST_HARBINGER;5"));
        // ein echtes Pet gibt seinen Schlüssel weiter
        assertEquals("LVL_1_MYTHIC_ENDERMITE", SkyBlockItems.petAuctionKey("ENDERMITE;5"));
    }

    @Test
    void ohneStufeOderBeiAndererKennungGibtEsKeineAuktionsform() {
        assertNull(SkyBlockItems.potionAuctionKey("POTION_SPEED;0"));
        assertNull(SkyBlockItems.potionAuctionKey("POTION_AWKWARD"));
        assertNull(SkyBlockItems.potionAuctionKey("WATER_BOTTLE"));
        assertNull(SkyBlockItems.potionAuctionKey("ENCHANTED_DIAMOND"));
        assertFalse(SkyBlockItems.priceCandidates("ENCHANTED_DIAMOND").stream().anyMatch(c -> c.contains("_POTION_")));
    }

    @Test
    void derNameImSpielZeigtStufeUndZusaetze() {
        assertEquals("Harvest Harbinger Potion 5", SkyBlockItems.readableName("POTION_HARVEST_HARBINGER;5"));
        assertEquals("Speed Potion 7 (Enhanced, Splash)", SkyBlockItems.readableName("POTION_SPEED;7_ENHANCED_SPLASH"));
        assertEquals("Speed Potion", SkyBlockItems.readableName("POTION_SPEED;0"));
        assertEquals("Awkward Potion", SkyBlockItems.readableName("POTION_AWKWARD"));
    }
}
