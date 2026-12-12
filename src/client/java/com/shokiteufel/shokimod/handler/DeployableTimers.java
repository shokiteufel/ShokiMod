package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.DeployableHudCategory;
import com.shokiteufel.shokimod.handler.DeployableCountdown.Reading;
import com.shokiteufel.shokimod.handler.DeployableReminder.Ending;
import com.shokiteufel.shokimod.handler.DeployableReminder.Kind;
import com.shokiteufel.shokimod.scanner.MiningState;
import com.shokiteufel.shokimod.util.DeployableLog;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The remaining time of the nearby deployables, for the timer box - and in such a way that it counts down evenly.
 *
 * <p>Hypixel writes the time into the name of the armor stand ("Plasmaflux 28s") and does not change the name every second:
 * whoever displays the number as it arrives sees it jump in steps of three, four seconds. Here the number is only taken as a
 * reading: every new value determines when the deployable ends, and between readings the display counts down by itself,
 * by the clock. Every tick it is checked whether the stand carries a new number; the search for new stands
 * (DeployableCountdown) runs every ten ticks.
 *
 * <p>The number is rounded to one second; whether Hypixel rounds up or down is not known. The end is therefore placed half a
 * second behind the number (the middle between the two possibilities): the error is at most half a second, no more in
 * either direction. If a new reading deviates from the end by less than one and a half seconds, that is rounding - then the
 * display does not jerk, the estimate only moves halfway towards it. If it deviates more, the new value applies.
 *
 * <p>The flare carries no time in its name; its end follows from the age of the stand in ticks (as for the warning).
 *
 * <p>Your own deployables keep running even when the stand can no longer be seen (you have walked far away): the end is
 * fixed, after all. Those of other players disappear with their stand.
 */
public final class DeployableTimers {

    /** A flare lasts three minutes, in ticks */
    private static final int FLARE_TICKS = 180 * 20;
    /** Two readings only differ by more than this if something has really changed - otherwise it is rounding */
    private static final long ROUNDING_MILLIS = 1_500L;
    /** The end lies behind the number: the middle between rounding up and down */
    private static final long HALF_SECOND = 500L;
    /** For this long an expired or vanished deployable stays in the list before it is removed */
    private static final long GRACE_MILLIS = 1_500L;
    /** You have to be this much closer than the range again for the line to come back - otherwise it flickers at the boundary */
    private static final double REACH_SLACK = 1.0;
    private static final Pattern COLOUR_CODE = Pattern.compile("§[0-9a-fk-or]");

    /** One line of the timer box */
    public record Row(String name, long remainingMs, boolean mine, double distance) {
    }

    /** A range ring: the deployable's position and how far it reaches (blocks) */
    public record Ring(double x, double y, double z, double range, boolean mine) {
    }

    private static final class Timer {
        final int id;
        final Kind kind;
        final String name;
        boolean mine;
        double distance;
        long expiryAt;
        int lastSeconds = -1;
        boolean lost = false;
        /** When the number last changed - for the log: how often does Hypixel rewrite the name */
        long changedAt = 0L;
        /** When the stand was first seen - a chat line "previous ... removed" never means one that has only just arrived */
        long bornAt = 0L;
        double x, y, z;
        /** No stand behind it: the flare was recognized by its rocket (see shot), the time counts from the shot */
        boolean standless = false;
        /** How far the deployable reaches (blocks); 0: unknown, then it counts as in range */
        double range = 0.0;
        /** Does it currently reach me? With one block of leeway at the boundary (see reach) */
        boolean inRange = true;

        Timer(int id, Kind kind, String name) {
            this.id = id;
            this.kind = kind;
            this.name = name;
        }
    }

    /** A new stand may be at most this far from the old one to count as its replacement (blocks) */
    private static final double RESPAWN_REACH = 2.0;

    /** The rocket of a flare rises before the stand is there (measured: stand seen 1.3 to 1.7 s after the right-click) */
    private static final long ROCKET_RISE_MILLIS = 1_000L;
    /** Numbers for entries without a stand: negative, so that they never coincide with an entity number */
    private static int standlessIds = 0;

    private static final Map<Integer, Timer> timers = new HashMap<>();
    /** The clock of the last tick - the timer box is rebuilt with every new tick (see SafariHud) */
    private static volatile long tickTime = 0L;

    private DeployableTimers() {
    }

    private static DeployableHudCategory cfg() {
        return ModConfig.INSTANCE.deployables.hud;
    }

    public static long tickTime() {
        return tickTime;
    }

    public static void reset() {
        timers.clear();
        standlessIds = 0;
    }

    /** How many deployables the timer box knows - shown or not */
    static int count() {
        return timers.size();
    }

