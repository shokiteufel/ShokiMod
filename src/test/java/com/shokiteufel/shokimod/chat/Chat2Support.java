package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.data.ModConfig.ChatTabCategory;

import net.minecraft.network.chat.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Shared code for the tests of Chat (part 2): lines with colour codes as a component, a place with everything the rewriting functions read, and a run with
 * its own clock. The lines of the tests are text with {@code §} codes: they are turned into components with real styles, the plain text is their text.
 */
final class Chat2Support {

    private Chat2Support() {
    }

    /** The line with colour codes as a component (with styles) */
    static Component component(String legacy) {
        return StyledText.ofLegacy(legacy).toComponent();
    }

    /** The plain text of a line with colour codes */
    static String plain(String legacy) {
        return StyledText.ofLegacy(legacy).plain();
    }

    /** This is how the chat path writes down a text with colour codes in normal form (a code only on change) - for the comparison */
    static String normal(String legacy) {
        return StyledText.ofLegacy(legacy).legacy();
    }

    /** Chat settings, with the switches the test needs */
    static ChatTabCategory config(Consumer<ChatTabCategory> on) {
        return ChatTestSupport.chat(on);
    }

    /** A place that a test sets freely: everything part 2 reads from the game */
    static final class Place implements ChatPlace {
        boolean skyblock = true;
        String area = "Hub";
        boolean dungeon = false;
        boolean experimentOpen = false;
        boolean menuOpen = false;
        Map<String, Integer> books = new HashMap<>();
        PowderContext powder = PowderContext.NONE;

        Place(String area) {
            this.area = area;
        }

        @Override
        public boolean skyblock() {
            return skyblock;
        }

        @Override
        public String area() {
            return area;
        }

        @Override
        public boolean dungeon() {
            return dungeon;
        }

        @Override
        public boolean sanctuary() {
            return false;
        }

        @Override
        public boolean alphaNetwork() {
            return false;
        }

        @Override
        public boolean experimentTableRecent(long now) {
            return experimentOpen;
        }

        @Override
        public Map<String, Integer> enchantedBooks() {
            return new HashMap<>(books);
        }

        @Override
        public boolean menuOpen() {
            return menuOpen;
        }

        @Override
        public PowderContext powderContext() {
            return powder;
        }
    }

    /** A sequence of lines through a machine, with a clock that the test advances */
    static final class Run {
        final ChatFilterEngine engine = new ChatFilterEngine();
        final ChatTabCategory config;
        final Place place;
        long now = 100_000L;
        /** Inventory > Pets > Pet Drop Rarity: does not come from the Chat tab but as its own value (since 2.12.8) */
        boolean petRarity = false;

        Run(ChatTabCategory config, Place place) {
            this.config = config;
            this.place = place;
        }

        /** A line (with colour codes) 20 milliseconds after the previous one */
        ChatVerdict line(String legacy) {
            now += 20;
            return engine.decide(plain(legacy), component(legacy), config, null, petRarity, place, now);
        }

        /** Advance the clock and ask what is due */
        ChatVerdict poll(long advanceMillis) {
            now += advanceMillis;
            return engine.poll(config, place, now);
        }
    }

    /** A verdict of the kind the test expects */
    static void assertKind(ChatVerdict.Kind kind, ChatVerdict v, String what) {
        assertEquals(kind, v.kind(), what);
    }

    /** The lines of a verdict as text with colour codes */
    static List<String> texts(ChatVerdict v) {
        return v.lines().stream().map(ChatVerdict.Line::legacyText).toList();
    }
}
