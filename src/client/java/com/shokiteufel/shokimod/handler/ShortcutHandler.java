package com.shokiteufel.shokimod.handler;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.Shortcut;
import com.shokiteufel.shokimod.gui.ShortcutScreen;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;

/**
 * Keys that send a command or sentence: press the key, the text goes into chat.
 *
 * A mouse button can also be the key (since 2.9.4, a user's wish): middle, right and the side buttons; it is stored as key code {@link #MOUSE_BASE} plus the game's
 * button ({@link #mouseCode}). Its state is supplied by {@link MouseButtonState}.
 *
 * Exactly once per press. Nothing is repeated while held, and there is at least a short pause
 * between two sends - the key is a shortcut for what you would otherwise type, not
 * rapid fire. Only the moment at which the key arrives at the bottom counts.
 *
 * The pause is {@link #GAP_MILLIS} long, as in Skyblocker ({@code KEY_BINDING_COOLDOWN}); up to 1.18.9
 * it was 400, and a further press within this time was lost. Now it waits: another key pressed during the
 * pause is sent right afterwards; the same press twice (a double tapper, a bouncing contact)
 * counts once. And the keys are not only polled once per tick (every 50 ms) but in every frame
 * ({@link #pollFrame}): that saves half the tick time on average and lets no short tap slip through between two
 * ticks.
 *
 * Sending only happens when the mouse pointer is grabbed by the game, i.e. no window is open:
 * whoever is typing in chat, in the inventory or on a sign triggers nothing. A key that is still held
 * does not count as a new press after a window is closed.
 *
 * The keys are polled, not registered as key bindings of the game: that way they are freely
 * selectable and do not show up in the controls settings.
 */
public final class ShortcutHandler {

    /** At least this much pause lies between two sends: 200 ms as in Skyblocker, up to 1.18.9 it was 400 */
    static final long GAP_MILLIS = 200L;

    /**
     * A mouse button as a key code: 1000 plus the game's button (1002 = middle, 1003 = right, 1004 = button 4 ...). Keyboard codes only go up to about 350 - the two
     * ranges do not touch, and a file from before that time stays as it was.
     */
    public static final int MOUSE_BASE = 1000;

    /**
     * Which keys were down at the last poll - for the moment of the press.
     *
     * Polling happens in every frame and in every tick. Previously this created a list, a table key -> down
     * and a set of the keys already seen each time, all with boxed numbers; now there are three sets of numbers that stay
     * and are only emptied. What they express is the same: a key that is not in here was not down.
     */
    private static IntOpenHashSet wasDown = new IntOpenHashSet();
    /** The keys that are down in this pass - becomes {@link #wasDown} after the pass */
    private static IntOpenHashSet nowDown = new IntOpenHashSet();
    /** The keys that already had an entry in this pass: per key only the first enabled one counts */
    private static final IntOpenHashSet seenKeys = new IntOpenHashSet();
    /** Pressed, but not yet sent because of the pause - in the order of the presses, at most one per key */
    private static final java.util.ArrayDeque<Shortcut> queued = new java.util.ArrayDeque<>();
    /** Far enough back that the first press never falls within the pause - and without overflow in the calculation */
    private static long lastSent = Long.MIN_VALUE / 2;
    private static int lastSentKey = 0;
    private static boolean openRequested = false;

    // The query "is the key down?" is called isKeyDown(Window, int) in 26.1 and 26.2, from 26.3 on
    // isKeyDown(int). The build is for 26.3, where it is called directly (isDown); the lookup
    // here is now only the fallback in case the method does not exist at runtime after all.
    private static boolean directMissing = false;
    private static boolean resolved = false;
    private static Method isDownKey;
    private static Method isDownWindowKey;
    private static boolean warnedKeys = false;

