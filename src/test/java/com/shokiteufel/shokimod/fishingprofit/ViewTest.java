package com.shokiteufel.shokimod.fishingprofit;

import com.shokiteufel.shokimod.scanner.CalcExport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Looks at every page and clicks through them, without the game: six pixels for every letter */
class ViewTest {

    private record Word(String text, int x, int y) {
    }

    private static final class Paper implements Surface.Painter {
        final List<Word> words = new ArrayList<>();
        int clips;

        @Override
        public void fill(int x1, int y1, int x2, int y2, int colour) {
        }

        @Override
        public void text(String text, int x, int y, int colour) {
            words.add(new Word(text, x, y));
        }

        @Override
        public void item(String icon, int x, int y, int size) {
            words.add(new Word(icon, x, y));
        }

        @Override
        public int width(String text) {
            return text.length() * 6;
        }

        @Override
        public void clip(int x1, int y1, int x2, int y2) {
            clips++;
        }

        @Override
        public void unclip() {
            clips--;
        }
    }

    private final List<View.Menu> opened = new ArrayList<>();
    private FishingProfit.Saved saved;
    private FishingProfit state;
    private View view;

    @BeforeEach
    void open() {
        CalcExport.Export export = ProfileTest.fisher();
        saved = new FishingProfit.Saved();
        state = FishingProfit.trial(new FishingProfit.World() {
            @Override
            public CalcExport.Export export() {
                return export;
            }

            @Override
            public int revision() {
                return 1;
            }

            @Override
            public Inputs.Live live() {
                return Inputs.Live.UNKNOWN;
            }

            @Override
            public void wantPrices() {
            }

            @Override
            public double sellOrder(String id) {
                return CalcTest.price(id);
            }

            @Override
            public double instantSell(String id) {
                return CalcTest.price(id) / 2;
            }

            @Override
            public double lowestBin(String id) {
                return -1;
            }
        }, saved);
        view = new View(state, new View.Host() {
            @Override
            public void read(View.Menu menu) {
                opened.add(menu);
            }

            @Override
            public void close() {
            }
        });
        // Most tests are about the profit page, which is no longer the first one
        view.open(View.Tab.PROFIT);
        state.refresh(1_000_000);
    }

    private Paper look(int width, int height) {
        Paper paper = new Paper();
        view.frame(paper, -1, -1, width, height);
        assertEquals(0, paper.clips, "every clipped part has to be closed again");
        return paper;
    }

    /** Clicks on the first text that begins like this */
    private void click(String text, int button) {
        Word word = look(680, 440).words.stream().filter(w -> w.text.startsWith(text)).findFirst().orElseThrow(() -> new AssertionError("no " + text));
        assertTrue(view.mouse(word.x + 1, word.y + 1, button == 1), text);
        state.refresh(1_000_100);
    }

    @Test
    void everyPageAtEverySize() {
        for (View.Tab tab : View.Tab.values()) {
            view.open(tab);
            for (int[] size : new int[][] {{680, 440}, {415, 228}, {308, 190}}) assertFalse(look(size[0], size[1]).words.isEmpty());
        }
        assertTrue(opened.contains(View.Menu.ATTRIBUTES) || opened.contains(View.Menu.STATS) || opened.isEmpty());
    }

    @Test
    void partyAndEvents() {
        double alone = total();
        click("minecraft:player_head", 0);
        assertEquals("1", saved.own.get("MATES"));
        assertTrue(total() > alone);
        assertTrue(look(680, 440).words.stream().anyMatch(w -> w.text.equals("+1")));
        click("minecraft:player_head", 1);
        assertEquals(alone, total(), 1e-6);
        click("MEGALODON;4", 0);
        assertTrue(state.inputs.on(Input.SHARK));
        click("MEGALODON;4", 0);
        assertFalse(state.inputs.on(Input.SHARK));
        click("DYE_AQUAMARINE", 0);
        assertTrue(state.inputs.on(Input.FOR_DYES));
        click("minecraft:gold_ingot", 0);
        assertFalse(state.inputs.on(Input.FOR_DYES));
        click("minecraft:hopper", 0);
        assertEquals(PriceList.MODES.get(1), state.inputs.text(Input.SELL));
    }

    private double total() {
        return state.outcome().rows().stream().mapToDouble(row -> row.worn().total()).sum();
    }

