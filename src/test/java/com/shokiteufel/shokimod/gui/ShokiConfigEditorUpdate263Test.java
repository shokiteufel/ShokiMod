package com.shokiteufel.shokimod.gui;

import io.github.notenoughupdates.moulconfig.gui.MoulConfigEditor;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The places where the settings window builds on MoulConfig in order to hide entries with the 26.3 switch off (since 2.6.3).
 *
 * A test does not build the editor itself: MoulConfig fetches the running game's font for that. What can be checked is what the mod relies on - a
 * private field and an overridable method of MoulConfig. If that changes with a new MoulConfig version, this test trips, instead of the hiding
 * silently ceasing. The interaction with the real editor is verified on the running client.
 */
class ShokiConfigEditorUpdate263Test {

    @Test
    void moulConfigStillKeepsItsVisibleOptionsInTheFieldWeRead() throws NoSuchFieldException {
        Field field = MoulConfigEditor.class.getDeclaredField("currentlyVisibleOptions");
        assertTrue(Set.class.isAssignableFrom(field.getType()), "a Set from which we remove entries");
        assertFalse(Modifier.isFinal(field.getModifiers()) && Modifier.isStatic(field.getModifiers()));
    }

    @Test
    void theMethodThatRebuildsTheEntriesCanBeOverridden() throws NoSuchMethodException {
        Method method = MoulConfigEditor.class.getMethod("updateSearchResults", boolean.class);
        assertTrue(Modifier.isPublic(method.getModifiers()));
        assertFalse(Modifier.isFinal(method.getModifiers()), "otherwise our hook does not take effect");
        // and the mod overrides exactly that one
        assertEquals(ShokiConfigEditor.class, ShokiConfigEditor.class.getMethod("updateSearchResults", boolean.class).getDeclaringClass());
    }

    @Test
    void theCodeWordCheckGivesTheSameAnswerTwice() {
        assertFalse(ShokiConfigEditor.isSecret("some search"));
        assertFalse(ShokiConfigEditor.isSecret("some search"), "from the memo");
        assertFalse(ShokiConfigEditor.isSecret(""));
        assertFalse(ShokiConfigEditor.isSecret("fishing"));
    }
}
