package com.shokiteufel.shokimod.handler;

import com.shokiteufel.shokimod.ShokiMod;
import com.shokiteufel.shokimod.data.BannerDesign;
import com.shokiteufel.shokimod.data.FeatureGate;
import com.shokiteufel.shokimod.data.GameState;
import com.shokiteufel.shokimod.data.ModConfig;
import com.shokiteufel.shokimod.data.ModConfig.NearbyRareCategory;
import com.shokiteufel.shokimod.render.DropBanner;
import com.shokiteufel.shokimod.util.AlertVolume;
import com.shokiteufel.shokimod.util.CustomSoundPlayer;
import com.shokiteufel.shokimod.util.SeaCreatures;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Rare sea creatures nearby - read from the mobs around you, not from the chat.
 *
 * <p>The detection is that of the HP display ({@link SeaCreatureHp}, rebuilt from Feesh): Hypixel puts a name tag
 * "[Lv600] Name 69M/100M" above each creature, and the mob stands below it (usually with the ID of the tag minus one, see {@link #mobUnder}). From this follows who is
 * nearby - even if someone else reeled it up and writes nothing into party chat, and even without any sentence appearing
 * in chat. There are two things for this: an announcement, once per mob, and a box around the mob ({@code SeaCreatureBoxRenderer}), which is also
 * visible through walls, but only within a small radius.
 *
 * <p>Announcement: the mob has to be visible for one second first. In that time the sentence appears in chat, if it appears, and the alert in the
 * "Rare catch" tab announces it - then this one does not say it again (the box stays). A mob that leaves the radius and
 * comes back is not announced again: it is the same one.
 */
public final class SeaCreatureNear {

    /** Check every five ticks, as in the HP display */
    private static final int SCAN_TICKS = 5;
    /** A mob has to be visible this long before it is announced - so that the chat alert gets its turn first */
    static final long SETTLE_MILLIS = 1000L;
    /** If the chat alert has already named the creature within this time, this one stays silent */
    static final long CHAT_ALERT_WINDOW_MILLIS = 10_000L;
    /** This long an announced mob stays in memory */
    private static final long REMEMBER_MILLIS = 6 * 60 * 1000L;
    /** A mob whose tag has not been read for this long is gone - and no longer gets a box */
    private static final long GONE_MILLIS = 3000L;
    /** How far from the tag the preceding ID may be for it to count: generous, a fast mob runs one tick ahead of the tag */
    private static final double GUESS_RADIUS = 2.5;
    /** How close a mob has to be below the tag if the ID gave nothing: tight, so that it is not the neighbour */
    private static final double SEARCH_RADIUS = 1.0;

    /** Who is currently nearby */
    public static final class Sighting {
        /** The ID of the name tag: it stays as long as the creature is there, and is therefore the key */
        final int standId;
        /** The ID of the mob below the tag - the one the box encloses. Determined anew on every pass */
        public int mobId;
        public final SeaCreatures.Creature creature;
        final long firstSeen;
        long lastSeen;
        double distance;
        boolean decided;

        Sighting(int standId, int mobId, SeaCreatures.Creature creature, long now) {
            this.standId = standId;
            this.mobId = mobId;
            this.creature = creature;
            this.firstSeen = now;
            this.lastSeen = now;
        }
    }

    /** ID of the name tag -> what it says. Only touched on the main thread */
    private static final Map<Integer, Sighting> current = new HashMap<>();
    /** When a creature was announced (or should have been), by the ID of its tag - so that it does not get another turn */
    private static final Map<Integer, Long> decidedAt = new HashMap<>();
    /** What the announcement did, for checks: "Yeti: shown" or "Yeti: suppressed" */
    private static final List<String> decisions = new ArrayList<>();
    private static int ticks = 0;

    private SeaCreatureNear() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(SeaCreatureNear::tick);
    }

    private static NearbyRareCategory cfg() {
        return ModConfig.INSTANCE.fishing.nearby;
    }

    // ---- The selection ----

    /** Does this creature count? Without your own choice: the rare ones yes, the others no - as in the "Rare catch" alert */
    public static boolean wants(SeaCreatures.Creature creature) {
        if (creature == null || creature.hpOnly()) return false;
        return cfg().picks.getOrDefault(creature.name(), creature.rare());
    }

    public static void toggle(SeaCreatures.Creature creature) {
        if (creature == null || creature.hpOnly()) return;
        cfg().picks.put(creature.name(), !wants(creature));
        ModConfig.INSTANCE.saveNow();
    }

    // ---- What is currently nearby (for the box) ----

    /** Is anyone nearby right now? Cheap: the renderer asks in every frame before touching anything */
    public static boolean hasSightings() {
        return !current.isEmpty();
    }

    /** The sightings that can get a box now. A copy */
    public static List<Sighting> sightings() {
        return new ArrayList<>(current.values());
    }

    /** For checks: what the announcements decided */
    static List<String> decisions() {
        return decisions;
    }

    /** For checks: forget everything */
    static void reset() {
        current.clear();
        decidedAt.clear();
        decisions.clear();
        ticks = 0;
    }

    // ---- Tick ----

    private static void tick(Minecraft client) {
        if (!FeatureGate.nearbyRare()) {
            if (!current.isEmpty()) current.clear();
            return;
        }
        if (++ticks < SCAN_TICKS) return;
        ticks = 0;

        if (client.level == null || client.player == null || !GameState.Server.isSkyblock()) {
            if (!current.isEmpty()) current.clear();
            return;
        }
        try {
            scan(client, System.currentTimeMillis());
        } catch (RuntimeException e) {
            // A name tag we do not know should not cripple the alert
            ShokiMod.LOGGER.warn("[NearRare] scan failed: {}", e.toString());
        }
    }

    /** One pass; the clock as a parameter, so that the times can be tested without waiting */
    static void scan(Minecraft client, long now) {
        NearbyRareCategory c = cfg();
        double range = Math.max(c.alertRange, c.hitbox ? c.hitboxRange : 0);
        String map = GameState.Server.map;

        Set<Integer> seenNow = new HashSet<>();
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand stand) || stand.getCustomName() == null) continue;
            // Cheap first: a creature's name tag contains "Lv"
            String plain = stand.getCustomName().getString();
            if (!plain.contains("Lv")) continue;
            double distance = client.player.distanceTo(stand);
            if (distance > range) continue;

            SeaCreatureHp.Parsed parsed = SeaCreatureHp.parse(stand.getId(), SeaCreatureHp.legacy(stand.getCustomName()), plain);
            if (parsed == null) continue;
            SeaCreatures.Creature creature = SeaCreatures.byName(parsed.name());
            if (creature == null || !wants(creature) || !SeaCreatures.availableIn(creature.name(), map)) continue;

            int standId = stand.getId();
            seenNow.add(standId);
            Sighting s = current.computeIfAbsent(standId, id -> new Sighting(id, -1, creature, now));
            s.mobId = mobUnder(client, stand);
            s.lastSeen = now;
            s.distance = distance;
        }

        // Whoever is no longer read is gone
        current.values().removeIf(s -> !seenNow.contains(s.standId) && now - s.lastSeen > GONE_MILLIS);
        decidedAt.values().removeIf(at -> now - at > REMEMBER_MILLIS);

        for (Sighting s : current.values()) {
            if (s.decided || now - s.firstSeen < SETTLE_MILLIS) continue;
            // Far away it is within the box radius, but not yet worth an announcement
            if (s.distance > c.alertRange) continue;
            s.decided = true;
            if (decidedAt.containsKey(s.standId)) continue;
            decidedAt.put(s.standId, now);
            if (RareCatchAlert.announcedRecently(s.creature.name(), CHAT_ALERT_WINDOW_MILLIS)) {
                decisions.add(s.creature.name() + ": suppressed");
                ShokiMod.LOGGER.info("[NearRare] {} at {} blocks - already announced from the chat", s.creature.name(), Math.round(s.distance));
                continue;
            }
            announce(s.creature, s.distance);
        }
    }

    // ---- The mob below the tag ----

    /**
     * Which mob belongs to this name tag. Hypixel spawns the mob first and the tag right after, so the mob has the ID of the
     * tag minus one (Feesh reads it that way too). But this only holds as long as nothing else is created in between - an animal that spawns
     * somewhere nearby slips into the count, and the mob is then two or three IDs before. That is why the ID only counts
     * if there really is one standing below the tag there; otherwise it is the closest one standing below the tag.
     */
    static int mobUnder(Minecraft client, ArmorStand stand) {
        int guessId = stand.getId() - 1;
        Entity guess = client.level.getEntity(guessId);
        if (guess != null && isUnder(guess, stand, GUESS_RADIUS)) return guessId;

        Entity best = null;
        double bestScore = Double.MAX_VALUE;
        for (Entity e : client.level.entitiesForRendering()) {
            if (!isUnder(e, stand, SEARCH_RADIUS)) continue;
            double dx = e.getX() - stand.getX();
            double dz = e.getZ() - stand.getZ();
            double score = dx * dx + dz * dz;
            if (score < bestScore) {
                bestScore = score;
                best = e;
            }
        }
        // Nothing found: stay with the preceding ID, as before
        return best != null ? best.getId() : guessId;
    }

    /** Is this entity below the tag? Same spot seen from above, and the tag above it */
    private static boolean isUnder(Entity e, ArmorStand stand, double radius) {
        if (e == stand || e instanceof ArmorStand || e.isRemoved()) return false;
        double dx = e.getX() - stand.getX();
        double dz = e.getZ() - stand.getZ();
        double above = stand.getY() - e.getY();
        return dx * dx + dz * dz <= radius * radius && above >= -1.0 && above <= 8.0;
    }

    // ---- The announcement ----

    /**
     * Banner, chat line and sound - as for a catch, only with "Nearby" in the line where the catcher otherwise appears.
     * The banner takes the design of "Rare catch", so that there are not two languages on the screen.
     */
    static void announce(SeaCreatures.Creature creature, double distance) {
        NearbyRareCategory c = cfg();
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) return;
        long blocks = Math.round(distance);
        decisions.add(creature.name() + ": shown");

        if (c.banner) {
            BannerDesign look = RareCatchAlert.design();
            String byline = "Nearby - " + blocks + " blocks";
            if (look.background == BannerDesign.Background.TITLE) {
                DropBanner.show(look, byline, RareCatchAlert.feeshTitle(creature, false), "", "",
                        creature.colour(), ItemStack.EMPTY, 0d);
            } else {
                DropBanner.show(look, byline, creature.name(), "", creature.rarity(), creature.colour(), ItemStack.EMPTY, 0d);
            }
        }
        if (c.chatLine) {
            client.player.sendSystemMessage(Component.literal("[ShokiMod] ")
                    .withStyle(ChatFormatting.DARK_AQUA)
                    .append(Component.literal(creature.name()).withStyle(style -> style.withColor(creature.colour()).withBold(true)))
                    .append(Component.literal(" nearby - " + blocks + " blocks").withStyle(ChatFormatting.GRAY)));
        }
        if (c.sound) {
            // The creature's own sound takes precedence; without it the general one from "Rare catch"
            String ton = RareCatchAlert.soundOf(creature);
            if (ton.isBlank()) ton = ModConfig.INSTANCE.fishing.rareCatch.sound;
            if (ton != null && !ton.isBlank()) CustomSoundPlayer.play(ton, AlertVolume.factor(), SeaCreatureNear.class);
        }
        ShokiMod.LOGGER.info("[NearRare] {} at {} blocks", creature.name(), blocks);
    }

    /** The button in the settings: demonstrate once, with a Yeti twelve blocks away */
    public static void test() {
        SeaCreatures.Creature probe = SeaCreatures.byName("Yeti");
        if (probe == null) {
            List<SeaCreatures.Creature> selten = SeaCreatures.rare();
            if (selten.isEmpty()) return;
            probe = selten.get(0);
        }
        announce(probe, 12.0);
    }
}
