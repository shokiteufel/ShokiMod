package com.shokiteufel.shokimod.chat;

import com.shokiteufel.shokimod.data.ModConfig.ChatFilterTypesCategory;
import com.shokiteufel.shokimod.data.ModConfig.ChatTabCategory;

import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Shared code for the tests of the chat filters: fixed places, fresh settings, a line through a filter without memory. */
final class ChatTestSupport {

    /** A long line, as Hypixel puts it around blocks */
    static final String WRAP = "▬".repeat(64);

    static final ChatPlace HUB = ChatPlace.of(true, "Hub", false);
    static final ChatPlace DUNGEON = ChatPlace.of(true, "Catacombs", true);

    private ChatTestSupport() {
    }

    static ChatPlace at(String area) {
        return ChatPlace.of(true, area, false);
    }

    /** Settings with the switches of Chat Filter Types that the test needs */
    static ChatTabCategory types(Consumer<ChatFilterTypesCategory> on) {
        ChatTabCategory c = new ChatTabCategory();
        on.accept(c.filterTypes);
        return c;
    }

    /** Settings with the switches of Chat that the test needs */
    static ChatTabCategory chat(Consumer<ChatTabCategory> on) {
        ChatTabCategory c = new ChatTabCategory();
        on.accept(c);
        return c;
    }

    static ChatVerdict once(String line, ChatTabCategory c, ChatPlace p) {
        return new ChatFilterEngine().decide(line, c, p, 1000L);
    }

    static void assertHides(String line, ChatTabCategory c, ChatPlace p) {
        assertEquals(ChatVerdict.Kind.HIDE, once(line, c, p).kind(), "hidden: " + line);
    }

    static void assertShows(String line, ChatTabCategory c, ChatPlace p) {
        assertEquals(ChatVerdict.Kind.SHOW, once(line, c, p).kind(), "stays: " + line);
    }

    /** Every line is hidden with the switch - and stays when everything is off (by default) */
    static void assertTypeHides(Consumer<ChatFilterTypesCategory> on, ChatPlace p, String... lines) {
        for (String line : lines) {
            assertHides(line, types(on), p);
            assertShows(line, new ChatTabCategory(), p);
        }
    }

    /** Every line stays, even with the switch */
    static void assertTypeShows(Consumer<ChatFilterTypesCategory> on, ChatPlace p, String... lines) {
        for (String line : lines) assertShows(line, types(on), p);
    }

    /** Every line is hidden with the Chat switch - and stays when everything is off */
    static void assertChatHides(Consumer<ChatTabCategory> on, ChatPlace p, String... lines) {
        for (String line : lines) {
            assertHides(line, chat(on), p);
            assertShows(line, new ChatTabCategory(), p);
        }
    }

    static void assertChatShows(Consumer<ChatTabCategory> on, ChatPlace p, String... lines) {
        for (String line : lines) assertShows(line, chat(on), p);
    }
}
