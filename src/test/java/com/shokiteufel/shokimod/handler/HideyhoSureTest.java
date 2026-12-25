package com.shokiteufel.shokimod.handler;

import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class HideyhoSureTest {

    private static Component option(String text, String command) {
        return Component.literal(text).withStyle(style -> style.withClickEvent(new ClickEvent.RunCommand(command)));
    }

    @Test
    void takesTheCommandOfSureAndNotOfNoThanks() {
        Component line = Component.literal("Select an option: ")
                .append(option("§a[Sure] ", "/selectnpcoption hideyho yes"))
                .append(option("§c[No thanks...] ", "/selectnpcoption hideyho no"));
        assertEquals("selectnpcoption hideyho yes", HideyhoSure.sureCommand(line));
    }

    @Test
    void theStoredButtonNumberIsTheMouseAndLettersStayKeys() {
        assertEquals(ShortcutHandler.mouseCode(1), HideyhoSure.keyCode(1));
        assertEquals(4, HideyhoSure.keyCode(4));
        assertEquals(0, HideyhoSure.keyCode(-1));
    }

    @Test
    void aLineWithoutSureHasNoCommand() {
        assertNull(HideyhoSure.sureCommand(Component.literal("Select an option: ").append(option("[No thanks...]", "/x"))));
    }
}
