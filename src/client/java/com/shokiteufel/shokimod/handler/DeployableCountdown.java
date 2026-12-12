package com.shokiteufel.shokimod.handler;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.DeployableHudCategory;
import com.shokiteufel.shokimod.handler.DeployableReminder.Kind;
import com.shokiteufel.shokimod.util.DeployableLog;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.phys.Vec3;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the remaining time of the nearby deployables, so that the warning can come before they expire - and
 * not only afterwards.
 *
 * <p>The chat line "Your ... despawned." arrives when the deployable is already gone. A warning before that
 * needs the remaining time, and that is only found in the world. How the other mods read it (SkyHanni,
 * Riccio's Fishing Utils, SkyCubed - texts and calculations looked up there):
 * <ul>
 * <li>Power Orb, Umberella, lanterns, Black Hole: the armor stand carries the name with the
 * remaining time, "Plasmaflux 28s", "Umberella 298s".</li>
 * <li>Totem of Corruption: three stands on top of each other - "Totem of Corruption", "Remaining: 2m 30s" and
 * "Owner: Name".</li>
 * <li>Flare: a stand with a head (the texture says which one), without a time in the name. SkyHanni
 * calculates the time from the age of the stand: three minutes minus the ticks since it appeared.</li>
 * </ul>
 *
 * <p><b>Which one counts.</b> The stand does not say whom the deployable belongs to - only the totem names
 * its owner. Up to 1.17.18 there was therefore a warning for every deployable within whose range you stand;
 * anyone fishing together with five people got the warning five times over. Now (setting "Only my own",
 * on by default) only what you placed yourself counts. This is recognized from the placing: a stand that
 * appears nearby for the first time shortly after your own right-click with a deployable in hand is
 * your own (see {@link #placedByMe}). What you did not see being placed does not belong to it. For the
 * totem, as before, only your own counts if the owner is stated with it.
 *
 * <p><b>Not when walking past.</b> A warning is only given if you saw the stand counting down: anyone who
 * passes a deployable with five seconds left gets no warning. For the flare, what counts is the age
 * since it appeared in your own client - anyone who joins later sees too much remaining time (SkyHanni
 * has the same), and the warning then comes correspondingly late.
 */
public final class DeployableCountdown {

    /** "Plasmaflux 28s", "Umberella 298s" - the name, a space, the seconds */
    private static final Pattern STAND = Pattern.compile(
            "^(Radiant|Mana Flux|Overflux|Plasmaflux|Dwarven Lantern|Mithril Lantern|Titanium Lantern"
                    + "|Glacite Lantern|Will-o'-wisp|Black Hole|Umberella) (\\d+)s$");
    /** "Remaining: 2m 30s" or "Remaining: 5s" */
    private static final Pattern REMAINING = Pattern.compile("^Remaining: (?:(\\d+)m )?(\\d+)s$");
    private static final Pattern OWNER = Pattern.compile("^Owner: (.+)$");
    private static final String TOTEM_NAME = "Totem of Corruption";
    private static final Pattern COLOUR_CODE = Pattern.compile("§[0-9a-fk-or]");
    /** How to recognize a stand text that belongs to a deployable but is not read */
    private static final Pattern LOOKS_LIKE = Pattern.compile(
            "(?i)power orb|flux|radiant|umberella|umbrella|lantern|totem|black hole|flare");

    /** For this long after a right-click, a newly appearing stand counts as placed by me */
    private static final long PLACE_WINDOW_MILLIS = 3_500L;
    /** How close to the player a stand has to be to count as your own when placing */
    private static final double PLACE_RANGE = 8.0;
    /**
     * A flare is shot into the sky: its stand appears a good second after the right-click and then stands high
     * above the player (measured: 10.3 blocks away, first seen 1.65 s after the right-click). For it, therefore, the
     * distance on the ground counts (as for the others), and upwards it may be this far away.
     */
    private static final double FLARE_SHOT_HEIGHT = 40.0;
    /**
     * Without a recognizable deployable in hand, only what appears almost at your own spot and almost immediately counts.
     * This catches deployables whose item ID the list below does not know - and is narrow enough that the
     * right-click with the fishing rod (several times a minute) does not turn every stand next to you into your own.
     */
    private static final long PLACE_STRICT_WINDOW_MILLIS = 1_500L;
    private static final double PLACE_STRICT_RANGE = 2.5;
    /** For this long a stand of your own stays remembered after you last saw it (longer than any deployable lasts) */
    private static final long MINE_KEEP_MILLIS = 15L * 60_000L;
    /** How to recognize a deployable item (SkyBlock ID of the item in hand) */
    private static final Pattern DEPLOYABLE_ITEM = Pattern.compile(
            "POWER_ORB|FLARE|UMBERELLA|UMBRELLA|LANTERN|WISP|BLACK_HOLE|TOTEM|RADIANT|FLUX");
    private static final int DECISION_LOG_LIMIT = 80;

    private static final int SCAN_TICKS = 10;
    private static final int FLARE_SECONDS = 180;
    private static final double FLARE_RANGE = 40.0;
    private static final double TOTEM_RANGE = 16.0;
    /** Stands of the totem that belong together are almost on top of each other */
    private static final double TOTEM_PART_REACH = 1.5;
    private static final double TOTEM_PART_HEIGHT = 3.5;
    private static final int LOG_LIMIT = 30;
    private static final int CACHE_LIMIT = 4000;

    /** The heads of the three flares (the hash in the texture URL), as SkyblockAddons and SkyHanni list them */
    private static final String WARNING_FLARE = "22e2bf6c1ec330247927ba63479e5872ac66b06903c86c82b52dac9f1c971458";
    private static final String ALERT_FLARE = "9d2bf9864720d87fd06b84efa80b795c48ed539b16523c3b1f1990b40c003f6b";
    private static final String SOS_FLARE = "c0062cc98ebda72a6a4b89783adcef2815b483a01d73ea87b3df76072a89d13b";

    /** What a stand currently says: which kind, under which name, how many seconds, how far it reaches */
    record Reading(Kind kind, String name, int seconds, double range) {
    }

    private static final class Tracked {
        /** It was seen counting down before the warning threshold was reached */
        final boolean fresh;
        boolean warned;

        Tracked(boolean fresh) {
            this.fresh = fresh;
        }
    }

    private static final Map<Integer, Tracked> seen = new HashMap<>();
    /** Stand number -> name of the flare, or "" for "no flare" - the head is decoded only once */
    private static final Map<Integer, String> heads = new HashMap<>();
    private static final Set<String> notUnderstood = new HashSet<>();
    private static int ticks = 0;
    /** Stands for which it has already been decided whether they are mine (decided on first sight) */
    private static final Set<Integer> known = new HashSet<>();
    /** My stands, with the time at which I last saw them */
    private static final Map<Integer, Long> mine = new HashMap<>();
    /** All deployable stands of this pass - so that "known" does not grow */
    private static final Set<Integer> scanned = new HashSet<>();
    private static int decisionsLogged = 0;

    /**
     * A right-click with a deployable: when (ParticleTracer.lastUseAt), with what, and where I stood. The flare rises vertically from there;
     * an orb or a lantern appears near this point.
     */
    private record Click(long at, String item, Vec3 pos) {
    }

    /**
     * My last right-click with a deployable per kind. A later right-click with something else (fishing rod, Hyperion) does not erase it:
     * the flare stand appears a good second after the shot, and in between you keep fishing.
     */
    private static final Map<Kind, Click> clicks = new EnumMap<>(Kind.class);
    /** The most recent right-click with a deployable, of whatever kind (for the log) */
    private static Click lastClick = null;

    /**
     * A flare shot whose rocket I am still waiting for. This is how Feesh recognizes the flare: right-click with a flare in hand, shortly after that
     * a new firework rocket nearby - then it is certain that one was placed, without reading the stand, without guessing
     * a distance, and no matter what gets clicked afterwards. The rockets that were already there before the click do not count.
     */
    private record Shot(long at, String name, Vec3 pos, Set<Integer> rocketsBefore) {
    }

    private static Shot pendingShot = null;
    private static long lastShotAt = 0L;
    /** The new rocket has to appear this close to me (or to the click point) (Feesh: 10 blocks) */
    private static final double ROCKET_RANGE = 10.0;
    /** For this long after the right-click the rocket is waited for (Feesh checks after 0.5 s) */
    private static final long ROCKET_WAIT_MILLIS = 2_000L;
    /** A second flare click this shortly afterwards does not count as a new shot (Feesh: "Prevent multiple clicks") */
    private static final long SHOT_SPAM_MILLIS = 500L;
    /**
     * Who was awarded the last right-click. A right-click places at most one deployable (you can only have one
     * of its kind out): if two stands of the same kind appear within the window, only the one closer to the click point is mine.
     */
    private static long claimKey = 0L;
    private static int claimId = -1;
    private static Kind claimKind = null;
    private static double claimScore = 0.0;
    /** By this much a second stand has to be closer to the click point to take the award away from the first (blocks) */
    private static final double CLAIM_MARGIN = 0.5;

    private DeployableCountdown() {
    }

    // ==========================================
    // Reading stand texts
    // ==========================================

    /** A stand with name and remaining time - or null */
    static Reading parse(String text) {
        Matcher m = STAND.matcher(text);
        if (!m.matches()) return null;

        String shortName = m.group(1);
        Kind kind = DeployableReminder.kindOf(shortName);
        if (kind == null) return null;
        int seconds;
        try {
            seconds = Integer.parseInt(m.group(2));
        } catch (NumberFormatException e) {
            return null;
        }
        return new Reading(kind, label(shortName, kind), seconds, rangeOf(shortName, kind));
    }

    /** The name as Hypixel lists it in the inventory: "Plasmaflux" is a Plasmaflux Power Orb */
    static String label(String shortName, Kind kind) {
        return kind == Kind.POWER_ORB ? shortName + " Power Orb" : shortName;
    }

    /** How far a deployable reaches - the values that SkyHanni lists */
    static double rangeOf(String shortName, Kind kind) {
        return switch (kind) {
            case POWER_ORB -> shortName.equals("Plasmaflux") ? 20.0 : 18.0;
            case LANTERN, UMBERELLA -> 30.0;
            case BLACK_HOLE -> 20.0;
            case FLARE -> FLARE_RANGE;
            case TOTEM -> TOTEM_RANGE;
        };
    }

    /** "Remaining: 2m 30s" in seconds, otherwise -1 */
    static int remainingSeconds(String text) {
        Matcher m = REMAINING.matcher(text);
        if (!m.matches()) return -1;
        try {
            int minutes = m.group(1) == null ? 0 : Integer.parseInt(m.group(1));
            return minutes * 60 + Integer.parseInt(m.group(2));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Which flare is in this texture? The value is the Base64 JSON of the skin property */
    static String flareFromTexture(String base64) {
        if (base64 == null || base64.isEmpty()) return "";
        String json;
        try {
            json = new String(Base64.getDecoder().decode(base64), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return "";
        }
        if (json.contains(WARNING_FLARE)) return "Warning Flare";
        if (json.contains(ALERT_FLARE)) return "Alert Flare";
        if (json.contains(SOS_FLARE)) return "SOS Flare";
        return "";
    }

    // ==========================================
    // When a warning is given
    // ==========================================

    /**
     * One reading of a stand. Returns true if a warning is due now - once per stand.
     *
     * A warning is only given if you saw the stand for the first time while there was still more than the threshold
     * left: anyone walking past a deployable with five seconds left should hear nothing.
     */
    static boolean observe(int id, Kind kind, String name, int remaining, int warnSeconds) {
        if (warnSeconds <= 0) return false;

        Tracked t = seen.get(id);
        if (t == null) {
            t = new Tracked(remaining > warnSeconds);
            seen.put(id, t);
            ShokiMod.LOGGER.info("[Deployables] watching {} ({}) - {} s left{}", name, kind, remaining,
                    t.fresh ? "" : " (already inside the warning time, no warning)");
        }
        if (t.warned || !t.fresh || remaining > warnSeconds) return false;
        t.warned = true;
        return true;
    }

    /** How many seconds in advance a warning is given for this kind, 0 = not at all */
    static int warnSeconds(Kind kind) {
        return kind == Kind.UMBERELLA ? cfgUmberella() : cfgMain();
    }

    private static int cfgMain() {
        return ModConfig.INSTANCE.deployables.warnSeconds;
    }

    private static int cfgUmberella() {
        return ModConfig.INSTANCE.deployables.umberellaAlert.warnSeconds;
    }

    static void reset() {
        DeployableTimers.reset();
        seen.clear();
        heads.clear();
        known.clear();
        mine.clear();
        scanned.clear();
        textsLogged.clear();
        clicks.clear();
        lastClick = null;
        pendingShot = null;
        lastShotAt = 0L;
        claimId = -1;
        claimKind = null;
        claimKey = 0L;
    }

    static int watching() {
        return seen.size();
    }

    // ==========================================
    // Tick: go through the surrounding stands
    // ==========================================

    static void tick(Minecraft client, long now) {
        // Every tick: new numbers of the stands the timer box knows - it should count down evenly
        DeployableTimers.tick(client, now);
        if (pendingShot != null) checkShot(client, now);
        if (++ticks < SCAN_TICKS) return;
        ticks = 0;
        if (client.level == null || client.player == null) return;
        boolean warnings = FeatureGate.deployables() && (cfgMain() > 0 || cfgUmberella() > 0);
        boolean panel = FeatureGate.deployableHud();
        boolean log = DeployableLog.enabled();
        if (!GameState.Server.isSkyblock() || (!warnings && !panel)) {
            if (!seen.isEmpty()) seen.clear();
            if (log) logStatus("skipped: skyblock=" + GameState.Server.isSkyblock() + " warnings=" + warnings + " panel=" + panel, "", now);
            return;
        }

        Vec3 me = client.player.position();
        String myName = client.player.getName().getString();
        Set<Integer> present = new HashSet<>();
        scanned.clear();
        List<Part> remaining = new ArrayList<>();
        List<Part> totems = new ArrayList<>();
        List<Part> owners = new ArrayList<>();
        int stands = 0;
        int named = 0;
        int understood = 0;

        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand)) continue;
            stands++;

            Component customName = stand.getCustomName();
            if (customName != null) {
                named++;
                String text = COLOUR_CODE.matcher(customName.getString()).replaceAll("").trim();
                Reading reading = parse(text);
                if (reading != null) {
                    understood++;
                    watch(stand, reading, me, present, now, warnings, panel);
                    continue;
                }
                if (remainingSeconds(text) >= 0) {
                    remaining.add(new Part(stand, text));
                    continue;
                }
                if (text.equals(TOTEM_NAME)) {
                    totems.add(new Part(stand, text));
                    continue;
                }
                if (OWNER.matcher(text).matches()) {
                    owners.add(new Part(stand, text));
                    continue;
                }
                logNotUnderstood(text);
                if (log) logTextNearUse(stand, text, me, now);
            }

            Reading flare = flare(stand);
            if (flare != null) {
                understood++;
                watch(stand, flare, me, present, now, warnings, panel);
            }
        }

        // The totem: "Remaining" belongs to the totem stand that is almost directly below or above it
        for (Part time : remaining) {
            if (next(time, totems) == null) continue;
            Part owner = next(time, owners);
            Reading totem = new Reading(Kind.TOTEM, TOTEM_NAME, remainingSeconds(time.text), TOTEM_RANGE);
            if (owner != null && !OWNER.matcher(owner.text).replaceFirst("$1").trim().equalsIgnoreCase(myName)) {
                // Someone else's totem: no warning, but the timer box shows it in the "all nearby" mode
                if (panel) DeployableTimers.seen(time.stand, totem, false, Math.sqrt(time.stand.distanceToSqr(me)), now);
                continue;
            }
            watch(time.stand, totem, me, present, now, warnings, panel);
        }

        seen.keySet().retainAll(present);
        // Whatever can no longer be seen is forgotten - except mine: they come back when you walk back
        known.retainAll(scanned);
        mine.values().removeIf(lastSeen -> now - lastSeen > MINE_KEEP_MILLIS);

        if (log) {
            DeployableHudCategory hud = ModConfig.INSTANCE.deployables.hud;
            long sinceUse = now - ParticleTracer.lastUseAt();
            logStatus(String.format(Locale.ROOT, "panel=%s mode=%s warnings=%s stands=%d named=%d read=%d totem parts=%d/%d/%d timers=%d rows=%d",
                            panel, hud.mode, warnings, stands, named, understood, totems.size(), remaining.size(), owners.size(),
                            DeployableTimers.count(), DeployableTimers.rows(now).size()),
                    String.format(Locale.ROOT, " | last right-click: %s, %s%s | %s", ParticleTracer.lastUseItem(),
                            ParticleTracer.lastUseAt() == 0L ? "never" : (sinceUse / 1000) + " s ago",
                            lastClick == null ? "" : ", last deployable: " + lastClick.item() + " " + ((now - lastClick.at()) / 1000) + " s ago",
                            DeployableTimers.describe(now)), now);
        }
    }

    // ==========================================
    // Log (setting "Deployable log")
    // ==========================================

    private static String lastStatus = "";
    private static long lastStatusAt = 0L;
    /** Texts near a right-click that are already in the log */
    private static final Set<String> textsLogged = new HashSet<>();
    private static final long STATUS_REPEAT_MILLIS = 15_000L;
    /** For this long after a right-click with a deployable, every stand text close to me is written to the log */
    private static final long TEXT_WINDOW_MILLIS = 6_000L;
    private static final double TEXT_RANGE = 5.0;
    private static final int TEXT_LIMIT = 200;

    /** One line with the state of things: only when the numbers have changed, otherwise every fifteen seconds */
    private static void logStatus(String signature, String extra, long now) {
        if (signature.equals(lastStatus) && now - lastStatusAt < STATUS_REPEAT_MILLIS) return;
        lastStatus = signature;
        lastStatusAt = now;
        DeployableLog.line("STATUS", signature + extra);
    }

    /**
     * Stand texts close to me, shortly after I used a deployable, even if they are not read: a Power Orb
     * consists of several stands, and precisely the one whose text the mod does not know should be in the log.
     */
    private static void logTextNearUse(ArmorStand stand, String text, Vec3 me, long now) {
        if (text.isEmpty() || textsLogged.size() >= TEXT_LIMIT) return;
        Click click = lastClick;
        if (click == null) return;
        long since = now - click.at();
        if (since < 0 || since > TEXT_WINDOW_MILLIS) return;
        double distance = Math.sqrt(stand.distanceToSqr(me));
        if (distance > TEXT_RANGE || !textsLogged.add(text)) return;
        DeployableLog.line("TEXT", String.format(Locale.ROOT, "near stand, not read: \"%s\" (%.1f blocks away, %d ms after the right-click)", text, distance, since));
    }

    /** A right-click with this item (SkyBlock ID) in the main hand - only deployables go into the log */
    static void noteUse(String item) {
        if (item == null || !DEPLOYABLE_ITEM.matcher(item).find()) return;
        // The right-click including the click point is remembered, even without the log
        Minecraft client = Minecraft.getInstance();
        Click click = new Click(ParticleTracer.lastUseAt(), item, client != null && client.player != null ? client.player.position() : null);
        lastClick = click;
        Kind kind = deployableKind(item);
        if (kind != null) clicks.put(kind, click);
        if (kind == Kind.FLARE) startShot(item, click);
        if (!DeployableLog.enabled()) return;
        DeployableLog.line("USE", "right-click with " + item + " (panel=" + FeatureGate.deployableHud() + ", skyblock=" + GameState.Server.isSkyblock() + ")");
    }

    /** The name of the flare this item shoots - as the stand carries it too (see flareFromTexture) */
    static String flareLabel(String item) {
        String id = item == null ? "" : item.toUpperCase(Locale.ROOT);
        if (id.contains("WARNING")) return "Warning Flare";
        if (id.contains("ALERT")) return "Alert Flare";
        return "SOS Flare";
    }

    /** A right-click with a flare: remember which rockets already exist and wait for a new one (see Shot) */
    private static void startShot(String item, Click click) {
        if (click.pos() == null || !FeatureGate.deployableHud() || !GameState.Server.isSkyblock()) return;
        if (click.at() - lastShotAt < SHOT_SPAM_MILLIS) return;
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.level == null) return;
        Set<Integer> before = new HashSet<>();
        for (Entity entity : client.level.entitiesForRendering()) {
            if (entity instanceof FireworkRocketEntity) before.add(entity.getId());
        }
        lastShotAt = click.at();
        pendingShot = new Shot(click.at(), flareLabel(item), click.pos(), before);
    }

    /** Every tick while a shot is waiting: if there is a new rocket, the flare starts in the timer box, even without a stand */
    private static void checkShot(Minecraft client, long now) {
        Shot shot = pendingShot;
        if (shot == null) return;
        if (client.level == null || client.player == null) {
            pendingShot = null;
            return;
        }
        Vec3 me = client.player.position();
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof FireworkRocketEntity) || shot.rocketsBefore().contains(entity.getId())) continue;
            double distance = Math.min(entity.position().distanceTo(me), entity.position().distanceTo(shot.pos()));
            if (distance > ROCKET_RANGE) continue;
            pendingShot = null;
            DeployableTimers.shot(shot.name(), shot.at(), shot.pos(), now);
            if (DeployableLog.enabled()) {
                DeployableLog.line("SHOT", String.format(Locale.ROOT, "%s: firework rocket id=%d %.1f blocks away, %d ms after the right-click - counts as my flare",
                        shot.name(), entity.getId(), distance, now - shot.at()));
            }
            return;
        }
        if (now - shot.at() > ROCKET_WAIT_MILLIS) {
            pendingShot = null;
            if (DeployableLog.enabled()) {
                DeployableLog.line("SHOT", String.format(Locale.ROOT, "%s: no new firework rocket within %.0f blocks in %d ms after the right-click - no flare counted",
                        shot.name(), ROCKET_RANGE, ROCKET_WAIT_MILLIS));
            }
        }
    }

    /**
     * How far is the stand from the click point? A flare rises vertically, so it is measured on the ground; everything else in space. Without a click point
     * (no right-click with a deployable remembered), the distance to me.
     */
    private static double clickScore(ArmorStand stand, Reading reading, double distanceToMe, Click click) {
        if (click == null || click.pos() == null) return distanceToMe;
        double flat = Math.hypot(stand.getX() - click.pos().x, stand.getZ() - click.pos().z);
        if (reading.kind() == Kind.FLARE) return flat;
        return Math.sqrt(flat * flat + Math.pow(stand.getY() - click.pos().y, 2));
    }

    /** A stand does not count as mine after all (another one fits the right-click better): take back ownership and timer box */
    private static void revokeMine(int id) {
        mine.remove(id);
        DeployableTimers.revoke(id);
    }

    /**
     * The stand is no longer mine because a new deployable of its kind replaces it or Hypixel has declared it gone. If it stays
     * for another tick or two, it must not reappear as mine and displace the new one.
     */
    static void forgetMine(int id) {
        mine.remove(id);
    }

    private record Part(ArmorStand stand, String text) {
    }

    /** The next stand from the list that belongs to the same structure - or null */
    private static Part next(Part of, List<Part> candidates) {
        Part best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Part c : candidates) {
            double dx = c.stand.getX() - of.stand.getX();
            double dz = c.stand.getZ() - of.stand.getZ();
            double dy = Math.abs(c.stand.getY() - of.stand.getY());
            double flat = dx * dx + dz * dz;
            if (flat > TOTEM_PART_REACH * TOTEM_PART_REACH || dy > TOTEM_PART_HEIGHT) continue;
            if (flat < bestDistance) {
                bestDistance = flat;
                best = c;
            }
        }
        return best;
    }

    private static void watch(ArmorStand stand, Reading reading, Vec3 me, Set<Integer> present, long now,
                              boolean warnings, boolean panel) {
        // Whom it belongs to is decided once when it appears - for the warning ("Only my own") as well as for the timer box
        boolean mine = owned(stand, reading, me, now);
        if (panel && DeployableTimers.seen(stand, reading, mine, Math.sqrt(stand.distanceToSqr(me)), now) && !mine) {
            // The replacement for one of my stands that Hypixel has set anew: it is mine too, the warning should keep following it
            DeployableCountdown.mine.put(stand.getId(), now);
            mine = true;
        }
        if (!warnings) return;
        if (ModConfig.INSTANCE.deployables.ownOnly && !mine) return;
        if (stand.distanceToSqr(me) > reading.range() * reading.range()) return;

        present.add(stand.getId());
        int warn = warnSeconds(reading.kind());
        if (observe(stand.getId(), reading.kind(), reading.name(), reading.seconds(), warn)) {
            DeployableReminder.early(reading.kind(), reading.name(), reading.seconds(), now);
        }
    }

    /**
     * Does the stand belong to me? This is decided once, when it appears for the first time - regardless of whether the warning only wants
     * your own ones ("Only my own"): the timer box in the "only mine" mode asks about it too.
     *
     * For the totem, which names the owner and is checked elsewhere, everyone who arrives here counts.
     */
    private static boolean owned(ArmorStand stand, Reading reading, Vec3 me, long now) {
        if (reading.kind() == Kind.TOTEM) return true;
        int id = stand.getId();
        scanned.add(id);
        if (mine.containsKey(id)) {
            mine.put(id, now);
            return true;
        }
        if (!known.add(id)) return false;
        boolean placed = placedByMe(stand, reading, me, now);
        if (placed) mine.put(id, now);
        return placed;
    }

    /**
     * Was this newly appeared stand placed by me?
     *
     * Yes, if my last right-click (main hand) is at most three and a half seconds ago and the stand is
     * close - with a deployable item in hand up to eight blocks away, otherwise only if it appears almost immediately and almost
     * at my spot. Every decision is in the log, with the numbers: this shows when the
     * item list does not know a deployable.
     */
    static boolean placedByMe(ArmorStand stand, Reading reading, Vec3 me, long now) {
        // The last right-click with a deployable of this kind, as long as it is within the window - even if the fishing rod or the
        // Hyperion was clicked afterwards. Measured: SOS Flare used, 0.2 s later a right-click with the giant fishing rod, the flare stand 1.5 s
        // after the shot: "not mine - right-click with GIANT_FISHING_ROD", the box stayed empty. Otherwise the last right-click, with whatever it was
        Click click = clicks.get(reading.kind());
        if (click != null && (now - click.at() < 0 || now - click.at() > PLACE_WINDOW_MILLIS)) click = null;
        long clickAt = click != null ? click.at() : ParticleTracer.lastUseAt();
        long since = now - clickAt;
        String item = click != null ? click.item() : ParticleTracer.lastUseItem();
        double distance = Math.sqrt(stand.distanceToSqr(me));
        boolean deployableItem = item != null && DEPLOYABLE_ITEM.matcher(item).find();
        boolean flareShot = deployableItem && reading.kind() == Kind.FLARE && item.contains("FLARE");
        double flat = Math.hypot(stand.getX() - me.x, stand.getZ() - me.z);
        double up = stand.getY() - me.y;
        boolean nearMe = flareShot ? flat <= PLACE_RANGE && Math.abs(up) <= FLARE_SHOT_HEIGHT : distance <= PLACE_RANGE;
        // Anyone who walks on after the shot or teleports with the Hyperion is standing elsewhere when the stand appears: it can also
        // be near the click point, and that is enough
        boolean nearClick = false;
        if (click != null && click.pos() != null) {
            double clickFlat = Math.hypot(stand.getX() - click.pos().x, stand.getZ() - click.pos().z);
            double clickUp = stand.getY() - click.pos().y;
            nearClick = flareShot ? clickFlat <= PLACE_RANGE && Math.abs(clickUp) <= FLARE_SHOT_HEIGHT
                    : Math.sqrt(clickFlat * clickFlat + clickUp * clickUp) <= PLACE_RANGE;
        }
        boolean near = nearMe || nearClick;
        // An item only places its own kind. Whoever shoots an SOS Flare has not put down a lantern, even if
        // someone else's appears next to them at that moment (measured: Will-o'-wisp 1.2 s after the flare, 6 blocks away - for the
        // "only mine" box that was someone else's deployable counted as mine). Also applies to the narrow path without a known item
        Kind itemKind = deployableKind(item);
        boolean wrongKind = itemKind != null && itemKind != reading.kind();
        boolean placed = !wrongKind && since >= 0 && since <= PLACE_WINDOW_MILLIS
                && ((deployableItem && near)
                || (since <= PLACE_STRICT_WINDOW_MILLIS && distance <= PLACE_STRICT_RANGE));
        // A right-click places at most one: if two of the same kind are in the window, only the closer one is mine.
        // Measured: one SOS Flare, two flare stands in the same pass, 4.8 and 0.5 blocks from where I stood - one was that of
        // another player next to me. Both counted as mine
        String contest = "";
        if (placed) {
            long key = clickAt;
            double score = clickScore(stand, reading, distance, click);
            if (claimId >= 0 && claimId != stand.getId() && claimKey == key && claimKind == reading.kind()) {
                if (score < claimScore - CLAIM_MARGIN) {
                    contest = String.format(Locale.ROOT, ", takes the right-click over from id %d (%.1f instead of %.1f blocks from where I clicked)",
                            claimId, score, claimScore);
                    revokeMine(claimId);
                } else {
                    placed = false;
                    contest = String.format(Locale.ROOT, ", id %d fits the right-click better (%.1f instead of %.1f blocks from where I clicked)",
                            claimId, claimScore, score);
                }
            }
            if (placed) {
                claimKey = key;
                claimId = stand.getId();
                claimKind = reading.kind();
                claimScore = score;
            }
        }
        // Only what was close enough to have been placed is worth an entry - other players' deployables in the distance are noise
        if ((distance <= 12.0 || flareShot) && decisionsLogged < DECISION_LOG_LIMIT) {
            decisionsLogged++;
            ShokiMod.LOGGER.info("[Deployables] {} ({}): {} - right-click {} ms ago with {}, {} blocks away{}{}",
                    reading.name(), reading.kind(), placed ? "MINE" : "not mine", since, item,
                    String.format(Locale.ROOT, "%.1f", distance),
                    wrongKind ? " (the item makes " + itemKind + ", not " + reading.kind() + ")" : "", contest);
        }
        if (DeployableLog.enabled()) {
            // A later right-click with something else does not count - the log says that it happened
            String later = click != null && ParticleTracer.lastUseAt() != click.at()
                    ? String.format(Locale.ROOT, ", a later right-click with %s (%d ms ago) did not count", ParticleTracer.lastUseItem(), now - ParticleTracer.lastUseAt())
                    : "";
            if (nearClick && !nearMe) later += ", close to where I clicked, not to where I stand now";
            DeployableLog.line("OWNER", String.format(Locale.ROOT, "id=%d %s (%s): %s - right-click %s with %s, %.1f blocks away (%.1f on the ground, %+.1f up; deployable item: %s%s%s%s; window %d ms, range %.0f%s - or %d ms / %.1f when the item is not known)",
                    stand.getId(), reading.name(), reading.kind(), placed ? "MINE" : "not mine",
                    clickAt == 0L ? "never" : since + " ms ago", item, distance, flat, up, deployableItem,
                    wrongKind ? ", wrong kind: the item makes " + itemKind + ", this stand is " + reading.kind() : "", contest, later,
                    PLACE_WINDOW_MILLIS, PLACE_RANGE, flareShot ? " on the ground, up to " + (int) FLARE_SHOT_HEIGHT + " up (flare)" : "",
                    PLACE_STRICT_WINDOW_MILLIS, PLACE_STRICT_RANGE));
        }
        return placed;
    }

    /**
     * Which kind does this item place? Null if it is not a deployable or the ID cannot be assigned to any kind -
     * then the windows above apply, without checking the kind.
     */
    static Kind deployableKind(String item) {
        if (item == null) return null;
        String id = item.toUpperCase(Locale.ROOT);
        if (id.contains("FLARE")) return Kind.FLARE;
        if (id.contains("POWER_ORB") || id.contains("FLUX") || id.contains("RADIANT")) return Kind.POWER_ORB;
        if (id.contains("UMBERELLA") || id.contains("UMBRELLA")) return Kind.UMBERELLA;
        if (id.contains("LANTERN") || id.contains("WISP")) return Kind.LANTERN;
        if (id.contains("BLACK_HOLE")) return Kind.BLACK_HOLE;
        if (id.contains("TOTEM")) return Kind.TOTEM;
        return null;
    }

    /** A flare: head with the texture of one of the three, time from the age of the stand */
    private static Reading flare(ArmorStand stand) {
        ItemStack head = stand.getItemBySlot(EquipmentSlot.HEAD);
        if (head.isEmpty() || !head.is(Items.PLAYER_HEAD)) return null;

        String name = heads.get(stand.getId());
        if (name == null) {
            name = flareFromTexture(texture(head));
            if (heads.size() < CACHE_LIMIT) heads.put(stand.getId(), name);
        }
        if (name.isEmpty()) return null;

        int left = Math.max(0, FLARE_SECONDS - stand.tickCount / 20);
        return new Reading(Kind.FLARE, name, left, FLARE_RANGE);
    }

    private static String texture(ItemStack head) {
        ResolvableProfile profile = head.get(DataComponents.PROFILE);
        if (profile == null) return "";
        GameProfile gp = profile.partialProfile();
        if (gp == null) return "";
        for (Property property : gp.properties().get("textures")) {
            return property.value();
        }
        return "";
    }

    /** A stand text that sounds like a deployable and is not read - once in the log, so that it gets noticed */
    private static void logNotUnderstood(String text) {
        if (text.isEmpty() || !LOOKS_LIKE.matcher(text).find()) return;
        if (notUnderstood.size() < LOG_LIMIT && notUnderstood.add(text.toLowerCase(Locale.ROOT))) {
            ShokiMod.LOGGER.info("[Deployables] stand text not understood: \"{}\"", text);
            DeployableLog.line("TEXT", "looks like a deployable but is not read: \"" + text + "\"");
        }
    }
}
