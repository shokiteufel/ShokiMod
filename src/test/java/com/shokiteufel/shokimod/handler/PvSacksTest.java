package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.handler.PvSacks.Scan;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Der Voll-Scan ueber SkyBlockPv (2.9.20). Die Mod ist im Test nicht da; die Attrappen haben dieselben oeffentlichen Methoden wie dort ({@code getRawInventory}, {@code getProfile},
 * {@code getId}, {@code getUserId}, {@code isOwnProfile}), denn gelesen wird nur per Reflexion nach diesen Namen.
 */
class PvSacksTest {

    private static final UUID ME = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final String PROFILE = "833f3e3c-aaaa-bbbb-cccc-0123456789ab";

    public static class FakeId {
        private final String value;

        public FakeId(String value) {
            this.value = value;
        }

        @Override
        public String toString() {
            return "ProfileId(id=" + value + ")";
        }
    }

    public static class FakeProfile {
        private final UUID user;

        public FakeProfile(UUID user) {
            this.user = user;
        }

        public Object getId() {
            return new FakeId(PROFILE.toUpperCase());
        }

        public UUID getUserId() {
            return user;
        }

        public boolean isOwnProfile() {
            return false;
        }
    }

    /** Ein Profil ohne getUserId: nur das Kennzeichen "eigenes Profil" */
    public static class FlagProfile {
        public Object getId() {
            return null;
        }

        public boolean isOwnProfile() {
            return true;
        }
    }

    public static class FakeScreen {
        private final Map<String, Long> counts;
        private final Object profile;

        public FakeScreen(Map<String, Long> counts, Object profile) {
            this.counts = counts;
            this.profile = profile;
        }

        public Map<String, Long> getRawInventory() {
            return counts;
        }

        public Object getProfile() {
            return profile;
        }
    }

    public static class NoProfileScreen {
        public Map<String, Long> getRawInventory() {
            return Map.of("COAL", 5L);
        }
    }

    public static class NotAMapScreen {
        public Object getRawInventory() {
            return "not a map";
        }
    }

    private static Map<String, Long> counts() {
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("ENCHANTED_COAL", 2_000L);
        counts.put("ZERO", 0L);
        counts.put("NEGATIVE", -4L);
        return counts;
    }

    // ------------------------------------------------------------------ Lesen

    @Test
    void theOwnProfileIsReadWithItsCountsAndTheCleanedId() {
        Scan scan = PvSacks.read(new FakeScreen(counts(), new FakeProfile(ME)), ME);
        assertNotNull(scan);
        assertTrue(scan.own());
        assertEquals(PROFILE, scan.profileKey(), "klein geschrieben, aus dem Text der Kennung");
        assertEquals(Map.of("ENCHANTED_COAL", 2_000L), scan.counts(), "null und negative fallen weg");
    }

    @Test
    void aProfileOfSomeoneElseIsNotOwn() {
        Scan scan = PvSacks.read(new FakeScreen(counts(), new FakeProfile(UUID.randomUUID())), ME);
        assertNotNull(scan);
        assertFalse(scan.own(), "fremde Profile werden nicht uebernommen");
    }

    @Test
    void withoutAnOwnerTheOwnProfileFlagDecides() {
        Scan scan = PvSacks.read(new FakeScreen(counts(), new FlagProfile()), ME);
        assertNotNull(scan);
        assertTrue(scan.own());
        assertNull(scan.profileKey(), "ohne Kennung gilt das aktuelle Profil");
    }

    @Test
    void withoutAProfileTheScanIsNotOwn() {
        Scan scan = PvSacks.read(new NoProfileScreen(), ME);
        assertNotNull(scan);
        assertFalse(scan.own());
        assertEquals(Map.of("COAL", 5L), scan.counts());
    }

    @Test
    void whenTheCountsAreNoMapNothingIsRead() {
        assertNull(PvSacks.read(new NotAMapScreen(), ME));
    }

    @Test
    void anObjectWithoutTheMethodIsNotRead() {
        assertNull(PvSacks.read("not a screen", ME), "die Namen passen nicht mehr: kein Absturz, nichts gelesen");
    }

