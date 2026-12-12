package com.shokiteufel.shokimod.data;

import com.google.gson.annotations.Expose;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A key that sends a command or chat text - once per press.
 *
 * More than one entry can be on a key, but only one of them is on: whoever ticks
 * one removes the tick from the others on the same key. That way all
 * variants stay saved, and one click switches which one applies.
 */
public class Shortcut {

    /** The key code (GLFW), 0 means: no key chosen yet; from 1001 on a mouse button (1000 plus the game's button, see ShortcutHandler.MOUSE_BASE) */
    @Expose
    public int key = 0;

    /** What is sent. With "/" at the start a command, otherwise a sentence into the chat */
    @Expose
    public String command = "";

    @Expose
    public boolean enabled = true;

    /** Nothing entered yet: such an entry is discarded when the window is closed */
    public boolean isUntouched() {
        return key == 0 && (command == null || command.isBlank());
    }

    /** Does this entry currently apply? Without key and without text there is nothing to do */
    public boolean isActive() {
        return enabled && key != 0 && command != null && !command.isBlank();
    }

    /**
     * Makes this entry the only switched-on one on its key.
     *
     * Applies to every touch that wants to leave the entry on or switch it on: setting the tick
     * and also choosing a key on which another one already is. The one touched last
     * wins - what you are doing right now is what you mean.
     */
    public void takeOverKey(List<Shortcut> all) {
        if (key == 0) return;
        for (Shortcut other : all) {
            if (other != this && other.key == key) other.enabled = false;
        }
    }

    /**
     * After loading: on each key at most the first switched-on entry stays on.
     * A hand-edited file should not put two commands on one press.
     */
    public static void normalize(List<Shortcut> all) {
        all.removeIf(java.util.Objects::isNull);
        Set<Integer> taken = new HashSet<>();
        for (Shortcut shortcut : all) {
            if (shortcut.command == null) shortcut.command = "";
            if (!shortcut.enabled || shortcut.key == 0) continue;
            if (!taken.add(shortcut.key)) shortcut.enabled = false;
        }
    }
}
