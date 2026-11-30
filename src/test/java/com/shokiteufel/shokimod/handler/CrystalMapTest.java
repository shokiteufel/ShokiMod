package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.util.CrystalPlaces.Place;

import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Mining > Map (30.11.2026): Orte erkennen, bestaetigen, vergessen, die Beschriftung, die Menues und die Befehle */
class CrystalMapTest {

    private static final String SYMBOL = "⏣";

    private String savedMap;
    private String savedGametype;

    @BeforeEach
    void freshState() {
        ModConfig.INSTANCE = new ModConfig();
        CrystalMap.forgetForTests();
        savedMap = GameState.Server.map;
        savedGametype = GameState.Server.gametype;
    }

    @AfterEach
    void restore() {
        GameState.Server.map = savedMap;
        GameState.Server.gametype = savedGametype;
        CrystalMap.forgetForTests();
    }

    private static List<Place> found() {
        return CrystalMap.found();
    }

    // ------------------------------------------------------------------ wo man ist

    @Test
    void insideTheHollowsOnlyInSkyblockOnTheCrystalHollowsMap() {
        GameState.Server.gametype = "SKYBLOCK";
        GameState.Server.map = "Crystal Hollows";
        assertTrue(CrystalMap.inHollows());
        GameState.Server.map = "Dwarven Mines";
        assertFalse(CrystalMap.inHollows());
        GameState.Server.gametype = "BEDWARS";
        GameState.Server.map = "Crystal Hollows";
        assertFalse(CrystalMap.inHollows());
    }

    @Test
    void theNamesInTheWorldNeedPlacesTheSettingAndTheHollows() {
        GameState.Server.gametype = "SKYBLOCK";
        GameState.Server.map = "Crystal Hollows";
        assertFalse(CrystalMap.worldNames(), "nichts markiert: nichts anzuschreiben");
        CrystalMap.add(Place.XALX, 300, 60, 300, false);
        assertTrue(CrystalMap.worldNames());
        ModConfig.INSTANCE.mining.map.worldNames = false;
        assertFalse(CrystalMap.worldNames(), "Schalter aus");
        ModConfig.INSTANCE.mining.map.worldNames = true;
        GameState.Server.map = "Dwarven Mines";
        assertFalse(CrystalMap.worldNames(), "nicht in den Crystal Hollows");
    }

    // ------------------------------------------------------------------ die Zone in der Seitenleiste

    @Test
    void theZoneLineOfTheSidebarNamesAPlace() {
        assertSame(Place.JUNGLE_TEMPLE, CrystalMap.zoneOf(List.of("§7Jan 5", "§7" + SYMBOL + " §aJungle Temple", "Purse: 1,000")));
    }

    @Test
    void theZoneIsFoundWithoutAnySymbolInTheNameAndWithAnAccent() {
        assertSame(Place.KHAZAD_DUM, CrystalMap.zoneOf(List.of("§7" + SYMBOL + " §eKhazad-dûm")));
        assertSame(Place.GOBLIN_QUEENS_DEN, CrystalMap.zoneOf(List.of("§7" + SYMBOL + " §6Goblin Queen’s Den")));
    }

    @Test
    void aLineWithoutTheZoneSymbolIsNotAZone() {
        assertNull(CrystalMap.zoneOf(List.of("Jungle Temple", "Purse: 1,000")), "ohne Ortszeichen ist es keine Zone");
    }

    @Test
    void aZoneThatIsNoPlaceGivesNothing() {
        assertNull(CrystalMap.zoneOf(List.of("§7" + SYMBOL + " §5Crystal Nucleus")));
        assertNull(CrystalMap.zoneOf(List.of("§7" + SYMBOL + " §5Jungle")));
        assertNull(CrystalMap.zoneOf(List.of()));
    }

