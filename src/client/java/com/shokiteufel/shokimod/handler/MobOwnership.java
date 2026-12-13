package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.util.SeaCreatures;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Whose sea creature just died: one's own or someone else's (loot share).
 *
 * <p>The idea is from DyeAddons by Anlg (CC0-1.0, {@code events/KillEventHandler.kt}): Hypixel never says whose a creature is, but it
 * says "A Squid appeared" (and the like) only to the one who fished it up. So every own catch is remembered by name, and the next name
 * tag with that name that shows up nearby is taken as one's own; every other name tag belongs to someone else. A name tag whose health
 * reaches 0 is a death. This is a description of how it works there - the code here is written anew.
 *
 * <p>What it is used for: {@link RareLootHandler} decides from the chat whether a find is shared loot (the receipt "LOOT SHARE You received
 * loot for assisting ..." right before it). That is wrong when one's own creature dies shortly after someone else's: no line lies in
 * between, and one's own drop is called a loot share. If only own creatures died around the drop line, the find is one's own after all.
 * In every other case (nothing seen, or both kinds died in the same moment) the chat decides as before.
 *
 * <p>Name tags are only read while it can matter: for five minutes after an own catch or a loot share receipt.
 */
public final class MobOwnership {

    /** An own catch waits this long for its name tag; after that it no longer makes a later creature of the same name one's own */
    static final long PENDING_MILLIS = 60_000L;
    /** A death counts for a drop line if it was seen at most this long before the line ... */
    static final long BEFORE_MILLIS = 100L;
    /** ... or this long after it: the chat line comes before the name tag shows 0, and the name tags are read once per tick */
    static final long AFTER_MILLIS = 200L;
    /** So long after a drop line the answer is final - whoever asks waits this long */
    public static final long DECIDE_AFTER_MILLIS = 250L;
    /** Deaths older than this are forgotten */
    private static final long DEATH_MEMORY_MILLIS = 5_000L;
    /** Reading stops this long after the last own catch or loot share receipt */
    private static final long ACTIVE_MILLIS = 5 * 60_000L;
    /** A little more than the reach of the loot share (30 blocks), so that a creature at the edge is not missed */
    private static final double RANGE = 40.0;

    private static final Pattern DOUBLE_HOOK = Pattern.compile("^It's a Double Hook!");
    private static final Pattern COCOONED = Pattern.compile("^CAUGHT! You cocooned (?:a|an) (?<name>.+)!$");
    private static final Pattern RECEIPT = Pattern.compile("^LOOT SHARE!? You received .+ (?:for assisting|from) .+$", Pattern.CASE_INSENSITIVE);

    /** What the deaths around a drop line say */
    public enum Verdict {
        /** Only own creatures died */
        OWN,
        /** Only creatures of others died */
        SHARED,
        /** Both kinds died in the same moment */
        MIXED,
        /** No death was seen */
        UNKNOWN
    }

    /** The memory, without the game - so that it can be tested */
    static final class Core {

        private record Pending(String name, long at) {
        }

        private record Death(long at, boolean owned, String name) {
        }

        private static final class Tag {
            final String name;
            final boolean owned;
            boolean dead;

            Tag(String name, boolean owned) {
                this.name = name;
                this.owned = owned;
            }
        }

        private final ArrayList<Pending> pending = new ArrayList<>();
        private final HashMap<Integer, Tag> tags = new HashMap<>();
        private final ArrayDeque<Death> deaths = new ArrayDeque<>();

        /** An own catch: the next {@code count} name tags with this name are one's own */
        void caught(String name, int count, long now) {
            if (name == null || name.isEmpty()) return;
            if (pending.size() > 64) pending.clear();
            for (int i = 0; i < count; i++) pending.add(new Pending(name, now));
        }

        /** A name tag as it stands now. The first sighting decides whose it is; health 0 is its death (counted once) */
        void seen(int id, String name, double hp, long now) {
            Tag tag = tags.get(id);
            if (tag == null || !tag.name.equalsIgnoreCase(name)) {
                tag = new Tag(name, takePending(name, now));
                tags.put(id, tag);
            }
            if (hp <= 0.0 && !tag.dead) {
                tag.dead = true;
                deaths.addLast(new Death(now, tag.owned, tag.name));
            }
            while (!deaths.isEmpty() && now - deaths.peekFirst().at() > DEATH_MEMORY_MILLIS) deaths.removeFirst();
        }

        private boolean takePending(String name, long now) {
            for (Iterator<Pending> it = pending.iterator(); it.hasNext(); ) {
                Pending p = it.next();
                if (now - p.at() > PENDING_MILLIS) {
                    it.remove();
                } else if (p.name().equalsIgnoreCase(name)) {
                    it.remove();
                    return true;
                }
            }
            return false;
        }

        /** Name tags that are gone are forgotten (their numbers are given out again) */
        void retain(Set<Integer> present) {
            tags.keySet().retainAll(present);
        }

        /** Is this name tag taken as one's own? (null: not known) */
        Boolean owned(int id) {
            Tag tag = tags.get(id);
            return tag == null ? null : tag.owned;
        }

        Verdict verdict(long lineAt) {
            boolean own = false;
            boolean foreign = false;
            for (Death d : deaths) {
                if (d.at() < lineAt - BEFORE_MILLIS || d.at() > lineAt + AFTER_MILLIS) continue;
                if (d.owned()) own = true;
                else foreign = true;
            }
            if (own && foreign) return Verdict.MIXED;
            if (own) return Verdict.OWN;
            return foreign ? Verdict.SHARED : Verdict.UNKNOWN;
        }

        /** The deaths around a line, for the diagnostics: "own Squid, other Sea Witch" */
        String describe(long lineAt) {
            StringBuilder sb = new StringBuilder();
            for (Death d : deaths) {
                if (d.at() < lineAt - BEFORE_MILLIS || d.at() > lineAt + AFTER_MILLIS) continue;
                if (sb.length() > 0) sb.append(", ");
                sb.append(d.owned() ? "own " : "other ").append(d.name());
            }
            return sb.length() == 0 ? "no death seen" : sb.toString();
        }

        boolean isEmpty() {
            return pending.isEmpty() && tags.isEmpty() && deaths.isEmpty();
        }

        void clear() {
            pending.clear();
            tags.clear();
            deaths.clear();
        }
    }

    private static final Core CORE = new Core();
    /** The text of each name tag at the last reading: an unchanged tag is not parsed again */
    private static final Map<Integer, String> lastRaw = new HashMap<>();
    private static final Set<Integer> present = new HashSet<>();
    private static long lastActivityAt = 0L;
    private static boolean doubleHook = false;

    private MobOwnership() {
    }

    /** Are the name tags being read right now? */
    public static boolean watching(long now) {
        return lastActivityAt > 0L && now - lastActivityAt <= ACTIVE_MILLIS;
    }

    /** Every chat line that is not from another player (without colour codes): own catches and loot share receipts */
    public static void onChatMessage(String clean, long now) {
        if (clean == null || clean.isEmpty()) return;
        if (DOUBLE_HOOK.matcher(clean).find()) {
            doubleHook = true;
            return;
        }
        Matcher cocoon = COCOONED.matcher(clean);
        if (cocoon.matches()) {
            SeaCreatures.Creature creature = SeaCreatures.byName(cocoon.group("name"));
            if (creature != null) {
                CORE.caught(creature.name(), 1, now);
                lastActivityAt = now;
            }
            return;
        }
        if (RECEIPT.matcher(clean).matches()) {
            lastActivityAt = now;
            return;
        }
        SeaCreatures.Creature caught = SeaCreatures.caughtIn(clean);
        if (caught == null) return;
        int count = doubleHook ? 2 : 1;
        doubleHook = false;
        // The Water Hydra splits in two when it is half dead; both halves are one's own
        if ("Water Hydra".equalsIgnoreCase(caught.name())) count *= 2;
        CORE.caught(caught.name(), count, now);
        lastActivityAt = now;
    }

    /** What the deaths around this drop line say. Final only {@link #DECIDE_AFTER_MILLIS} after the line */
    public static Verdict verdict(long lineAt) {
        return CORE.verdict(lineAt);
    }

    public static String describe(long lineAt) {
        return CORE.describe(lineAt);
    }

    /** After a world change nothing of it applies anymore */
    public static void reset() {
        CORE.clear();
        lastRaw.clear();
        lastActivityAt = 0L;
        doubleHook = false;
    }

    /** Every tick: read the name tags of the creatures nearby - only while {@link #watching} */
    public static void tick(Minecraft client) {
        long now = System.currentTimeMillis();
        if (!watching(now)) {
            if (!CORE.isEmpty() || !lastRaw.isEmpty()) {
                CORE.clear();
                lastRaw.clear();
            }
            return;
        }
        if (client.level == null || client.player == null || !GameState.Server.isSkyblock()) return;
        present.clear();
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand)) continue;
            Component name = stand.getCustomName();
            if (name == null) continue;
            // Cheap first: the name tag of a creature contains "[Lv"
            String raw = name.getString();
            if (!raw.contains("[Lv")) continue;
            if (client.player.distanceTo(stand) > RANGE) continue;
            int id = stand.getId();
            present.add(id);
            if (raw.equals(lastRaw.get(id))) continue;
            lastRaw.put(id, raw);
            String formatted = SeaCreatureHp.legacy(name);
            SeaCreatureHp.Parsed parsed = SeaCreatureHp.parse(id, formatted, SeaCreatureHp.plainOf(formatted));
            // Without health points (the Puddle Jumper) a death cannot be seen
            if (parsed == null || parsed.maxHp() <= 0.0) continue;
            CORE.seen(id, parsed.name(), parsed.hp(), now);
        }
        lastRaw.keySet().retainAll(present);
        CORE.retain(present);
    }
}
