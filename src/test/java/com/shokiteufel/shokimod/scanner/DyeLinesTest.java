package com.shokiteufel.shokimod.scanner;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DyeLinesTest {
    private static final long SECOND = 1_000_000_000L;
    private final DyeLines lines = new DyeLines();

    @Test
    void theOwnFindCounts() {
        var drop = lines.read("WOW! [MVP+] Fisher found a Periwinkle Dye!", "Fisher", SECOND);
        assertNotNull(drop);
        assertEquals(1, drop.amount());
        assertEquals("DYE_PERIWINKLE", drop.itemIdCandidates().get(0));
    }

    @Test
    void otherPlayersFindsDoNotCount() {
        assertNull(lines.read("WOW! [MVP+] Somebody found a Periwinkle Dye!", "Fisher", SECOND));
        assertNull(lines.read("SUPER WOW! [MVP+] Somebody lootshared an Iceberg Dye!", "Fisher", SECOND));
        assertNull(lines.read("WOW! [MVP+] Somebody found a Periwinkle Dye!", null, SECOND));
        assertNull(lines.read("Party > [MVP+] Fisher: WOW! [MVP+] Fisher found a Periwinkle Dye!", "Fisher", SECOND));
        assertNull(lines.read("WOW! [MVP+] Fisher did NOT find a Periwinkle Dye!", "Fisher", SECOND));
    }

    @Test
    void aSharedDyeCountsThroughItsReceipt() {
        assertNull(lines.read("SUPER WOW! [MVP+] Somebody lootshared an Iceberg Dye!", "Fisher", SECOND));
        assertNotNull(lines.read("LOOT SHARE! Iceberg Dye", "Fisher", SECOND));
    }

    @Test
    void announcementAndReceiptCountOnce() {
        assertNotNull(lines.read("SUPER WOW! [MVP+] Fisher lootshared an Iceberg Dye!", "Fisher", SECOND));
        assertNull(lines.read("LOOT SHARE! Iceberg Dye", "Fisher", 2 * SECOND));
        lines.clear();
        assertNotNull(lines.read("LOOT SHARE! Iceberg Dye", "Fisher", 3 * SECOND));
        assertNull(lines.read("SUPER WOW! [MVP+] Fisher lootshared an Iceberg Dye!", "Fisher", 4 * SECOND));
    }

    @Test
    void twoFindsOfTheSameDyeCountTwice() {
        assertNotNull(lines.read("WOW! Fisher found a Matcha Dye #43!", "Fisher", SECOND));
        assertNotNull(lines.read("WOW! Fisher found a Matcha Dye #44!", "Fisher", 6 * SECOND));
    }

    @Test
    void aDyeIsRecognisedByItsId() {
        assertTrue(DyeLines.isDye(List.of("DYE_PERIWINKLE", "PERIWINKLE_DYE")));
        assertFalse(DyeLines.isDye(List.of("HELIXIS")));
    }
}