    @Test
    void onlyTheRealClassIsTheSacksScreen() {
        assertFalse(PvSacks.isSacksScreen(null));
        assertFalse(PvSacks.isSacksScreen("x"));
        assertFalse(PvSacks.isSacksScreen(new FakeScreen(counts(), null)));
        assertEquals("me.owdding.skyblockpv.screens.windowed.tabs.inventory.SacksScreen", PvSacks.SCREEN);
        assertEquals("skyblockpv", PvSacks.MOD_ID);
    }

    // ------------------------------------------------------------------ Kennung

    @Test
    void theFirstUuidInATextIsFound() {
        assertEquals(PROFILE, PvSacks.uuidIn("ProfileId(id=" + PROFILE.toUpperCase() + ")"));
        assertEquals(PROFILE, PvSacks.uuidIn(PROFILE));
        assertEquals("833f3e3c-aaaa-bbbb-cccc-0123456789ab", PvSacks.uuidIn("833F3E3CAAAABBBBCCCC0123456789AB"), "ohne Striche");
        assertNull(PvSacks.uuidIn("no id here"));
        assertNull(PvSacks.uuidIn(""));
        assertNull(PvSacks.uuidIn(null));
    }

    // ------------------------------------------------------------------ Posten

    @Test
    void theItemsGetTheirNameTheColourOfTheirTierAndTheirIds() {
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("ENCHANTED_COAL", 2_000L);
        counts.put("MYSTERY_ITEM", 3L);
        List<SackOverview.Entry> entries = PvSacks.entriesOf(counts,
                id -> id.equals("ENCHANTED_COAL") ? "Enchanted Coal" : null,
                id -> id.equals("ENCHANTED_COAL") ? "UNCOMMON" : null,
                id -> List.of(id));
        assertEquals(2, entries.size());
        assertEquals("Enchanted Coal", entries.get(0).name());
        assertEquals("§a", entries.get(0).colour());
        assertEquals(2_000L, entries.get(0).amount());
        assertEquals(List.of("ENCHANTED_COAL"), entries.get(0).ids());
        assertEquals("Mystery Item", entries.get(1).name(), "unbekannt: aus der Kennung gemacht");
        assertEquals("§f", entries.get(1).colour());
    }

    @Test
    void gemsOfAllGradesAreOneItemInWholeFine() {
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("ROUGH_RUBY_GEM", 128_000L);
        counts.put("FLAWED_RUBY_GEM", 800L);
        counts.put("FINE_RUBY_GEM", 5L);
        counts.put("ROUGH_JADE_GEM", 6_399L);
        List<SackOverview.Entry> entries = PvSacks.entriesOf(counts, id -> null, id -> null, id -> List.of(id));
        assertEquals(1, entries.size(), "Jade hat weniger als ein Fine");
        SackOverview.Entry ruby = entries.get(0);
        assertEquals("Fine Ruby Gemstone", ruby.name());
        assertEquals("§9", ruby.colour());
        assertEquals(35L, ruby.amount(), "128.000 + 800 x 80 + 5 x 6.400 = 224.000 Rough = 35 Fine");
        assertEquals(List.of("FINE_RUBY_GEM"), ruby.ids());
    }

    @Test
    void theColourFollowsTheTier() {
        assertEquals("§f", PvSacks.colourOfTier("COMMON"));
        assertEquals("§a", PvSacks.colourOfTier("uncommon"));
        assertEquals("§9", PvSacks.colourOfTier("RARE"));
        assertEquals("§5", PvSacks.colourOfTier("EPIC"));
        assertEquals("§6", PvSacks.colourOfTier("LEGENDARY"));
        assertEquals("§d", PvSacks.colourOfTier("MYTHIC"));
        assertEquals("§c", PvSacks.colourOfTier("SPECIAL"));
        assertEquals("§f", PvSacks.colourOfTier(null));
        assertEquals("§f", PvSacks.colourOfTier("SOMETHING_NEW"));
    }

    @Test
    void anIdBecomesAReadableName() {
        assertEquals("Enchanted Raw Salmon", PvSacks.prettify("ENCHANTED_RAW_SALMON"));
        assertEquals("Coal", PvSacks.prettify("COAL"));
        assertEquals("", PvSacks.prettify(""));
        assertEquals("", PvSacks.prettify(null));
    }
}