    @Test
    void beaconsAreComparedOnTheStatsPage() {
        view.open(View.Tab.STATS);
        state.build().loadout(0).beacon = "Sea Creature Chance";
        state.changed();
        state.refresh(1_000_100);
        Word tracking = look(680, 1200).words.stream().filter(w -> w.text.equals("Tracking")).reduce((first, second) -> second).orElseThrow();
        assertTrue(view.mouse(tracking.x + 1, tracking.y + 1, false));
        assertEquals("Tracking", state.build().loadout(0).beacon);
        view.open(View.Tab.PROFIT);
        state.refresh(1_000_200);
        assertTrue(look(680, 440).words.stream().anyMatch(w -> w.text.contains("Beacon: Tracking")));
    }

    @Test
    void aSlotOfTheInventoryOpensAListAndTheStatsFollow() {
        view.open(View.Tab.STATS);
        // Drawing the page takes over the bobbers close by
        look(680, 440);
        state.build().gear.put("necklace", "-");
        double plain = sheet(Stat.SCC);
        Word belt = look(680, 440).words.stream().filter(w -> w.text.startsWith("minecraft:light_gray") || w.text.startsWith("item:")).findFirst().orElseThrow();
        assertTrue(view.mouse(belt.x + 1, belt.y + 1, false));
        click("Magma Lord Necklace", 0);
        assertEquals("Magma Lord Necklace", state.build().gear.get("necklace"));
        assertTrue(sheet(Stat.SCC) > plain);
        assertTrue(look(680, 440).words.stream().anyMatch(w -> w.text.equals("item:Magma Lord Necklace")));
        int level = new Sources(state.build(), state.profile()).fishingLevel();
        state.build().fishingLevel = level - 10;
        double lower = sheet(Stat.FS);
        state.build().fishingLevel = level;
        // Bobbin' Time raises the level's Fishing Speed like all the rest
        double boost = 1 + new Sources(state.build(), state.profile()).sheet().bobbinPercent / 100;
        assertEquals(10 * boost, sheet(Stat.FS) - lower, 1e-9);
    }

    @Test
    void theFiveLoadoutsKeepTheirOwnGearAndEarnings() {
        view.open(View.Tab.STATS);
        assertEquals(Loadouts.COUNT, state.outcome().loadouts().size());
        state.build().gear.put("necklace", "Magma Lord Necklace");
        state.changed();
        state.refresh(1_000_100);
        click("Loadout 2", 0);
        assertEquals(1, state.build().active);
        assertFalse(state.build().gear.containsKey("necklace"));
        click("Loadout 1", 0);
        assertEquals("Magma Lord Necklace", state.build().gear.get("necklace"));
        // Fewer catches in loadout 2, less money at every spot
        state.build().loadout(1).hooks = 100;
        state.changed();
        state.refresh(1_000_200);
        String spot = state.outcome().rows().get(0).worn().spot.name();
        assertTrue(state.outcome().loadouts().get(1).get(spot) < state.outcome().loadouts().get(0).get(spot));
    }

    @Test
    void anOwnRodIsRecognisedAndWorn() {
        List<String> lore = List.of("Fishing Speed: +120", "Sea Creature Chance: +20%", "", "LEGENDARY FISHING ROD");
        assertEquals("rod", Loadouts.slotOf(lore));
        assertTrue(Loadouts.useful("rod", "My Rod", lore));
        assertFalse(Loadouts.useful("helmet", "Plain Helmet", List.of("Health: +100", "", "RARE HELMET")));
        assertEquals("", Loadouts.slotOf(List.of("Cost", "1,000 Coins")));
        state.profile().owned.put("My Rod", new Gear("rod", "My Rod", lore));
        double before = sheet(Stat.FS);
        state.build().gear.put("rod", "own:My Rod");
        assertTrue(sheet(Stat.FS) >= 120);
        assertTrue(sheet(Stat.FS) != before);
    }

