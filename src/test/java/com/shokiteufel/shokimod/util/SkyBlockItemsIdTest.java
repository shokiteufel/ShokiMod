package com.shokiteufel.shokimod.util;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.CustomData;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Die Kennung aus den eigenen Daten eines Stapels: jede Sorte, die ihre Kennung neben dem Feld "id" traegt, und das Gemerkte je
 * Datenobjekt (es wird je Objekt einmal kopiert und gelesen statt bei jeder Frage).
 */
class SkyBlockItemsIdTest {

    private static CompoundTag tag(String id) {
        CompoundTag tag = new CompoundTag();
        if (id != null) tag.putString("id", id);
        return tag;
    }

    private static CompoundTag mit(CompoundTag tag, String liste, String name, int stufe) {
        CompoundTag unter = tag.getCompoundOrEmpty(liste);
        unter.putInt(name, stufe);
        tag.put(liste, unter);
        return tag;
    }

    // ------------------------------------------------------------------ die Kennung selbst

    @Test
    void einGewoehnlichesItemTraegtSeineKennungImFeldId() {
        assertEquals("ENCHANTED_DIAMOND", SkyBlockItems.idFromTag(tag("ENCHANTED_DIAMOND")));
        assertEquals("SHARD_QUEEN_BEE", SkyBlockItems.idFromTag(tag("SHARD_QUEEN_BEE")));
    }

    @Test
    void ohneFeldIdIstEsKeinSkyBlockItem() {
        assertNull(SkyBlockItems.idFromTag(new CompoundTag()));
        assertNull(SkyBlockItems.idFromTag(tag("")));
        CompoundTag falscheSorte = new CompoundTag();
        falscheSorte.putInt("id", 7);
        assertNull(SkyBlockItems.idFromTag(falscheSorte));
    }

    @Test
    void einBuchMitGenauEinerVerzauberungTraegtDerenKennung() {
        assertEquals("ENCHANTMENT_SHARPNESS_6", SkyBlockItems.idFromTag(mit(tag("ENCHANTED_BOOK"), "enchantments", "sharpness", 6)));
        assertEquals("ENCHANTMENT_ULTIMATE_WISE_3", SkyBlockItems.idFromTag(mit(tag("ENCHANTED_BOOK"), "enchantments", "ultimate_wise", 3)));
    }

    @Test
    void einBuchOhneOderMitMehrerenVerzauberungenBleibtEinBuch() {
        assertEquals("ENCHANTED_BOOK", SkyBlockItems.idFromTag(tag("ENCHANTED_BOOK")));
        CompoundTag zwei = mit(mit(tag("ENCHANTED_BOOK"), "enchantments", "sharpness", 6), "enchantments", "growth", 5);
        assertEquals("ENCHANTED_BOOK", SkyBlockItems.idFromTag(zwei));
        assertEquals("ENCHANTED_BOOK", SkyBlockItems.idFromTag(mit(tag("ENCHANTED_BOOK"), "enchantments", "sharpness", 0)));
        // Die Stufe steht als Text statt als Zahl: nicht lesbar, also Stufe 0
        CompoundTag text = tag("ENCHANTED_BOOK");
        CompoundTag unter = new CompoundTag();
        unter.putString("sharpness", "6");
        text.put("enchantments", unter);
        assertEquals("ENCHANTED_BOOK", SkyBlockItems.idFromTag(text));
    }

    @Test
    void einPetTraegtArtUndSeltenheit() {
        CompoundTag pet = tag("PET");
        pet.putString("petInfo", "{\"type\":\"GOLDEN_DRAGON\",\"tier\":\"LEGENDARY\",\"exp\":1.0}");
        assertEquals("GOLDEN_DRAGON;4", SkyBlockItems.idFromTag(pet));

        CompoundTag klein = tag("PET");
        klein.putString("petInfo", "{\"type\":\"baby_yeti\",\"tier\":\"mythic\"}");
        assertEquals("BABY_YETI;5", SkyBlockItems.idFromTag(klein));

        String[] stufen = {"COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC"};
        for (int i = 0; i < stufen.length; i++) {
            CompoundTag p = tag("PET");
            p.putString("petInfo", "{\"type\":\"BEE\",\"tier\":\"" + stufen[i] + "\"}");
            assertEquals("BEE;" + i, SkyBlockItems.idFromTag(p));
        }
    }