    /** Is there something to show? */
    public static boolean hasRows() {
        return !rows(tickTime).isEmpty();
    }

    // ==========================================
    // Readings
    // ==========================================

    /** A new reading: the number, as the stand shows it, determines the end */
    static void anchor(Timer t, int seconds, long now) {
        long target = now + seconds * 1000L + HALF_SECOND;
        if (t.lastSeconds < 0) {
            t.expiryAt = target;
        } else {
            long diff = target - t.expiryAt;
            t.expiryAt = Math.abs(diff) <= ROUNDING_MILLIS ? t.expiryAt + diff / 2 : target;
        }
        if (DeployableLog.enabled()) {
            DeployableLog.line("TIME", String.format(Locale.ROOT, "id=%d %s %s -> %ds, %s, ends in %.1f s", t.id, t.kind,
                    t.lastSeconds < 0 ? "first reading" : t.lastSeconds + "s", seconds,
                    t.changedAt == 0L ? "first change" : (now - t.changedAt) + " ms after the last", (t.expiryAt - now) / 1000.0));
        }
        t.changedAt = now;
        t.lastSeconds = seconds;
    }

    /**
     * The search has found a stand (every ten ticks). Creates it or refreshes ownership and distance.
     *
     * If, instead of a stand that has just vanished, one of the same kind appears at the same spot (Hypixel then does not
     * rewrite the name but sets a new stand), it inherits that one's ownership and replaces it: otherwise your own
     * deployable would no longer be one after the first switch.
     *
     * @param mine whether the deployable is mine (see DeployableCountdown.owned)
     * @return whether it is mine - also when it is the replacement of one of my stands and owned() does not know it
     */
    static boolean seen(ArmorStand stand, Reading reading, boolean mine, double distance, long now) {
        Timer t = timers.get(stand.getId());
        if (t == null) {
            t = new Timer(stand.getId(), reading.kind(), reading.name());
            Timer before = replacedBy(stand, reading.kind());
            if (before != null) {
                mine |= before.mine;
                timers.remove(before.id);
            }
            t.bornAt = now;
            timers.put(stand.getId(), t);
            if (DeployableLog.enabled()) {
                DeployableLog.line("STAND", String.format(Locale.ROOT, "id=%d %s \"%s\" %ds, %.1f blocks away at %.1f %.1f %.1f, %s%s",
                        t.id, t.kind, reading.name(), reading.seconds(), distance, stand.getX(), stand.getY(), stand.getZ(),
                        mine ? "counts as mine" : "not mine",
                        before == null ? "" : ", replaces id " + before.id + (before.mine ? " (was mine)" : "")));
            }
            // You can only have one of its kind out: when a new one comes, the old one is gone - even if its stand is merely out of sight
            if (mine) dropOtherMine(reading.kind(), stand.getId(), "a new one of mine took its place");
        }
        t.x = stand.getX();
        t.y = stand.getY();
        t.z = stand.getZ();
        // Whatever was mine once stays mine: owned() does not know a replacement stand, and on the next pass it should not be someone else's again
        t.mine |= mine;
        t.distance = distance;
        t.range = reading.range();
        reach(t);
        t.lost = false;
        if (reading.kind() == Kind.FLARE) {
            t.expiryAt = now + Math.max(0, FLARE_TICKS - stand.tickCount) * 50L;
        } else if (reading.seconds() != t.lastSeconds) {
            anchor(t, reading.seconds(), now);
        }
        return t.mine;
    }

    /**
     * A flare shot that the rocket has confirmed (see DeployableCountdown.Shot): an entry of its own without a stand that runs for three minutes
     * from the shot. If the flare's stand is later read as mine, it replaces this entry (dropOtherMine) and the time
     * follows its age; if it is never read or does not count as mine, the entry stays until it expires - or until Hypixel writes
     * that the flare is gone. A new shot replaces the old one, you can only have one flare out.
     */
    static void shot(String name, long at, Vec3 pos, long now) {
        int id = --standlessIds;
        Timer t = new Timer(id, Kind.FLARE, name);
        t.standless = true;
        t.mine = true;
        t.lost = true;
        t.bornAt = now;
        t.expiryAt = at + FLARE_TICKS * 50L + ROCKET_RISE_MILLIS;
        t.x = pos.x;
        t.y = pos.y;
        t.z = pos.z;
        t.range = DeployableCountdown.rangeOf(name, Kind.FLARE);
        dropOtherMine(Kind.FLARE, id, "a new shot of mine took its place");
        timers.put(id, t);
        if (DeployableLog.enabled()) {
            DeployableLog.line("STAND", String.format(Locale.ROOT, "id=%d %s \"%s\" no stand, from the rocket: ends in %.1f s, counts as mine",
                    id, t.kind, name, (t.expiryAt - now) / 1000.0));
        }
    }

