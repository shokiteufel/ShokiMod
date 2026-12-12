package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.data.ModConfig.PlayerMessagesCategory;

import java.util.Map;
import java.util.function.Consumer;

/**
 * Shared code for the tests of Chat (part 4): lines with colour codes as {@link StyledText}, a place with player name and tab list, settings of Player Messages.
 */
final class Chat4Support {

    private Chat4Support() {
    }

    /** The line with colour codes, with real styles */
    static StyledText line(String legacy) {
        return StyledText.ofLegacy(legacy);
    }

    /** A text with colour codes in normal form (a code only on change) - for the comparison with {@link StyledText#legacy()} */
    static String normal(String legacy) {
        return StyledText.ofLegacy(legacy).legacy();
    }

    /** Settings of Player Messages, switched on, with the test's changes */
    static PlayerMessagesCategory on(Consumer<PlayerMessagesCategory> change) {
        PlayerMessagesCategory c = new PlayerMessagesCategory();
        c.enable = true;
        change.accept(c);
        return c;
    }

    /** A place that a test sets freely */
    static final class Place implements ChatPlace {
        boolean skyblock = true;
        String area = "Hub";
        String own = "";
        Map<String, TabPlayers.Extra> tab = Map.of();

        Place(String area) {
            this.area = area;
        }

        Place own(String name) {
            this.own = name;
            return this;
        }

        Place tab(Map<String, TabPlayers.Extra> tab) {
            this.tab = tab;
            return this;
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
            return false;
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
        public String ownName() {
            return own;
        }

        @Override
        public Map<String, TabPlayers.Extra> tabPlayers() {
            return tab;
        }
    }

    /** Taking apart, with the name "Me" and without a private island */
    static PlayerChatParser.Parsed parse(String legacy) {
        return PlayerChatParser.parse(line(legacy), "Me", false);
    }

    /**
     * A line through taking apart and putting together again: the result, or null if the line is not a player line or nothing changes.
     */
    static StyledText format(String legacy, PlayerMessagesCategory config, Place place) {
        StyledText in = line(legacy);
        PlayerChatParser.Parsed p = PlayerChatParser.parse(in, place.ownName(), place.privateIsland());
        if (p == null) return null;
        return PlayerChatFormatter.format(in, p, config, place);
    }
}