    @Test
    void einPetOhneLesbareAngabenBleibtPet() {
        assertEquals("PET", SkyBlockItems.idFromTag(tag("PET")));

        CompoundTag kaputt = tag("PET");
        kaputt.putString("petInfo", "{kein json");
        assertEquals("PET", SkyBlockItems.idFromTag(kaputt));

        CompoundTag keinObjekt = tag("PET");
        keinObjekt.putString("petInfo", "[1,2]");
        assertEquals("PET", SkyBlockItems.idFromTag(keinObjekt));

        CompoundTag ohneArt = tag("PET");
        ohneArt.putString("petInfo", "{\"tier\":\"EPIC\"}");
        assertEquals("PET", SkyBlockItems.idFromTag(ohneArt));

        // Ohne Seltenheit zaehlt die gewoehnliche, eine unbekannte ebenso
        CompoundTag ohneStufe = tag("PET");
        ohneStufe.putString("petInfo", "{\"type\":\"BEE\"}");
        assertEquals("BEE;0", SkyBlockItems.idFromTag(ohneStufe));
        CompoundTag fremd = tag("PET");
        fremd.putString("petInfo", "{\"type\":\"BEE\",\"tier\":\"DIVINE\"}");
        assertEquals("BEE;0", SkyBlockItems.idFromTag(fremd));
    }

    @Test
    void eineRuneTraegtNameUndStufe() {
        assertEquals("BLOOD_2_RUNE;3", SkyBlockItems.idFromTag(mit(tag("RUNE"), "runes", "blood_2", 3)));
        assertEquals("RUNE", SkyBlockItems.idFromTag(tag("RUNE")));
        assertEquals("RUNE", SkyBlockItems.idFromTag(mit(tag("RUNE"), "runes", "blood_2", 0)));
        assertEquals("RUNE", SkyBlockItems.idFromTag(mit(mit(tag("RUNE"), "runes", "blood_2", 3), "runes", "gem", 1)));
    }

    @Test
    void einAttributsplitterTraegtSeinAttribut() {
        assertEquals("ATTRIBUTE_SHARD_MANA_POOL;1", SkyBlockItems.idFromTag(mit(tag("ATTRIBUTE_SHARD"), "attributes", "mana_pool", 4)));
        assertEquals("ATTRIBUTE_SHARD", SkyBlockItems.idFromTag(tag("ATTRIBUTE_SHARD")));
        assertEquals("ATTRIBUTE_SHARD", SkyBlockItems.idFromTag(mit(tag("ATTRIBUTE_SHARD"), "attributes", "", 4)));
        assertEquals("ATTRIBUTE_SHARD",
                SkyBlockItems.idFromTag(mit(mit(tag("ATTRIBUTE_SHARD"), "attributes", "mana_pool", 4), "attributes", "speed", 1)));
    }

    @Test
    void einTrankTraegtNameUndStufe() {
        CompoundTag name = tag("POTION");
        name.putString("potion_name", "Mana Regen");
        name.putInt("potion_level", 5);
        name.putString("potion", "ignored");
        assertEquals("POTION_MANA_REGEN;5", SkyBlockItems.idFromTag(name));

        CompoundTag kurz = tag("POTION");
        kurz.putString("potion", "speed");
        assertEquals("POTION_SPEED;0", SkyBlockItems.idFromTag(kurz));

        CompoundTag art = tag("POTION");
        art.putString("potion_type", "awkward");
        art.putInt("potion_level", 2);
        assertEquals("POTION_AWKWARD", SkyBlockItems.idFromTag(art));

        assertEquals("WATER_BOTTLE", SkyBlockItems.idFromTag(tag("POTION")));
    }

    // ------------------------------------------------------------------ gemerkt je Datenobjekt

