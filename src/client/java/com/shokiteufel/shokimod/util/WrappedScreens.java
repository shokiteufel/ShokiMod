package com.shokiteufel.shokimod.util;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The container window behind a window of another mod that stands in for it.
 *
 * <p>A storage overview can be a window of its own that keeps the game's container window inside instead of drawing over it (NoammAddons from 1.3.8 on: the open window
 * is then no container window any more, and Chest value saw no page - the user, 22.12.: "with Noamm's storage overlay you still do not see the value"). Such a window
 * hands its container window out through a public method without parameters; that is looked for once per class, by the type it returns and not by any mod's name.
 */
public final class WrappedScreens {

    private static final Map<Class<?>, Object> GETTERS = new ConcurrentHashMap<>();
    private static final Object NONE = new Object();

    private WrappedScreens() {
    }

    /** The container window that is open: the window itself, or the one a stand-in window keeps; null if there is none */
    public static AbstractContainerScreen<?> containerOf(Screen screen) {
        if (screen == null) return null;
        if (screen instanceof AbstractContainerScreen<?> container) return container;
        Object getter = GETTERS.computeIfAbsent(screen.getClass(), WrappedScreens::find);
        if (getter == NONE) return null;
        try {
            return ((Method) getter).invoke(screen) instanceof AbstractContainerScreen<?> inner ? inner : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            GETTERS.put(screen.getClass(), NONE);
            return null;
        }
    }

    /** Does this window stand in for a container window (and is not one itself)? */
    public static boolean standsIn(Screen screen) {
        return screen != null && !(screen instanceof AbstractContainerScreen<?>) && containerOf(screen) != null;
    }

    /** Pure: the public method without parameters of this class that returns a container window, or the marker for none. The game's own windows have none */
    static Object find(Class<?> type) {
        if (type.getName().startsWith("net.minecraft.")) return NONE;
        for (Method method : type.getMethods()) {
            if (method.getParameterCount() != 0 || Modifier.isStatic(method.getModifiers())) continue;
            if (!AbstractContainerScreen.class.isAssignableFrom(method.getReturnType())) continue;
            try {
                method.setAccessible(true);
            } catch (RuntimeException e) {
                continue;
            }
            return method;
        }
        return NONE;
    }
}
