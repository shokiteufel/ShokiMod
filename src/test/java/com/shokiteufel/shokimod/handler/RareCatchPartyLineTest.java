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
 * Report of the user (11.12.): beamerboyy7 wrote into the party "WOAH! A Water Hydra just surfaced! Catch #261 after 1d 9h!" - that is
 * the wording of RFU (RiccioFishingUtils), and the "Rare catch" alert so far only read Feesh and SkyHanni. Here the line from the picture,
 * the variants that RFU's template produces, and the two older wordings that had no test until then.
 */
class RareCatchPartyLineTest {

    private static GruppenFang lesen(String text) {
        return RareCatchAlert.lesen(text);
    }

    @Test
    void theLineFromTheScreenshotIsRead() {
        String zeile = "Party > [MVP+] beamerboyy7: WOAH! A Water Hydra just surfaced! Catch #261 after 1d 9h!";
        Matcher m = RareCatchAlert.PARTY_LINE.matcher(zeile);
        assertTrue(m.matches(), "Hypixel's party line");
        assertEquals("beamerboyy7", m.group("player"));
        GruppenFang fang = lesen(m.group("text").trim());
        assertNotNull(fang);
        assertEquals("Water Hydra", fang.name());
        assertFalse(fang.doppelt());
        SeaCreatures.Creature c = SeaCreatures.byName(fang.name());
        assertNotNull(c, "the name is in the table");
        assertTrue(c.rare(), "the Hydra is one of the rare ones: without a choice of your own it reports itself");
    }

    @Test
    void aDoubleHookIsRecognisedByTheTextRfuPutsBetween() {
        GruppenFang fang = lesen("WOAH! A Yeti just surfaced! (Double Hook) Catch #3 after 12m 5s!");
        assertEquals(new GruppenFang("Yeti", true), fang);
        // the text is configurable in RFU: wherever something stands, it was a double, whatever it says
        assertEquals(new GruppenFang("Yeti", true), lesen("WOAH! A Yeti just surfaced! DH! Catch #3 after 12m 5s!"));
    }

    @Test
    void anArticleBeforeAVowelIsDropped() {
        assertEquals(new GruppenFang("Abyssal Miner", false), lesen("WOAH! An Abyssal Miner just surfaced! Catch #12 after 3h 20m!"));
        assertEquals(new GruppenFang("Alligator", false), lesen("WOAH! An Alligator just surfaced! Catch #7 after 40m!"));
    }

    @Test
    void aNameWithTheStaysWhole() {
        // RFU does not put an article before "The ..."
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
        // a name that begins with "A" is not cut into
        assertEquals("Abyssal Miner", lesen("WOAH! Abyssal Miner just surfaced! Catch #2 after 5m!").name());
    }

    @Test
    void everyRareCreatureRfuListsIsKnownHere() {
        // RFU's default list of "special" catches (sc-config.json, as of 11.12.2026); each one has to be listed with us under the same name
        List<String> rfu = List.of("Great White Shark", "Thunder", "Water Hydra", "Alligator", "Hub Guardian", "Blue Ringed Octopus",
                "Carrot King", "Abyssal Miner", "Grim Reaper", "Nessie", "Lord Jawbus", "Wiki Tiki", "The Loch Emperor", "Titanoboa",
                "Phantom Fisher", "Yeti", "Reindrake", "Plhlegblast", "Fiery Scuttler", "Ragnarok", "Frog Prince", "Puddle Jumper",
                "Silkbreeze", "Giant Isopod");
        for (String name : rfu) {
            String artikel = name.startsWith("The ") ? "" : ("AEIOU".indexOf(name.charAt(0)) >= 0 ? "An " : "A ");
            GruppenFang fang = lesen("WOAH! " + artikel + name + " just surfaced! Catch #9 after 8m!");
            assertNotNull(fang, name);
            assertEquals(name, fang.name());
            assertNotNull(SeaCreatures.byName(fang.name()), "not in the table: " + name);
        }
    }

    @Test
    void otherLinesAreNoCatches() {
        assertNull(lesen("WOAH! A Yeti was cocooned!"), "the cocoon is not a new catch");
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
        // SkyHanni calls the Loch Emperor by its old name
        assertEquals("The Loch Emperor", lesen("I caught a The Sea Emperor!").name());
    }
}
