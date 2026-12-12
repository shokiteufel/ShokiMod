package com.shokiteufel.shokimod.handler;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.function.ToIntFunction;

/**
 * One's own fishing hook - even when the field {@code player.fishing} does not (or no longer) name it.
 *
 * Occasion (28.11.2026, the user's Fishing log, "the last hook was not detected"): if one casts again right after reeling in, the new hook appeared in the log
 * (id 288094) and 100 ms later {@code player.fishing == null}, although the hook was still there in the game (screenshot: line and "!!" on the hook). Minecraft sets the field
 * unconditionally to {@code null} when a hook is removed on the client side ({@code FishingHook.onClientRemoval}); if the removal of the old hook arrives after the
 * new one, it deletes the pointer to the new one. Everything that depended on the field - the Hook display, the alert from the sound, the volume while fishing - then did not see the new
 * hook.
 *
 * Therefore: if the field names a living hook, it counts. Otherwise the world is searched for hooks that belong to the player ({@code getPlayerOwner() == player}); if there are
 * several (the old one, not yet removed, and the new one), the youngest wins - entity numbers grow over time. The search runs at most once per tick
 * (cache), and only if the field is empty.
 */
public final class OwnHook {

    /** This far around the player the search goes (a hook with the giant rod can lie far out) */
    private static final double SEARCH_RANGE = 96.0;

    private static Object cachedFor = null;
    private static long cachedAt = Long.MIN_VALUE;
    private static FishingHook cached = null;

    private OwnHook() {
    }

    /** One's own hook, or null if none is out */
    public static FishingHook of(LocalPlayer player) {
        if (player == null) return null;
        FishingHook field = player.fishing;
        if (field != null && !field.isRemoved()) return field;

        Level level = player.level();
        long now = level.getGameTime();
        if (cachedFor == player && cachedAt == now) return cached;
        List<FishingHook> own = level.getEntitiesOfClass(FishingHook.class, player.getBoundingBox().inflate(SEARCH_RANGE),
                hook -> !hook.isRemoved() && hook.getPlayerOwner() == player);
        cached = newest(own, FishingHook::getId);
        cachedFor = player;
        cachedAt = now;
        return cached;
    }

    /** Did the hook only come about through the search - does the field not name it? For the Fishing log */
    public static boolean foundBySearch(LocalPlayer player, FishingHook hook) {
        return player != null && hook != null && player.fishing != hook;
    }

    /** The youngest item of the list (the highest number); null for an empty list. Pure, so that the choice can be tested without the game */
    static <T> T newest(List<T> items, ToIntFunction<T> id) {
        T best = null;
        for (T item : items) {
            if (best == null || id.applyAsInt(item) > id.applyAsInt(best)) best = item;
        }
        return best;
    }
}