    @Test
    void whatThePlayerHasHidesItsLowerTiers() {
        assertEquals("Giant Fishing Rod", Loadouts.tableName("rod", "Stiff Giant Fishing Rod"));
        assertEquals("Hellfire Rod", Loadouts.tableName("rod", "Chomp Hellfire Rod ✪✪✪✪✪"));
        List<String> have = List.of("Rod of the Sea", "Thunder Helmet");
        for (String gone : List.of("Rod of the Sea", "Rod of Legends", "Fishing Rod", "Taurus Helmet", "Thunder Helmet")) {
            assertTrue(Loadouts.outgrown(gone, have), gone);
        }
        for (String stays : List.of("Hellfire Rod", "Giant Fishing Rod", "Magma Lord Helmet", "Flaming Chestplate")) {
            assertFalse(Loadouts.outgrown(stays, have), stays);
        }
        // Own copies of the best one stay, however many there are
        assertFalse(Loadouts.upgraded("Rod of the Sea", have));
    }

    @Test
    void accessoriesCountWithoutTheSwitch() {
        state.profile().accessories.add("Fish Affinity Talisman");
        Sources.Total total = new Sources(state.build(), state.profile()).sheet();
        assertFalse(state.build().countTicks);
        assertTrue(total.parts.stream().anyMatch(part -> part.name().equals("Fish Affinity Talisman (Accessory)") && part.value() == 5));
    }

    @Test
    void theMixinAndTheMapHaveTheirOwnSay() {
        double plain = sheet(Stat.FS);
        state.build().mixin = true;
        assertEquals(30 * (1 + new Sources(state.build(), state.profile()).sheet().bobbinPercent / 100), sheet(Stat.FS) - plain, 0.01);
        for (Calc.Spot spot : Calc.spots(true)) {
            String place = Loadouts.placeOf(spot);
            assertTrue(Sources.places().stream().anyMatch(each -> each.name().equals(place)), spot.name() + " -> " + place);
        }
    }

    @Test
    void onlyMayorPerksWaitForTheSwitch() {
        state.build().levels.put("use:God Potion", 1);
        state.build().levels.put("other:Mayor Diana", 1);
        state.build().levels.put("other:Community Shop", 5);
        List<String> off = new Sources(state.build(), state.profile()).sheet().parts.stream().map(Sources.Part::name).toList();
        assertTrue(off.stream().anyMatch(name -> name.startsWith("Community Shop")), off.toString());
        assertFalse(off.stream().anyMatch(name -> name.startsWith("Mayor Diana")), off.toString());
        state.build().countTicks = true;
        assertTrue(new Sources(state.build(), state.profile()).sheet().parts.stream().anyMatch(part -> part.name().startsWith("Mayor Diana")));
    }

    @Test
    void theRelicLeavesTheGiftOfTheAmmoniteAlone() {
        state.build().gear.put("pet", "Ammonite (Legendary, HotM 10)");
        state.build().gear.put("petitem", "Hephaestus Relic");
        List<Sources.Part> parts = new Sources(state.build(), state.profile()).sheet().parts.stream().filter(p -> p.name().startsWith("Ammonite")).toList();
        assertTrue(parts.stream().anyMatch(p -> p.stat() == Stat.FS && p.value() == 55), parts.toString());
        assertTrue(parts.stream().anyMatch(p -> p.stat() == Stat.SCC && p.value() == 22.5), parts.toString());
    }

    @Test
    void theWornPetCountsWhatItsStatLinesLeaveOut() {
        state.profile().gear.removeIf(piece -> piece.kind.equals("pet"));
        double plain = sheet(Stat.FS);
        double boost = 1 + new Sources(state.build(), state.profile()).sheet().bobbinPercent / 100;
        state.profile().gear.add(new Gear("pet", "[Lvl 100] Precursor Drone", List.of("Speed: +25", "", "Held Item: Burnt Texts", "", "LEGENDARY PET")));
        assertEquals(plain - 50 * boost, sheet(Stat.FS), 0.01);
        state.profile().gear.removeIf(piece -> piece.kind.equals("pet"));
        state.profile().gear.add(new Gear("pet", "[Lvl 100] Ammonite", List.of("Sea Creature Chance: +15%", "", "LEGENDARY PET")));
        assertEquals(plain + 55 * boost, sheet(Stat.FS), 0.01);
    }