    @Test
    void theFirstLineWithTheSymbolDecides() {
        assertNull(CrystalMap.zoneOf(List.of("§7" + SYMBOL + " §5Crystal Nucleus", "§7" + SYMBOL + " §aJungle Temple")));
    }

    @Test
    void markingAZoneAddsThePlaceOnceAndNeverMovesIt() {
        assertTrue(CrystalMap.markZone(Place.JUNGLE_TEMPLE, 300, 70, 400));
        assertFalse(CrystalMap.markZone(Place.JUNGLE_TEMPLE, 350, 70, 450), "schon gemerkt: nicht wandern lassen");
        CrystalMap.Found f = CrystalMap.snapshot()[0];
        assertEquals(300, f.x);
        assertEquals(400, f.z);
        assertFalse(f.verified);
    }

    // ------------------------------------------------------------------ Zeilen, die einen Ort belegen

    @Test
    void anNpcLineMarksThePlaceWhereYouStandAndConfirmsIt() {
        assertTrue(CrystalMap.verifyFromLine("[NPC] King Yolkar: Welcome, traveller.", 400, 80, 500));
        CrystalMap.Found f = CrystalMap.snapshot()[0];
        assertSame(Place.KING_YOLKAR, f.place);
        assertEquals(400, f.x);
        assertTrue(f.verified);
    }

    @Test
    void aConfirmedPlaceStaysWhereItIs() {
        assertTrue(CrystalMap.verifyFromLine("[NPC] Odawa: Hello.", 400, 80, 500));
        assertFalse(CrystalMap.verifyFromLine("[NPC] Odawa: Hello again.", 600, 80, 700));
        assertEquals(400, CrystalMap.snapshot()[0].x);
    }

    @Test
    void aLineAfterTheZoneMovesTheMarkToTheExactSpot() {
        CrystalMap.markZone(Place.MINES_OF_DIVAN, 300, 70, 300);
        assertFalse(CrystalMap.snapshot()[0].verified);
        assertTrue(CrystalMap.verifyFromLine(" ".repeat(32) + "Jade Crystal", 320, 75, 310));
        CrystalMap.Found f = CrystalMap.snapshot()[0];
        assertEquals(320, f.x);
        assertTrue(f.verified);
    }

    @Test
    void anOtherLineChangesNothing() {
        assertFalse(CrystalMap.verifyFromLine("Someone: hello", 300, 70, 300));
        assertTrue(CrystalMap.snapshot().length == 0);
    }

    // ------------------------------------------------------------------ Zustand

    @Test
    void anAddedPlaceIsInTheSnapshotInTheOrderOfTheList() {
        CrystalMap.add(Place.XALX, 300, 60, 300, false);
        CrystalMap.add(Place.JUNGLE_TEMPLE, 500, 70, 400, false);
        assertEquals(List.of(Place.JUNGLE_TEMPLE, Place.XALX), found(), "in der Reihenfolge der Liste, nicht der des Findens");
        assertEquals(2, CrystalMap.snapshot().length);
    }

    @Test
    void aFoundPlaceKnowsItsBlockAndItsColour() {
        CrystalMap.add(Place.JUNGLE_TEMPLE, 500, 70, 400, false);
        CrystalMap.Found f = CrystalMap.snapshot()[0];
        assertEquals(500, f.pos.getX());
        assertEquals(70, f.pos.getY());
        assertEquals(400, f.pos.getZ());
        assertEquals(0xFF000000 | Place.JUNGLE_TEMPLE.rgb, f.argb);
        assertEquals("Jungle Temple", f.label(), "bis zur ersten Erneuerung steht nur der Name da");
    }

    @Test
    void addingAPlaceAgainReplacesIt() {
        CrystalMap.add(Place.XALX, 300, 60, 300, false);
        CrystalMap.add(Place.XALX, 310, 61, 301, false);
        assertEquals(1, CrystalMap.snapshot().length);
        assertEquals(310, CrystalMap.snapshot()[0].x);
    }

