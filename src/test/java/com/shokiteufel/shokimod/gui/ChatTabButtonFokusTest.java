package com.shokiteufel.shokimod.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.client.gui.navigation.ScreenDirection;
import net.minecraft.network.chat.Component;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The tab buttons above the chat must never get focus via the keys (report from the user 11.12.: arrow up brings back the old message, but it can no longer be edited).
 *
 * <p>Without a running game a button cannot be built (building it reads the game's font). So here it is created without a constructor; for the question "does a key lead
 * to it" {@code active} and {@code visible} are enough. An ordinary component serves as a counter-check: it returns the path - this is how the button would have behaved without the override.
 */
class ChatTabButtonFokusTest {

    /** An ordinary component, as ChatTabButton would be without the override */
    private static final class PlainWidget extends AbstractWidget {
        PlainWidget() {
            super(0, 0, 10, 10, Component.empty());
        }

        @Override
        protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
        }
    }

    private static <T extends AbstractWidget> T bare(Class<T> type) throws Exception {
        Field theUnsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        theUnsafe.setAccessible(true);
        Object unsafe = theUnsafe.get(null);
        Object widget = unsafe.getClass().getMethod("allocateInstance", Class.class).invoke(unsafe, type);
        T w = type.cast(widget);
        w.active = true;
        w.visible = true;
        return w;
    }

    @Test
    void anOrdinaryWidgetTakesTheFocusFromAnArrowKey() throws Exception {
        PlainWidget plain = bare(PlainWidget.class);
        assertNotNull(plain.nextFocusPath(new FocusNavigationEvent.ArrowNavigation(ScreenDirection.UP)),
                "without the override, arrow up leads to the component - that was the bug");
    }

    @Test
    void noArrowKeyLeadsToATabButton() throws Exception {
        ChatTabButton button = bare(ChatTabButton.class);
        for (ScreenDirection direction : ScreenDirection.values()) {
            assertNull(button.nextFocusPath(new FocusNavigationEvent.ArrowNavigation(direction)), "Arrow " + direction + " must not put focus on the button");
        }
    }

    @Test
    void theTabKeyDoesNotLeadToATabButtonEither() throws Exception {
        ChatTabButton button = bare(ChatTabButton.class);
        assertNull(button.nextFocusPath(new FocusNavigationEvent.TabNavigation(true)));
        assertNull(button.nextFocusPath(new FocusNavigationEvent.TabNavigation(false)));
    }
}