    @Test
    void theHookComesFromTheRodOfTheSetup() {
        state.profile().owned.put("Stiff Rod", new Gear("rod", "Stiff Rod", List.of("\u0d9e Spooky Hook", "Grants a chance.", "", "MYTHIC FISHING ROD")));
        Sources.Build build = new Sources.Build();
        build.gear.put("rod", Sources.OWN + "Stiff Rod");
        assertEquals("Spooky Hook", new Sources(build, state.profile()).rodHook("Hotspot Hook"));
        build.gear.put("rod", "-");
        assertEquals(Calc.NONE, new Sources(build, state.profile()).rodHook("Hotspot Hook"));
    }

    @Test
    void theKuudraPetsTrophyChanceCountsOnTheCrimsonIsleOnly() {
        List<String> lore = List.of("Trophy Bait", "Grants +15\ue02a Trophy Chance while", "on the Crimson Isle.");
        assertEquals(15, FishingProfit.trophyBaitOf("[Lvl 100] Kuudra", lore));
        assertEquals(0, FishingProfit.trophyBaitOf("[Lvl 100] Ammonite", lore));
        state.build().place = "Hub";
        double without = sheet(Stat.TPC);
        state.build().place = "Crimson Isle";
        double there = sheet(Stat.TPC);
        state.profile().trophyBait = 15;
        double boost = 1 + new Sources(state.build(), state.profile()).sheet().bobbinPercent / 100;
        assertEquals(there + 15 * boost, sheet(Stat.TPC), 0.01);
        state.build().place = "Hub";
        assertEquals(without, sheet(Stat.TPC), 0.01);
    }

    @Test
    void theRodDecidesBetweenLavaAndWater() {
        state.profile().owned.put("Lava Stick", new Gear("rod", "Lava Stick", List.of("Lava Rod", "", "RARE FISHING ROD")));
        state.profile().owned.put("Water Stick", new Gear("rod", "Water Stick", List.of("", "RARE FISHING ROD")));
        Sources.Build build = new Sources.Build();
        build.gear.put("rod", Sources.OWN + "Lava Stick");
        assertEquals(true, new Sources(build, state.profile()).lavaRod());
        build.gear.put("rod", Sources.OWN + "Water Stick");
        assertEquals(false, new Sources(build, state.profile()).lavaRod());
        build.gear.put("rod", "Hellfire Rod");
        assertEquals(true, new Sources(build, state.profile()).lavaRod());
    }

    @Test
    void theProfitPagePicksItsLoadout() {
        view.open(View.Tab.PROFIT);
        click("Loadout 1", 0);
        click("Loadout 2", 0);
        assertEquals(1, saved.build.active);
    }

    @Test
    void bestOnSpotListsTheSetOfEverySpot() {
        view.open(View.Tab.PROFIT);
        click("Best on Spot", 0);
        List<Word> words = look(680, 440).words;
        assertTrue(words.stream().anyMatch(w -> w.text.equals("Set for it")));
        assertFalse(words.stream().anyMatch(w -> w.text.startsWith("needs a ")));
    }

    private double sheet(int stat) {
        return new Sources(state.build(), state.profile()).sheet().value[stat];
    }

    @Test
    void whatIsMissingForTheBestGear() {
        for (boolean forDyes : new boolean[] {false, true}) {
            saved.own.put("FOR_DYES", String.valueOf(forDyes));
            state.changed();
            state.refresh(1_000_100);
            int changes = 0;
            for (Calc.SpotRow row : state.outcome().rows()) {
                if (row.missing().isEmpty()) continue;
                changes += row.missing().size();
                Calc.Step last = row.missing().get(row.missing().size() - 1);
                assertEquals(row.worn(), row.missing().get(0).before());
                assertEquals(row.best().rig, last.after().rig, "all changes together are the best gear");
                assertEquals(row.best().total() - row.worn().total(), row.missing().stream().mapToDouble(Calc.Step::coins).sum(), 1e-3);
            }
            assertTrue(changes > 0);
            List<Word> words = look(680, 440).words;
            assertTrue(words.stream().anyMatch(w -> w.text.equals("->")));
            assertTrue(words.stream().anyMatch(w -> w.text.startsWith("What you are missing")));
        }
    }

    @Test
    void treasureFishing() {
        click("TREASURE_HOOK", 0);
        assertTrue(state.inputs.on(Input.TREASURE));
        for (Calc.SpotRow row : state.outcome().rows()) {
            for (Calc.Result result : List.of(row.worn(), row.best())) {
                assertEquals(Calc.TREASURE_HOOK, result.rig.hook());
                assertTrue(result.creatures.isEmpty());
            }
        }
        List<Word> words = look(680, 440).words;
        assertTrue(words.stream().anyMatch(w -> w.text.startsWith("No sea creatures")));
        click("TREASURE_HOOK", 0);
        assertFalse(state.outcome().rows().get(0).worn().creatures.isEmpty());
    }