    private ShortcutHandler() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(ShortcutHandler::tick);
    }

    /** /shoki shortcut: the window opens in the next tick, once the chat is closed */
    public static void requestOpen() {
        openRequested = true;
    }

    /** The key code of a mouse button of the game (1 = left ... 8): {@link #MOUSE_BASE} plus the button */
    public static int mouseCode(int button) {
        return MOUSE_BASE + button;
    }

    /** Is this key code a mouse button? */
    public static boolean isMouseCode(int key) {
        return key > MOUSE_BASE && key <= MOUSE_BASE + InputConstants.MOUSE_BUTTON_8;
    }

    /** The name of a mouse button as it appears in the line of the shortcut: "Mouse Middle", "Mouse Right", "Mouse 4" */
    static String mouseName(int button) {
        if (button == InputConstants.MOUSE_BUTTON_LEFT) return "Mouse Left";
        if (button == InputConstants.MOUSE_BUTTON_MIDDLE) return "Mouse Middle";
        if (button == InputConstants.MOUSE_BUTTON_RIGHT) return "Mouse Right";
        return "Mouse " + button;
    }

    /** The name of a key as the game writes it in the controls */
    public static String keyName(int key) {
        if (key == 0) return "None";
        if (isMouseCode(key)) return mouseName(key - MOUSE_BASE);
        String fromGame = null;
        try {
            fromGame = InputConstants.Type.KEYBOARD.getOrCreate(key).getDisplayName().getString();
        } catch (RuntimeException e) {
            // then our own table applies
        }
        return readableKeyName(key, fromGame);
    }

    /**
     * Pure: the name of a key as displayed. The game sometimes names a key only by its raw key ("key.keyboard.341" when the language file does not know the
     * name - that is how it appeared in the sentence "Bypass by holding key.keyboard.341" of the locked visitor buttons); then our own name applies ("Left Control").
     *
     * @param fromGame what the game delivered as the name, or null
     */
    static String readableKeyName(int key, String fromGame) {
        if (fromGame != null && !fromGame.isBlank() && !fromGame.startsWith("key.")) return fromGame;
        return fallbackKeyName(key);
    }

    /** Our own name of a key (GLFW code): letters, digits, arrows, F keys, Shift/Ctrl/Alt, numpad; otherwise "Key 123" */
    static String fallbackKeyName(int key) {
        if (key >= 65 && key <= 90) return String.valueOf((char) key);
        if (key >= 48 && key <= 57) return String.valueOf((char) key);
        if (key >= 290 && key <= 314) return "F" + (key - 289);
        if (key >= 320 && key <= 329) return "Keypad " + (key - 320);
        return switch (key) {
            case 32 -> "Space";
            case 39 -> "'";
            case 44 -> ",";
            case 45 -> "-";
            case 46 -> ".";
            case 47 -> "/";
            case 59 -> ";";
            case 61 -> "=";
            case 91 -> "[";
            case 92 -> "\\";
            case 93 -> "]";
            case 96 -> "`";
            case 256 -> "Escape";
            case 257 -> "Enter";
            case 258 -> "Tab";
            case 259 -> "Backspace";
            case 260 -> "Insert";
            case 261 -> "Delete";
            case 262 -> "Right Arrow";
            case 263 -> "Left Arrow";
            case 264 -> "Down Arrow";
            case 265 -> "Up Arrow";
            case 266 -> "Page Up";
            case 267 -> "Page Down";
            case 268 -> "Home";
            case 269 -> "End";
            case 280 -> "Caps Lock";
            case 281 -> "Scroll Lock";
            case 282 -> "Num Lock";
            case 283 -> "Print Screen";
            case 284 -> "Pause";
            case 330 -> "Keypad .";
            case 331 -> "Keypad /";
            case 332 -> "Keypad *";
            case 333 -> "Keypad -";
            case 334 -> "Keypad +";
            case 335 -> "Keypad Enter";
            case 336 -> "Keypad =";
            case 340 -> "Left Shift";
            case 341 -> "Left Control";
            case 342 -> "Left Alt";
            case 343 -> "Left Super";
            case 344 -> "Right Shift";
            case 345 -> "Right Control";
            case 346 -> "Right Alt";
            case 347 -> "Right Super";
            case 348 -> "Menu";
            default -> "Key " + key;
        };
    }

    private static void tick(Minecraft client) {
        if (openRequested) {
            openRequested = false;
            client.setScreenAndShow(new ShortcutScreen());
            return;
        }

        poll(client);
    }

    /**
     * Called from the drawing of every frame ({@code WorldTextRenderMixin}): the keys are not only polled in the tick.
     * A tick is 50 ms long; whoever taps the key for less would have pressed and released between two polls.
     * {@code wasDown} remembers when a key is down - whether tick or frame sees it first does not matter, it is sent once.
     */
    public static void pollFrame(Minecraft client) {
        poll(client);
    }

    private static void poll(Minecraft client) {
        // Without focus the release of a mouse button does not arrive: then none counts as down
        if (!client.isWindowActive()) MouseButtonState.clear();
        List<Shortcut> list = ModConfig.INSTANCE.shortcuts;
        ClientPacketListener connection = client.getConnection();
        if (list == null || list.isEmpty() || client.player == null || connection == null) {
            if (!wasDown.isEmpty()) wasDown.clear();
            queued.clear();
            return;
        }

        // No window open and the game in the foreground: then a press counts
        boolean canFire = client.mouseHandler.isMouseGrabbed() && client.isWindowActive();
        List<Shortcut> fire = step(list, IS_DOWN, canFire, System.currentTimeMillis());
        // Almost always there is nothing to send: then no loop over the empty list either
        if (fire.isEmpty()) return;
        for (Shortcut shortcut : fire) send(connection, shortcut);
    }

    /** The question to the keyboard, created once */
    private static final java.util.function.IntPredicate IS_DOWN = ShortcutHandler::isDown;

    /** One pass: detect the new presses and decide what is sent now. With clock and key state as parameters, so that this can be tested without waiting */
    static List<Shortcut> step(List<Shortcut> list, java.util.function.IntPredicate isDown, boolean canFire, long now) {
        return schedule(due(list, isDown, canFire), canFire, now);
    }

    /**
     * When what is sent.
     *
     * At most one send per pass, and after it a pause of {@link #GAP_MILLIS}. A press during the pause is not lost, it
     * waits and goes out on the first pass after the pause - unless it is the same press as the one just sent (a
     * double tapper) or the same key is already waiting: then it does not count again. If no press is allowed any more (a window
     * opened), whatever was waiting expires: a command that only appears in chat later is not the one that was meant.
     */
    static List<Shortcut> schedule(List<Shortcut> pressed, boolean canFire, long now) {
        if (!canFire) {
            queued.clear();
            return List.of();
        }
        // Without a new press (the normal case, per frame) there is nothing to go through here
        if (!pressed.isEmpty()) {
            for (Shortcut press : pressed) {
                if (press.key == lastSentKey && now - lastSent < GAP_MILLIS) continue;
                boolean waiting = false;
                for (Shortcut other : queued) {
                    if (other.key == press.key) {
                        waiting = true;
                        break;
                    }
                }
                if (!waiting) queued.add(press);
            }
        }
        if (queued.isEmpty() || now - lastSent < GAP_MILLIS) return List.of();

        Shortcut next = queued.poll();
        lastSent = now;
        lastSentKey = next.key;
        return List.of(next);
    }

    /** Forget everything left over from earlier - for checks */
    static void reset() {
        wasDown.clear();
        nowDown.clear();
        seenKeys.clear();
        queued.clear();
        lastSent = Long.MIN_VALUE / 2;
        lastSentKey = 0;
    }

    /**
     * Which entries are sent off this tick.
     *
     * An entry is due if its key is down now, was not in the tick before and
     * sending is allowed. The state of the keys is carried forward in any case - even if a
     * window is open - so that a key that is still held does not count as a new press on
     * closing. Per key at most one entry comes into question: the first enabled one.
     */
    static List<Shortcut> due(List<Shortcut> list, java.util.function.IntPredicate isDown, boolean canFire) {
        // A list only comes into being with the first new press - so in almost every pass none
        List<Shortcut> out = null;
        IntOpenHashSet now = nowDown;
        now.clear();
        seenKeys.clear();
        for (Shortcut shortcut : list) {
            if (shortcut == null || !shortcut.isActive() || !seenKeys.add(shortcut.key)) continue;

            boolean down = isDown.test(shortcut.key);
            if (down) now.add(shortcut.key);
            boolean before = wasDown.contains(shortcut.key);
            if (down && !before && canFire) {
                if (out == null) out = new java.util.ArrayList<>();
                out.add(shortcut);
            }
        }
        // Only now the new state applies - if the query breaks off midway, the old one stays, as before
        nowDown = wasDown;
        wasDown = now;
        return out == null ? List.of() : out;
    }

    private static void send(ClientPacketListener connection, Shortcut shortcut) {
        String text = shortcut.command.trim();
        if (text.isEmpty() || text.equals("/")) return;
        if (text.startsWith("/")) connection.sendCommand(text.substring(1));
        else connection.sendChat(text);
    }

    /** Is the key down now? Also for the hotspot key */
    public static boolean isDown(int key) {
        // A mouse button: state from the mixin (the game's keyboard query does not know it)
        if (isMouseCode(key)) return MouseButtonState.isDown(key - MOUSE_BASE);
        // 26.3: InputConstants.isKeyDown(int), directly. Via Method.invoke the key was boxed and a
        // parameter array created on every query - and it is queried per frame, per entry. It is the same method that the lookup found
        if (!directMissing) {
            try {
                return InputConstants.isKeyDown(key);
            } catch (LinkageError e) {
                // The method is missing in this game: from now on the old way via the lookup
                directMissing = true;
            } catch (RuntimeException e) {
                if (!warnedKeys) {
                    warnedKeys = true;
                    ShokiMod.LOGGER.warn("[Shortcut] could not read the keyboard", e);
                }
                return false;
            }
        }
        try {
            if (!resolved) resolve();
            if (isDownKey != null) return (boolean) isDownKey.invoke(null, key);
            if (isDownWindowKey != null) {
                Window window = Minecraft.getInstance().getWindow();
                return window != null && (boolean) isDownWindowKey.invoke(null, window, key);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!warnedKeys) {
                warnedKeys = true;
                ShokiMod.LOGGER.warn("[Shortcut] could not read the keyboard", e);
            }
        }
        return false;
    }

    private static void resolve() {
        resolved = true;
        for (Method method : InputConstants.class.getMethods()) {
            if (!method.getName().equals("isKeyDown") || !Modifier.isStatic(method.getModifiers())) continue;
            Class<?>[] types = method.getParameterTypes();
            if (types.length == 1 && types[0] == int.class) isDownKey = method;
            else if (types.length == 2 && types[0] == Window.class && types[1] == int.class) isDownWindowKey = method;
        }
        if (isDownKey == null && isDownWindowKey == null) {
            ShokiMod.LOGGER.warn("[Shortcut] no keyboard query found - shortcuts will not fire");
        }
    }
}
