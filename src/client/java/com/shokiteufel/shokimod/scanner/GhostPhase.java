package com.shokiteufel.shokimod.scanner;

import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dead in the mineshaft: as long as the player is a ghost, their inventory belongs to the server.
 *
 * Whoever dies in Kuudra (and similar instances) gets a different inventory for the waiting
 * time: Haunt, Open Shop and Purchase Revive in the hotbar, all their own things gone.
 * With the revival the real inventory comes back - and in portions over
 * several ticks. The comparison in {@link ItemChanges} saw additions in that: in the log of 05.11.
 * (Kuudra, three deaths) Terminator, Hyperion, Fire Veil Wand, Gemstone Gauntlet and
 * Aspect of the Void were in the box as finds, plus the find alarm including a message in party and
 * guild ("OMG!! RARE DROP! Terminator"). The bulk protection ({@code BULK_IDS}) only caught the
 * large part of the goods; the first portion had five types and was
 * below it. The three items of the ghost also counted as finds themselves at every death
 * (Open Shop at 600k).
 *
 * Here there is only the question "is the player currently a ghost?", without Minecraft classes,
 * so that it can be tested with the timeline from the log. Two signs count:
 *
 * <ul>
 *   <li><b>The ghost's items</b> in the hotbar. This is the exact
 *       sign: it is there as long as the player is dead, and is gone as soon as the real
 *       inventory is back.</li>
 *   <li><b>The death message</b> "You died! You will be respawned in N seconds." It comes
 *       before the inventory and also covers the case that the items are named differently.
 *       It applies for N seconds plus three, and a disappearance of the items ends it
 *       early - whoever buys themselves back with Purchase Revive should not have to wait.</li>
 * </ul>
 */
final class GhostPhase {

    /** What the server puts into the ghost's hotbar: control elements, never loot */
    private static final Set<String> GHOST_ITEMS = Set.of(
            "HAUNT_ABILITY", "KUUDRA_SHOP_ITEM", "AUTO_REVIVE_PERK_ITEM");

    /** "You died! You will be respawned in 20 seconds." - like this, and only like this, in the log of 05.11. */
    private static final Pattern DIED =
            Pattern.compile("^You died! You will be respawned in (\\d{1,3}) seconds?\\.?$");

    /** Extra on top of the announced time: the inventory comes back shortly before or after it expires */
    static final long MARGIN_MILLIS = 3_000L;
    /** 20 to 26 seconds have been seen. A number far above that is an error and does not keep the state for minutes */
    static final long MAX_SECONDS = 120L;

    /** What has changed in the state since it was last queried */
    enum Step { OFF, ENTERED, ON, LEFT }

    private boolean active;
    /** Are the ghost's items currently in the inventory? */
    private boolean marker;
    /** Until when the death message holds the state */
    private long until;

    /** Is this an item that only a ghost carries? */
    static boolean isGhostItem(String itemId) {
        return itemId != null && GHOST_ITEMS.contains(itemId);
    }

    /** A chat line. Returns whether it was one's own death message */
    boolean onChat(String plain, long now) {
        if (plain == null) return false;
        Matcher m = DIED.matcher(plain.trim());
        if (!m.matches()) return false;
        long seconds = Math.min(Long.parseLong(m.group(1)), MAX_SECONDS);
        until = now + seconds * 1_000L + MARGIN_MILLIS;
        return true;
    }

    /** The inventory has changed: are the ghost's items in it? */
    void onInventory(boolean ghostItemsPresent) {
        if (ghostItemsPresent) {
            marker = true;
        } else if (marker) {
            marker = false;
            // The real inventory is back. The announced time no longer applies
            until = 0L;
        }
    }

    /** The state of this tick. ENTERED and LEFT each come once, on the change */
    Step step(long now) {
        boolean on = marker || now < until;
        if (on == active) return on ? Step.ON : Step.OFF;
        active = on;
        return on ? Step.ENTERED : Step.LEFT;
    }

    boolean active() {
        return active;
    }

    void reset() {
        active = false;
        marker = false;
        until = 0L;
    }
}
