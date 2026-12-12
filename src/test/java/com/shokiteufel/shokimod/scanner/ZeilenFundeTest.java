package com.shokiteufel.shokimod.scanner;

import com.shokiteufel.shokimod.scanner.ZeilenFunde.Anspruch;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The families of the lines that report an item with an amount - just as they were in Schiggy's recordings of 09.11. (about nine hours of chat,
 * 68 different templates with an amount and a loot word; all families are here).
 */
class ZeilenFundeTest {

    /** Every simple item is "known"; an enumeration ("A x2 and B") is not - as with the real item list */
    private static final Predicate<String> ALLES = n -> !n.contains(" and ") && !n.contains(", ");
    private static final Predicate<String> NUR_SLOW_AND_GROOVY = Set.of("Slow and Groovy Vinyl")::contains;

    @Test
    void aPestKillLineIsRead() {
        assertEquals(List.of(new Anspruch("Enchanted Wheat", 22)),
                ZeilenFunde.lesen("You received 22x Enchanted Wheat for killing a Field Mouse!", ALLES));
        assertEquals(List.of(new Anspruch("Enchanted Melon Slice", 76)),
                ZeilenFunde.lesen("You received 76x Enchanted Melon Slice for killing an Earthworm!", ALLES));
        assertEquals(List.of(new Anspruch("Overclocker 3000", 1)),
                ZeilenFunde.lesen("You received 1x Overclocker 3000 for killing a Dragonfly!", ALLES));
    }

    @Test
    void aThousandsSeparatorInTheAmountIsRead() {
        assertEquals(List.of(new Anspruch("Enchanted Carrot", 1202)),
                ZeilenFunde.lesen("You received 1,202x Enchanted Carrot for killing a Cricket!", ALLES));
    }

    @Test
    void theHiveLineNamesTwoItemsAndASecondOneWithoutAnAmount() {
        assertEquals(List.of(new Anspruch("Honeycomb", 29), new Anspruch("Enchanted Honeycomb", 1)),
                ZeilenFunde.lesen("HIVE! You found Honeycomb x29 and Enchanted Honeycomb!", ALLES));
    }

    @Test
    void coinsAndShardsAreNotSackGoods() {
        assertEquals(List.of(new Anspruch("Honeycomb", 44)),
                ZeilenFunde.lesen("HIVE! You found Honeycomb x44 and 2,160 Coins!", ALLES));
        assertEquals(List.of(new Anspruch("Honeycomb", 30)),
                ZeilenFunde.lesen("HIVE! You found Honeycomb x30 and Honeybuzz Shard!", ALLES));
        assertTrue(ZeilenFunde.lesen("You caught x3 Honeybuzz Shards!", ALLES).isEmpty());
        assertTrue(ZeilenFunde.lesen("CHARM! You charmed the Ghost and received 3 Ghost Shards!", ALLES).isEmpty(), "the shard path already has it");
    }

    @Test
    void theSafariCaptureNamesAnAnimalAndAShardButNoGood() {
        // Without the exception, "and" split the line into "Bloodbat" and "gained 2x ... Shard", and "Bloodbat" would have become a claim
        assertTrue(ZeilenFunde.lesen("CAPTURE! You caught a Bloodbat and gained 2x Bloodbat Shard! (3)", ALLES).isEmpty());
    }

    @Test
    void powderIsACurrencyNotAnItem() {
        assertTrue(ZeilenFunde.lesen("GRUB! You received 800 ᠅ Mithril Powder from killing a Mithril Grubber!", ALLES).isEmpty());
    }

    @Test
    void aGoodCatchWithTheAmountBehindTheName() {
        assertEquals(List.of(new Anspruch("Sponge", 16)), ZeilenFunde.lesen(" GOOD CATCH! You caught a Sponge x16!", ALLES));
    }

    @Test
    void aPrivateUseSymbolInFrontOfTheShoutDoesNotHideTheLine() {
        // This is how it appears in the capture: before "GOOD CATCH!" there is U+E025
        assertEquals(List.of(new Anspruch("Sponge", 16)), ZeilenFunde.lesen(" GOOD CATCH! You caught a Sponge x16!", ALLES));
    }

    @Test
    void anAdditionalDropOfARat() {
        assertEquals(List.of(new Anspruch("Honey Jar", 1)), ZeilenFunde.lesen("RAT! You dropped an additional Honey Jar!", ALLES));
    }

    @Test
    void anotherPlayersLineIsNeverRead() {
        assertTrue(ZeilenFunde.lesen("[MVP+] TestPlayer has obtained Superboom TNT x2!", ALLES).isEmpty());
        assertTrue(ZeilenFunde.lesen("Party > [MVP+] Someone: You found a Diamond x3!", ALLES).isEmpty());
    }

    @Test
    void linesWithoutAWareAreIgnored() {
        assertTrue(ZeilenFunde.lesen("You earned 108 GEXP from playing SkyBlock!", ALLES).isEmpty());
        assertTrue(ZeilenFunde.lesen("RARE DROP! Volta (+487  Magic Find)", ALLES).isEmpty(), "the drop line has its own path");
        assertTrue(ZeilenFunde.lesen("You released all Pests from Trap #2!", ALLES).isEmpty());
        assertTrue(ZeilenFunde.lesen("", ALLES).isEmpty());
        assertTrue(ZeilenFunde.lesen(null, ALLES).isEmpty());
    }

    @Test
    void aNameWithAndInItIsOneItemWhenTheListKnowsIt() {
        assertEquals(List.of(new Anspruch("Slow and Groovy Vinyl", 1)),
                ZeilenFunde.lesen("You found Slow and Groovy Vinyl!", NUR_SLOW_AND_GROOVY));
    }
}
