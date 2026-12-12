package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.ModConfig;

import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Chat > Hide Clickable Hints at a place in the mod that can be tested without the game: the line for reordering in the Bazaar. (The invite lines and
 * those of the yearly winnings are created in the middle of methods that need the player; they use the same function {@code ClickableHints.attach}, which is
 * tested in {@code ClickableHintsTest}.)
 */
class ClickableHintsCallSitesTest {

    private static Component reorderWith(boolean hide) {
        ModConfig saved = ModConfig.INSTANCE;
        try {
            ModConfig.INSTANCE = new ModConfig();
            ModConfig.INSTANCE.chatTab.hideClickableHints = hide;
            return BazaarHelpers.reorderLine(new BazaarHelpers.Reorder("Wheat", 2_000, "12,345"));
        } finally {
            ModConfig.INSTANCE = saved;
        }
    }

    @Test
    void theReorderLineKeepsItsButtonFromTheStart() {
        Component line = reorderWith(false);
        assertTrue(line.getString().contains("[Click to order again]"));
        assertNull(line.getStyle().getClickEvent(), "only the button is clickable");
    }

    @Test
    void withTheSwitchTheReorderLineHasNoButtonButIsClickableAsAWhole() {
        Component line = reorderWith(true);
        String text = line.getString();
        assertFalse(text.contains("[Click to order again]"));
        assertTrue(text.contains("Bazaar buy order cancelled."));
        assertTrue(text.contains("2,000x Wheat"));
        assertTrue(text.contains("12,345 coins"));
        assertEquals("/shoki bzreorder", ((ClickEvent.RunCommand) line.getStyle().getClickEvent()).command());
        assertNotNull(line.getStyle().getHoverEvent());
    }
}
