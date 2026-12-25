package com.shokiteufel.shokimod.handler;

import net.minecraft.network.chat.ClickEvent;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class HideyhoSureTest {

    private static Component option(String text, ClickEvent click) {
        return Component.literal(text).withStyle(style -> style.withClickEvent(click));
    }

    private static ClickEvent answer(String key) {
        return new ClickEvent.Custom(Identifier.parse("skyblock:dialogue_response"), Optional.of(StringTag.valueOf(key)));
    }

    @Test
    void takesTheAnswerOfSureAndNotOfNoThanks() {
        Component line = Component.literal("Select an option: ")
                .append(option("§a[Sure] ", answer("r_4_1")))
                .append(option("§c[No thanks...] ", answer("r_4_2")));
        assertEquals(answer("r_4_1"), HideyhoSure.sureClick(line));
    }

    @Test
    void theStoredButtonNumberIsTheMouseAndLettersStayKeys() {
        assertEquals(ShortcutHandler.mouseCode(1), HideyhoSure.keyCode(1));
        assertEquals(4, HideyhoSure.keyCode(4));
        assertEquals(0, HideyhoSure.keyCode(-1));
    }

    @Test
    void aLineWithoutSureHasNoCommand() {
        assertNull(HideyhoSure.sureClick(Component.literal("Select an option: ").append(option("[No thanks...]", answer("r_4_2")))));
    }
}
