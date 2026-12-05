package com.shokiteufel.shokimod.handler;

import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

/** Search overlay: das Lesen der vier Zeilen eines Schildes (der Rest braucht das Spiel) */
class SearchOverlayTest {

    @Test
    void fourLinesAreReadAsTheyAre() {
        List<Component> messages = List.of(Component.literal("glow"), Component.literal(""), Component.literal("^^^^^^^^^^^^^^^"), Component.literal("Enter query"));
        assertArrayEquals(new String[] {"glow", "", "^^^^^^^^^^^^^^^", "Enter query"}, SearchOverlay.linesOf(messages));
    }

    @Test
    void aMissingLineIsEmpty() {
        assertArrayEquals(new String[] {"a", "", "", ""}, SearchOverlay.linesOf(List.of(Component.literal("a"))));
        assertArrayEquals(new String[] {"", "", "", ""}, SearchOverlay.linesOf(List.of()));
        assertArrayEquals(new String[] {"", "", "", ""}, SearchOverlay.linesOf(null));
    }

    @Test
    void aNullEntryIsEmpty() {
        List<Component> messages = new ArrayList<>();
        messages.add(null);
        messages.add(Component.literal("b"));
        assertArrayEquals(new String[] {"", "b", "", ""}, SearchOverlay.linesOf(messages));
    }

    @Test
    void moreThanFourLinesAreCutAtFour() {
        List<Component> messages = List.of(Component.literal("1"), Component.literal("2"), Component.literal("3"), Component.literal("4"), Component.literal("5"));
        assertArrayEquals(new String[] {"1", "2", "3", "4"}, SearchOverlay.linesOf(messages));
    }
}