    /** A stand does not count as mine after all (see DeployableCountdown.placedByMe): stays in the box only in the "all nearby" mode */
    static void revoke(int id) {
        Timer t = timers.get(id);
        if (t != null) t.mine = false;
    }

    /**
     * Remove my other deployables of this kind: you can only have one of its kind out (Feesh keeps exactly one per kind).
     * Up to now, your own ones that could no longer be seen stayed in the box until they expired - even if Hypixel had long since removed them
     * when a new one was placed: four SOS Flares in the box although only one was out.
     */
    private static void dropOtherMine(Kind kind, int keepId, String why) {
        for (Iterator<Timer> it = timers.values().iterator(); it.hasNext(); ) {
            Timer t = it.next();
            if (t.id == keepId || !t.mine || t.kind != kind) continue;
            if (DeployableLog.enabled()) {
                DeployableLog.line("DROP", String.format(Locale.ROOT, "id=%d %s \"%s\": %s", t.id, t.kind, t.name, why));
            }
            DeployableCountdown.forgetMine(t.id);
            it.remove();
        }
    }

    /**
     * A line from Hypixel says that a deployable is gone: "Your previous X was removed!" (a new one has replaced it),
     * "Your flare disappeared because you were too far away!" or "Your X despawned." My deployables of this kind drop out of the box.
     * Whatever only appeared within the last 250 ms is the new one and stays.
     */
    static void ended(Kind kind, Ending ending, long now) {
        if (ending == Ending.SOON) return;
        for (Iterator<Timer> it = timers.values().iterator(); it.hasNext(); ) {
            Timer t = it.next();
            if (!t.mine || t.kind != kind || now - t.bornAt < NEW_MILLIS) continue;
            if (DeployableLog.enabled()) {
                DeployableLog.line("DROP", String.format(Locale.ROOT, "id=%d %s \"%s\": Hypixel says it is gone (%s)", t.id, t.kind, t.name, ending));
            }
            DeployableCountdown.forgetMine(t.id);
            it.remove();
        }
    }

    /** A stand this young is "new": a line arriving at the same time means its predecessor */
    private static final long NEW_MILLIS = 250L;

    // ==========================================
    // Every tick
    // ==========================================

    /** Every tick: read new numbers of the known stands, remove expired ones */
    static void tick(Minecraft client, long now) {
        tickTime = now;
        if (client.level == null || client.player == null || !FeatureGate.deployableHud() || !GameState.Server.isSkyblock()) {
            if (!timers.isEmpty()) timers.clear();
            return;
        }
        if (timers.isEmpty()) return;

        for (Iterator<Timer> it = timers.values().iterator(); it.hasNext(); ) {
            Timer t = it.next();
            Entity entity = t.standless ? null : client.level.getEntity(t.id);
            if (entity instanceof ArmorStand stand && !stand.isRemoved()) {
                t.lost = false;
                t.x = stand.getX();
                t.y = stand.getY();
                t.z = stand.getZ();
                refresh(t, stand, now);
            } else {
                if (!t.lost && !t.standless && DeployableLog.enabled()) {
                    DeployableLog.line("GONE", String.format(Locale.ROOT, "id=%d %s \"%s\": stand no longer there, %s, %.1f s left by my count",
                            t.id, t.kind, t.name, t.mine ? "mine - keeps counting" : "not mine - dropped", (t.expiryAt - now) / 1000.0));
                }
                t.lost = true;
            }
            // The distance counts from the deployable's position, even when its stand can no longer be seen (you have walked away):
            // otherwise the last value would remain, and the line would never know that you are far away
            t.distance = Math.sqrt(client.player.distanceToSqr(t.x, t.y, t.z));
            reach(t);
            // Expired, or vanished and not my own (that one keeps counting until it expires)
            boolean over = now > t.expiryAt + GRACE_MILLIS;
            if (over || (t.lost && !t.mine)) it.remove();
        }
    }

    /**
     * Does the deployable reach me? Whoever stands farther away than its effect reaches (lantern 30 blocks) gets nothing from it: the
     * line disappears from the box and comes back when you are closer. The time keeps running the whole time.
     */
    private static void reach(Timer t) {
        if (t.range <= 0.0) {
            t.inRange = true;
            return;
        }
        boolean was = t.inRange;
        if (was && t.distance > t.range) t.inRange = false;
        else if (!was && t.distance < t.range - REACH_SLACK) t.inRange = true;
        if (was != t.inRange && DeployableLog.enabled()) {
            DeployableLog.line("RANGE", String.format(Locale.ROOT, "id=%d %s \"%s\": %.1f blocks away, reaches %.0f - %s", t.id, t.kind, t.name,
                    t.distance, t.range, t.inRange ? "back in range, listed again" : "out of range, not listed"));
        }
    }