    @Test
    void everyDyeOnItsOwn() {
        assertEquals("1/109h", View.oneIn(1 / 109.2));
        assertEquals("1/2.5h", View.oneIn(0.4));
        assertEquals("1/12,345h", View.oneIn(1 / 12345.0));
        assertEquals("-", View.oneIn(0));
        // Without a rod no spot is ruled out: the dyes of lava and water stand side by side
        saved.build.gear.put("rod", "-");
        for (boolean forDyes : new boolean[] {false, true}) {
            saved.own.put("FOR_DYES", String.valueOf(forDyes));
            state.changed();
            state.refresh(1_000_100);
            List<Word> words = look(680, 440).words;
            for (String dye : List.of("DYE_AQUAMARINE", "DYE_CARMINE")) {
                assertTrue(words.stream().anyMatch(icon -> icon.text.equals(dye) && words.stream().anyMatch(w -> w.text.matches("1/[0-9.,]+h") && w.y == icon.y + 1 && w.x == icon.x + 12)), dye);
            }
            assertFalse(words.stream().anyMatch(w -> w.text.equals("DYE_TREASURE")), "only when fishing for treasure");
        }
        Calc.Result hub = state.outcome().rows().stream().map(Calc.SpotRow::worn).filter(r -> r.items.containsKey("DYE_BONE")).findFirst().orElseThrow();
        assertTrue(hub.dyeRows().size() >= 2);
        assertEquals(hub.dyes(), hub.dyeRows().stream().mapToDouble(Calc.ItemRow::amount).sum(), 1e-12);
    }

    @Test
    void asksForCharactersOnlyWhileAFieldIsOpen() {
        view.open(View.Tab.STATS);
        assertFalse(view.typing());
        click("auto ", 0);
        assertTrue(view.typing());
        assertTrue(view.press(View.Key.ENTER));
        assertFalse(view.typing());
    }

    @Test
    void typingANumberAndTakingItBack() {
        view.open(View.Tab.STATS);
        click("auto ", 0);
        for (String key : "250".split("")) assertTrue(view.write(key));
        assertTrue(view.press(View.Key.ENTER));
        assertEquals(250, saved.build.loadout(saved.build.active).hooks);
        click("250", 1);
        assertEquals(0, saved.build.loadout(saved.build.active).hooks);
    }

    @Test
    void escapeClosesAFieldBeforeTheWindow() {
        view.open(View.Tab.STATS);
        assertFalse(view.press(View.Key.ESCAPE));
        click("auto ", 0);
        assertTrue(view.press(View.Key.ESCAPE));
        assertFalse(view.press(View.Key.ESCAPE));
        assertTrue(saved.own.isEmpty());
    }

    @Test
    void choosingFromAList() {
        view.open(View.Tab.STATS);
        click("V Scorched", 0);
        click("II", 0);
        assertEquals("II", state.inputs.text(Input.BEACON_LEVEL));
        // The list is gone, the page reacts again
        click("item:Empty Chumcap Bucket", 0);
        assertTrue(state.inputs.on(Input.CHUMCAP));
    }

    @Test
    void aPriceOfOnesOwn() {
        view.open(View.Tab.PRICES);
        click("Search", 0);
        for (String key : "chum".split("")) view.write(key);
        Paper paper = look(680, 440);
        assertTrue(paper.words.stream().anyMatch(w -> w.text.equals("Chum")));
        assertFalse(paper.words.stream().anyMatch(w -> w.text.equals("Alligator Shard")));
    }

    @Test
    void ticksForWhatNoMenuShows() {
        view.open(View.Tab.STATS);
        // The list stands below the general settings: a tall window shows all of it
        Word potion = look(680, 1600).words.stream().filter(w -> w.text.startsWith("God Potion")).findFirst().orElseThrow();
        assertTrue(view.mouse(potion.x + 1, potion.y + 1, false));
        assertEquals(1, saved.build.levels.get("use:God Potion"));
    }
}
