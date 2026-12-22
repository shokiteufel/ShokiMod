package com.shokiteufel.shokimod.util;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class WrappedScreensTest {

    /** Shaped like a storage overview that keeps the container window inside */
    public static class StandIn {
        public ContainerScreen getContainerScreen() {
            return null;
        }

        public String getTitleText() {
            return "";
        }
    }

    public static class Plain {
        public AbstractContainerScreen<?> withArgument(int page) {
            return null;
        }
    }

    @Test
    void theGetterIsFoundByWhatItReturns() {
        Object found = WrappedScreens.find(StandIn.class);
        assertEquals("getContainerScreen", assertInstanceOf(Method.class, found).getName());
    }

    @Test
    void aWindowWithoutSuchAGetterIsNoStandIn() {
        assertFalse(WrappedScreens.find(Plain.class) instanceof Method);
        assertFalse(WrappedScreens.find(net.minecraft.client.gui.screens.ChatScreen.class) instanceof Method);
    }
}