    @Test
    void dieUuidKommtAusDenselbenDaten() {
        CompoundTag tag = tag("ASPECT_OF_THE_END");
        tag.putString("uuid", "0c9b0c4e-1111-2222-3333-444455556666");
        CustomData data = CustomData.of(tag);
        assertEquals("0c9b0c4e-1111-2222-3333-444455556666", SkyBlockItems.uuidOf(data));
        // Wie vorher: dasselbe, was ein Blick in die Kopie lieferte
        assertEquals(data.copyTag().getStringOr("uuid", ""), SkyBlockItems.uuidOf(data));
        assertEquals("", SkyBlockItems.uuidOf(CustomData.of(tag("ENCHANTED_DIAMOND"))));
        assertEquals("", SkyBlockItems.uuidOf(CustomData.of(new CompoundTag())));
        assertEquals("", SkyBlockItems.uuidOf(null));
        // Auch ohne Kennung steht die uuid da (gefragt wird sie nur mit Kennung, gelesen wird sie wie zuvor unabhaengig davon)
        CompoundTag nurUuid = new CompoundTag();
        nurUuid.putString("uuid", "abc");
        assertEquals("abc", SkyBlockItems.uuidOf(CustomData.of(nurUuid)));
    }

    @Test
    void jedesDatenobjektBehaeltSeineEigenenAngabenAuchWennMehrDaSindAlsPlaetze() {
        // Dreimal so viele Objekte wie Plaetze: sie verdraengen einander, und jedes muss trotzdem seine eigene Kennung liefern.
        // Zwei Objekte mit gleichem Inhalt (equals) sind dabei, damit auffiele, wenn nach Gleichheit statt nach Identitaet gesucht wuerde
        List<CustomData> daten = new ArrayList<>();
        List<String> kennungen = new ArrayList<>();
        List<String> uuids = new ArrayList<>();
        for (int i = 0; i < 3072; i++) {
            CompoundTag tag;
            String kennung;
            switch (i % 4) {
                case 0 -> {
                    tag = tag("ITEM_" + i);
                    kennung = "ITEM_" + i;
                }
                case 1 -> {
                    tag = mit(tag("ENCHANTED_BOOK"), "enchantments", "ench" + i, 1 + i % 7);
                    kennung = "ENCHANTMENT_ENCH" + i + "_" + (1 + i % 7);
                }
                case 2 -> {
                    tag = tag("PET");
                    tag.putString("petInfo", "{\"type\":\"PET" + i + "\",\"tier\":\"EPIC\"}");
                    kennung = "PET" + i + ";3";
                }
                default -> {
                    tag = new CompoundTag();
                    kennung = null;
                }
            }
            String uuid = i % 3 == 0 ? "" : "uuid-" + i;
            if (!uuid.isEmpty()) tag.putString("uuid", uuid);
            daten.add(CustomData.of(tag));
            kennungen.add(kennung);
            uuids.add(uuid);
        }
        for (int runde = 0; runde < 3; runde++) {
            for (int i = 0; i < daten.size(); i++) {
                CustomData data = daten.get(i);
                assertEquals(kennungen.get(i), SkyBlockItems.idFromTag(data.copyTag()), "der Weg davor, Objekt " + i);
                assertEquals(kennungen.get(i), SkyBlockItems.idOf(data), "Kennung, Objekt " + i);
                assertEquals(uuids.get(i), SkyBlockItems.uuidOf(data), "uuid, Objekt " + i);
                // Zweimal hintereinander: einmal frisch gelesen, einmal aus dem Gemerkten
                assertEquals(kennungen.get(i), SkyBlockItems.idOf(data), "Kennung aus dem Gemerkten, Objekt " + i);
                assertEquals(uuids.get(i), SkyBlockItems.uuidOf(data), "uuid aus dem Gemerkten, Objekt " + i);
            }
        }
    }

    @Test
    void gleicherInhaltInZweiObjektenWirdJeObjektGelesen() {
        CompoundTag eins = tag("PET");
        eins.putString("petInfo", "{\"type\":\"BEE\",\"tier\":\"RARE\"}");
        eins.putString("uuid", "u1");
        CustomData a = CustomData.of(eins);
        CustomData b = CustomData.of(eins.copy());
        assertEquals(a, b);
        assertEquals("BEE;2", SkyBlockItems.idOf(a));
        assertEquals("BEE;2", SkyBlockItems.idOf(b));
        assertEquals("u1", SkyBlockItems.uuidOf(a));
        assertEquals("u1", SkyBlockItems.uuidOf(b));
        assertNull(SkyBlockItems.idOf((CustomData) null));
        assertNull(SkyBlockItems.idOf(CustomData.of(new CompoundTag())));
    }
}
