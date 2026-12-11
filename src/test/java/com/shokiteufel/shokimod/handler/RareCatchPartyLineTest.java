package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.RareCatchAlert.GruppenFang;
import com.shokiteufel.shokimod.util.SeaCreatures;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.regex.Matcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Meldung des Users (11.12.): beamerboyy7 schrieb in die Gruppe "WOAH! A Water Hydra just surfaced! Catch #261 after 1d 9h!" - das ist
 * der Wortlaut von RFU (RiccioFishingUtils), und der Alarm "Rare catch" las bisher nur Feesh und SkyHanni. Hier die Zeile aus dem Bild,
 * die Varianten, die RFUs Vorlage erzeugt, und die beiden älteren Wortlaute, die bis dahin keinen Test hatten.
 */
class RareCatchPartyLineTest {

    private static GruppenFang lesen(String text) {
        return RareCatchAlert.lesen(text);
    }

    @Test
    void theLineFromTheScreenshotIsRead() {
        String zeile = "Party > [MVP+] beamerboyy7: WOAH! A Water Hydra just surfaced! Catch #261 after 1d 9h!";
        Matcher m = RareCatchAlert.PARTY_LINE.matcher(zeile);
        assertTrue(m.matches(), "Hypixels Gruppenzeile");
        assertEquals("beamerboyy7", m.group("player"));
        GruppenFang fang = lesen(m.group("text").trim());
        assertNotNull(fang);
        assertEquals("Water Hydra", fang.name());
        assertFalse(fang.doppelt());
        SeaCreatures.Creature c = SeaCreatures.byName(fang.name());
        assertNotNull(c, "der Name steht in der Tabelle");
        assertTrue(c.rare(), "die Hydra gehört zu den seltenen: ohne eigene Wahl meldet sie sich");
    }

    @Test
    void aDoubleHookIsRecognisedByTheTextRfuPutsBetween() {
        GruppenFang fang = lesen("WOAH! A Yeti just surfaced! (Double Hook) Catch #3 after 12m 5s!");
        assertEquals(new GruppenFang("Yeti", true), fang);
        // der Text ist bei RFU einstellbar: wo etwas steht, war es doppelt, gleich was
        assertEquals(new GruppenFang("Yeti", true), lesen("WOAH! A Yeti just surfaced! DH! Catch #3 after 12m 5s!"));
    }

    @Test
    void anArticleBeforeAVowelIsDropped() {
        assertEquals(new GruppenFang("Abyssal Miner", false), lesen("WOAH! An Abyssal Miner just surfaced! Catch #12 after 3h 20m!"));
        assertEquals(new GruppenFang("Alligator", false), lesen("WOAH! An Alligator just surfaced! Catch #7 after 40m!"));
    }

    @Test
    void aNameWithTheStaysWhole() {
        // RFU setzt vor "The ..." keinen Artikel
        GruppenFang fang = lesen("WOAH! The Loch Emperor just surfaced! Catch #4 after 2h 1m!");
        assertEquals(new GruppenFang("The Loch Emperor", false), fang);
        assertNotNull(SeaCreatures.byName(fang.name()));
    }

    @Test
    void theFirstCatchHasNoDurationButAText() {
        assertEquals(new GruppenFang("Grim Reaper", false), lesen("WOAH! A Grim Reaper just surfaced! Catch #1 after First Catch!"));
    }

    @Test
    void aLowerCaseOrMissingArticleDoesNotMatter() {
        assertEquals("Yeti", lesen("WOAH! a Yeti just surfaced! Catch #2 after 5m!").name());
        assertEquals("Yeti", lesen("WOAH! Yeti just surfaced! Catch #2 after 5m!").name());
        // ein Name, der mit "A" beginnt, wird nicht angeschnitten
        assertEquals("Abyssal Miner", lesen("WOAH! Abyssal Miner just surfaced! Catch #2 after 5m!").name());
    }

    @Test
    void everyRareCreatureRfuListsIsKnownHere() {
        // RFUs Standardliste der "besonderen" Fänge (sc-config.json, Stand 11.12.2026); jeder muss bei uns unter demselben Namen stehen
        List<String> rfu = List.of("Great White Shark", "Thunder", "Water Hydra", "Alligator", "Hub Guardian", "Blue Ringed Octopus",
                "Carrot King", "Abyssal Miner", "Grim Reaper", "Nessie", "Lord Jawbus", "Wiki Tiki", "The Loch Emperor", "Titanoboa",
                "Phantom Fisher", "Yeti", "Reindrake", "Plhlegblast", "Fiery Scuttler", "Ragnarok", "Frog Prince", "Puddle Jumper",
                "Silkbreeze", "Giant Isopod");
        for (String name : rfu) {
            String artikel = name.startsWith("The ") ? "" : ("AEIOU".indexOf(name.charAt(0)) >= 0 ? "An " : "A ");
            GruppenFang fang = lesen("WOAH! " + artikel + name + " just surfaced! Catch #9 after 8m!");
            assertNotNull(fang, name);
            assertEquals(name, fang.name());
            assertNotNull(SeaCreatures.byName(fang.name()), "nicht in der Tabelle: " + name);
        }
    }

    @Test
    void otherLinesAreNoCatches() {
        assertNull(lesen("WOAH! A Yeti was cocooned!"), "der Kokon ist kein neuer Fang");
        assertNull(lesen("Catch #261 after 1d 9h!"));
        assertNull(lesen("WOAH! that was close"));
        assertNull(lesen("hello"));
        assertNull(lesen(""));
        assertNull(lesen(null));
    }

    @Test
    void feeshAndSkyHanniStayAsTheyWere() {
        assertEquals(new GruppenFang("YETI", false), lesen("--> A YETI has spawned <--"));
        assertEquals(new GruppenFang("YETI", true), lesen("--> DOUBLE HOOK! Two YETIs have spawned <--"));
        assertEquals(new GruppenFang("Yeti", false), lesen("I caught a Yeti!"));
        assertEquals(new GruppenFang("Yeti", true), lesen("DOUBLE HOOK: I caught a Yeti!"));
        // SkyHanni nennt den Loch Emperor beim alten Namen
        assertEquals("The Loch Emperor", lesen("I caught a The Sea Emperor!").name());
    }
}