    /** A stand of the same kind at the position of one that has just vanished - the new one is its replacement (see seen) */
    private static Timer replacedBy(ArmorStand stand, Kind kind) {
        Timer best = null;
        double bestDistance = RESPAWN_REACH * RESPAWN_REACH;
        for (Timer t : timers.values()) {
            if (!t.lost || t.kind != kind) continue;
            double dx = t.x - stand.getX();
            double dy = t.y - stand.getY();
            double dz = t.z - stand.getZ();
            double d = dx * dx + dy * dy + dz * dz;
            if (d <= bestDistance) {
                bestDistance = d;
                best = t;
            }
        }
        return best;
    }

    /** What the timer box currently knows, in one line - for the log */
    static String describe(long now) {
        if (timers.isEmpty()) return "no timers";
        StringBuilder out = new StringBuilder();
        for (Timer t : timers.values()) {
            if (out.length() > 0) out.append("; ");
            out.append(String.format(Locale.ROOT, "id=%d %s %s%s %.1fm %.1fs%s", t.id, t.kind, t.mine ? "mine" : "other",
                    t.lost ? " lost" : "", t.distance, (t.expiryAt - now) / 1000.0, t.inRange ? "" : " out-of-range"));
        }
        return out.toString();
    }

    private static void refresh(Timer t, ArmorStand stand, long now) {
        if (t.kind == Kind.FLARE) {
            t.expiryAt = now + Math.max(0, FLARE_TICKS - stand.tickCount) * 50L;
            return;
        }
        Component name = stand.getCustomName();
        if (name == null) return;
        String text = COLOUR_CODE.matcher(name.getString()).replaceAll("").trim();
        int seconds;
        if (t.kind == Kind.TOTEM) {
            seconds = DeployableCountdown.remainingSeconds(text);
        } else {
            Reading reading = DeployableCountdown.parse(text);
            seconds = reading == null ? -1 : reading.seconds();
        }
        if (seconds >= 0 && seconds != t.lastSeconds) anchor(t, seconds, now);
    }

    // ==========================================
    // The lines
    // ==========================================

    /** What the box shows: depending on the setting, your own or all nearby, the nearest end first */
    public static List<Row> rows(long now) {
        DeployableHudCategory c = cfg();
        List<Row> out = new ArrayList<>();
        if (c == null || !c.enabled) return out;
        boolean own = c.mode == ModConfig.DeployableHudMode.OWN;
        // In the Mineshaft the range does not count: the lantern works there for the whole shaft, and only the time still matters
        boolean shaft = MiningState.inShaft();
        for (Timer t : timers.values()) {
            if (own ? !t.mine : (!t.mine && t.distance > c.nearbyRange)) continue;
            if (c.onlyInRange && !t.inRange && !shaft) continue;
            long left = t.expiryAt - now;
            if (left < -200L) continue;
            out.add(new Row(t.name, Math.max(0L, left), t.mine, t.distance));
        }
        out.sort((a, b) -> Long.compare(a.remainingMs(), b.remainingMs()));
        int max = Math.max(1, Math.min(10, c.maxRows));
        return out.size() > max ? new ArrayList<>(out.subList(0, max)) : out;
    }

    /**
     * The rings that are drawn: for every deployable the box knows that has a range - depending on the setting your own
     * or all nearby, as in the box. Regardless of whether the box is on and whether you are currently in range: the ring is meant
     * to show where it ends. In the Mineshaft there is none, the lantern works there for the whole shaft and only the time counts.
     */
    public static List<Ring> rings(long now) {
        DeployableHudCategory c = cfg();
        List<Ring> out = new ArrayList<>();
        if (c == null || !c.rangeRing || MiningState.inShaft()) return out;
        boolean own = c.mode == ModConfig.DeployableHudMode.OWN;
        for (Timer t : timers.values()) {
            if (t.range <= 0.0) continue;
            if (own ? !t.mine : (!t.mine && t.distance > c.nearbyRange)) continue;
            if (t.expiryAt - now < -200L) continue;
            out.add(new Ring(t.x, t.y, t.z, t.range, t.mine));
        }
        return out;
    }

    /** "2:07" from one minute up, below that "27.4s" (or "28s" without tenths) - rounded up, so that the display only reads 0 at 0 */
    public static String format(long ms, boolean tenths) {
        long left = Math.max(0L, ms);
        if (left >= 60_000L) {
            long s = (left + 999L) / 1000L;
            return String.format(Locale.ROOT, "%d:%02d", s / 60L, s % 60L);
        }
        if (tenths) return String.format(Locale.ROOT, "%.1fs", left / 1000.0);
        return ((left + 999L) / 1000L) + "s";
    }
}
