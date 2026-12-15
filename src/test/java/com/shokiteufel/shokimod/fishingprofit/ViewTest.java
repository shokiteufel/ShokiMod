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
        assertTrue(view.mouse(word.x + 1, word.y + 1, button), text);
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
        click("Party: solo", 0);
        assertEquals("1", saved.own.get("MATES"));
        assertTrue(total() > alone);
        click("Party: +1", 1);
        assertEquals(alone, total(), 1e-6);
        click("Sharks", 0);
        assertTrue(state.inputs.on(Input.SHARK));
    }

    private double total() {
        return state.outcome().rows().stream().mapToDouble(row -> row.worn().total()).sum();
    }

    @Test
    void typingANumberAndTakingItBack() {
        view.open(View.Tab.SETUP);
        assertEquals("100.5", state.inputs.text(Input.MAGIC_FIND));
        click("100.5", 0);
        for (String key : "250".split("")) assertTrue(view.write(key));
        assertTrue(view.press(257));
        assertEquals("250", saved.own.get("MAGIC_FIND"));
        click("250", 1);
        assertEquals("100.5", state.inputs.text(Input.MAGIC_FIND));
    }

    @Test
    void escapeClosesAFieldBeforeTheWindow() {
        view.open(View.Tab.SETUP);
        assertFalse(view.press(256));
        click("100.5", 0);
        assertTrue(view.press(256));
        assertFalse(view.press(256));
        assertTrue(saved.own.isEmpty());
    }

    @Test
    void choosingFromAList() {
        view.open(View.Tab.SETUP);
        click("Hotspot Hook", 0);
        click("Epic Hook", 0);
        assertEquals("Epic Hook", state.inputs.text(Input.HOOK));
        // The list is gone, the page reacts again
        click("Spooky Savant", 0);
        assertTrue(state.inputs.on(Input.SPOOKY_SAVANT));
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
    void ticksInTheBuilder() {
        view.open(View.Tab.BUILDER);
        click("Other", 0);
        click("Fish Affinity Talisman", 0);
        assertEquals(1, saved.build.levels.get("other:Fish Affinity Talisman"));
        click("Fish Affinity Talisman", 1);
        assertTrue(saved.build.levels.isEmpty());
    }
}
