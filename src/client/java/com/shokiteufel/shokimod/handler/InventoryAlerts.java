package com.shokiteufel.shokimod.handler;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Rare Loot: alerts that the inventory path has already reported - so that the chat line of the same find does not raise the alert again.
 *
 * <p>A find arrives in two ways: as a gain in the inventory and as a chat line ("CRAZY RARE DROP! (Overflux Capacitor)"). Which one is there first depends on the loot. With mob loot
 * (slayer boss, RNG meter) the gain comes first and the chat line one to two seconds after it (core log: "drop-zeile belegt (Fund war zuerst)"). The inventory path already knew
 * "chat first, inventory after" ({@code announced} in {@code RareLootHandler}); the reverse case was missing - the find raised the alert twice. Report of the user (5.12.): "with a single
 * boss there was now 2x loot message and after that then Doubled"; in the log of 6.12. the same loot appears twice as "alert tier 1", once from "inventory ..." and one second later from the
 * chat line.
 *
 * <p>Here the inventory path remembers its alert, and the chat line collects it ({@link #take}): it then does not raise the alert again and takes over the banner of the first alert, so that "Double or
 * Nothing" can still change it afterwards ("DOUBLED!!!" or "DELETED!!"). An alert applies to only one chat line - a second drop of the same item is reported again - and only for a limited time.
 *
 * <p>Pure (without Minecraft): the banner comes as an arbitrary value {@code T} (null: the alert had no banner). The identifiers of an item are its price spellings ({@code candidates}); a
 * match in one of them is enough.
 *
 * @param <T> what the alert showed (in the mod: the banner)
 */
final class InventoryAlerts<T> {

    /** A reported alert: when, and what it showed */
    private record Entry<T>(long at, T payload) {
    }

    /** The result of {@link #take}: there was an alert. {@code payload} is what it showed - null if it had no banner */
    record Taken<T>(T payload) {
    }

    /** No more than this many entries are kept; before that the expired ones are thrown out */
    private static final int MAX_ENTRIES = 200;

    private final long windowMillis;
    private final Map<String, Entry<T>> byId = new HashMap<>();

    /**
     * @param windowMillis for this long after the alert the chat line may collect it
     */
    InventoryAlerts(long windowMillis) {
        this.windowMillis = windowMillis;
    }

    /**
     * The inventory path has reported.
     *
     * @param candidates the spellings of the item
     * @param now        the clock in milliseconds
     * @param payload    what the alert showed (null: nothing)
     */
    synchronized void remember(List<String> candidates, long now, T payload) {
        if (candidates == null || candidates.isEmpty()) return;
        if (byId.size() > MAX_ENTRIES) purge(now);
        Entry<T> entry = new Entry<>(now, payload);
        for (String id : candidates) {
            if (id != null) byId.put(id, entry);
        }
    }

    /**
     * The chat line asks: has the inventory path just reported this item? If so, the alert is collected - there is no second time.
     *
     * @return the collected alert, or null if there was none (or none left)
     */
    synchronized Taken<T> take(List<String> candidates, long now) {
        if (candidates == null) return null;
        Entry<T> found = null;
        for (String id : candidates) {
            if (id == null) continue;
            Entry<T> e = byId.get(id);
            if (e != null && now - e.at() <= windowMillis) {
                found = e;
                break;
            }
        }
        if (found == null) return null;
        // The alert applies to all spellings of the item at once: it is gone
        Entry<T> gone = found;
        byId.values().removeIf(e -> e == gone);
        return new Taken<>(found.payload());
    }

    private void purge(long now) {
        byId.values().removeIf(e -> now - e.at() > windowMillis);
        if (byId.size() > MAX_ENTRIES) byId.clear();
    }

    synchronized int size() {
        return byId.size();
    }

    /** New world: whatever was still remembered no longer belongs here */
    synchronized void clear() {
        byId.clear();
    }
}
