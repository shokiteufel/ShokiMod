package com.shokiteufel.shokimod.chat;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The list of call names: complete (85 contacts of the wiki plus the names from NotEnoughUpdates, so that everything SkyHanni suggests is in it), cleanly
 * written, and every contact can be reached through at least one name.
 */
class AbiphoneContactsTest {

    /** One contact per line, with all one-word names the wiki gives for it (as of 27.11.2026) */
    private static final String[][] CONTACTS = {
            {"agatha"}, {"alc", "alch", "alchemist"}, {"alda"}, {"anita"}, {"aranya"}, {"archie"}, {"bartender"}, {"blacksmith"}, {"brynmor"},
            {"build", "builder"}, {"bulvar"}, {"ahone", "captain"}, {"carrolyn"}, {"clerk", "clerk_seraphine", "seraphine"}, {"crag", "kuudra", "kuudra_gatekeeper"},
            {"dalir"}, {"dean"}, {"duncan"}, {"dusk"}, {"einary"}, {"community_shop", "elizabeth"}, {"elle"}, {"fan", "fann", "pet_trainer"},
            {"fear", "fearmongerer", "spooky"}, {"scott"}, {"ted"}, {"forge", "forge_foreman", "fred"}, {"alex", "frozen", "frozen_alex"}, {"gemma", "gem"},
            {"gemstone", "geo"}, {"george", "pet_collector"}, {"hoppity"}, {"igrupan"}, {"jacob"}, {"jake"}, {"arrow", "arrow_forger", "jax"},
            {"drill", "drill_fuel_mechanic", "jot", "jotraeline"}, {"joel", "junker_joel"}, {"cat", "kat", "pet_sitter"}, {"kaus"}, {"kiara"},
            {"fusion", "fusionmachine", "kysha"}, {"lumber", "lumber_merchant", "lumbermerchant"}, {"engineer", "mad", "mad_redstone_engineer", "redstone"},
            {"maddox", "slayer"}, {"malik"}, {"marigold"}, {"max", "maxwell"}, {"miria"}, {"moby"}, {"dungeon", "gatekeeper", "mort"}, {"odger"}, {"ophelia"},
            {"oringo"}, {"pablo"}, {"pesthunter", "pesthunter_phillip", "philip", "phillip"}, {"joe", "plumber", "plumberjoe"}, {"wind", "wynd"},
            {"mismyla", "queen_mismyla", "queenmismyla"}, {"nyx", "queen", "queennyx"}, {"roddy"}, {"rollim"}, {"rosemary"}, {"janitor", "rusty"}, {"shaggy"},
            {"shady_bartender", "shifty"}, {"sirih"}, {"sirius"}, {"spider", "spider_tamer", "tamer"}, {"st_jerry", "stjerry"}, {"suus"}, {"talbot"}, {"taylor"},
            {"terry"}, {"fairy", "tia", "tiathefairy"}, {"tomioka"}, {"tony"}, {"trevor"}, {"trinity"}, {"tyzzo"}, {"vincent"}, {"vulcan"}, {"walter"},
            {"weaver", "wool", "woolweaver"}, {"zog"}
    };

    /** The names with spaces that the wiki gives */
    private static final List<String> WIKI_WITH_SPACES = List.of("feast baker scott", "feast chef ted", "professor wind", "professor wynd");

    /** What NotEnoughUpdates (SkyHanni's source, as of 28.11.2026) lists beyond the wiki's table */
    private static final List<String> FROM_NEU = List.of("alixer", "bingo", "thaumaturgist", "clerk seraphine", "mad redstone engineer", "spider tamer", "wool weaver",
            "professor wynd");

    @Test
    void allEightyFiveContactsAreThere() {
        assertEquals(85, CONTACTS.length, "the wiki lists 85 contacts");
        for (String[] contact : CONTACTS) {
            boolean reachable = false;
            for (String name : contact) {
                if (AbiphoneContacts.NAMES.contains(name)) reachable = true;
            }
            assertTrue(reachable, "contact without a name in the list: " + String.join("/", contact));
        }
    }

    @Test
    void everyNameOfBothSourcesIsThereAndNothingElse() {
        Set<String> expected = new HashSet<>();
        for (String[] contact : CONTACTS) expected.addAll(List.of(contact));
        assertEquals(143, expected.size(), "the one-word names of the table");
        expected.addAll(WIKI_WITH_SPACES);
        expected.addAll(FROM_NEU);
        assertEquals(154, expected.size(), "143 one-word names, 3 more from NEU and 8 names with spaces (professor wynd is in both sources)");
        for (String name : expected) {
            assertTrue(AbiphoneContacts.NAMES.contains(name), "missing: " + name);
        }
        assertEquals(expected.size(), AbiphoneContacts.NAMES.size(), "nothing in the list that neither of the two sources gives");
    }

    @Test
    void theEightThatSkyHanniOfferedAndWeLackedAreThere() {
        // Up to 2.6.7 these eight were missing compared with SkyHanni
        for (String name : List.of("alixer", "bingo", "clerk seraphine", "mad redstone engineer", "professor wynd", "spider tamer", "thaumaturgist", "wool weaver")) {
            assertTrue(AbiphoneContacts.NAMES.contains(name), name);
        }
    }

    @Test
    void theNamesAreCleanSortedAndUnique() {
        List<String> names = AbiphoneContacts.NAMES;
        assertEquals(new HashSet<>(names).size(), names.size(), "no duplicates");
        List<String> sorted = new ArrayList<>(names);
        sorted.sort(null);
        assertEquals(sorted, names, "alphabetisch");
        for (String name : names) {
            assertEquals(name.toLowerCase(Locale.ROOT), name, "in lower case: " + name);
            assertFalse(name.isBlank() || name.startsWith(" ") || name.endsWith(" ") || name.contains("  "), "no stray spaces: '" + name + "'");
        }
    }

    @Test
    void theOldSevenAreStillThere() {
        for (String name : List.of("anita", "elizabeth", "jotraeline", "kysha", "odger", "phillip", "trevor")) {
            assertTrue(AbiphoneContacts.NAMES.contains(name), name);
        }
    }

    @Test
    void shortNamesAndUnderscoreNamesCompleteLikeTheGameTakesThem() {
        assertTrue(AbiphoneContacts.NAMES.contains("alch"));
        assertTrue(AbiphoneContacts.NAMES.contains("kuudra_gatekeeper"));
        assertTrue(AbiphoneContacts.NAMES.contains("pet_trainer"));
        assertTrue(AbiphoneContacts.NAMES.contains("st_jerry"));
    }
}
