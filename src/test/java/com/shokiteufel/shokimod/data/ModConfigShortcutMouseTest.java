package com.shokiteufel.shokimod.data;

import com.mojang.blaze3d.platform.InputConstants;
import com.shokiteufel.shokimod.handler.ShortcutHandler;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Shortcuts on a mouse button (2.9.4): the key code of a mouse button is in the settings file like any other; a file from the time before stays as it was.
 */
class ModConfigShortcutMouseTest {

    private static Shortcut shortcut(int key, String command, boolean enabled) {
        Shortcut s = new Shortcut();
        s.key = key;
        s.command = command;
        s.enabled = enabled;
        return s;
    }

    @Test
    void aMouseCodeSurvivesSavingAndLoading() {
        ModConfig c = new ModConfig();
        c.shortcuts.add(shortcut(ShortcutHandler.mouseCode(InputConstants.MOUSE_BUTTON_4), "/warp garden", true));
        ModConfig again = ModConfig.GSON.fromJson(ModConfig.GSON.toJson(c), ModConfig.class);
        assertEquals(1, again.shortcuts.size());
        assertEquals(1004, again.shortcuts.get(0).key);
        assertEquals("/warp garden", again.shortcuts.get(0).command);
        assertTrue(again.shortcuts.get(0).isActive(), "with mouse button and text the entry is valid");
    }

    @Test
    void aFileFromBeforeKeepsItsKeyboardShortcuts() {
        ModConfig c = ModConfig.GSON.fromJson("{\"shortcuts\":[{\"key\":71,\"command\":\"/hub\",\"enabled\":true},{\"key\":341,\"command\":\"/is\",\"enabled\":false}]}", ModConfig.class);
        assertEquals(2, c.shortcuts.size());
        assertEquals(71, c.shortcuts.get(0).key);
        assertFalse(ShortcutHandler.isMouseCode(c.shortcuts.get(0).key));
        assertEquals(341, c.shortcuts.get(1).key);
    }

    @Test
    void twoEntriesOnTheSameMouseButtonKeepOnlyTheFirstTickedOne() {
        int code = ShortcutHandler.mouseCode(InputConstants.MOUSE_BUTTON_MIDDLE);
        List<Shortcut> all = new ArrayList<>(List.of(shortcut(code, "/a", true), shortcut(code, "/b", true)));
        Shortcut.normalize(all);
        assertTrue(all.get(0).enabled);
        assertFalse(all.get(1).enabled, "the same rule as for every key: only one entry per key is on");
    }

    @Test
    void aMouseButtonAndAKeyboardKeyDoNotShareTheirTickedStatus() {
        List<Shortcut> all = new ArrayList<>(List.of(
                shortcut(ShortcutHandler.mouseCode(InputConstants.MOUSE_BUTTON_4), "/a", true),
                shortcut(71, "/b", true)));
        Shortcut.normalize(all);
        assertTrue(all.get(0).enabled);
        assertTrue(all.get(1).enabled, "the mouse button and the key G are two keys");
    }

    @Test
    void takingOverAMouseButtonSwitchesTheOtherEntryOnThatButtonOff() {
        int code = ShortcutHandler.mouseCode(InputConstants.MOUSE_BUTTON_5);
        Shortcut first = shortcut(code, "/a", true);
        Shortcut second = shortcut(code, "/b", true);
        List<Shortcut> all = new ArrayList<>(List.of(first, second));
        second.takeOverKey(all);
        assertFalse(first.enabled);
        assertTrue(second.enabled);
    }
}