    @Test
    void aNamedPlaceTakesAnUnknownNearbyAlong() {
        CrystalMap.add(Place.UNKNOWN, 300, 60, 300, false);
        CrystalMap.add(Place.JUNGLE_TEMPLE, 320, 60, 300, false);
        assertEquals(List.of(Place.JUNGLE_TEMPLE), found(), "20 Bloecke entfernt: derselbe Ort");
    }

    @Test
    void anUnknownFarAwayStays() {
        CrystalMap.add(Place.UNKNOWN, 300, 60, 300, false);
        CrystalMap.add(Place.JUNGLE_TEMPLE, 500, 60, 500, false);
        assertEquals(List.of(Place.UNKNOWN, Place.JUNGLE_TEMPLE), found());
    }

    @Test
    void anUnknownDoesNotTakeAnotherUnknownAlong() {
        CrystalMap.add(Place.UNKNOWN, 300, 60, 300, false);
        CrystalMap.add(Place.UNKNOWN, 305, 60, 300, false);
        assertEquals(1, CrystalMap.snapshot().length);
        assertEquals(305, CrystalMap.snapshot()[0].x);
    }

    @Test
    void removingAPlaceForgetsItAndSaysWhetherItWasThere() {
        CrystalMap.add(Place.XALX, 300, 60, 300, false);
        assertTrue(CrystalMap.remove(Place.XALX));
        assertEquals(0, CrystalMap.snapshot().length);
        assertFalse(CrystalMap.remove(Place.XALX));
    }

    @Test
    void theMissingPlacesAreTheOnesNotYetFoundWithoutUnknownByDefault() {
        CrystalMap.add(Place.XALX, 300, 60, 300, false);
        List<Place> missing = CrystalMap.missing(false);
        assertEquals(11, missing.size());
        assertFalse(missing.contains(Place.XALX));
        assertFalse(missing.contains(Place.UNKNOWN));
        assertTrue(CrystalMap.missing(true).contains(Place.UNKNOWN));
    }

    // ------------------------------------------------------------------ Lobby

    @Test
    void aNewLobbyForgetsEverythingBecauseEveryLobbyHasItsOwnPlaces() {
        CrystalMap.onLobby("mini12A");
        CrystalMap.add(Place.XALX, 300, 60, 300, false);
        assertFalse(CrystalMap.onLobby("mini12A"), "dieselbe Lobby");
        assertEquals(1, CrystalMap.snapshot().length);
        assertTrue(CrystalMap.onLobby("mini99Z"), "andere Lobby");
        assertEquals(0, CrystalMap.snapshot().length);
    }

    @Test
    void theFirstLobbyOfTheSessionForgetsNothingThatWasNotThere() {
        assertFalse(CrystalMap.onLobby("mini12A"));
    }

    @Test
    void aMissingLobbyIdIsTreatedAsEmpty() {
        CrystalMap.onLobby("mini12A");
        CrystalMap.add(Place.XALX, 300, 60, 300, false);
        assertTrue(CrystalMap.onLobby(null));
        assertEquals(0, CrystalMap.snapshot().length);
    }

    // ------------------------------------------------------------------ Beschriftung

    @Test
    void theLabelNamesThePlaceAndTheDistanceInBlocks() {
        CrystalMap.add(Place.JUNGLE_TEMPLE, 500, 70, 400, false);
        CrystalMap.refreshLabels(500.5, 70, 387.5);
        assertEquals("Jungle Temple (13m)", CrystalMap.snapshot()[0].label());
    }

    @Test
    void theDistanceCountsInThreeDimensions() {
        CrystalMap.add(Place.JUNGLE_TEMPLE, 500, 70, 400, false);
        CrystalMap.refreshLabels(500.5, 70 - 30, 400.5);
        assertEquals("Jungle Temple (30m)", CrystalMap.snapshot()[0].label());
    }

    // ------------------------------------------------------------------ Menues

