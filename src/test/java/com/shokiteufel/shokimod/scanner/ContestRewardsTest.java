package com.shokiteufel.shokimod.scanner;

import java.util.ArrayList;
import java.util.List;

import com.shokiteufel.shokimod.scanner.ContestRewards.Reward;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ContestRewardsTest {

    private static List<Reward> all(String... lines) {
        ContestRewards block = new ContestRewards();
        List<Reward> found = new ArrayList<>();
        for (String line : lines) {
            Reward r = block.read(line, 0L);
            if (r != null) found.add(r);
        }
        return found;
    }

    @Test
    void theRealStarlynBlockIsRead() {
        // latest.log, 15.12., 21:01:45
        assertEquals(List.of(new Reward("Miria's Coupon", 780), new Reward("Desert Whispers", 1749915), new Reward("Forest Essence", 1560),
                        new Reward("Foraging Experience", 1380000), new Reward("Miria's Prize", 3), new Reward("Bits", 6952),
                        new Reward("First-Class Safari Ticket", 17), new Reward("Basic Safari Ticket", 3)),
                all("  STARLYN CONTEST REWARDS CLAIMED", "  REWARDS", "    §7§9Miria's Coupon §8x780", "    §7§8+§61,749,915 Desert Whispers",
                        "    §7§8+§f1,560x §dForest Essence", "    §7§8+§31,380,000 §7Foraging Experience", "    §7§5Miria's Prize §8x3",
                        "    §7§8+§b6,952 Bits", "    §7§8+§e17 §6First-Class Safari Ticket", "    §7§8+§e3 §2Basic Safari Ticket"));
    }

    @Test
    void aSinglePieceHasNoAmount() {
        // Older logs: one prize of the contest, and the farming contest
        assertEquals(List.of(new Reward("Agatha's Coupon", 180), new Reward("Agatha's Prize", 1)),
                all("  STARLYN CONTEST REWARDS CLAIMED", "  REWARDS", "    §7§aAgatha's Coupon §8x180", "    §7§9Agatha's Prize"));
        assertEquals(List.of(new Reward("Jacob's Ticket", 227), new Reward("Overclocker 3000", 1), new Reward("Turbo-Melon I Book", 1)),
                all("  FARMING CONTEST REWARDS CLAIMED", "  REWARDS", "    §7§aJacob's Ticket §8x227", "    §7§6Overclocker 3000", "    §7§81x §9Turbo-Melon I Book"));
    }

    @Test
    void theFirstLineAtTheMarginEndsTheBlock() {
        assertEquals(List.of(new Reward("Miria's Coupon", 5)),
                all("  STARLYN CONTEST REWARDS CLAIMED", "    Miria's Coupon x5", "You caught a Brineling! (52)", "    Miria's Coupon x7"));
    }

    @Test
    void otherRewardListsAreNotTouched() {
        assertEquals(List.of(), all("  UMBER CORPSE LOOT!", "  REWARDS", "    Enchanted Umber x5"));
        assertEquals(List.of(), all("Party > [MVP+] Someone: STARLYN CONTEST REWARDS CLAIMED", "    Miria's Coupon x5"));
    }

    @Test
    void aMuchLaterLineIsNotPartOfIt() {
        ContestRewards block = new ContestRewards();
        block.read("  FARMING CONTEST REWARDS CLAIMED", 0L);
        assertNull(block.read("    Miria's Coupon x5", 3_000_000_000L));
    }

    @Test
    void theSackMessageHalfAMinuteLaterCountsOnlyTheRest() {
        List<Vormerkung> aside = new ArrayList<>(List.of(new Vormerkung("MIRIA_COUPON", 780, 0L, new Object())));
        assertEquals(0, Vormerkung.fuerSack(aside, List.of("MIRIA_COUPON"), 780, 28_000_000_000L, 60_000_000_000L));
        assertEquals(5, Vormerkung.fuerSack(aside, List.of("MIRIA_COUPON"), 5, 28_000_000_000L, 60_000_000_000L));
    }
}
