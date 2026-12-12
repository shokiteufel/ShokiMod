package com.shokiteufel.shokimod.paket.kern;

import com.shokiteufel.shokimod.paket.kern.Ereignis.Kurz;
import com.shokiteufel.shokimod.paket.kern.Kern.Abgang;
import com.shokiteufel.shokimod.paket.kern.Kern.Ursache;
import com.shokiteufel.shokimod.paket.kern.Kern.Zugang;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Scenarios from the recording {@code verkehr-20261107-222043-927}: Ender Chest test (seq 10 078 274 to 10 108 993, container 5),
 * purchase at the Lumber Merchant (seq 8 770 823 to 8 770 901, container 1), mob drops (Zombie #708), island sample (potato).
 */
class KernTest {
    private static final int ENDER = 5;
    private Kern kern;
    private List<Zugang> zugaenge;
    private List<Abgang> abgaenge;

    @BeforeEach
    void aufbauen() {
        kern = new Kern();
        zugaenge = new ArrayList<>();
        abgaenge = new ArrayList<>();
        kern.hoeren(new Kern.Hoerer() {
            @Override
            public void zugang(Zugang z) {
                zugaenge.add(z);
            }

            @Override
            public void abgang(Abgang a) {
                abgaenge.add(a);
            }
        });
    }

    // ------------------------------------------------------------------ Helpers

    private static Stapel ware(String id, String vanilla, String name, int menge, String uuid) {
        return new Stapel(id, vanilla, name, menge, uuid);
    }

    private static Stapel fleisch(int menge) {
        return ware("ROTTEN_FLESH", "minecraft:rotten_flesh", "Rotten Flesh", menge, null);
    }

    private static Stapel revenant(int menge) {
        return ware("REVENANT_FLESH", "minecraft:rotten_flesh", "Revenant Flesh", menge, null);
    }

    private static Stapel schwert(String uuid) {
        return ware("EARTH_SWORD", "minecraft:stone_sword", "Legendary Earthen Blade", 1, uuid);
    }

    private static List<Stapel> leer(int n) {
        return new ArrayList<>(Collections.nCopies(n, Stapel.LEER));
    }

    /** Container 0 with the given slots (rest empty) as the starting state. */
    private void inventarSetzen(long nr, Map<Integer, Stapel> plaetze) {
        List<Stapel> l = leer(Kern.PLAETZE);
        plaetze.forEach(l::set);
        kern.bei(new Ereignis.Welt(nr));
        kern.bei(new Ereignis.Inhalt(nr + 1, 0, l));
        zugaenge.clear();
        abgaenge.clear();
    }

    /**
     * Menu with 90 slots (54 menu, 36 player): first all slots individually, then the complete contents, as Hypixel does when opening it.
     * {@code teil} = contents of the menu, {@code spieler} = slots 0 to 35 of the player part.
     */
    private void menueOeffnen(long nr, int id, Map<Integer, Stapel> teil, Map<Integer, Stapel> spieler) {
        kern.bei(new Ereignis.MenueAuf(nr, id, "Menue"));
        List<Stapel> l = leer(90);
        teil.forEach(l::set);
        spieler.forEach((idx, s) -> l.set(54 + idx, s));
        for (int i = 0; i < 90; i++) {
            kern.bei(new Ereignis.Platz(nr + 1, id, i, l.get(i)));
        }
        kern.bei(new Ereignis.Inhalt(nr + 2, id, l));
    }

    private Zugang einziger() {
        assertEquals(1, zugaenge.size(), () -> "expected exactly one addition, seen: " + zugaenge);
        return zugaenge.get(0);
    }

    // ------------------------------------------------------------------ Ender Chest case

    @Test
    void wordlessMobDropWhileEnderChestIsOpenIsAMobDrop() {
        inventarSetzen(10_078_000L, Map.of(39, fleisch(12)));
        menueOeffnen(10_078_274L, ENDER, Map.of(), Map.of(30, fleisch(12)));
        assertTrue(zugaenge.isEmpty(), "opening and complete contents are not an addition");

        kern.bei(new Ereignis.MobTod(10_079_408L, 9255));
        // menu slot 85 = player part index 31 = hotbar slot 4 = container 0 slot 40
        kern.bei(new Ereignis.Platz(10_079_416L, ENDER, 85, revenant(3)));

        Zugang z = einziger();
        assertEquals(Ursache.MOB_DROP, z.ursache());
        assertEquals("REVENANT_FLESH", z.id());
        assertEquals(3, z.menge());
        assertEquals(ENDER, z.container());
        assertEquals(40, z.platz());
    }

    @Test
    void closingAndTheContainerZeroUpdateAfterwardsAddsNothing() {
        inventarSetzen(10_078_000L, Map.of());
        menueOeffnen(10_078_274L, ENDER, Map.of(), Map.of());
        kern.bei(new Ereignis.MobTod(10_079_408L, 9255));
        kern.bei(new Ereignis.Platz(10_079_416L, ENDER, 85, revenant(3)));
        assertEquals(1, zugaenge.size());

        kern.bei(new Ereignis.MenueZu(10_079_900L, ENDER));
        // 800 packets later the same again via container 0
        kern.bei(new Ereignis.Platz(10_080_216L, 0, 40, revenant(3)));
        assertEquals(1, zugaenge.size(), "no second addition on resync");
    }

    @Test
    void anotherStackGrowingCountsOnlyTheDifference() {
        inventarSetzen(10_078_000L, Map.of(39, fleisch(12)));
        menueOeffnen(10_078_274L, ENDER, Map.of(), Map.of(30, fleisch(12)));
        kern.bei(new Ereignis.MobTod(10_079_408L, 9255));
        // menu slot 84 = index 30 = container 0 slot 39
        kern.bei(new Ereignis.Platz(10_079_416L, ENDER, 84, fleisch(15)));
        Zugang z = einziger();
        assertEquals(Ursache.MOB_DROP, z.ursache());
        assertEquals(3, z.menge());
    }

    @Test
    void shiftClicksMoveItemsWithTheirIdentityAndAreNoGain() {
        inventarSetzen(10_078_000L, Map.of());
        menueOeffnen(10_078_274L, ENDER, Map.of(50, schwert("U-1")), Map.of());

        // Shift click: slot 50 empty, hotbar slot 88 (index 34 = container 0 slot 43) filled; the server does not respond
        kern.bei(new Ereignis.Klick(10_078_500L, ENDER, 50, "QUICK_MOVE",
                Map.of(50, Kurz.LEER, 88, new Kurz("minecraft:stone_sword", 1)), Kurz.LEER));
        assertEquals(1, zugaenge.size());
        assertEquals(Ursache.UMZUG, zugaenge.get(0).ursache());
        assertEquals("U-1", kern.inventar(43).uuid(), "the identity moves along");
        assertTrue(kern.imBesitz("U-1"));

        // Close, then the full stack via container 0: equal to the mirror, so nothing new
        zugaenge.clear();
        kern.bei(new Ereignis.MenueZu(10_078_900L, ENDER));
        kern.bei(new Ereignis.Platz(10_079_700L, 0, 43, schwert("U-1")));
        assertTrue(zugaenge.isEmpty());
    }

    @Test
    void mobDropAfterShiftClicksFarEarlierIsStillAMobDrop() {
        inventarSetzen(10_078_000L, Map.of());
        menueOeffnen(10_078_274L, ENDER, Map.of(50, schwert("U-1")), Map.of());
        kern.bei(new Ereignis.Klick(10_078_500L, ENDER, 50, "QUICK_MOVE",
                Map.of(50, Kurz.LEER, 88, new Kurz("minecraft:stone_sword", 1)), Kurz.LEER));
        zugaenge.clear();
        kern.bei(new Ereignis.MobTod(10_079_408L, 9255));
        kern.bei(new Ereignis.Platz(10_079_416L, ENDER, 85, revenant(3)));
        assertEquals(Ursache.MOB_DROP, einziger().ursache());
    }

    // ------------------------------------------------------------------ Purchase

    @Test
    void purchaseIsExplainedByClickAndChatAndNeverAMobDrop() {
        inventarSetzen(8_769_000L, Map.of());
        Stapel angebot = ware("WOOD_AXE", "minecraft:wooden_axe", "Wooden Axe", 1, null);
        menueOeffnen(8_769_547L, 1, Map.of(30, angebot), Map.of());
        // Purchase click: PICKUP on slot 30, the client predicts: slot empty, cursor = axe
        kern.bei(new Ereignis.Klick(8_770_823L, 1, 30, "PICKUP", Map.of(30, Kurz.LEER), new Kurz("minecraft:wooden_axe", 1)));
        kern.bei(new Ereignis.Chat(8_770_896L, "You bought Wooden Axe!"));
        kern.bei(new Ereignis.Platz(8_770_901L, 1, 83, ware("WOOD_AXE", "minecraft:wooden_axe", "Wooden Axe", 1, "U-AXE")));

        Zugang z = einziger();
        assertEquals(Ursache.KAUF, z.ursache());
        assertEquals(78, kern.klickFenster(), "the measured window stays");
    }

    @Test
    void purchaseWhileAMobDiesIsStillAPurchaseBecauseTheNameMatches() {
        inventarSetzen(8_769_000L, Map.of());
        Stapel angebot = ware("WOOD_AXE", "minecraft:wooden_axe", "Wooden Axe", 1, null);
        menueOeffnen(8_769_547L, 1, Map.of(30, angebot), Map.of());
        kern.bei(new Ereignis.Klick(8_770_823L, 1, 30, "PICKUP", Map.of(30, Kurz.LEER), new Kurz("minecraft:wooden_axe", 1)));
        kern.bei(new Ereignis.MobTod(8_770_890L, 77));
        kern.bei(new Ereignis.Chat(8_770_896L, "You bought Wooden Axe!"));
        kern.bei(new Ereignis.Platz(8_770_901L, 1, 83, ware("WOOD_AXE", "minecraft:wooden_axe", "Wooden Axe", 1, "U-AXE")));
        assertEquals(Ursache.KAUF, einziger().ursache());
    }

    @Test
    void purchaseSlowerThanTheWindowIsStillAPurchaseAndWidensTheWindow() {
        inventarSetzen(1L, Map.of());
        Stapel angebot = ware("WOOD_AXE", "minecraft:wooden_axe", "Wooden Axe", 1, null);
        menueOeffnen(10L, 1, Map.of(30, angebot), Map.of());
        kern.bei(new Ereignis.Klick(1_000L, 1, 30, "PICKUP", Map.of(30, Kurz.LEER), new Kurz("minecraft:wooden_axe", 1)));
        kern.bei(new Ereignis.Chat(1_150L, "You bought Wooden Axe!"));
        kern.bei(new Ereignis.Platz(1_200L, 1, 83, ware("WOOD_AXE", "minecraft:wooden_axe", "Wooden Axe", 1, "U-AXE")));
        assertEquals(Ursache.KAUF, einziger().ursache());
        assertEquals(200, kern.klickFenster());
    }

    @Test
    void answerToAClickWithoutChatIsAClickAnswerWhenTheItemMatchesTheClickedSlot() {
        inventarSetzen(1L, Map.of());
        Stapel angebot = ware("WOOD_AXE", "minecraft:wooden_axe", "Wooden Axe", 1, null);
        menueOeffnen(10L, 1, Map.of(30, angebot), Map.of());
        kern.bei(new Ereignis.Klick(1_000L, 1, 30, "PICKUP", Map.of(30, Kurz.LEER), new Kurz("minecraft:wooden_axe", 1)));
        kern.bei(new Ereignis.MobTod(1_040L, 77));
        kern.bei(new Ereignis.Platz(1_050L, 1, 83, ware("WOOD_AXE", "minecraft:wooden_axe", "Wooden Axe", 1, "U-AXE")));
        assertEquals(Ursache.KLICK_ANTWORT, einziger().ursache(), "item matches the clicked slot: no mob drop, not ambiguous either");
    }

    // ------------------------------------------------------------------ Ambiguity and missing evidence

    @Test
    void mobDeathAndAClickThatDoesNotExplainTheItemAreAmbiguous() {
        inventarSetzen(1L, Map.of());
        menueOeffnen(10L, ENDER, Map.of(50, schwert("U-1")), Map.of());
        kern.bei(new Ereignis.Klick(1_000L, ENDER, 50, "PICKUP", Map.of(50, Kurz.LEER), new Kurz("minecraft:stone_sword", 1)));
        kern.bei(new Ereignis.MobTod(1_020L, 9255));
        kern.bei(new Ereignis.Platz(1_030L, ENDER, 85, revenant(3)));
        assertEquals(Ursache.MEHRDEUTIG, einziger().ursache());
    }

    @Test
    void twoMobDeathsInTheWindowAreAmbiguousButTheSameMobTwiceIsOne() {
        inventarSetzen(1L, Map.of());
        menueOeffnen(10L, ENDER, Map.of(), Map.of());
        kern.bei(new Ereignis.MobTod(1_000L, 9255));
        kern.bei(new Ereignis.MobTod(1_005L, 9300));
        kern.bei(new Ereignis.Platz(1_010L, ENDER, 85, revenant(3)));
        assertEquals(Ursache.MEHRERE_TODE, einziger().ursache(), "the server gave it, which mob remains open");

        zugaenge.clear();
        kern.bei(new Ereignis.MobTod(2_000L, 9255));
        kern.bei(new Ereignis.MobTod(2_005L, 9255));
        kern.bei(new Ereignis.Platz(2_010L, ENDER, 86, revenant(1)));
        assertEquals(Ursache.MOB_DROP, einziger().ursache());
    }

    @Test
    void withoutAnyEvidenceTheSourceIsUnknownAndADeathOutsideTheWindowIsNoEvidence() {
        inventarSetzen(1L, Map.of());
        menueOeffnen(10L, ENDER, Map.of(), Map.of());
        kern.bei(new Ereignis.Platz(1_000L, ENDER, 85, revenant(3)));
        assertEquals(Ursache.UNBEKANNT, einziger().ursache());

        zugaenge.clear();
        kern.bei(new Ereignis.MobTod(2_000L, 9255));
        kern.bei(new Ereignis.Platz(2_000L + Kern.TOD_FENSTER_STANDARD + 1, ENDER, 86, revenant(1)));
        assertEquals(Ursache.UNBEKANNT, einziger().ursache());
    }

    @Test
    void menuPartUpdatesAreNotInventoryGains() {
        inventarSetzen(1L, Map.of());
        menueOeffnen(10L, ENDER, Map.of(), Map.of());
        kern.bei(new Ereignis.MobTod(1_000L, 9255));
        kern.bei(new Ereignis.Platz(1_005L, ENDER, 10, revenant(3)));
        assertTrue(zugaenge.isEmpty(), "slot 10 is Ender Chest contents");
    }

    // ------------------------------------------------------------------ Without a menu (container 0)

    @Test
    void mobDropWithoutAMenuHasTheSameChain() {
        inventarSetzen(2_279_000L, Map.of());
        kern.bei(new Ereignis.MobTod(2_300_000L, 708));
        kern.bei(new Ereignis.Platz(2_300_003L, 0, 22, ware("FESTERING_FLY", "minecraft:spider_eye", "Festering Fly", 1, null)));
        kern.bei(new Ereignis.Platz(2_300_006L, 0, 23, ware("LAPIS_ARMOR_HELMET", "minecraft:sea_lantern", "Lapis Armor Helmet", 1, "U-HELM")));
        assertEquals(2, zugaenge.size());
        assertEquals(Ursache.MOB_DROP, zugaenge.get(0).ursache());
        assertEquals(Ursache.MOB_DROP, zugaenge.get(1).ursache());
        assertEquals(0, zugaenge.get(0).container());
    }

    @Test
    void ownPickupJustBeforeIsPickedUpAndAThrownStackComingBackIsAReturn() {
        // Island: 2 potatoes in slot 38, one thrown away (THROW button 0), picked up again
        inventarSetzen(2_200_000L, Map.of(38, ware("POTATO", "minecraft:potato", "Potato", 2, null)));
        kern.bei(new Ereignis.Klick(2_227_670L, 0, 38, "THROW", Map.of(38, new Kurz("minecraft:potato", 1)), Kurz.LEER));
        assertEquals(1, abgaenge.size());
        assertEquals(Ursache.WURF, abgaenge.get(0).ursache());
        kern.bei(new Ereignis.ItemEntity(2_227_680L, 5000));
        kern.bei(new Ereignis.Platz(2_227_690L, 0, 38, ware("POTATO", "minecraft:potato", "Potato", 1, null))); // Response from the server, equal to the mirror
        assertTrue(zugaenge.isEmpty());

        kern.bei(new Ereignis.Aufsammeln(2_229_702L, 5000));
        kern.bei(new Ereignis.Platz(2_229_704L, 0, 38, ware("POTATO", "minecraft:potato", "Potato", 2, null)));
        assertEquals(Ursache.RUECKKEHR, einziger().ursache());
    }

    @Test
    void aFloorItemPickedUpWithoutOurThrowIsPickedUp() {
        inventarSetzen(1L, Map.of());
        kern.bei(new Ereignis.Aufsammeln(1_000L, 777));
        kern.bei(new Ereignis.Platz(1_002L, 0, 12, ware("POTATO", "minecraft:potato", "Potato", 1, null)));
        assertEquals(Ursache.AUFGESAMMELT, einziger().ursache());
    }

    // ------------------------------------------------------------------ Identity instead of counting

    @Test
    void armourSwapInEitherOrderIsNeverAFind() {
        // Helmet with uuid sits in armor slot 5; Hypixel splits the swap into two packets, sometimes a second apart
        Stapel helm = ware("HELM", "minecraft:diamond_helmet", "Helm", 1, "U-H");
        inventarSetzen(1L, Map.of(5, helm));
        kern.bei(new Ereignis.Platz(100L, 0, 12, helm));        // first the inventory, the armor slot still has it
        kern.bei(new Ereignis.Platz(900L, 0, 5, Stapel.LEER));  // then the armor slot
        assertEquals(1, zugaenge.size());
        assertEquals(Ursache.UMZUG, zugaenge.get(0).ursache());
        assertEquals(Ursache.UMZUG, abgaenge.get(abgaenge.size() - 1).ursache());

        zugaenge.clear();
        abgaenge.clear();
        // the other way around: first the armor slot, then the inventory
        kern.bei(new Ereignis.Platz(2_000L, 0, 5, helm));
        kern.bei(new Ereignis.Platz(2_100L, 0, 12, Stapel.LEER));
        zugaenge.clear();
        kern.bei(new Ereignis.Platz(2_200L, 0, 13, helm));
        assertTrue(zugaenge.stream().noneMatch(z -> z.ursache() == Ursache.MOB_DROP || z.ursache() == Ursache.UNBEKANNT));
    }

    @Test
    void anItemWithAKnownUuidComingBackLaterIsAReturnNotAFind() {
        inventarSetzen(1L, Map.of(12, schwert("U-1")));
        kern.bei(new Ereignis.Platz(100L, 0, 12, Stapel.LEER));   // gone
        kern.bei(new Ereignis.MobTod(5_000L, 1));
        kern.bei(new Ereignis.Platz(5_005L, 0, 14, schwert("U-1"))); // back years later, even with a mob death before it
        assertEquals(Ursache.RUECKKEHR, einziger().ursache());
    }

    @Test
    void anUnclearIdentityFromAPredictionIsReplacedByTheFullStackWithoutAGain() {
        inventarSetzen(1L, Map.of());
        menueOeffnen(10L, ENDER, Map.of(), Map.of());
        // A click fills slot 85 with an item whose source the core does not know (only vanilla ID and amount)
        kern.bei(new Ereignis.Klick(1_000L, ENDER, 60, "PICKUP", Map.of(85, new Kurz("minecraft:paper", 2)), Kurz.LEER));
        assertTrue(zugaenge.isEmpty(), "unclear goods never count");
        kern.bei(new Ereignis.Platz(1_500L, ENDER, 85, ware("PAPER_X", "minecraft:paper", "Paper X", 2, null)));
        assertTrue(zugaenge.isEmpty());
        assertEquals("PAPER_X", kern.inventar(40).id());
    }

    // ------------------------------------------------------------------ World and display slot

    @Test
    void theFirstCompleteInventoryAfterANewWorldIsABaselineNotAGain() {
        List<Stapel> l = leer(Kern.PLAETZE);
        l.set(9, fleisch(30));
        l.set(10, schwert("U-1"));
        kern.bei(new Ereignis.Welt(1L));
        kern.bei(new Ereignis.Inhalt(2L, 0, l));
        assertTrue(zugaenge.isEmpty());
        // a later complete contents with one difference is a resync, not a find
        List<Stapel> l2 = new ArrayList<>(l);
        l2.set(11, revenant(5));
        kern.bei(new Ereignis.Inhalt(500L, 0, l2));
        assertEquals(Ursache.RESYNC, einziger().ursache());
    }

    @Test
    void theDisplaySlotNeverCounts() {
        inventarSetzen(1L, Map.of());
        kern.bei(new Ereignis.MobTod(100L, 1));
        kern.bei(new Ereignis.Platz(105L, 0, 44, ware("SOMETHING", "minecraft:nether_star", "Menu", 1, null)));
        assertFalse(zugaenge.stream().anyMatch(z -> "SOMETHING".equals(z.id())));
    }

    /** The server constantly resends the worn armor, alternating between full (with uuid) and shortened (without): never a find. */
    @Test
    void wornArmourNeverCountsWhenTheServerResendsItInTwoVersions() {
        Stapel voll = ware("MAGMA_LORD_CHESTPLATE", "minecraft:leather_chestplate", "Festive Magma Lord Chestplate", 1,
                "5f6c2bf6-933e-437c-8f20-7bbbc5593f32");
        Stapel gekuerzt = ware("MAGMA_LORD_CHESTPLATE", "minecraft:leather_chestplate", null, 1, null);
        inventarSetzen(1L, Map.of(6, voll));
        long nr = 100L;
        for (int i = 0; i < 60; i++) {
            kern.bei(new Ereignis.Platz(nr++, 0, 6, gekuerzt));
            kern.bei(new Ereignis.Platz(nr++, 0, 6, voll));
        }
        assertFalse(zugaenge.isEmpty(), "the core sees the swap (otherwise the test checks nothing)");
        assertTrue(zugaenge.stream().noneMatch(FundRegel::istFund), () -> "armor must never be a find, seen: " + zugaenge);
    }

    /** A mob death shortly before turned the resending of the armor into a "mob drop" (while fishing something is constantly dying). */
    @Test
    void wornArmourResentRightAfterAMobDeathIsNoMobDrop() {
        Stapel voll = ware("MAGMA_LORD_BOOTS", "minecraft:leather_boots", "Festive Magma Lord Boots", 1, "378bfd79-d81a-4ebb-b587-b87db6036322");
        Stapel gekuerzt = ware("MAGMA_LORD_BOOTS", "minecraft:leather_boots", null, 1, null);
        inventarSetzen(1L, Map.of(8, voll));
        kern.bei(new Ereignis.MobTod(100L, 7));
        kern.bei(new Ereignis.Platz(105L, 0, 8, gekuerzt));
        assertFalse(zugaenge.isEmpty(), "the core sees the swap (otherwise the test checks nothing)");
        assertTrue(zugaenge.stream().noneMatch(FundRegel::istFund), () -> "armor must never be a find, seen: " + zugaenge);
    }

    @Test
    void armourPutOnOrSwappedByTheServerIsNoFindOnAnyOfTheFourSlots() {
        inventarSetzen(1L, Map.of());
        long nr = 100L;
        String[] vanilla = {"minecraft:player_head", "minecraft:leather_chestplate", "minecraft:leather_leggings", "minecraft:leather_boots"};
        for (int slot = 5; slot <= 8; slot++) {
            // no mob death, no click before it: in any other slot this would be "server (source unknown)" and therefore a find
            kern.bei(new Ereignis.Platz(nr++, 0, slot, ware("INFERNAL_CRIMSON_PIECE_" + slot, vanilla[slot - 5], "Infernal Crimson", 1, "uuid-" + slot)));
            kern.bei(new Ereignis.Platz(nr++, 0, slot, ware("SORROW_PIECE_" + slot, vanilla[slot - 5], "Sorrow", 1, "uuid-s" + slot)));
            kern.bei(new Ereignis.Platz(nr++, 0, slot, Stapel.LEER));
        }
        assertFalse(zugaenge.isEmpty(), "the core sees the swaps (otherwise the test checks nothing)");
        assertTrue(zugaenge.stream().noneMatch(FundRegel::istFund), () -> "armor must never be a find, seen: " + zugaenge);
    }

    @Test
    void anItemNextToTheArmourSlotsStillCounts() {
        // Cross-check: the fix only applies to 5 to 8, slot 9 (first main slot) remains a normal slot
        inventarSetzen(1L, Map.of());
        kern.bei(new Ereignis.MobTod(100L, 1));
        kern.bei(new Ereignis.Platz(105L, 0, 9, fleisch(2)));
        assertEquals(Ursache.MOB_DROP, einziger().ursache());
        assertEquals(9, einziger().platz());
        assertTrue(FundRegel.istFund(einziger()), "a mob drop in a main slot remains a find");
    }

    @Test
    void thePlayerPartOfAMenuMapsOntoTheContainerZeroNumbers() {
        assertEquals(9, Kern.invPlatz(0));
        assertEquals(35, Kern.invPlatz(26));
        assertEquals(36, Kern.invPlatz(27));
        assertEquals(44, Kern.invPlatz(35));
    }

    // ------------------------------------------------------------------ Command, menu number, removal account

    @Test
    void anOwnCommandExplainsTheAnswerLikeAClickAndAMobDeathMakesItAmbiguous() {
        inventarSetzen(1L, Map.of());
        kern.bei(new Ereignis.Befehl(1_000L));
        kern.bei(new Ereignis.Platz(1_010L, 0, 12, ware("COBBLESTONE", "minecraft:cobblestone", "Cobblestone", 64, null)));
        assertEquals(Ursache.KLICK_ANTWORT, einziger().ursache(), "e.g. /gfs gets goods from the sack");

        zugaenge.clear();
        kern.bei(new Ereignis.Befehl(5_000L));
        kern.bei(new Ereignis.MobTod(5_005L, 77));
        kern.bei(new Ereignis.Platz(5_010L, 0, 13, ware("COBBLESTONE", "minecraft:cobblestone", "Cobblestone", 64, null)));
        assertEquals(Ursache.MEHRDEUTIG, einziger().ursache());
    }

    @Test
    void containerZeroUpdatesWhileAMenuIsOpenCarryTheMenuNumber() {
        inventarSetzen(1L, Map.of());
        menueOeffnen(10L, ENDER, Map.of(), Map.of());
        kern.bei(new Ereignis.MobTod(1_000L, 9255));
        kern.bei(new Ereignis.Platz(1_005L, 0, 12, revenant(1)));
        assertEquals(ENDER, einziger().container(), "menu open means container not equal to 0");
    }

    @Test
    void whatLeftTheInventoryIsCreditedAndASackMessageDrawsFromIt() {
        inventarSetzen(1L, Map.of(12, ware("RAW_FISH", "minecraft:cod", "Raw Fish", 5, null)));
        kern.uhr(1_000_000_000L);
        kern.bei(new Ereignis.Platz(100L, 0, 12, Stapel.LEER)); // the server puts the catch into the sack: removal without any step of your own
        assertEquals(1, abgaenge.size());
        assertEquals(Ursache.UNBEKANNT, abgaenge.get(0).ursache());

        kern.uhr(4_000_000_000L);
        assertEquals(2, kern.abgangAbziehen("RAW_FISH", 7, 5_000_000_000L), "5 came from the inventory, 2 went straight into the sack");
        assertEquals(3, kern.abgangAbziehen("RAW_FISH", 3, 5_000_000_000L), "the same item counts only once");
    }

    @Test
    void shardsPutIntoASackByAClickInAMenuAreCreditedAndTheSackMessageDrawsFromThem() {
        // Schiggy 09.11., 18:39: 36 Snoozling shards from the Bazaar, 12 used up, the remaining 24 stored by click in a menu
        Stapel shards = ware("SNOOZLING", "minecraft:player_head", "Snoozling Shard", 24, null);
        inventarSetzen(1L, Map.of(37, shards));
        menueOeffnen(10L, 1, Map.of(), Map.of(28, shards));
        kern.uhr(1_000_000_000L);
        kern.bei(new Ereignis.Klick(1_000L, 1, 82, "QUICK_MOVE", Map.of(82, Kurz.LEER), Kurz.LEER));
        kern.bei(new Ereignis.Platz(1_032L, 1, 82, Stapel.LEER));
        assertEquals(1, abgaenge.size(), () -> "seen: " + abgaenge);
        assertEquals(24, abgaenge.get(0).menge());

        kern.uhr(3_000_000_000L);
        assertEquals(0, kern.abgangAbziehen("SNOOZLING", 24, 5_000_000_000L), "the stored 24 are not a find");
    }

    @Test
    void aDepositByHandCountsForAMinuteEvenWhenTheWindowOfTheMessageIsShort() {
        Stapel shards = ware("SNOOZLING", "minecraft:player_head", "Snoozling Shard", 24, null);
        inventarSetzen(1L, Map.of(37, shards));
        menueOeffnen(10L, 1, Map.of(), Map.of(28, shards));
        kern.uhr(1_000_000_000L);
        kern.bei(new Ereignis.Klick(1_000L, 1, 82, "QUICK_MOVE", Map.of(82, Kurz.LEER), Kurz.LEER));
        kern.bei(new Ereignis.Platz(1_032L, 1, 82, Stapel.LEER));

        kern.uhr(21_000_000_000L);
        assertEquals(24, kern.abgangAbziehen("SNOOZLING", 24, 5_000_000_000L), "20 s old with a window of 5 s: the message's account does not apply");
        assertEquals(0, kern.eigeneAbgangAbziehen("SNOOZLING", 24, 60_000_000_000L), "storing by hand counts for one minute");
        assertEquals(24, kern.eigeneAbgangAbziehen("SNOOZLING", 24, 60_000_000_000L), "the same 24 do not count twice");
    }

    @Test
    void whatWasMovedInTheInventoryOrThrownIsNoDepositByHand() {
        // without an open menu a removal is not storing by hand (the server puts it into the sack itself, or you move stacks around)
        inventarSetzen(1L, Map.of(12, ware("RAW_FISH", "minecraft:cod", "Raw Fish", 5, null)));
        kern.uhr(1_000_000_000L);
        kern.bei(new Ereignis.Platz(100L, 0, 12, Stapel.LEER));
        assertEquals(5, kern.eigeneAbgangAbziehen("RAW_FISH", 5, 60_000_000_000L));
    }

    @Test
    void anOutflowOlderThanTheWindowOfTheMessageIsNotUsed() {
        inventarSetzen(1L, Map.of(12, ware("RAW_FISH", "minecraft:cod", "Raw Fish", 5, null)));
        kern.uhr(1_000_000_000L);
        kern.bei(new Ereignis.Platz(100L, 0, 12, Stapel.LEER));
        kern.uhr(10_000_000_000L);
        assertEquals(5, kern.abgangAbziehen("RAW_FISH", 5, 5_000_000_000L), "9 s old with a window of 5 s");
    }

    @Test
    void whatCameIntoTheInventoryByAnOwnStepIsCreditedAndARemovedLineDrawsFromIt() {
        inventarSetzen(1L, Map.of());
        kern.uhr(1_000_000_000L);
        kern.bei(new Ereignis.Befehl(100L)); // /gfs: the bait moves from the sack into the inventory
        kern.bei(new Ereignis.Platz(104L, 0, 12, ware("BLESSED_BAIT", "minecraft:lime_dye", "Blessed Bait", 10, null)));
        assertEquals(Ursache.KLICK_ANTWORT, einziger().ursache());

        kern.uhr(4_000_000_000L);
        assertEquals(20, kern.zugangAbziehen("BLESSED_BAIT", 30, 5_000_000_000L), "10 were fetched, 20 used up while fishing");
        assertEquals(5, kern.zugangAbziehen("BLESSED_BAIT", 5, 5_000_000_000L), "the same item counts only once");
    }

    @Test
    void anIntakeOlderThanTheWindowOfTheMessageIsNotUsed() {
        inventarSetzen(1L, Map.of());
        kern.uhr(1_000_000_000L);
        kern.bei(new Ereignis.Befehl(100L));
        kern.bei(new Ereignis.Platz(104L, 0, 12, ware("BLESSED_BAIT", "minecraft:lime_dye", "Blessed Bait", 10, null)));
        kern.uhr(10_000_000_000L);
        assertEquals(10, kern.zugangAbziehen("BLESSED_BAIT", 10, 5_000_000_000L), "9 s old with a window of 5 s");
    }

    @Test
    void aMobDropIsNotCreditedAsMovedIn() {
        inventarSetzen(1L, Map.of());
        kern.uhr(1_000_000_000L);
        kern.bei(new Ereignis.MobTod(1_000L, 9255));
        kern.bei(new Ereignis.Platz(1_005L, 0, 12, revenant(1)));
        assertEquals(Ursache.MOB_DROP, einziger().ursache());
        assertEquals(1, kern.zugangAbziehen("REVENANT_FLESH", 1, 10_000_000_000L), "a drop did not come from a sack");
    }

    @Test
    void throwsAndResyncsAreNotCreditedBecauseTheyDoNotGoToASack() {
        inventarSetzen(1L, Map.of(38, ware("POTATO", "minecraft:potato", "Potato", 2, null)));
        kern.uhr(1_000_000_000L);
        kern.bei(new Ereignis.Klick(10L, 0, 38, "THROW", Map.of(38, new Kurz("minecraft:potato", 1)), Kurz.LEER));
        assertEquals(Ursache.WURF, abgaenge.get(0).ursache());
        assertEquals(1, kern.abgangAbziehen("POTATO", 1, 10_000_000_000L), "a throw does not go into a sack");

        // a complete contents that lacks the rest: resync, not a sack either
        kern.bei(new Ereignis.Inhalt(500L, 0, leer(Kern.PLAETZE)));
        assertEquals(Ursache.RESYNC, abgaenge.get(abgaenge.size() - 1).ursache());
        assertEquals(1, kern.abgangAbziehen("POTATO", 1, 10_000_000_000L));
    }

    // ------------------------------------------------------------------ Decorations on the island (recording Schiggy 09.11., 11:55)

    private static Stapel torte() {
        return ware("CHOCOLATE_CENTURY_CAKE", "minecraft:player_head", "Chocolate Century Cake", 1, null);
    }

    @Test
    void aDecorationTakenBackFromTheIslandIsAReturnAndNeverAFind() {
        // Chat "removed" 10 packets before the slot update, as on 09.11. (seq 1 044 157 and 1 044 167); no pickup, no click, no mob death
        inventarSetzen(1_044_000L, Map.of());
        kern.bei(new Ereignis.Chat(1_044_157L, "You removed a Chocolate Century Cake. (19/20)"));
        kern.bei(new Ereignis.Platz(1_044_167L, 0, 41, torte()));

        Zugang z = einziger();
        assertEquals(Ursache.RUECKKEHR, z.ursache());
        assertFalse(FundRegel.istFund(z), "your own decoration item is not a gain");
    }

    @Test
    void theRemovedLineExplainsOnlyOneArrival() {
        inventarSetzen(1L, Map.of());
        kern.bei(new Ereignis.Chat(1_000L, "You removed a Chocolate Century Cake. (19/20)"));
        kern.bei(new Ereignis.Platz(1_005L, 0, 41, torte()));
        kern.bei(new Ereignis.Platz(1_010L, 0, 42, ware("SOMETHING_ELSE", "minecraft:stone", "Chocolate Century Cake", 1, null)));
        assertEquals(2, zugaenge.size());
        assertEquals(Ursache.RUECKKEHR, zugaenge.get(0).ursache());
        assertEquals(Ursache.UNBEKANNT, zugaenge.get(1).ursache(), "a second addition no longer has any evidence");
    }

    @Test
    void aRemovedLineOfAnotherItemOrFarBeforeIsNoEvidence() {
        inventarSetzen(1L, Map.of());
        kern.bei(new Ereignis.Chat(1_000L, "You removed a Chocolate Century Cake. (19/20)"));
        kern.bei(new Ereignis.Platz(1_005L, 0, 41, ware("DIAMOND_THING", "minecraft:diamond", "Shiny Diamond Thing", 1, null)));
        assertEquals(Ursache.UNBEKANNT, einziger().ursache(), "different name");

        zugaenge.clear();
        kern.bei(new Ereignis.Chat(2_000L, "You removed a Chocolate Century Cake. (18/20)"));
        kern.bei(new Ereignis.Platz(2_000L + Kern.ENTFERNEN_FENSTER_STANDARD + 1, 0, 42, torte()));
        assertEquals(Ursache.UNBEKANNT, einziger().ursache(), "too long ago");
    }

    @Test
    void placingAndTakingBackFiveTimesGivesNoFindAtAll() {
        // 11:55:07 to 11:55:19: take it down and put it up again five times
        inventarSetzen(1_044_000L, Map.of());
        long nr = 1_044_100L;
        for (int i = 0; i < 5; i++) {
            kern.bei(new Ereignis.Chat(nr, "You removed a Chocolate Century Cake. (19/20)"));
            kern.bei(new Ereignis.Platz(nr + 10, 0, 41, torte()));
            kern.bei(new Ereignis.Chat(nr + 3_000, "You placed a Chocolate Century Cake. (20/20)"));
            kern.bei(new Ereignis.Platz(nr + 3_003, 0, 41, Stapel.LEER));
            nr += 6_000;
        }
        assertEquals(5, zugaenge.size());
        for (Zugang z : zugaenge) {
            assertFalse(FundRegel.istFund(z), z.beleg());
        }
    }
}