    private static void collect(Component c, List<Component> out) {
        out.add(c);
        for (Component sibling : c.getSiblings()) collect(sibling, out);
    }

    private static List<Component> buttons(Component menu) {
        List<Component> all = new ArrayList<>();
        collect(menu, all);
        List<Component> out = new ArrayList<>();
        for (Component c : all) {
            if (c.getString().startsWith("[") && c.getStyle().getClickEvent() instanceof ClickEvent.RunCommand) out.add(c);
        }
        return out;
    }

    @Test
    void theMenuHasOneButtonPerPlaceInItsColourWithItsCommand() {
        MutableComponent menu = CrystalMap.menu("§7Mark: ", List.of(Place.JUNGLE_TEMPLE, Place.XALX), place -> CrystalMap.addCommand(500, 70, 400, place), "Mark here");
        List<Component> buttons = buttons(menu);
        assertEquals(2, buttons.size());
        assertEquals("[Jungle Temple]", buttons.get(0).getString());
        assertEquals("[Xalx]", buttons.get(1).getString());
        assertEquals(Place.JUNGLE_TEMPLE.rgb, buttons.get(0).getStyle().getColor().getValue());
        assertEquals(Place.XALX.rgb, buttons.get(1).getStyle().getColor().getValue());
        assertEquals("/shoki chwaypoint add 500 70 400 Jungle Temple", ((ClickEvent.RunCommand) buttons.get(0).getStyle().getClickEvent()).command());
        assertEquals("/shoki chwaypoint add 500 70 400 Xalx", ((ClickEvent.RunCommand) buttons.get(1).getStyle().getClickEvent()).command());
        assertNotNull(buttons.get(0).getStyle().getHoverEvent(), "ein Text beim Zeigen");
    }

    @Test
    void theMenuStartsWithTheModNameAndTheIntro() {
        MutableComponent menu = CrystalMap.menu("§7Mark here (1 2 3) as: ", List.of(Place.XALX), p -> "/x", "Mark here");
        String text = menu.getString();
        assertTrue(text.startsWith("[ShokiMod] Mark here (1 2 3) as: "), text);
    }

    @Test
    void theCommandsOfTheButtonsAreTheOnesTheCommandLineAccepts() {
        assertEquals("/shoki chwaypoint add 1 2 3 Goblin Queen's Den", CrystalMap.addCommand(1, 2, 3, Place.GOBLIN_QUEENS_DEN));
        assertEquals("/shoki chwaypoint remove Lost Precursor City", CrystalMap.removeCommand(Place.LOST_PRECURSOR_CITY));
    }

    // ------------------------------------------------------------------ Befehle (ohne Spiel: die Antworten im Chat fallen weg, der Zustand nicht)

    @Test
    void theAddCommandMarksThePlaceByItsNameInAnySpelling() {
        CrystalMap.commandAdd(500, 70, 400, "jungle temple");
        assertEquals(List.of(Place.JUNGLE_TEMPLE), found());
        CrystalMap.commandAdd(320, 120, 780, "khazad-dum");
        assertTrue(found().contains(Place.KHAZAD_DUM));
    }

    @Test
    void theAddCommandRefusesAnUnknownNameAndCoordinatesOutsideTheHollows() {
        CrystalMap.commandAdd(500, 70, 400, "Crystal Nucleus");
        CrystalMap.commandAdd(10, 70, 10, "Jungle Temple");
        CrystalMap.commandAdd(500, 300, 400, "Jungle Temple");
        assertEquals(0, CrystalMap.snapshot().length);
    }

    @Test
    void theRemoveCommandForgetsThePlace() {
        CrystalMap.commandAdd(500, 70, 400, "Jungle Temple");
        CrystalMap.commandRemove("Jungle Temple");
        assertEquals(0, CrystalMap.snapshot().length);
        CrystalMap.commandRemove("Jungle Temple");
        CrystalMap.commandRemove("nonsense");
    }
}
